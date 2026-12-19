package dev.island.engine

import dev.island.model.ActivityType
import dev.island.model.HideReason
import dev.island.model.IslandActivity
import dev.island.model.IslandMode
import dev.island.model.IslandUiState
import dev.island.model.PriorityOrder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Device and system conditions that affect what the island may show. */
data class Environment(
    val screenOn: Boolean = true,
    val locked: Boolean = false,
    val landscape: Boolean = false,
    val statusBarVisible: Boolean = true,
    val shadeOpen: Boolean = false,
    /** A security-sensitive screen (PIN entry, permission dialog, installer) is in front. */
    val secureScreen: Boolean = false,
    /** Set when something the island depends on is broken (e.g. notification access revoked). */
    val error: String? = null,
)

/** User settings the orchestrator needs. The full settings live in core:data. */
data class EngineSettings(
    val enabled: Boolean = true,
    val idleVisible: Boolean = true,
    val priorityOrder: PriorityOrder = PriorityOrder(),
    val disabledTypes: Set<ActivityType> = emptySet(),
    val redactOnLockScreen: Boolean = true,
    val privacyMode: Boolean = false,
    val showOnLockScreen: Boolean = true,
    /** Allow alerts and landscape player controls when an app hides the status bar. */
    val alertsOverFullscreen: Boolean = true,
    /** Hide while the notification shade is open; otherwise the island stays above it. */
    val hideInShade: Boolean = false,
    val expandedTimeoutMs: Long = 8_000,
)

/** Things the user can ask the island to do through gestures. */
sealed interface UserIntent {
    /** Expand [id], or the current primary when null. */
    data class Expand(val id: String? = null) : UserIntent
    data object Collapse : UserIntent
    data object Minimize : UserIntent
    data object Next : UserIntent
    data object Previous : UserIntent
    data object ShowStack : UserIntent
    /** Dismiss the transient activity being shown. */
    data object DismissTransient : UserIntent
    /** The user is interacting; postpone auto-collapse. */
    data object Touch : UserIntent
    data class Pause(val paused: Boolean) : UserIntent
}

/**
 * Central state machine. Providers publish persistent activities with [setPersistent] and one-off
 * events with [post]; the overlay renders [state] and sends gestures through [intent].
 *
 * Not thread-safe: call it from a single thread (the main thread in the app, a test dispatcher in tests).
 */
class Orchestrator(
    private val scope: CoroutineScope,
    private val maxQueue: Int = 24,
) {
    private val persistent = LinkedHashMap<String, List<IslandActivity>>()
    private val queue = ArrayList<IslandActivity>()
    private var current: IslandActivity? = null
    private var currentJob: Job? = null
    private var expandedId: String? = null
    private var showingStack = false
    private var focusId: String? = null
    private var minimized = false
    private var minimizedIds: Set<String> = emptySet()
    private var paused = false
    private var collapseJob: Job? = null
    private var env = Environment()
    private var settings = EngineSettings()

    private val _state = MutableStateFlow(IslandUiState())
    val state: StateFlow<IslandUiState> = _state.asStateFlow()

    /** Counters for diagnostics (no content is kept). */
    var postedCount = 0L
        private set
    var droppedCount = 0L
        private set

    // ---------------- inputs ----------------

    fun setPersistent(source: String, activities: List<IslandActivity>) {
        val filtered = activities.filter { it.persistent }
        if (persistent[source] == filtered) return
        if (filtered.isEmpty()) persistent.remove(source) else persistent[source] = filtered
        recompute()
    }

    /** Shows a transient activity. Re-posting the same id updates it in place. */
    fun post(activity: IslandActivity) {
        if (activity.type in settings.disabledTypes) return
        postedCount++
        val cur = current
        if (cur != null && cur.id == activity.id) {
            if (cur != activity) {
                current = activity
                armTransientTimeout(activity)
                recompute()
            }
            return
        }
        queue.removeAll { it.id == activity.id }
        queue.add(activity)
        sortQueue()
        while (queue.size > maxQueue) { queue.removeAt(queue.lastIndex); droppedCount++ }
        if (cur == null) {
            showNext()
        } else if (rank(activity) < rank(cur)) {
            // Higher priority interrupts; the interrupted one goes back to the front of its class.
            queue.remove(activity)
            queue.add(0, cur)
            sortQueue()
            show(activity)
        } else {
            recompute()
        }
    }

    /** Removes a transient or queued activity, e.g. when its notification was cleared. */
    fun remove(id: String) {
        queue.removeAll { it.id == id }
        if (current?.id == id) showNext() else recompute()
    }

    fun setEnvironment(e: Environment) {
        if (e == env) return
        val screenTurnedOff = env.screenOn && !e.screenOn
        env = e
        if (screenTurnedOff) { expandedId = null; showingStack = false }
        recompute()
    }

    fun setSettings(s: EngineSettings) {
        if (s == settings) return
        settings = s
        queue.removeAll { it.type in s.disabledTypes }
        if (current?.type in s.disabledTypes) showNext() else recompute()
    }

    fun intent(i: UserIntent) {
        when (i) {
            is UserIntent.Expand -> {
                val id = i.id ?: _state.value.primary?.id
                if (id != null && visiblePersistent().any { it.id == id }) {
                    expandedId = id; showingStack = false; minimized = false
                    armCollapse()
                }
            }
            UserIntent.Collapse -> { expandedId = null; showingStack = false; collapseJob?.cancel() }
            UserIntent.Minimize -> {
                minimized = true
                minimizedIds = visiblePersistent().map { it.id }.toSet()
                expandedId = null; showingStack = false
            }
            UserIntent.Next, UserIntent.Previous -> {
                val list = visiblePersistent()
                if (list.size > 1) {
                    val idx = list.indexOfFirst { it.id == _state.value.primary?.id }.coerceAtLeast(0)
                    val step = if (i == UserIntent.Next) 1 else -1
                    focusId = list[(idx + step).mod(list.size)].id
                    expandedId = null
                }
            }
            UserIntent.ShowStack -> if (visiblePersistent().size > 2) { showingStack = true; expandedId = null; armCollapse() }
            UserIntent.DismissTransient -> if (current != null) { showNext(); return }
            UserIntent.Touch -> if (expandedId != null || showingStack) armCollapse()
            is UserIntent.Pause -> paused = i.paused
        }
        recompute()
    }

    // ---------------- internals ----------------

    private fun rank(a: IslandActivity) = settings.priorityOrder.rank(a.priority)

    private fun sortQueue() {
        // Stable sort keeps arrival order within the same priority.
        val sorted = queue.sortedBy { rank(it) }
        queue.clear(); queue.addAll(sorted)
    }

    private fun showNext() {
        currentJob?.cancel()
        current = null
        if (queue.isNotEmpty()) show(queue.removeAt(0)) else recompute()
    }

    private fun show(a: IslandActivity) {
        current = a
        armTransientTimeout(a)
        recompute()
    }

    private fun armTransientTimeout(a: IslandActivity) {
        currentJob?.cancel()
        currentJob = scope.launch {
            delay(a.timeoutMs)
            if (current?.id == a.id) showNext()
        }
    }

    private fun armCollapse() {
        collapseJob?.cancel()
        collapseJob = scope.launch {
            delay(settings.expandedTimeoutMs)
            expandedId = null; showingStack = false
            recompute()
        }
    }

    private fun visiblePersistent(): List<IslandActivity> =
        persistent.values.flatten()
            .filter { it.type !in settings.disabledTypes }
            .filter { !env.landscape || env.statusBarVisible || it.type == ActivityType.MEDIA || it.type == ActivityType.INCOMING_CALL }
            .withIndex()
            .sortedWith(compareBy({ rank(it.value) }, { it.index }))
            .map { it.value }

    private fun recompute() {
        val all = visiblePersistent()
        val locked = env.locked
        val redact = (locked && settings.redactOnLockScreen) || settings.privacyMode
        fun hidden(r: HideReason, mode: IslandMode = IslandMode.HIDDEN) =
            IslandUiState(mode = mode, hideReason = r, locked = locked, redact = redact, landscape = env.landscape)

        val next: IslandUiState = run {
            if (!settings.enabled) return@run hidden(HideReason.DISABLED)
            if (!env.screenOn) return@run hidden(HideReason.SCREEN_OFF)
            if (env.shadeOpen && settings.hideInShade) return@run hidden(HideReason.SHADE_OPEN)
            if (locked && !settings.showOnLockScreen) return@run hidden(HideReason.NONE)
            if (env.secureScreen) return@run hidden(HideReason.SECURE_SCREEN, IslandMode.SUSPENDED)
            if (paused) return@run hidden(HideReason.USER_PAUSED, IslandMode.SUSPENDED)

            val base = IslandUiState(locked = locked, redact = redact, landscape = env.landscape, stack = all)
            val incoming = all.firstOrNull { it.type == ActivityType.INCOMING_CALL }
            if (incoming != null) {
                return@run base.copy(mode = IslandMode.INTERACTIVE, primary = incoming, expanded = true)
            }

            val fullscreen = !env.statusBarVisible
            val cur = current
            if (cur != null && (!fullscreen || settings.alertsOverFullscreen)) {
                val mode = when (cur.type) {
                    ActivityType.NOTIFICATION -> IslandMode.NOTIFICATION
                    ActivityType.CHARGING -> IslandMode.CHARGING
                    ActivityType.BLUETOOTH -> if (cur.popup) IslandMode.NOTIFICATION else IslandMode.COMPACT
                    ActivityType.TIMER_DONE -> IslandMode.INTERACTIVE
                    else -> IslandMode.COMPACT
                }
                return@run base.copy(
                    mode = mode, primary = cur,
                    expanded = mode == IslandMode.NOTIFICATION || mode == IslandMode.INTERACTIVE,
                    queued = queue.size,
                )
            }
            if (fullscreen && !(env.landscape && settings.alertsOverFullscreen && all.isNotEmpty())) {
                return@run hidden(HideReason.FULLSCREEN)
            }

            if (showingStack && all.size > 2) {
                return@run base.copy(mode = IslandMode.EXPANDED, primary = all.first(), showingStack = true, expanded = true)
            }
            expandedId?.let { id ->
                all.firstOrNull { it.id == id }?.let { a ->
                    val interactive = a.actions.isNotEmpty() || a.media != null
                    return@run base.copy(mode = if (interactive) IslandMode.INTERACTIVE else IslandMode.EXPANDED, primary = a, expanded = true)
                }
                expandedId = null
            }
            if (all.isEmpty()) {
                minimized = false
                return@run when {
                    env.error != null -> base.copy(mode = IslandMode.ERROR)
                    settings.idleVisible || locked -> base.copy(mode = IslandMode.IDLE)
                    else -> hidden(HideReason.NONE)
                }
            }
            // A new activity ends minimized mode.
            if (minimized && all.any { it.id !in minimizedIds }) minimized = false
            val focused = all.firstOrNull { it.id == focusId }
            if (focused == null) focusId = null
            val ordered = if (focused != null) listOf(focused) + (all - focused) else all
            if (minimized) return@run base.copy(mode = IslandMode.MINIMAL, primary = ordered.first())
            when (ordered.size) {
                1 -> base.copy(mode = IslandMode.COMPACT, primary = ordered[0])
                2 -> base.copy(mode = IslandMode.DUAL, primary = ordered[0], secondary = ordered[1])
                else -> base.copy(mode = IslandMode.MULTIPLE, primary = ordered[0], secondary = ordered[1])
            }
        }
        _state.value = next
    }
}

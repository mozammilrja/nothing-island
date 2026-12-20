package dev.island

import dev.island.model.ThemeMode
import kotlinx.coroutines.flow.first
import dev.island.overlay.IslandPalette
import dev.island.model.ThemeResolver
import android.content.res.Configuration
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.animation.ValueAnimator
import androidx.core.app.NotificationManagerCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.island.data.DiagnosticsLog
import dev.island.data.SettingsRepository
import dev.island.engine.EngineSettings
import dev.island.engine.Environment
import dev.island.engine.Orchestrator
import dev.island.engine.UserIntent
import dev.island.integrations.ActionResult
import dev.island.integrations.ActivityProvider
import dev.island.integrations.ActivitySink
import dev.island.integrations.BatteryProvider
import dev.island.integrations.BluetoothProvider
import dev.island.integrations.CalendarProvider
import dev.island.integrations.MediaProvider
import dev.island.integrations.NotificationProvider
import dev.island.integrations.SystemEventsProvider
import dev.island.integrations.TelecomProvider
import dev.island.model.ActivityType
import dev.island.model.Gesture
import dev.island.model.GestureAction
import dev.island.model.Glyph
import dev.island.model.IslandActivity
import dev.island.model.IslandMode
import dev.island.model.IslandSettings
import dev.island.model.IslandUiState
import dev.island.model.PriorityClass
import dev.island.model.PriorityOrder
import dev.island.overlay.RenderConfig
import dev.island.fitness.island.FitnessIslandProvider
import dev.island.fitness.ui.FitnessRoutes
import dev.island.timer.TimerProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** What the host (the accessibility service) must do after a gesture. */
sealed interface HostEffect {
    data class Launch(val intent: PendingIntent, val fallbackPackage: String? = null) : HostEffect
    data class LaunchApp(val packageName: String) : HostEffect
    data class Reply(val activityId: String, val actionId: String, val label: String) : HostEffect
    data object OpenTroubleshooting : HostEffect
    data object InCallScreen : HostEffect
    data object OpenShade : HostEffect
}

/** Keep the tapped player as a fallback if Android cancels its session activity before delivery. */
internal fun openPlayer(packageName: String, intent: PendingIntent?): HostEffect {
    if (intent == null || !intent.isActivity) return HostEffect.LaunchApp(packageName)
    return HostEffect.Launch(intent, fallbackPackage = packageName)
}

/** Live activities open the controls for the tapped session. Other alerts use their provider's intent. */
internal fun fitnessControlRoute(activityId: String): String? = when (activityId) {
    "fitness:workout" -> FitnessRoutes.ACTIVE_WORKOUT
    "fitness:rest" -> FitnessRoutes.REST_TIMER
    "fitness:mindful" -> FitnessRoutes.RECOVERY
    "fitness:hydration_reminder" -> FitnessRoutes.HYDRATION
    else -> null
}

/**
 * Owns the orchestrator and every provider while the island is running. All calls happen on the main thread;
 * provider callbacks from other threads are posted to it.
 */
@Singleton
class IslandRuntime @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepo: SettingsRepository,
    private val diagnostics: DiagnosticsLog,
    val media: MediaProvider,
    val notifications: NotificationProvider,
    val battery: BatteryProvider,
    val bluetooth: BluetoothProvider,
    val system: SystemEventsProvider,
    val telecom: TelecomProvider,
    val calendar: CalendarProvider,
    val timers: TimerProvider,
    val fitness: FitnessIslandProvider,
    private val rulesDao: dev.island.data.AppRuleDao,
) {
    private val main = Handler(Looper.getMainLooper())
    private var scope: CoroutineScope? = null
    private var orchestrator: Orchestrator? = null

    private val providers: List<ActivityProvider> = listOf(notifications, media, telecom, battery, bluetooth, system, calendar, timers, fitness)

    private val _state = MutableStateFlow(IslandUiState())
    /** The island state, also available to the app UI (live preview, diagnostics). */
    val state: StateFlow<IslandUiState> = _state.asStateFlow()

    private val _settings = MutableStateFlow(IslandSettings())
    val settings: StateFlow<IslandSettings> = _settings.asStateFlow()

    private val _running = MutableStateFlow(false)
    val running: StateFlow<Boolean> = _running.asStateFlow()

    private var env = Environment()

    /** Rolling render statistics (written by the overlay host). */
    @Volatile var framesDrawn = 0L
    @Volatile var stateUpdates = 0L
    val startedAt get() = startedAtElapsed
    private var startedAtElapsed = 0L

    var listenerComponent: ComponentName? = null
        set(value) { field = value; media.listenerComponent = value }

    private val sink = object : ActivitySink {
        override fun setPersistent(source: String, activities: List<IslandActivity>) = onMain { orchestrator?.setPersistent(source, activities) }
        override fun post(activity: IslandActivity) = onMain { orchestrator?.post(activity) }
        override fun remove(id: String) = onMain { orchestrator?.remove(id) }
    }

    private fun onMain(f: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) f() else main.post(f)
    }

    /**
     * Default app choice (user request): every app shows on the island except the SMS app ("Messages"). Done once,
     * so switching Messages back on in the Apps screen sticks.
     */
    private suspend fun applySmsDefaultOff() {
        if (settingsRepo.settings.first().smsDefaultOffApplied) return
        val pm = context.packageManager
        val candidates = listOfNotNull(
            runCatching { android.provider.Telephony.Sms.getDefaultSmsPackage(context) }.getOrNull(),
            "com.google.android.apps.messaging", "com.android.messaging", "com.samsung.android.messaging",
        ).distinct().filter { runCatching { pm.getPackageInfo(it, 0) }.isSuccess }
        val existing = rulesDao.all().associateBy { it.packageName }
        rulesDao.upsertAll(candidates.map { (existing[it] ?: dev.island.data.AppRule(it)).copy(blocked = true) })
        settingsRepo.update { it.copy(smsDefaultOffApplied = true) }
    }

    fun start() {
        if (orchestrator != null) return
        val s = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        scope = s
        startedAtElapsed = SystemClock.elapsedRealtime()
        val o = Orchestrator(s)
        orchestrator = o
        s.launch {
            o.state.collect {
                stateUpdates++
                if (it.mode != _state.value.mode || it.hideReason != _state.value.hideReason) android.util.Log.i("Island", "mode ${it.mode} hide=${it.hideReason}")
                _state.value = it
            }
        }
        s.launch {
            settingsRepo.settings.collect { set ->
                _settings.value = set
                o.setSettings(set.toEngineSettings())
            }
        }
        s.launch(Dispatchers.IO) { applySmsDefaultOff() }
        telecom.notificationShowsCall = { notifications.hasCallNotification() }
        media.notificationIntent = { pkg, token -> IslandNotificationListener.instance?.mediaIntent(pkg, token) }
        system.onInterruptionFilter = { notifications.interruptionFilter = it }
        timers.openTimers = MainActivity.pendingIntent(context, MainActivity.ROUTE_TIMER)
        fitness.openFitnessIntent = MainActivity.pendingIntent(context, MainActivity.ROUTE_FITNESS)
        listenerComponent = ComponentName(context, IslandNotificationListener::class.java)
        providers.forEach { p -> runCatching { p.start(sink) }.onFailure { diagnostics.log(s, "provider_error", "${p.id}: ${it.javaClass.simpleName}") } }
        IslandNotificationListener.instance?.snapshot()
        checkHealth()
        _running.value = true
        diagnostics.log(s, "island_started")
    }

    fun stop() {
        providers.forEach { runCatching { it.stop() } }
        scope?.let { diagnostics.log(it, "island_stopped") }
        scope?.cancel()
        scope = null
        orchestrator = null
        _running.value = false
        _state.value = IslandUiState()
    }

    fun setEnvironment(e: Environment) {
        if (e != env) android.util.Log.i("Island", "env screen=${e.screenOn} locked=${e.locked} land=${e.landscape} bar=${e.statusBarVisible} shade=${e.shadeOpen} secure=${e.secureScreen} err=${e.error}")
        env = e
        orchestrator?.setEnvironment(e)
    }

    fun environment() = env

    /** Re-checks things the island depends on and raises the error state when something is off. */
    fun checkHealth() {
        val listener = NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
        val err = if (!listener) "Notification access is off" else null
        if (err != env.error) setEnvironment(env.copy(error = err))
    }

    fun intent(i: UserIntent) = orchestrator?.intent(i)
    fun post(a: IslandActivity) = sink.post(a)
    fun counters() = (orchestrator?.postedCount ?: 0) to (orchestrator?.droppedCount ?: 0)

    private fun systemDark() =
        context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

    /**
     * The theme's colour for island highlights: wallpaper colour for Material You (a light tone, readable on black),
     * otherwise the same accent as the app (Nothing red / custom accent; none for monochrome).
     */
    private fun themeAccent(s: IslandSettings): Int? = when (s.themeMode) {
        ThemeMode.DYNAMIC -> runCatching { context.getColor(android.R.color.system_accent1_200) }.getOrNull()
        else -> ThemeResolver.alertAccent(s)?.toInt()
    }

    fun renderConfig(s: IslandSettings): RenderConfig {
        val power = context.getSystemService(PowerManager::class.java)
        val saver = s.lowPowerAnimations && power.isPowerSaveMode
        return RenderConfig(
            scale = s.sizeScale,
            expandedMarginDp = s.expandedMarginDp,
            outline = s.outline || s.highContrast,
            alertAccent = ThemeResolver.alertAccent(s)?.toInt(),
            themeAccent = themeAccent(s),
            expandedPalette = when (ThemeResolver.islandCard(s, systemDark())) {
                ThemeResolver.Card.BLACK -> IslandPalette.Black
                ThemeResolver.Card.DARK -> IslandPalette.Dark
                ThemeResolver.Card.LIGHT -> IslandPalette.Light
                ThemeResolver.Card.HIGH_CONTRAST -> IslandPalette.HighContrast
            },
            dotDigits = s.dotMatrixDigits,
            showLock = dev.island.model.SystemActivity.LOCK in s.systemActivities,
            reducedMotion = s.reducedMotion || !ValueAnimator.areAnimatorsEnabled(),
            bounciness = if (saver) 0f else s.bounciness,
            speed = s.animationSpeed,
            waveform = s.waveformStyle,
            showArt = s.showAlbumArt,
            showProgress = s.showProgress,
            showActions = s.notificationActions,
            maxFps = if (saver) 30 else s.maxAnimationFps,
        )
    }

    /** Decides what a gesture does, following the user's gesture settings. */
    fun onGesture(g: Gesture, target: IslandActivity?, zone: String?): HostEffect? {
        val o = orchestrator ?: return null
        val st = _state.value
        o.intent(UserIntent.Touch)
        if (st.mode == IslandMode.ERROR && g == Gesture.TAP) return HostEffect.OpenTroubleshooting
        if (zone == "outside") {
            if (st.expanded || st.showingStack) o.intent(UserIntent.Collapse)
            return null
        }
        // Resting island (nothing showing): tap reopens recent music, swipe down opens the shade as the status bar would.
        if (target == null && st.mode == IslandMode.IDLE) {
            return when (g) {
                Gesture.TAP -> media.sessionPackage?.let { openPlayer(it, media.sessionIntent()) }
                Gesture.SWIPE_DOWN -> HostEffect.OpenShade
                else -> null
            }
        }
        if (g == Gesture.TAP && zone != null) {
            when {
                zone.startsWith("action:") && target != null -> return action(target, zone.removePrefix("action:"))
                (zone.startsWith("media:") || zone.startsWith("seek:")) && target != null -> return action(target, zone)
                zone.startsWith("stack:") -> { o.intent(UserIntent.Expand(zone.removePrefix("stack:"))); return null }
                zone == "bubble" && target != null -> { o.intent(UserIntent.Expand(target.id)); return null }
            }
        }
        val s = _settings.value
        return when (s.gesture(g)) {
            GestureAction.NONE -> null
            GestureAction.OPEN_APP -> open(target)
            GestureAction.EXPAND -> { if (target != null) o.intent(UserIntent.Expand(target.id)); null }
            GestureAction.COLLAPSE -> { o.intent(UserIntent.Collapse); null }
            GestureAction.DISMISS -> {
                if (target?.type == ActivityType.BLUETOOTH) bluetooth.dismissPopup()
                if (target != null && !target.persistent) o.intent(UserIntent.DismissTransient) else o.intent(UserIntent.Collapse)
                null
            }
            GestureAction.NEXT -> { o.intent(UserIntent.Next); null }
            GestureAction.PREVIOUS -> { o.intent(UserIntent.Previous); null }
            GestureAction.PLAY_PAUSE -> {
                val player = target?.takeIf { it.type == ActivityType.MEDIA }?.id ?: "media:"
                media.onAction(player, "media:play")
                null
            }
            GestureAction.SHOW_STACK -> { o.intent(UserIntent.ShowStack); null }
            GestureAction.MINIMIZE -> { o.intent(UserIntent.Minimize); null }
        }
    }

    private fun providerFor(a: IslandActivity) = providers.firstOrNull { it.owns(a.id) }

    private fun open(target: IslandActivity?): HostEffect? {
        val o = orchestrator ?: return null
        target ?: return null
        if (target.type == ActivityType.INCOMING_CALL || target.type == ActivityType.ONGOING_CALL) {
            providerFor(target)?.openIntent(target.id)?.let { return HostEffect.Launch(it) }
            return HostEffect.InCallScreen
        }
        val pi = fitnessControlRoute(target.id)?.let { MainActivity.pendingIntent(context, it) }
            ?: providerFor(target)?.openIntent(target.id)
        if (target.type == ActivityType.BLUETOOTH) bluetooth.dismissPopup()
        if (!target.persistent) o.intent(UserIntent.DismissTransient) else if (_state.value.expanded) o.intent(UserIntent.Collapse)
        val pkg = target.packageName
        return when {
            target.type == ActivityType.MEDIA && pkg != null -> openPlayer(pkg, pi)
            pi != null -> HostEffect.Launch(pi)
            pkg != null -> HostEffect.LaunchApp(pkg)
            else -> { o.intent(UserIntent.Expand(target.id)); null }
        }
    }

    private fun action(target: IslandActivity, actionId: String): HostEffect? {
        val p = providerFor(target) ?: return null
        return when (val r = p.onAction(target.id, actionId)) {
            is ActionResult.Launch -> HostEffect.Launch(r.intent)
            is ActionResult.NeedsInput -> HostEffect.Reply(r.activityId, r.actionId, r.label)
            ActionResult.Done, ActionResult.NotHandled -> null
        }
    }

    /** Called by the quick-reply screen. */
    fun reply(activityId: String, actionId: String, text: String): Boolean {
        val p = providers.firstOrNull { it.owns(activityId) } ?: return false
        return p.onAction(activityId, actionId, text) == ActionResult.Done
    }

    /**
     * Shows the system's reason after the in-app biometric prompt ends with an error (lockout, no hardware).
     * Only real BiometricPrompt results reach here; the island is hidden while the prompt itself is on screen.
     */
    fun showAuthenticationError(reason: String) = post(
        IslandActivity(
            id = "app:auth", type = ActivityType.AUTH, priority = PriorityClass.BACKGROUND, persistent = false,
            title = reason.ifBlank { "Authentication unavailable" }, glyph = Glyph.FINGERPRINT, accent = IslandActivity.RED,
            timeoutMs = 2_500, origin = IslandActivity.Origin.NATIVE,
        )
    )

    /** Shows the unlock animation after the in-app biometric lock succeeds. */
    fun showAuthenticated() = post(
        IslandActivity(
            id = "app:auth", type = ActivityType.AUTH, priority = PriorityClass.BACKGROUND, persistent = false, title = "Unlocked",
            glyph = Glyph.UNLOCK, accent = IslandActivity.GREEN, timeoutMs = 1200, origin = IslandActivity.Origin.NATIVE,
        )
    )
}

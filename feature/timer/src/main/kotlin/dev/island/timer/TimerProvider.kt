package dev.island.timer

import kotlinx.coroutines.flow.distinctUntilChanged

import kotlinx.coroutines.flow.map

import android.app.PendingIntent
import android.content.Context
import android.os.SystemClock
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.island.data.LapEntity
import dev.island.data.SettingsRepository
import dev.island.data.StopwatchEntity
import dev.island.data.TimerEntity
import dev.island.data.TimerState
import dev.island.integrations.ActionResult
import dev.island.integrations.ActivityProvider
import dev.island.integrations.ActivitySink
import dev.island.model.ActionStyle
import dev.island.model.ActivityAction
import dev.island.model.ActivityType
import dev.island.model.Chrono
import dev.island.model.Glyph
import dev.island.model.IslandActivity
import dev.island.model.LiveSource
import dev.island.model.PriorityClass
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** Shows the app's own timers and stopwatch in the island, with pause / +1 min / stop / lap controls. */
@Singleton
class TimerProvider @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repo: TimerRepository,
    private val settingsRepo: SettingsRepository,
) : ActivityProvider {
    override val id = "timer"

    /** Set by the app: opens the timer screen. */
    var openTimers: PendingIntent? = null

    private var sink: ActivitySink? = null
    private var scope: CoroutineScope? = null
    private val ringingShown = HashSet<Long>()
    private val timeFormat = android.text.format.DateFormat.getTimeFormat(context)

    override fun start(sink: ActivitySink) {
        this.sink = sink
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main).also { s ->
            s.launch(Dispatchers.IO) {
                settingsRepo.settings.map { it.timerLockScreenCard }.distinctUntilChanged().collect { repo.syncLive() }
            }
            s.launch {
                combine(repo.timersFlow, repo.stopwatchFlow, repo.lapsFlow, settingsRepo.settings) { t, sw, laps, set ->
                    if (LiveSource.TIMERS in set.liveSources) Triple(t, sw, laps) else Triple(emptyList(), null, emptyList())
                }.collectLatest { (t, sw, laps) -> publish(t, sw, laps) }
            }
        }
    }

    override fun stop() {
        scope?.cancel()
        sink?.setPersistent(id, emptyList())
        sink = null
    }

    private fun publish(timers: List<TimerEntity>, sw: StopwatchEntity?, laps: List<LapEntity>) {
        val s = sink ?: return
        val now = SystemClock.elapsedRealtime()
        val list = ArrayList<IslandActivity>()
        for (t in timers) {
            when (t.state) {
                TimerState.RUNNING, TimerState.PAUSED -> list += run {
                    // After "+1 min" the time left can exceed the original duration; keep the progress bar meaningful.
                    val total = maxOf(t.durationMs, TimerMath.remaining(t, now))
                    IslandActivity(
                    id = "$id:t:${t.id}", type = ActivityType.TIMER, priority = PriorityClass.TIMER_COMPLETION, persistent = true,
                    title = t.label, subtitle = if (t.state == TimerState.PAUSED) "Paused" else "Ends at " + timeFormat.format(java.util.Date(t.endAtWall)), appName = "Island timer",
                    glyph = Glyph.TIMER, accent = IslandActivity.ORANGE,
                    chrono = if (t.state == TimerState.RUNNING) Chrono(zeroAtElapsed = t.endAtElapsed, countDown = true, totalMs = total)
                    else Chrono(frozenMs = t.remainingMs, countDown = true, totalMs = total),
                    actions = listOf(
                        if (t.state == TimerState.RUNNING) ActivityAction("pause", "Pause", ActionStyle.PRIMARY) else ActivityAction("resume", "Resume", ActionStyle.PRIMARY),
                        ActivityAction("add", "+1 min"),
                        ActivityAction("cancel", "Cancel"),
                    ),
                    origin = IslandActivity.Origin.NATIVE,
                    )
                }
                TimerState.RINGING -> {
                    val done = IslandActivity(
                        id = "$id:done:${t.id}", type = ActivityType.TIMER_DONE, priority = PriorityClass.TIMER_COMPLETION, persistent = false,
                        title = t.label, subtitle = "Time's up", appName = "Island timer", glyph = Glyph.TIMER, accent = IslandActivity.ORANGE,
                        trailing = "0:00", timeoutMs = 60_000,
                        actions = listOf(ActivityAction("stop", "Stop", ActionStyle.PRIMARY), ActivityAction("add", "+1 min")),
                        origin = IslandActivity.Origin.NATIVE,
                    )
                    if (ringingShown.add(t.id)) s.post(done)
                }
                TimerState.IDLE -> {}
            }
            if (t.state != TimerState.RINGING && ringingShown.remove(t.id)) s.remove("$id:done:${t.id}")
        }
        if (sw != null && (sw.running || sw.accumulatedMs > 0)) {
            val elapsed = TimerMath.stopwatchElapsed(sw, now)
            list += IslandActivity(
                id = "$id:sw", type = ActivityType.STOPWATCH, priority = PriorityClass.TIMER_COMPLETION, persistent = true,
                title = "Stopwatch", subtitle = if (laps.isNotEmpty()) "Lap ${laps.size + 1}" else if (sw.running) "Running" else "Paused",
                appName = "Island stopwatch", glyph = Glyph.STOPWATCH, accent = IslandActivity.ORANGE,
                chrono = if (sw.running) Chrono(zeroAtElapsed = now - elapsed) else Chrono(frozenMs = elapsed),
                actions = listOf(
                    ActivityAction(if (sw.running) "sw-pause" else "sw-start", if (sw.running) "Pause" else "Resume", ActionStyle.PRIMARY),
                    ActivityAction(if (sw.running) "sw-lap" else "sw-reset", if (sw.running) "Lap" else "Reset"),
                ),
                origin = IslandActivity.Origin.NATIVE,
            )
        }
        s.setPersistent(id, list)
    }

    override fun onAction(activityId: String, actionId: String, input: String?): ActionResult {
        val tid = activityId.substringAfterLast(':').toLongOrNull()
        scope?.launch {
            when (actionId) {
                "pause" -> tid?.let { repo.pause(it) }
                "resume" -> tid?.let { repo.start(it) }
                "add" -> tid?.let { repo.addMinute(it) }
                "cancel" -> tid?.let { repo.reset(it) }
                "stop" -> tid?.let { repo.stopRinging(it) }
                "sw-pause", "sw-start" -> repo.stopwatchToggle()
                "sw-lap" -> repo.lap()
                "sw-reset" -> repo.stopwatchReset()
            }
        }
        return ActionResult.Done
    }

    override fun openIntent(activityId: String): PendingIntent? = openTimers
}

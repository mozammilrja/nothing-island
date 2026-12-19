package dev.island.widgets

import android.content.Context
import android.os.SystemClock
import android.text.format.DateFormat
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.island.IslandRuntime
import dev.island.data.CountdownDao
import dev.island.data.TimerState
import dev.island.data.WidgetRepository
import dev.island.integrations.BatteryProvider
import dev.island.integrations.BluetoothProvider
import dev.island.integrations.CalendarProvider
import dev.island.integrations.FitnessProvider
import dev.island.integrations.HabitProvider
import dev.island.integrations.ImageStore
import dev.island.integrations.SystemTelemetryProvider
import dev.island.integrations.WeatherProvider
import dev.island.model.ActivityType
import dev.island.timer.TimerMath
import dev.island.timer.TimerRepository
import kotlinx.coroutines.flow.first
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** Builds live [WidgetSnapshot] instances using shared repositories and telemetry providers. */
@Singleton
class WidgetSnapshotBuilder @Inject constructor(
    @ApplicationContext private val context: Context,
    private val runtime: IslandRuntime,
    private val images: ImageStore,
    private val timers: TimerRepository,
    private val countdowns: CountdownDao,
    private val widgetRepo: WidgetRepository,
    private val weather: WeatherProvider,
    private val battery: BatteryProvider,
    private val bluetooth: BluetoothProvider,
    private val calendar: CalendarProvider,
    private val telemetry: SystemTelemetryProvider,
    private val habits: HabitProvider,
    private val fitness: FitnessProvider,
) {
    private data class CachedMusic(val art: WidgetArt.Music, val packageName: String?, val sessionId: String?)
    @Volatile private var lastMusic: CachedMusic? = null

    suspend fun build(
        sampleFitness: Boolean = false,
        refreshWeatherIfStale: Boolean = false,
    ): WidgetSnapshot {
        val studio = widgetRepo.currentStudio()
        val nowWall = System.currentTimeMillis()
        val nowElapsed = SystemClock.elapsedRealtime()

        val musicPair = resolveMusic(nowElapsed)
        val timerTriple = resolveTimer(nowElapsed)
        val sw = timers.stopwatchFlow.first()
        val swRunning = sw?.running == true
        val swElapsed = if (swRunning) sw!!.accumulatedMs + (nowElapsed - sw.startAtElapsed).coerceAtLeast(0L) else (sw?.accumulatedMs ?: 0L)
        val cdList = resolveCountdowns(nowWall)
        val calEvents = if (calendar.hasPermission()) calendar.upcomingEvents(31) else emptyList()

        return WidgetSnapshot(
            nowWallMs = nowWall,
            nowElapsedMs = nowElapsed,
            is24Hour = DateFormat.is24HourFormat(context),
            worldTimeZones = studio.worldCities,
            weather = weather.currentStatus(refreshIfStale = refreshWeatherIfStale),
            battery = battery.snapshot(),
            bluetooth = bluetooth.currentAudioSnapshot(),
            music = musicPair?.art,
            musicSessionId = musicPair?.sessionId,
            musicPackage = musicPair?.packageName,
            timer = timerTriple.first,
            timerId = timerTriple.second,
            timerEndAtElapsed = timerTriple.third,
            stopwatch = WidgetArt.Stopwatch(swElapsed, swRunning),
            countdown = cdList.firstOrNull(),
            countdowns = cdList,
            calendarPermitted = calendar.hasPermission(),
            calendarEvents = calEvents,
            cpu = telemetry.cpu(),
            ram = telemetry.ram(),
            storage = telemetry.storage(),
            network = telemetry.network(),
            habits = habits.snapshot(35),
            fitness = fitness.sampleAndSnapshot(studio.dailyStepGoal, sampleHardware = sampleFitness),
            islandState = runtime.state.value,
            islandSettings = runtime.settings.value,
            smartConfig = studio.smartConfig,
        )
    }

    private fun resolveMusic(nowElapsed: Long): CachedMusic? {
        val a = WidgetUpdater.selectMusicActivity(
            runtime.state.value.stack,
            runtime.media.activeActivity(),
        ) { runtime.media.isMusicPackage(it) }
        if (a == null) {
            lastMusic?.takeIf { runtime.media.isMusicPackage(it.packageName) }?.let { last ->
                return last.copy(
                    art = last.art.copy(playing = false, progress = null),
                    sessionId = null,
                ).also { lastMusic = it }
            }
            val pkg = WidgetUpdater.lastMusicPackage(context) ?: return null
            val label = runCatching {
                context.packageManager.getApplicationLabel(context.packageManager.getApplicationInfo(pkg, 0)).toString()
            }.getOrNull() ?: return null
            return CachedMusic(WidgetArt.Music(label, "Tap play to resume", label, null, false, null, true, true), pkg, null)
        }
        a.packageName?.takeIf { runtime.media.isMusicPackage(it) && context.packageManager.getLaunchIntentForPackage(it) != null }
            ?.let { pkg ->
                if (pkg != WidgetUpdater.lastMusicPackage(context)) {
                    WidgetUpdater.saveLastMusicPackage(context, pkg)
                }
            }
        val m = a.media
        val progress = m?.takeIf { it.durationMs > 0 }?.let { it.positionNow(nowElapsed).toFloat() / it.durationMs }
        val art = WidgetArt.Music(
            app = a.appName.ifBlank { "Music" },
            title = a.title,
            artist = a.subtitle,
            art = a.imageKey?.let { images.image(it) },
            playing = m?.playing == true,
            progress = progress,
            canPrev = m?.canSkipPrev ?: true,
            canNext = m?.canSkipNext ?: true,
            playbackKnown = m?.playbackKnown ?: true,
        )
        return CachedMusic(art, a.packageName, a.id).also { lastMusic = it }
    }

    private suspend fun resolveTimer(nowElapsed: Long): Triple<WidgetArt.Timer?, Long?, Long?> {
        val ours = timers.timersFlow.first().filter { it.state != TimerState.IDLE }
            .minByOrNull { if (it.state == TimerState.RUNNING) TimerMath.remaining(it, nowElapsed) else Long.MAX_VALUE }
        if (ours != null) {
            val rem = if (ours.state == TimerState.RINGING) 0L else TimerMath.remaining(ours, nowElapsed)
            return Triple(
                WidgetArt.Timer(ours.label, rem, ours.durationMs, ours.state == TimerState.RUNNING, ours = true),
                ours.id,
                if (ours.state == TimerState.RUNNING) nowElapsed + rem else null,
            )
        }
        val other = runtime.state.value.stack.firstOrNull {
            it.type == ActivityType.TIMER && !it.id.startsWith("timer:") && it.chrono?.countDown == true
        }
        val ch = other?.chrono
        if (other != null && ch != null) {
            val rem = ch.valueMs(nowElapsed) ?: 0
            return Triple(
                WidgetArt.Timer(other.appName.ifBlank { other.title }, rem, ch.totalMs ?: 0, ch.running, ours = false),
                null,
                if (ch.running) nowElapsed + rem else null,
            )
        }
        return Triple(null, null, null)
    }

    private suspend fun resolveCountdowns(nowWall: Long): List<WidgetArt.Countdown> {
        val fmt = SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
        return countdowns.observe().first().filter { it.targetWall > nowWall }.sortedBy { it.targetWall }.map { next ->
            val left = next.targetWall - nowWall
            val days = TimeUnit.MILLISECONDS.toDays(left)
            val hours = TimeUnit.MILLISECONDS.toHours(left)
            val (big, unit) = when {
                days >= 1 -> "$days" to if (days == 1L) "DAY" else "DAYS"
                hours >= 1 -> "$hours" to if (hours == 1L) "HOUR" else "HOURS"
                else -> "${TimeUnit.MILLISECONDS.toMinutes(left).coerceAtLeast(1)}" to "MIN"
            }
            WidgetArt.Countdown(next.title, big, unit, fmt.format(Date(next.targetWall)))
        }
    }
}

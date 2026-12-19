package dev.island.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.os.BatteryManager
import android.os.Bundle
import android.os.SystemClock
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.Settings
import android.util.SizeF
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import dev.island.IslandRuntime
import dev.island.MainActivity
import dev.island.R
import dev.island.data.CountdownDao
import dev.island.data.SettingsRepository
import dev.island.data.WidgetRepository
import dev.island.integrations.HabitProvider
import dev.island.integrations.ImageStore
import dev.island.integrations.WeatherProvider
import dev.island.model.ActivityType
import dev.island.model.IslandActivity
import dev.island.model.ThemeResolver
import dev.island.model.WaveformStyle
import dev.island.model.WidgetCategory
import dev.island.model.WidgetKind
import dev.island.timer.TimerRepository
import dev.island.ui.Routes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.TimeUnit

@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetDeps {
    fun runtime(): IslandRuntime
    fun timers(): TimerRepository
    fun countdowns(): CountdownDao
    fun images(): ImageStore
    fun widgetRepo(): WidgetRepository
    fun settingsRepo(): SettingsRepository
    fun snapshotBuilder(): WidgetSnapshotBuilder
    fun habits(): HabitProvider
    fun weather(): WeatherProvider
}

/**
 * Builds and pushes widget content across all 40 Nothing Island widgets.
 * Only placed widget kinds are rendered; unplaced widgets cost zero work.
 */
object WidgetUpdater {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val hitIds = intArrayOf(R.id.hit0, R.id.hit1, R.id.hit2, R.id.hit3, R.id.hit4, R.id.hit5)
    private var started = false
    private val systemDark = MutableStateFlow(false)
    private val renderLock = Mutex()
    @Volatile private var timerRunning = false
    @Volatile private var musicPlaying = false

    private fun deps(c: Context) = EntryPointAccessors.fromApplication(c.applicationContext, WidgetDeps::class.java)
    private fun ids(c: Context, k: WidgetKind): IntArray =
        AppWidgetManager.getInstance(c).getAppWidgetIds(ComponentName(c, WidgetProviderRegistry.providerClass(k)))

    fun update(context: Context, kind: WidgetKind) {
        updateKinds(context, listOf(kind))
    }

    fun updateCategory(context: Context, category: WidgetCategory) {
        val kinds = WidgetKind.entries.filter { it.category == category || it == WidgetKind.SMART_CONTEXT }
        updateKinds(context, kinds)
    }

    fun updateKinds(context: Context, kinds: List<WidgetKind>, refreshSources: Boolean = true) {
        val c = context.applicationContext
        scope.launch {
            runCatching {
                val placed = kinds.filter { ids(c, it).isNotEmpty() }
                if (placed.isNotEmpty()) pushKinds(c, placed, refreshSources)
            }.onFailure { android.util.Log.i("IslandWidget", "batch update failed: ${it.javaClass.simpleName}") }
        }
    }

    /** A launcher keeps the last bitmap until we explicitly publish a new one. */
    fun onConfigurationChanged(config: Configuration) {
        systemDark.value = config.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    }

    fun updateAll(context: Context) = updateKinds(context, WidgetKind.entries)

    fun onDeleted(context: Context, appWidgetIds: IntArray) {
        val c = context.applicationContext
        scope.launch { runCatching { deps(c).widgetRepo().clearInstanceOverrides(appWidgetIds.toList()) } }
    }

    /** Keeps placed widgets live while the app process runs. */
    fun start(context: Context) {
        if (started) return
        started = true
        val c = context.applicationContext
        val d = deps(c)
        onConfigurationChanged(c.resources.configuration)
        val musicGroup = WidgetKind.entries.filter { it.category == WidgetCategory.MUSIC || it.category == WidgetCategory.ISLAND || it == WidgetKind.SMART_CONTEXT }
        val timerGroup = listOf(WidgetKind.PROD_POMODORO, WidgetKind.PROD_FOCUS, WidgetKind.PROD_TIMELINE, WidgetKind.ISLAND_CONTROLS, WidgetKind.SMART_CONTEXT)
        val timeGroup = WidgetKind.entries.filter {
            it.category == WidgetCategory.CLOCK || it.category == WidgetCategory.CALENDAR ||
                it == WidgetKind.PROD_TIMELINE || it == WidgetKind.WEATHER_SUN_ARC || it == WidgetKind.SMART_CONTEXT
        }
        val batteryGroup = WidgetKind.entries.filter { it.category == WidgetCategory.BATTERY || it == WidgetKind.SMART_CONTEXT }

        scope.launch {
            combine(
                d.runtime().state.map { s ->
                    s.stack.filter { it.type == ActivityType.MEDIA }.map { it.copy(media = it.media?.copy(positionMs = 0, positionAtElapsed = 0)) }
                }.distinctUntilChanged(),
                d.runtime().media.activeKey,
            ) { _, _ -> }.collect { updateKinds(c, musicGroup) }
        }
        scope.launch {
            d.runtime().state.map { s -> s.stack.filter { it.type == ActivityType.TIMER } }
                .distinctUntilChanged().collect { updateKinds(c, timerGroup) }
        }
        scope.launch {
            d.runtime().state.map { s -> Triple(s.mode, s.primary?.id, s.stack.size) }
                .distinctUntilChanged().collect {
                    updateKinds(c, WidgetKind.entries.filter { it.category == WidgetCategory.ISLAND || it == WidgetKind.SMART_CONTEXT })
                }
        }
        scope.launch { d.timers().timersFlow.collect { updateKinds(c, timerGroup) } }
        scope.launch { d.timers().stopwatchFlow.collect { updateKinds(c, listOf(WidgetKind.PROD_FOCUS, WidgetKind.PROD_TIMELINE)) } }
        scope.launch { d.countdowns().observe().collect { updateKinds(c, listOf(WidgetKind.PROD_COUNTDOWN, WidgetKind.SMART_CONTEXT)) } }
        scope.launch {
            val dark = combine(d.settingsRepo().settings, systemDark) { settings, night ->
                ThemeResolver.isDark(settings.themeMode, night)
            }.distinctUntilChanged()
            // Recolour immediately using local data. Network and sensor refreshes run independently.
            combine(d.widgetRepo().studio, dark) { _, _ -> }.collect {
                updateKinds(c, WidgetKind.entries, refreshSources = false)
            }
        }
        scope.launch {
            d.widgetRepo().weather.collect {
                updateKinds(c, WidgetKind.entries.filter { it.category == WidgetCategory.WEATHER || it == WidgetKind.SMART_CONTEXT })
            }
        }

        c.registerReceiver(object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, i: Intent) {
                updateKinds(c, timeGroup)
            }
        }, IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK); addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED); addAction(Intent.ACTION_DATE_CHANGED)
        })

        // Refresh song progress cleanly while music is actively playing.
        scope.launch {
            while (true) {
                delay(15_000)
                if (musicPlaying) updateCategory(c, WidgetCategory.MUSIC)
                if (timerRunning) updateKinds(c, timerGroup)
            }
        }

        var lastBattery: Pair<Int, Boolean>? = null
        c.registerReceiver(object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, i: Intent) {
                val key = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) to (i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0)
                if (key != lastBattery) {
                    lastBattery = key
                    updateKinds(c, batteryGroup)
                }
            }
        }, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    }

    private suspend fun pushKinds(c: Context, kinds: List<WidgetKind>, refreshSources: Boolean) {
        val manager = AppWidgetManager.getInstance(c)
        val d = deps(c)
        val snapshot = d.snapshotBuilder().build(
            sampleFitness = refreshSources && kinds.any { it.category == WidgetCategory.FITNESS },
            refreshWeatherIfStale = refreshSources && kinds.any { it.category == WidgetCategory.WEATHER || it == WidgetKind.SMART_CONTEXT },
        )
        // Read appearance at publish time so a slow data refresh cannot put the previous theme back.
        renderLock.withLock {
            val settings = d.settingsRepo().settings.first()
            val studio = d.widgetRepo().currentStudio()
            val dark = ThemeResolver.isDark(settings.themeMode, systemDark.value)
            val current = snapshot.copy(islandSettings = settings, smartConfig = studio.smartConfig)
            timerRunning = current.timerEndAtElapsed != null
            musicPlaying = current.music?.playing == true
            val hub = WidgetRendererHub(c)
            for (kind in kinds) {
                for (id in ids(c, kind)) {
                    val style = studio.configFor(kind, id)
                    val sizes = sizes(manager.getAppWidgetOptions(id), kind)
                    val views = RemoteViews(sizes.associateWith { size ->
                        build(c, hub, kind, style, current, id, size.width, size.height, dark)
                    })
                    manager.updateAppWidget(id, views)
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun sizes(o: Bundle, kind: WidgetKind): List<SizeF> {
        val list = o.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)?.filter { it.width > 0 && it.height > 0 }
        if (!list.isNullOrEmpty()) return list.take(3)
        val w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).toFloat()
        val h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).toFloat()
        if (w > 0 && h > 0) return listOf(SizeF(w, h))
        return listOf(SizeF(kind.defaultSize.widthDp, kind.defaultSize.heightDp))
    }

    private fun build(
        c: Context,
        hub: WidgetRendererHub,
        kind: WidgetKind,
        style: dev.island.model.WidgetStyleConfig,
        snapshot: WidgetSnapshot,
        widgetId: Int,
        w: Float,
        h: Float,
        dark: Boolean,
    ): RemoteViews {
        val v = RemoteViews(c.packageName, R.layout.widget_canvas)
        val rendered = hub.draw(kind, w, h, style, snapshot, drawChronoTime = false, forceDark = dark)
        v.setImageViewBitmap(R.id.canvas, rendered.frame.bitmap)

        val slot = rendered.chronoSlot
        val t = snapshot.timer
        if (slot != null && t?.remainingMs != null) {
            val pal = WidgetPalette.resolve(c, style, dark)
            v.setViewVisibility(R.id.chrono, View.VISIBLE)
            place(v, R.id.chrono, slot)
            v.setTextColor(R.id.chrono, pal.fg)
            v.setTextViewTextSize(R.id.chrono, TypedValue.COMPLEX_UNIT_DIP, (slot.height() * 0.62f).coerceAtMost(40f))
            val base = SystemClock.elapsedRealtime() + t.remainingMs
            v.setChronometerCountDown(R.id.chrono, true)
            v.setChronometer(R.id.chrono, base, null, snapshot.timerEndAtElapsed != null)
        } else {
            v.setViewVisibility(R.id.chrono, View.GONE)
        }

        hitIds.forEach { v.setViewVisibility(it, View.GONE) }
        rendered.frame.hits.take(hitIds.size).forEachIndexed { i, hit ->
            val vid = hitIds[i]
            v.setViewVisibility(vid, View.VISIBLE)
            place(v, vid, hit.rect)
            v.setOnClickPendingIntent(vid, intentFor(c, kind, hit.id, widgetId, snapshot))
        }
        return v
    }

    private fun place(v: RemoteViews, id: Int, r: android.graphics.RectF) {
        val dip = TypedValue.COMPLEX_UNIT_DIP
        v.setViewLayoutMargin(id, RemoteViews.MARGIN_LEFT, r.left, dip)
        v.setViewLayoutMargin(id, RemoteViews.MARGIN_TOP, r.top, dip)
        v.setViewLayoutWidth(id, r.width(), dip)
        v.setViewLayoutHeight(id, r.height(), dip)
    }

    private fun intentFor(c: Context, kind: WidgetKind, hit: String, widgetId: Int, snap: WidgetSnapshot): PendingIntent {
        if (hit == "open") {
            return when (kind.category) {
                WidgetCategory.MUSIC -> musicOpenIntent(c, snap)
                WidgetCategory.BATTERY -> batteryIntent(c)
                WidgetCategory.CLOCK -> PendingIntent.getActivity(c, 42, Intent(AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)
                WidgetCategory.CALENDAR -> calendarIntent(c)
                WidgetCategory.SYSTEM -> PendingIntent.getActivity(c, 44, Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)
                WidgetCategory.PRODUCTIVITY -> MainActivity.pendingIntent(c, if (kind == WidgetKind.PROD_COUNTDOWN) Routes.COUNTDOWNS else Routes.TIMER)
                else -> MainActivity.pendingIntent(c, Routes.WIDGETS)
            }
        }
        if (hit.startsWith("action:")) {
            return when (hit.removePrefix("action:")) {
                "music" -> musicOpenIntent(c, snap)
                "battery" -> batteryIntent(c)
                "timer" -> MainActivity.pendingIntent(c, Routes.TIMER)
                "calendar" -> calendarIntent(c)
                "storage" -> PendingIntent.getActivity(c, 44, Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)
                "wifi" -> PendingIntent.getActivity(c, 45, Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)
                "bt_settings" -> PendingIntent.getActivity(c, 46, Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)
                "preview" -> MainActivity.pendingIntent(c, Routes.PREVIEW)
                "appearance" -> MainActivity.pendingIntent(c, Routes.APPEARANCE)
                "countdowns" -> MainActivity.pendingIntent(c, Routes.COUNTDOWNS)
                "grant_calendar", "grant_fitness" -> MainActivity.pendingIntent(c, Routes.PERMISSIONS)
                "weather_setup", "smart_config", "habits_setup", "fitness" -> MainActivity.pendingIntent(c, Routes.WIDGETS)
                "refresh_weather" -> broadcastAction(c, hit, widgetId, snap)
                else -> MainActivity.pendingIntent(c, Routes.WIDGETS)
            }
        }
        return broadcastAction(c, hit, widgetId, snap)
    }

    private fun batteryIntent(c: Context): PendingIntent = PendingIntent.getActivity(
        c, 40, Intent(Intent.ACTION_POWER_USAGE_SUMMARY).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE,
    )

    private fun calendarIntent(c: Context): PendingIntent = PendingIntent.getActivity(
        c, 43,
        Intent(Intent.ACTION_VIEW, CalendarContract.CONTENT_URI.buildUpon().appendPath("time").appendPath(System.currentTimeMillis().toString()).build())
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE,
    )

    private fun broadcastAction(c: Context, hit: String, widgetId: Int, snap: WidgetSnapshot): PendingIntent {
        val i = Intent(c, WidgetActionReceiver::class.java).setAction(WidgetActionReceiver.ACTION)
            .putExtra("hit", hit)
            .putExtra("timer", snap.timerId ?: -1L)
        if (hit.startsWith("media:")) {
            i.identifier = snap.musicSessionId ?: snap.musicPackage
            i.putExtra("mediaSession", snap.musicSessionId).putExtra("mediaPackage", snap.musicPackage)
        }
        return PendingIntent.getBroadcast(c, (hit + widgetId).hashCode(), i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun musicOpenIntent(c: Context, snap: WidgetSnapshot): PendingIntent {
        val media = deps(c).runtime().media
        val intent = when {
            snap.musicSessionId != null -> media.openIntent(snap.musicSessionId)
            snap.music == null -> media.sessionIntent()
            else -> null
        }
        if (intent?.isActivity == true) return intent
        val launch = snap.musicPackage?.let { c.packageManager.getLaunchIntentForPackage(it) }
            ?: Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC)
        return PendingIntent.getActivity(c, 41, launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun prefs(c: Context) = c.getSharedPreferences("widgets", Context.MODE_PRIVATE)
    fun lastMusicPackage(c: Context): String? =
        prefs(c).getString("last_music_pkg", null)?.takeIf { deps(c).runtime().media.isMusicPackage(it) }

    fun saveLastMusicPackage(c: Context, pkg: String) {
        prefs(c).edit().putString("last_music_pkg", pkg).apply()
    }

    internal fun selectMusicActivity(
        stack: List<IslandActivity>,
        liveFallback: IslandActivity?,
        isMusic: (String?) -> Boolean,
    ): IslandActivity? =
        stack.firstOrNull { it.type == ActivityType.MEDIA && isMusic(it.packageName) }
            ?: liveFallback?.takeIf { isMusic(it.packageName) }
}

/** Handles interactive taps on any widget button (music, timers, habits, weather refresh, island toggles). */
class WidgetActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION) return
        val hit = intent.getStringExtra("hit") ?: return
        val d = EntryPointAccessors.fromApplication(context.applicationContext, WidgetDeps::class.java)
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                when {
                    hit.startsWith("media:") -> {
                        val session = intent.getStringExtra("mediaSession")
                        val pkg = intent.getStringExtra("mediaPackage")
                        kotlinx.coroutines.withContext(Dispatchers.Main) {
                            val media = d.runtime().media
                            when {
                                session != null -> media.onAction(session, hit)
                                !media.hasSession && pkg == WidgetUpdater.lastMusicPackage(context) -> mediaKey(context, hit)
                                pkg != null && pkg == media.sessionPackage -> media.onAction("media:", hit)
                                else -> Unit
                            }
                        }
                        delay(400); WidgetUpdater.updateCategory(context, WidgetCategory.MUSIC)
                        delay(1500); WidgetUpdater.updateCategory(context, WidgetCategory.MUSIC)
                    }
                    hit.startsWith("start:") -> {
                        val min = hit.removePrefix("start:").toIntOrNull() ?: return@launch
                        d.timers().create("$min min", min * 60_000L)
                        WidgetUpdater.updateCategory(context, WidgetCategory.PRODUCTIVITY)
                    }
                    hit == "sw:toggle" -> {
                        d.timers().stopwatchToggle()
                        WidgetUpdater.update(context, WidgetKind.PROD_FOCUS)
                    }
                    hit == "sw:lap" -> d.timers().lap()
                    hit == "sw:reset" -> {
                        d.timers().stopwatchReset()
                        WidgetUpdater.update(context, WidgetKind.PROD_FOCUS)
                    }
                    hit == "timer:pause" -> {
                        intent.getLongExtra("timer", -1).takeIf { it >= 0 }?.let { d.timers().pause(it) }
                        WidgetUpdater.updateCategory(context, WidgetCategory.PRODUCTIVITY)
                    }
                    hit == "timer:resume" -> {
                        intent.getLongExtra("timer", -1).takeIf { it >= 0 }?.let { d.timers().start(it) }
                        WidgetUpdater.updateCategory(context, WidgetCategory.PRODUCTIVITY)
                    }
                    hit.startsWith("habit:toggle:") -> {
                        val hid = hit.removePrefix("habit:toggle:").toLongOrNull() ?: return@launch
                        d.habits().toggleToday(hid)
                        WidgetUpdater.updateCategory(context, WidgetCategory.PRODUCTIVITY)
                        WidgetUpdater.updateCategory(context, WidgetCategory.FITNESS)
                    }
                    hit == "island:waveform" -> {
                        d.settingsRepo().update { s ->
                            s.copy(waveformStyle = if (s.waveformStyle == WaveformStyle.DOTS) WaveformStyle.BARS else WaveformStyle.DOTS)
                        }
                        WidgetUpdater.updateCategory(context, WidgetCategory.ISLAND)
                    }
                    hit == "island:outline" -> {
                        d.settingsRepo().update { s -> s.copy(outline = !s.outline) }
                        WidgetUpdater.updateCategory(context, WidgetCategory.ISLAND)
                    }
                    hit == "island:motion" -> {
                        d.settingsRepo().update { s -> s.copy(reducedMotion = !s.reducedMotion) }
                        WidgetUpdater.updateCategory(context, WidgetCategory.ISLAND)
                    }
                    hit == "action:refresh_weather" -> {
                        d.weather().refresh(force = false)
                        WidgetUpdater.updateCategory(context, WidgetCategory.WEATHER)
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }

    private fun mediaKey(context: Context, hit: String) {
        val code = when (hit) {
            "media:prev" -> android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS
            "media:next" -> android.view.KeyEvent.KEYCODE_MEDIA_NEXT
            else -> android.view.KeyEvent.KEYCODE_MEDIA_PLAY
        }
        val am = context.getSystemService(android.media.AudioManager::class.java)
        am.dispatchMediaKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, code))
        am.dispatchMediaKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, code))
    }

    companion object { const val ACTION = "dev.island.WIDGET_ACTION" }
}

/** Battery-aware periodic refresh for weather, fitness steps, system telemetry, and calendar widgets. */
@HiltWorker
class WidgetRefreshWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val d = EntryPointAccessors.fromApplication(applicationContext, WidgetDeps::class.java)
        runCatching { d.weather().refresh(force = false) }
        WidgetUpdater.updateAll(applicationContext)
        return Result.success()
    }
}

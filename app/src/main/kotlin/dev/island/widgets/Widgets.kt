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
import dev.island.NothingWeatherService
import dev.island.R
import dev.island.data.CountdownDao
import dev.island.data.SettingsRepository
import dev.island.data.WidgetRepository
import dev.island.fitness.data.FitnessRepository
import dev.island.fitness.sensors.FitnessTrackerEngine
import dev.island.fitness.ui.FitnessRoutes
import dev.island.integrations.HabitProvider
import dev.island.integrations.ImageStore
import dev.island.integrations.WeatherProvider
import dev.island.model.ActivityType
import dev.island.model.IslandActivity
import dev.island.model.ThemeResolver
import dev.island.model.WaveformStyle
import dev.island.model.WidgetCategory
import dev.island.model.WidgetKind
import dev.island.model.WorkoutType
import dev.island.timer.TimerRepository
import dev.island.ui.Routes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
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
    fun fitnessRepo(): FitnessRepository
    fun trackerEngine(): FitnessTrackerEngine
}

/** Shared by standalone fitness widgets and the corresponding cards inside a Smart Stack. */
internal fun fitnessWidgetRoute(kind: WidgetKind, hit: String, workoutActive: Boolean): String? {
    if (kind.category != WidgetCategory.FITNESS) return null
    when (hit) {
        "action:fitness_walk" -> return FitnessRoutes.workouts(WorkoutType.OUTDOOR_WALK)
        "action:fitness_run" -> return FitnessRoutes.workouts(WorkoutType.OUTDOOR_RUN)
        "action:fitness_lift" -> return FitnessRoutes.workouts(WorkoutType.STRENGTH)
        "open", "action:fitness", "action:fitness_workouts" -> Unit
        else -> return null // Keep quick-add and permission actions separate from navigation.
    }
    return when (kind) {
        WidgetKind.FITNESS_STEPS -> FitnessRoutes.detail("STEPS")
        WidgetKind.FITNESS_DISTANCE -> FitnessRoutes.detail("DISTANCE")
        WidgetKind.FITNESS_CALORIES -> FitnessRoutes.detail("MOVE")
        WidgetKind.FITNESS_EXERCISE -> FitnessRoutes.detail("EXERCISE")
        WidgetKind.FITNESS_STREAK -> FitnessRoutes.detail("STREAKS")
        WidgetKind.FITNESS_WEEKLY -> FitnessRoutes.TRENDS
        WidgetKind.FITNESS_HYDRATION -> FitnessRoutes.HYDRATION
        WidgetKind.FITNESS_NUTRITION -> FitnessRoutes.NUTRITION
        WidgetKind.FITNESS_SLEEP -> FitnessRoutes.SLEEP
        WidgetKind.FITNESS_WEIGHT -> FitnessRoutes.BODY
        WidgetKind.FITNESS_RECOVERY, WidgetKind.FITNESS_BREATHING_TIMER, WidgetKind.FITNESS_TRAINING_LOAD -> FitnessRoutes.RECOVERY
        WidgetKind.FITNESS_WORKOUT_LAUNCHER -> FitnessRoutes.WORKOUTS
        WidgetKind.FITNESS_WORKOUT_TIMER -> if (workoutActive) FitnessRoutes.ACTIVE_WORKOUT else FitnessRoutes.WORKOUTS
        WidgetKind.FITNESS_WORKOUT_CALENDAR -> FitnessRoutes.CALENDAR
        WidgetKind.FITNESS_PERSONAL_RECORDS -> FitnessRoutes.EXERCISES
        WidgetKind.FITNESS_GOALS -> FitnessRoutes.GOAL_SETUP
        else -> FitnessRoutes.SUMMARY
    }
}

/**
 * Builds and pushes widget content across all Nothing Island widgets.
 * Only placed widget kinds are rendered; unplaced widgets cost zero work.
 */
object WidgetUpdater {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val hitIds = intArrayOf(R.id.hit0, R.id.hit1, R.id.hit2, R.id.hit3, R.id.hit4, R.id.hit5)
    private var started = false
    private val systemDark = MutableStateFlow(false)
    private val renderLock = Mutex()
    private val stacks = StackRemoteViews()
    @Volatile private var appContext: Context? = null
    @Volatile private var lastOrientation: Int = Configuration.ORIENTATION_UNDEFINED
    @Volatile private var timerRunning = false
    @Volatile private var musicPlaying = false

    private fun deps(c: Context) = EntryPointAccessors.fromApplication(c.applicationContext, WidgetDeps::class.java)
    private fun ids(c: Context, category: WidgetCategory): IntArray =
        AppWidgetManager.getInstance(c).getAppWidgetIds(ComponentName(c, WidgetProviderRegistry.providerClass(category)))

    fun update(context: Context, kind: WidgetKind) {
        updateKinds(context, listOf(kind))
    }

    fun updateIds(context: Context, category: WidgetCategory, appWidgetIds: IntArray) {
        if (appWidgetIds.isEmpty()) return
        val c = context.applicationContext
        scope.launch {
            runCatching {
                val filter = appWidgetIds.toSet()
                val kinds = WidgetKind.entries.filter { it.category == category }
                pushKinds(c, kinds, refreshSources = true, idFilter = filter)
            }.onFailure { android.util.Log.i("IslandWidget", "id update failed: ${it.javaClass.simpleName}") }
        }
    }

    suspend fun pushSingleWidget(context: Context, category: WidgetCategory, appWidgetId: Int) {
        val c = context.applicationContext
        val kinds = WidgetKind.entries.filter { it.category == category }
        pushKinds(c, kinds, refreshSources = true, idFilter = setOf(appWidgetId))
    }

    fun updateCategory(context: Context, category: WidgetCategory) {
        val kinds = WidgetKind.entries.filter {
            it.category == category || it == WidgetKind.SMART_CONTEXT ||
                (it == WidgetKind.NOTHING_DAILY && (category == WidgetCategory.CLOCK || category == WidgetCategory.WEATHER || category == WidgetCategory.FITNESS))
        }
        updateKinds(context, kinds)
    }

    /** Refreshes Fitness & Daily widgets from already-synced Room state without re-sampling hardware sensors. */
    fun updateFitnessDisplay(context: Context) {
        val kinds = WidgetKind.entries.filter {
            it.category == WidgetCategory.FITNESS || it == WidgetKind.NOTHING_DAILY || it == WidgetKind.SMART_CONTEXT
        }
        updateKinds(context, kinds, refreshSources = false)
    }

    fun updateKinds(context: Context, kinds: List<WidgetKind>, refreshSources: Boolean = true) {
        val c = context.applicationContext
        scope.launch {
            runCatching {
                val stackIds = ids(c, WidgetCategory.STACK)
                val categories = kinds.map { it.category }.distinct().filter {
                    it != WidgetCategory.STACK && ids(c, it).isNotEmpty()
                }
                val updateStack = stackIds.isNotEmpty() && (WidgetKind.SMART_STACK in kinds || run {
                    val studio = deps(c).widgetRepo().currentStudio()
                    stackIds.any { id ->
                        studio.configFor(WidgetKind.SMART_STACK, id).stackConfig().kinds().any { it in kinds }
                    }
                })
                val affected = kinds.filter { it.category in categories } +
                    if (updateStack) listOf(WidgetKind.SMART_STACK) else emptyList()
                if (affected.isNotEmpty()) pushKinds(c, affected, refreshSources)
            }.onFailure { android.util.Log.i("IslandWidget", "batch update failed: ${it.javaClass.simpleName}") }
        }
    }

    /** A launcher keeps the last bitmap until we explicitly publish a new one. */
    fun onConfigurationChanged(config: Configuration) {
        systemDark.value = config.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        val prev = lastOrientation
        lastOrientation = config.orientation
        if (prev != Configuration.ORIENTATION_UNDEFINED && prev != config.orientation) {
            appContext?.let { c -> updateKinds(c, listOf(WidgetKind.SMART_STACK), refreshSources = false) }
        }
    }

    fun updateAll(context: Context) = updateKinds(context, WidgetKind.entries)

    /** Refreshes weather & AQI while foregrounded (where location access is permitted) and updates widgets. */
    fun syncWeatherOnForeground(context: Context) {
        val c = context.applicationContext
        scope.launch {
            runCatching {
                val status = deps(c).weather().currentStatus(refreshIfStale = true)
                if (status is WeatherProvider.Status.Ready) {
                    updateKinds(
                        c,
                        WidgetKind.entries.filter {
                            it.category == WidgetCategory.WEATHER || it == WidgetKind.NOTHING_DAILY || it == WidgetKind.SMART_CONTEXT
                        },
                        refreshSources = false,
                    )
                }
            }
        }
    }

    fun onDeleted(context: Context, appWidgetIds: IntArray) {
        val c = context.applicationContext
        scope.launch {
            renderLock.withLock { stacks.forget(appWidgetIds) }
            runCatching { deps(c).widgetRepo().clearInstanceOverrides(appWidgetIds.toList()) }
        }
    }

    /** Keeps placed widgets live while the app process runs. */
    fun start(context: Context) {
        if (started) return
        started = true
        val c = context.applicationContext
        appContext = c
        val d = deps(c)
        onConfigurationChanged(c.resources.configuration)
        val musicGroup = WidgetKind.entries.filter { it.category == WidgetCategory.MUSIC || it.category == WidgetCategory.ISLAND || it == WidgetKind.SMART_CONTEXT }
        val timerGroup = listOf(WidgetKind.PROD_POMODORO, WidgetKind.PROD_FOCUS, WidgetKind.PROD_TIMELINE, WidgetKind.ISLAND_CONTROLS, WidgetKind.SMART_CONTEXT)
        val timeGroup = WidgetKind.entries.filter {
            it.category == WidgetCategory.CLOCK || it.category == WidgetCategory.CALENDAR ||
                it == WidgetKind.PROD_TIMELINE || it == WidgetKind.WEATHER_SUN_ARC ||
                it == WidgetKind.NOTHING_DAILY || it == WidgetKind.SMART_CONTEXT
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
        scope.launch {
            // Stationary workouts may have no step events. Publish on session changes and minute boundaries.
            d.runtime().fitness.live.map { live ->
                if (!live.workoutActive) null else {
                    val elapsed = if (live.workoutPaused) live.workoutPausedElapsedMs
                        else (SystemClock.elapsedRealtime() - live.workoutStartElapsedMs).coerceAtLeast(0L)
                    Triple(live.workoutTitle, live.workoutPaused, elapsed / 60_000L)
                }
            }.distinctUntilChanged().drop(1).collect {
                updateKinds(c, listOf(WidgetKind.FITNESS_WORKOUT_TIMER), refreshSources = false)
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
            combine(d.widgetRepo().weather, NothingWeatherService.reading) { _, _ -> }.collect {
                updateKinds(
                    c,
                    WidgetKind.entries.filter {
                        it.category == WidgetCategory.WEATHER || it == WidgetKind.NOTHING_DAILY || it == WidgetKind.SMART_CONTEXT
                    },
                    refreshSources = false,
                )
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

    private suspend fun pushKinds(
        c: Context,
        kinds: List<WidgetKind>,
        refreshSources: Boolean,
        idFilter: Set<Int>? = null,
    ) {
        val manager = AppWidgetManager.getInstance(c)
        val d = deps(c)
        val categories = kinds.map { it.category }.distinct()
        val sources = categories.toMutableSet()
        if (WidgetCategory.STACK in sources) {
            val studio = d.widgetRepo().currentStudio()
            for (id in ids(c, WidgetCategory.STACK)) {
                if (idFilter != null && id !in idFilter) continue
                studio.configFor(WidgetKind.SMART_STACK, id).stackConfig().kinds().mapTo(sources) { it.category }
            }
        }
        val needsWeather = sources.any { it == WidgetCategory.WEATHER || it == WidgetCategory.DAILY || it == WidgetCategory.SMART }
        val snapshot = d.snapshotBuilder().build(
            sampleFitness = refreshSources && sources.any { it == WidgetCategory.FITNESS || it == WidgetCategory.DAILY },
            refreshWeatherIfStale = refreshSources && needsWeather,
        )
        // Read current appearance and weather at publish time so older jobs cannot restore stale values.
        renderLock.withLock {
            onConfigurationChanged(c.resources.configuration)
            val settings = d.settingsRepo().settings.first()
            val studio = d.widgetRepo().currentStudio()
            val dark = ThemeResolver.isDark(settings.themeMode, systemDark.value)
            val current = snapshot.copy(
                weather = if (needsWeather) d.weather().currentStatus() else snapshot.weather,
                cardStyles = studio.configs,
                nothingWeather = NothingWeatherService.reading.value,
                nowElapsedMs = SystemClock.elapsedRealtime(),
                islandSettings = settings,
                smartConfig = studio.smartConfig,
                dailyConfig = studio.nothingDaily.normalized(),
                worldTimeZones = studio.worldCities,
                fitness = snapshot.fitness.copy(goal = studio.dailyStepGoal),
            )
            timerRunning = current.timerEndAtElapsed != null
            musicPlaying = current.music?.playing == true
            val hub = WidgetRendererHub(c)
            val targetKinds = kinds.toSet()
            for (category in categories) {
                val defaultKind = WidgetProviderRegistry.defaultKind(category)
                for (id in ids(c, category)) {
                    if (idFilter != null && id !in idFilter) continue
                    val resolvedKind = studio.kindFor(defaultKind, id)
                    if (resolvedKind !in targetKinds) continue
                    val style = studio.configFor(resolvedKind, id)
                    val sizes = sizes(manager.getAppWidgetOptions(id), resolvedKind)
                    if (resolvedKind == WidgetKind.SMART_STACK) {
                        val stackCfg = style.stackConfig()
                        stacks.publish(
                            c, id, sizes, stackCfg, current,
                            render = { size, index, card, pixels, targets ->
                                build(c, hub, card, style, current, id, size.width, size.height, dark, index, pixels, targets)
                            },
                        ) { views -> manager.updateAppWidget(id, views) }
                        continue
                    }
                    val views = RemoteViews(sizes.associateWith { size ->
                        build(c, hub, resolvedKind, style, current, id, size.width, size.height, dark)
                    })
                    manager.updateAppWidget(id, views)
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun sizes(o: Bundle, kind: WidgetKind): List<SizeF> {
        val list = o.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)?.filter { it.width > 0 && it.height > 0 }
        if (!list.isNullOrEmpty()) return list.distinct().take(3)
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
        stackIndex: Int = 0,
        pixelBudget: Int = Int.MAX_VALUE,
        stackTargets: Bundle? = null,
    ): RemoteViews {
        val v = RemoteViews(c.packageName, R.layout.widget_canvas)
        val rendered = hub.draw(if (stackTargets == null) kind else WidgetKind.SMART_STACK, w, h, style,
            snapshot, drawChronoTime = false, forceDark = dark, stackIndex = stackIndex, pixelBudget = pixelBudget)
        if (stackTargets != null) {
            v.setContentDescription(android.R.id.background, "${kind.title}, card ${stackIndex + 1} of ${style.stackConfig().cards.size}")
            // StackView measures cards "at most" its size; an explicit size keeps every card exactly as big as the widget.
            v.setViewLayoutWidth(android.R.id.background, w, TypedValue.COMPLEX_UNIT_DIP)
            v.setViewLayoutHeight(android.R.id.background, h, TypedValue.COMPLEX_UNIT_DIP)
        }
        v.setImageViewBitmap(R.id.canvas, rendered.frame.bitmap)

        val slot = rendered.chronoSlot
        val t = snapshot.timer
        if (slot != null && t?.remainingMs != null) {
            val pal = WidgetPalette.resolve(c, snapshot.cardStyles[kind.name]?.takeIf { stackTargets != null } ?: style, dark)
            val scaledSlot = if (stackTargets == null) slot else slot.scaleForStack()
            v.setViewVisibility(R.id.chrono, View.VISIBLE)
            place(v, R.id.chrono, scaledSlot)
            v.setTextColor(R.id.chrono, pal.fg)
            v.setTextViewTextSize(R.id.chrono, TypedValue.COMPLEX_UNIT_DIP, (scaledSlot.height() * 0.62f).coerceAtMost(40f))
            val base = snapshot.timerEndAtElapsed ?: (SystemClock.elapsedRealtime() + t.remainingMs)
            v.setChronometerCountDown(R.id.chrono, true)
            v.setChronometer(R.id.chrono, base, null, snapshot.timerEndAtElapsed != null)
        } else {
            v.setViewVisibility(R.id.chrono, View.GONE)
        }

        hitIds.forEach { v.setViewVisibility(it, View.GONE) }
        rendered.frame.hits.take(hitIds.size).forEachIndexed { i, hit ->
            val vid = hitIds[i]
            v.setViewVisibility(vid, View.VISIBLE)
            place(v, vid, if (stackTargets == null) hit.rect else hit.rect.scaleForStack())
            val target = intentFor(c, kind, hit.id, widgetId, snapshot)
            if (stackTargets == null) {
                v.setOnClickPendingIntent(vid, target)
            } else {
                val key = "${kind.name}/${hit.id}"
                stackTargets.putParcelable(key, target)
                v.setOnClickFillInIntent(vid, StackTapActivity.fillIn(key))
                v.setContentDescription(vid, if (hit.id == "open") kind.title else hit.id.substringAfter(':').replace('_', ' '))
            }
        }
        return v
    }

    /** Stack cards are shown at full widget size (see StackRemoteViews.fitFrontCard), so tap areas need no scaling. */
    private fun android.graphics.RectF.scaleForStack(): android.graphics.RectF = this

    private fun place(v: RemoteViews, id: Int, r: android.graphics.RectF) {
        val dip = TypedValue.COMPLEX_UNIT_DIP
        v.setViewLayoutMargin(id, RemoteViews.MARGIN_LEFT, r.left, dip)
        v.setViewLayoutMargin(id, RemoteViews.MARGIN_TOP, r.top, dip)
        v.setViewLayoutWidth(id, r.width(), dip)
        v.setViewLayoutHeight(id, r.height(), dip)
    }

    private fun intentFor(c: Context, kind: WidgetKind, hit: String, widgetId: Int, snap: WidgetSnapshot): PendingIntent {
        fitnessWidgetRoute(kind, hit, snap.fitnessRich.activeWorkoutTitle != null)?.let {
            return MainActivity.pendingIntent(c, it)
        }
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
        if (hit.startsWith("daily:")) {
            return when (hit.removePrefix("daily:")) {
                "clock" -> PendingIntent.getActivity(c, 42, Intent(AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)
                "date" -> calendarIntent(c)
                "weather" -> MainActivity.pendingIntent(c, Routes.DAILY_WEATHER)
                "aqi" -> MainActivity.pendingIntent(c, Routes.DAILY_AQI)
                "steps" -> MainActivity.pendingIntent(c, Routes.FITNESS)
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
                "weather_setup", "smart_config", "habits_setup" -> MainActivity.pendingIntent(c, Routes.WIDGETS)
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

    private fun broadcastAction(
        c: Context,
        hit: String,
        widgetId: Int,
        snap: WidgetSnapshot,
        stackCount: Int = 0,
    ): PendingIntent {
        val i = Intent(c, WidgetActionReceiver::class.java).setAction(WidgetActionReceiver.ACTION)
            .putExtra("hit", hit)
            .putExtra("widgetId", widgetId)
            .putExtra("stackCount", stackCount)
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
                    hit.startsWith("fitness:water:") -> {
                        val ml = hit.removePrefix("fitness:water:").toIntOrNull() ?: 250
                        d.fitnessRepo().addHydration(ml)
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
                        d.weather().refresh(force = true)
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
        runCatching { d.trackerEngine().syncTodayFromSensors() }
        runCatching { d.weather().refresh(force = false) }
        WidgetUpdater.updateAll(applicationContext)
        return Result.success()
    }
}

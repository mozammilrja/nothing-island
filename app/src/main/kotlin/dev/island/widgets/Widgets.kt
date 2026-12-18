package dev.island.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Bundle
import android.os.SystemClock
import android.util.SizeF
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import dev.island.IslandRuntime
import dev.island.MainActivity
import dev.island.R
import dev.island.data.CountdownDao
import dev.island.data.TimerState
import dev.island.integrations.ImageStore
import dev.island.model.ActivityType
import dev.island.timer.TimerMath
import dev.island.timer.TimerRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.concurrent.TimeUnit

@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetDeps {
    fun runtime(): IslandRuntime
    fun timers(): TimerRepository
    fun countdowns(): CountdownDao
    fun images(): ImageStore
}

enum class WidgetKind { MUSIC, BATTERY, TIMER, COUNTDOWN, CLOCK, DIAL, CALENDAR, STOPWATCH, STORAGE }

abstract class IslandWidget(private val kind: WidgetKind) : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = WidgetUpdater.update(context, kind)
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        WidgetUpdater.update(context, kind)
}

class MusicWidget : IslandWidget(WidgetKind.MUSIC)
class BatteryWidget : IslandWidget(WidgetKind.BATTERY)
class TimerWidget : IslandWidget(WidgetKind.TIMER)
class CountdownWidget : IslandWidget(WidgetKind.COUNTDOWN)
class ClockWidget : IslandWidget(WidgetKind.CLOCK)
class DialWidget : IslandWidget(WidgetKind.DIAL)
class CalendarWidget : IslandWidget(WidgetKind.CALENDAR)
class StopwatchWidget : IslandWidget(WidgetKind.STOPWATCH)
class StorageWidget : IslandWidget(WidgetKind.STORAGE)

/**
 * Builds and pushes widget content. Data comes from the same places as the island: media sessions of any music
 * app, the app's own timers plus timers other clock apps show in notifications, the system battery, and the
 * user's countdowns. Nothing is stored for the widgets.
 */
object WidgetUpdater {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val hitIds = intArrayOf(R.id.hit0, R.id.hit1, R.id.hit2, R.id.hit3, R.id.hit4, R.id.hit5)
    private var lastMusic: WidgetArt.Music? = null
    private var started = false
    @Volatile private var timerRunning = false

    private fun deps(c: Context) = EntryPointAccessors.fromApplication(c.applicationContext, WidgetDeps::class.java)
    private fun providerClass(k: WidgetKind) = when (k) {
        WidgetKind.MUSIC -> MusicWidget::class.java
        WidgetKind.BATTERY -> BatteryWidget::class.java
        WidgetKind.TIMER -> TimerWidget::class.java
        WidgetKind.COUNTDOWN -> CountdownWidget::class.java
        WidgetKind.CLOCK -> ClockWidget::class.java
        WidgetKind.DIAL -> DialWidget::class.java
        WidgetKind.CALENDAR -> CalendarWidget::class.java
        WidgetKind.STOPWATCH -> StopwatchWidget::class.java
        WidgetKind.STORAGE -> StorageWidget::class.java
    }

    private fun ids(c: Context, k: WidgetKind) = AppWidgetManager.getInstance(c).getAppWidgetIds(ComponentName(c, providerClass(k)))

    fun update(context: Context, kind: WidgetKind) {
        val c = context.applicationContext
        if (ids(c, kind).isEmpty()) return
        scope.launch { runCatching { push(c, kind) }.onFailure { android.util.Log.i("IslandWidget", "update ${kind.name} failed: ${it.javaClass.simpleName}") } }
    }

    fun updateAll(context: Context) = WidgetKind.entries.forEach { update(context, it) }

    /** Keeps widgets live while the app process runs (it does whenever the island is on). */
    fun start(context: Context) {
        if (started) return
        started = true
        val c = context.applicationContext
        val d = deps(c)
        scope.launch {
            d.runtime().state.map { s -> s.stack.filter { it.type == ActivityType.MEDIA || it.type == ActivityType.TIMER }.map { it.copy(media = it.media?.copy(positionMs = 0, positionAtElapsed = 0)) } }
                .distinctUntilChanged().collect { update(c, WidgetKind.MUSIC); update(c, WidgetKind.TIMER) }
        }
        scope.launch { d.timers().timersFlow.collect { update(c, WidgetKind.TIMER) } }
        scope.launch { d.countdowns().observe().collect { update(c, WidgetKind.COUNTDOWN) } }
        scope.launch { d.timers().stopwatchFlow.collect { update(c, WidgetKind.STOPWATCH) } }
        // Clocks and the calendar change with the minute and the day.
        c.registerReceiver(object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, i: Intent) {
                update(c, WidgetKind.CLOCK); update(c, WidgetKind.DIAL); update(c, WidgetKind.CALENDAR)
            }
        }, IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK); addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED); addAction(Intent.ACTION_DATE_CHANGED)
        })
        // Song progress moves without any state change: refresh it now and then while something plays.
        scope.launch {
            while (true) {
                delay(15_000)
                if (lastMusic?.playing == true) update(c, WidgetKind.MUSIC)
                if (timerRunning) update(c, WidgetKind.TIMER)
            }
        }
        var lastBattery: Pair<Int, Boolean>? = null
        c.registerReceiver(object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, i: Intent) {
                val key = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) to (i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0)
                if (key != lastBattery) { lastBattery = key; update(c, WidgetKind.BATTERY) }
            }
        }, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    }

    // ------------------------------------------------------------------ data

    private fun music(c: Context): WidgetArt.Music? {
        val d = deps(c)
        val rt = d.runtime()
        val a = rt.state.value.stack.firstOrNull { it.type == ActivityType.MEDIA }
        if (a == null) {
            // The island drops a paused song after a while, and the music app may be closed altogether: keep showing
            // the last song (in memory only), or after a restart the last music app, so play can resume it.
            lastMusic?.let { return it.copy(playing = false, progress = if (rt.media.hasSession) it.progress else null).also { m -> lastMusic = m } }
            val pkg = lastMusicPackage(c) ?: return null
            val label = runCatching { c.packageManager.getApplicationLabel(c.packageManager.getApplicationInfo(pkg, 0)).toString() }.getOrNull() ?: return null
            return WidgetArt.Music(label, "Tap play to resume", label, null, false, null, true, true)
        }
        a.packageName?.let { if (it != lastMusicPackage(c)) prefs(c).edit().putString("last_music_pkg", it).apply() }
        val now = SystemClock.elapsedRealtime()
        val m = a.media
        val progress = m?.takeIf { it.durationMs > 0 }?.let { it.positionNow(now).toFloat() / it.durationMs }
        return WidgetArt.Music(
            app = a.appName.ifBlank { "Music" }, title = a.title, artist = a.subtitle,
            art = a.imageKey?.let { d.images().image(it) }, playing = m?.playing == true, progress = progress,
            canPrev = m?.canSkipPrev ?: true, canNext = m?.canSkipNext ?: true,
        ).also { lastMusic = it }
    }

    private fun prefs(c: Context) = c.getSharedPreferences("widgets", Context.MODE_PRIVATE)
    /** Only the package name of the last music app is kept, so play can resume it after the app was closed. */
    fun lastMusicPackage(c: Context): String? = prefs(c).getString("last_music_pkg", null)

    /** Where tapping the music widget goes: the playing app, the last music app, or the phone's music app. */
    private fun musicOpenIntent(c: Context): PendingIntent {
        deps(c).runtime().media.sessionIntent()?.let { return it }
        val launch = lastMusicPackage(c)?.let { c.packageManager.getLaunchIntentForPackage(it) }
            ?: Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC)
        return PendingIntent.getActivity(c, 41, launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun battery(c: Context): WidgetArt.Battery {
        val i = c.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = i?.let { it.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / it.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1) } ?: 0
        val charging = (i?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
        val left = c.getSystemService(BatteryManager::class.java).computeChargeTimeRemaining()
        val detail = when {
            charging && level >= 100 -> "Fully charged"
            charging && left > 0 -> "Full in ${duration(left)}"
            charging -> "Charging"
            else -> "Battery"
        }
        return WidgetArt.Battery(level, charging, detail)
    }

    private class TimerData(val art: WidgetArt.Timer?, val ourId: Long?, val endAtElapsed: Long?)

    private suspend fun timer(c: Context): TimerData {
        val d = deps(c)
        val now = SystemClock.elapsedRealtime()
        val ours = d.timers().timersFlow.first().filter { it.state != TimerState.IDLE }
            .minByOrNull { if (it.state == TimerState.RUNNING) TimerMath.remaining(it, now) else Long.MAX_VALUE }
        if (ours != null) {
            val rem = if (ours.state == TimerState.RINGING) 0L else TimerMath.remaining(ours, now)
            return TimerData(WidgetArt.Timer(ours.label, rem, ours.durationMs, ours.state == TimerState.RUNNING, ours = true), ours.id,
                if (ours.state == TimerState.RUNNING) now + rem else null)
        }
        // A timer from another clock app, as the island shows it.
        val other = d.runtime().state.value.stack.firstOrNull { it.type == ActivityType.TIMER && !it.id.startsWith("timer:") && it.chrono?.countDown == true }
        val ch = other?.chrono
        if (other != null && ch != null) {
            val rem = ch.valueMs(now) ?: 0
            return TimerData(WidgetArt.Timer(other.appName.ifBlank { other.title }, rem, ch.totalMs ?: 0, ch.running, ours = false), null,
                if (ch.running) now + rem else null)
        }
        return TimerData(null, null, null)
    }

    private suspend fun countdown(c: Context): WidgetArt.Countdown? {
        val now = System.currentTimeMillis()
        val next = deps(c).countdowns().observe().first().filter { it.targetWall > now }.minByOrNull { it.targetWall } ?: return null
        val left = next.targetWall - now
        val days = TimeUnit.MILLISECONDS.toDays(left)
        val hours = TimeUnit.MILLISECONDS.toHours(left)
        val (big, unit) = when {
            days >= 1 -> "$days" to if (days == 1L) "DAY" else "DAYS"
            hours >= 1 -> "$hours" to if (hours == 1L) "HOUR" else "HOURS"
            else -> "${TimeUnit.MILLISECONDS.toMinutes(left).coerceAtLeast(1)}" to "MIN"
        }
        val date = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(next.targetWall)
        return WidgetArt.Countdown(next.title, big, unit, date)
    }

    private fun clock(c: Context): WidgetArt.Clock {
        val now = java.util.Date()
        val h24 = android.text.format.DateFormat.is24HourFormat(c)
        val time = java.text.SimpleDateFormat(if (h24) "HH:mm" else "h:mm", java.util.Locale.getDefault()).format(now)
        val date = java.text.SimpleDateFormat("EEE d MMM", java.util.Locale.getDefault()).format(now)
        val ampm = if (h24) null else java.text.SimpleDateFormat("a", java.util.Locale.getDefault()).format(now).uppercase()
        return WidgetArt.Clock(time, date, ampm)
    }

    private fun dial(): WidgetArt.Dial {
        val cal = java.util.Calendar.getInstance()
        val date = java.text.SimpleDateFormat("EEE d", java.util.Locale.getDefault()).format(cal.time).uppercase()
        return WidgetArt.Dial(cal.get(java.util.Calendar.HOUR_OF_DAY), cal.get(java.util.Calendar.MINUTE), date)
    }

    private fun month(c: Context): WidgetArt.Month {
        val cal = java.util.Calendar.getInstance()
        val today = cal.get(java.util.Calendar.DAY_OF_MONTH)
        val days = cal.getActualMaximum(java.util.Calendar.DAY_OF_MONTH)
        val first = cal.firstDayOfWeek
        val start = (cal.clone() as java.util.Calendar).apply { set(java.util.Calendar.DAY_OF_MONTH, 1) }
        val column = (start.get(java.util.Calendar.DAY_OF_WEEK) - first + 7) % 7
        val symbols = java.text.DateFormatSymbols.getInstance().shortWeekdays
        val weekdays = (0 until 7).map { symbols[(first - 1 + it) % 7 + 1].take(1).uppercase() }
        val title = java.text.SimpleDateFormat("MMMM", java.util.Locale.getDefault()).format(cal.time)
        return WidgetArt.Month(title, weekdays, column, days, today, nextEvent(c))
    }

    /** Next calendar event in the coming week (title and time), only with calendar permission. */
    private fun nextEvent(c: Context): String? {
        if (c.checkSelfPermission(android.Manifest.permission.READ_CALENDAR) != android.content.pm.PackageManager.PERMISSION_GRANTED) return null
        val now = System.currentTimeMillis()
        val uri = android.provider.CalendarContract.Instances.CONTENT_URI.buildUpon()
            .appendPath(now.toString()).appendPath((now + TimeUnit.DAYS.toMillis(7)).toString()).build()
        return runCatching {
            c.contentResolver.query(uri, arrayOf(android.provider.CalendarContract.Instances.TITLE, android.provider.CalendarContract.Instances.BEGIN,
                android.provider.CalendarContract.Instances.ALL_DAY), "${android.provider.CalendarContract.Instances.END} > ?", arrayOf(now.toString()),
                "${android.provider.CalendarContract.Instances.BEGIN} ASC")?.use { cur ->
                if (!cur.moveToFirst()) return@use null
                val title = cur.getString(0)?.ifBlank { null } ?: "Event"
                val begin = cur.getLong(1)
                val when_ = if (cur.getInt(2) == 1) "All day" else DateFormat.getTimeInstance(DateFormat.SHORT).format(begin)
                val day = if (android.text.format.DateUtils.isToday(begin)) "Today" else java.text.SimpleDateFormat("EEE d", java.util.Locale.getDefault()).format(begin)
                "$title\n$day · $when_"
            }
        }.getOrNull()
    }

    private suspend fun stopwatch(c: Context): WidgetArt.Stopwatch {
        val s = deps(c).timers().stopwatchFlow.first() ?: return WidgetArt.Stopwatch(0, false)
        return WidgetArt.Stopwatch(TimerMath.stopwatchElapsed(s, SystemClock.elapsedRealtime()), s.running)
    }

    private fun storage(): WidgetArt.Storage {
        val st = android.os.StatFs(android.os.Environment.getDataDirectory().path)
        val total = st.totalBytes.toDouble(); val free = st.availableBytes.toDouble()
        fun gb(b: Double) = if (b >= 1e12) "%.1f TB".format(b / 1e12) else "%.0f GB".format(b / 1e9)
        return WidgetArt.Storage(((total - free) / total).toFloat(), gb(free), gb(total))
    }

    private fun duration(ms: Long): String {
        val h = TimeUnit.MILLISECONDS.toHours(ms); val m = TimeUnit.MILLISECONDS.toMinutes(ms) % 60
        return if (h > 0) "${h}h ${m}m" else "${m.coerceAtLeast(1)}m"
    }

    // ------------------------------------------------------------------ views

    private suspend fun push(c: Context, kind: WidgetKind) {
        val manager = AppWidgetManager.getInstance(c)
        val art = WidgetArt(c)
        val data: Any? = when (kind) {
            WidgetKind.MUSIC -> music(c)
            WidgetKind.BATTERY -> battery(c)
            WidgetKind.TIMER -> timer(c).also { timerRunning = it.endAtElapsed != null }
            WidgetKind.COUNTDOWN -> countdown(c)
            WidgetKind.CLOCK -> clock(c)
            WidgetKind.DIAL -> dial()
            WidgetKind.CALENDAR -> month(c)
            WidgetKind.STOPWATCH -> stopwatch(c)
            WidgetKind.STORAGE -> storage()
        }
        for (id in ids(c, kind)) {
            val sizes = sizes(manager.getAppWidgetOptions(id), kind)
            val views = RemoteViews(sizes.associateWith { s -> build(c, art, kind, data, id, s.width, s.height) })
            manager.updateAppWidget(id, views)
        }
    }

    @Suppress("DEPRECATION")
    private fun sizes(o: Bundle, kind: WidgetKind): List<SizeF> {
        val list = o.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)?.filter { it.width > 0 && it.height > 0 }
        if (!list.isNullOrEmpty()) return list.take(3)
        val w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).toFloat()
        val h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).toFloat()
        if (w > 0 && h > 0) return listOf(SizeF(w, h))
        return listOf(if (kind == WidgetKind.MUSIC) SizeF(320f, 150f) else SizeF(160f, 160f))
    }

    private fun build(c: Context, art: WidgetArt, kind: WidgetKind, data: Any?, widgetId: Int, w: Float, h: Float): RemoteViews {
        val v = RemoteViews(c.packageName, R.layout.widget_canvas)
        val (frame, slot, extra) = when (kind) {
            WidgetKind.MUSIC -> Triple(art.music(w, h, data as WidgetArt.Music?), null, null)
            WidgetKind.BATTERY -> Triple(art.battery(w, h, data as WidgetArt.Battery), null, null)
            WidgetKind.COUNTDOWN -> Triple(art.countdown(w, h, data as WidgetArt.Countdown?), null, null)
            WidgetKind.CLOCK -> Triple(art.clock(w, h, data as WidgetArt.Clock), null, null)
            WidgetKind.DIAL -> Triple(art.dial(w, h, data as WidgetArt.Dial), null, null)
            WidgetKind.CALENDAR -> Triple(art.month(w, h, data as WidgetArt.Month), null, null)
            WidgetKind.STORAGE -> Triple(art.storage(w, h, data as WidgetArt.Storage), null, null)
            WidgetKind.STOPWATCH -> {
                val sw = data as WidgetArt.Stopwatch
                val (f, s) = art.stopwatch(w, h, sw)
                Triple(f, s, sw)
            }
            WidgetKind.TIMER -> {
                val t = data as TimerData
                val (f, s) = art.timer(w, h, t.art)
                Triple(f, s, t)
            }
        }
        v.setImageViewBitmap(R.id.canvas, frame.bitmap)

        // The ticking time of a timer is a Chronometer, so it counts down without the app waking up every second.
        val t = extra as? TimerData
        val sw = extra as? WidgetArt.Stopwatch
        if (slot != null && sw != null) {
            // Stopwatch: counts up from (now - elapsed); frozen while paused.
            v.setViewVisibility(R.id.chrono, View.VISIBLE)
            place(v, R.id.chrono, slot)
            v.setTextColor(R.id.chrono, art.fgColor())
            v.setTextViewTextSize(R.id.chrono, TypedValue.COMPLEX_UNIT_DIP, (slot.height() * 0.62f).coerceAtMost(40f))
            v.setChronometerCountDown(R.id.chrono, false)
            v.setChronometer(R.id.chrono, SystemClock.elapsedRealtime() - sw.elapsedMs, null, sw.running)
        } else if (slot != null && t?.art?.remainingMs != null) {
            v.setViewVisibility(R.id.chrono, View.VISIBLE)
            place(v, R.id.chrono, slot)
            v.setTextColor(R.id.chrono, art.fgColor())
            v.setTextViewTextSize(R.id.chrono, TypedValue.COMPLEX_UNIT_DIP, (slot.height() * 0.62f).coerceAtMost(40f))
            val base = SystemClock.elapsedRealtime() + t.art.remainingMs
            v.setChronometerCountDown(R.id.chrono, true)
            v.setChronometer(R.id.chrono, base, null, t.endAtElapsed != null)
        } else v.setViewVisibility(R.id.chrono, View.GONE)

        hitIds.forEach { v.setViewVisibility(it, View.GONE) }
        frame.hits.take(hitIds.size).forEachIndexed { i, hit ->
            val vid = hitIds[i]
            v.setViewVisibility(vid, View.VISIBLE)
            place(v, vid, hit.rect)
            v.setOnClickPendingIntent(vid, intentFor(c, kind, hit.id, widgetId, t?.ourId))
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

    private fun intentFor(c: Context, kind: WidgetKind, hit: String, widgetId: Int, timerId: Long?): PendingIntent {
        if (hit == "open") {
            if (kind == WidgetKind.MUSIC) return musicOpenIntent(c)
            if (kind == WidgetKind.BATTERY) return PendingIntent.getActivity(c, 40,
                Intent(Intent.ACTION_POWER_USAGE_SUMMARY).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)
            when (kind) {
                WidgetKind.CLOCK, WidgetKind.DIAL -> return PendingIntent.getActivity(c, 42,
                    Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)
                WidgetKind.CALENDAR -> return PendingIntent.getActivity(c, 43,
                    Intent(Intent.ACTION_VIEW, android.provider.CalendarContract.CONTENT_URI.buildUpon().appendPath("time")
                        .appendPath(System.currentTimeMillis().toString()).build()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)
                WidgetKind.STORAGE -> return PendingIntent.getActivity(c, 44,
                    Intent(android.provider.Settings.ACTION_INTERNAL_STORAGE_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)
                else -> {}
            }
            val route = when (kind) { WidgetKind.TIMER, WidgetKind.STOPWATCH -> MainActivity.ROUTE_TIMER; WidgetKind.COUNTDOWN -> "countdowns"; else -> "dashboard" }
            return MainActivity.pendingIntent(c, route)
        }
        val i = Intent(c, WidgetActionReceiver::class.java).setAction(WidgetActionReceiver.ACTION)
            .putExtra("hit", hit).putExtra("timer", timerId ?: -1L)
        return PendingIntent.getBroadcast(c, (hit + widgetId).hashCode(), i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }
}

/** Buttons on the widgets: music controls (any app) and the island's own timers. */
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
                        val handled = kotlinx.coroutines.withContext(Dispatchers.Main) { d.runtime().media.onAction("media:", hit) }
                        if (handled == dev.island.integrations.ActionResult.NotHandled) mediaKey(context, hit)
                        delay(400); WidgetUpdater.update(context, WidgetKind.MUSIC)
                        delay(1600); WidgetUpdater.update(context, WidgetKind.MUSIC)
                    }
                    hit.startsWith("start:") -> {
                        val min = hit.removePrefix("start:").toIntOrNull() ?: return@launch
                        d.timers().create("$min min", min * 60_000L)
                    }
                    hit == "sw:toggle" -> { d.timers().stopwatchToggle(); WidgetUpdater.update(context, WidgetKind.STOPWATCH) }
                    hit == "sw:lap" -> d.timers().lap()
                    hit == "sw:reset" -> { d.timers().stopwatchReset(); WidgetUpdater.update(context, WidgetKind.STOPWATCH) }
                    hit == "timer:pause" -> intent.getLongExtra("timer", -1).takeIf { it >= 0 }?.let { d.timers().pause(it) }
                    hit == "timer:resume" -> intent.getLongExtra("timer", -1).takeIf { it >= 0 }?.let { d.timers().start(it) }
                }
                WidgetUpdater.update(context, WidgetKind.TIMER)
            } finally { pending.finish() }
        }
    }

    /**
     * No live session (the music app is closed): send a media key through the system, which hands it to the app
     * that played last. Apps that support playback resumption start again, the same as the headphone play button.
     */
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

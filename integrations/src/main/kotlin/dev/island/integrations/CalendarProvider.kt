package dev.island.integrations

import android.Manifest
import android.app.PendingIntent
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.CalendarContract
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.island.data.CountdownDao
import dev.island.data.CountdownEntity
import dev.island.data.SettingsRepository
import dev.island.model.ActivityType
import dev.island.model.Chrono
import dev.island.model.Glyph
import dev.island.model.IslandActivity
import dev.island.model.IslandSettings
import dev.island.model.LiveSource
import dev.island.model.PriorityClass
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Calendar meetings (next 15 minutes and in progress, READ_CALENDAR) and the user's own countdowns.
 * Re-checks are scheduled for the next boundary instead of polling.
 */
@Singleton
class CalendarProvider @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepo: SettingsRepository,
    private val countdownDao: CountdownDao,
) : ActivityProvider {
    override val id = "cal"

    private val main = Handler(Looper.getMainLooper())
    private var sink: ActivitySink? = null
    private var scope: CoroutineScope? = null
    private var settings = IslandSettings()
    private var countdowns: List<CountdownEntity> = emptyList()
    private var meetings: List<Meeting> = emptyList()
    private val intents = HashMap<String, PendingIntent>()
    private val refresh = Runnable { reload() }

    private data class Meeting(val id: Long, val title: String, val begin: Long, val end: Long)

    private val observer = object : ContentObserver(main) {
        override fun onChange(selfChange: Boolean) = reload()
    }

    fun hasPermission() = context.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    override fun start(sink: ActivitySink) {
        this.sink = sink
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main).also { s ->
            s.launch { settingsRepo.settings.collectLatest { settings = it; reload() } }
            s.launch { countdownDao.observe().collectLatest { countdowns = it; publish() } }
        }
        if (hasPermission()) runCatching {
            context.contentResolver.registerContentObserver(CalendarContract.Instances.CONTENT_URI, true, observer)
        }
    }

    override fun stop() {
        runCatching { context.contentResolver.unregisterContentObserver(observer) }
        main.removeCallbacks(refresh)
        scope?.cancel()
        sink?.setPersistent(id, emptyList())
        sink = null
    }

    fun reload() {
        val s = scope ?: return
        s.launch {
            meetings = if (LiveSource.CALENDAR in settings.liveSources && hasPermission()) withContext(Dispatchers.IO) { query() } else emptyList()
            publish()
        }
    }

    private fun query(): List<Meeting> = runCatching {
        val now = System.currentTimeMillis()
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon()
        ContentUris.appendId(uri, now - 12 * HOUR)
        ContentUris.appendId(uri, now + 12 * HOUR)
        val out = ArrayList<Meeting>()
        context.contentResolver.query(
            uri.build(),
            arrayOf(CalendarContract.Instances.EVENT_ID, CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN, CalendarContract.Instances.END, CalendarContract.Instances.ALL_DAY),
            "${CalendarContract.Instances.VISIBLE} = 1", null, CalendarContract.Instances.BEGIN,
        )?.use { c ->
            while (c.moveToNext()) {
                if (c.getInt(4) == 1) continue
                out += Meeting(c.getLong(0), c.getString(1).orEmpty(), c.getLong(2), c.getLong(3))
            }
        }
        out.distinctBy { it.title.trim().lowercase() to it.begin }
    }.getOrDefault(emptyList())

    private fun publish() {
        val s = sink ?: return
        val now = System.currentTimeMillis()
        val el = SystemClock.elapsedRealtime()
        fun elapsedAt(wall: Long) = el + (wall - now)
        val list = ArrayList<IslandActivity>()
        var nextBoundary = Long.MAX_VALUE

        for (m in meetings) {
            val soon = m.begin - now in 0..15 * MINUTE
            val inProgress = m.begin <= now && now < m.end
            if (m.begin - 15 * MINUTE > now) nextBoundary = minOf(nextBoundary, m.begin - 15 * MINUTE)
            if (m.end > now) nextBoundary = minOf(nextBoundary, if (now < m.begin) m.begin else m.end)
            if (!soon && !inProgress) continue
            val aid = "$id:meet:${m.id}:${m.begin}"
            intents[aid] = PendingIntent.getActivity(
                context, m.id.toInt(),
                Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, m.id)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE,
            )
            list += IslandActivity(
                id = aid, type = ActivityType.COUNTDOWN, priority = PriorityClass.BACKGROUND, persistent = true,
                title = m.title.ifBlank { "Meeting" }, subtitle = if (inProgress) "In progress" else "Starts soon",
                appName = "Calendar", glyph = Glyph.CALENDAR, accent = IslandActivity.WHITE,
                chrono = if (inProgress) Chrono(zeroAtElapsed = elapsedAt(m.end), countDown = true, totalMs = m.end - m.begin)
                else Chrono(zeroAtElapsed = elapsedAt(m.begin), countDown = true, totalMs = 15 * MINUTE),
                sensitive = true, origin = IslandActivity.Origin.NATIVE,
            )
        }

        if (LiveSource.COUNTDOWNS in settings.liveSources) for (c in countdowns) {
            if (!c.showInIsland) continue
            val left = c.targetWall - now
            if (left in 0..DAY) {
                list += IslandActivity(
                    id = "$id:cd:${c.id}", type = ActivityType.COUNTDOWN, priority = PriorityClass.BACKGROUND, persistent = true,
                    title = c.title, subtitle = "Countdown", appName = "Countdown", glyph = Glyph.TIMER, accent = IslandActivity.RED,
                    chrono = Chrono(zeroAtElapsed = elapsedAt(c.targetWall), countDown = true), origin = IslandActivity.Origin.NATIVE,
                )
                nextBoundary = minOf(nextBoundary, c.targetWall)
            } else if (left > DAY) nextBoundary = minOf(nextBoundary, c.targetWall - DAY)
        }
        s.setPersistent(id, list)

        main.removeCallbacks(refresh)
        if (nextBoundary != Long.MAX_VALUE) main.postDelayed(refresh, (nextBoundary - now + 500).coerceIn(1_000, 6 * HOUR))
    }

    data class EventItem(val id: Long, val title: String, val beginMs: Long, val endMs: Long, val allDay: Boolean)

    /** Reads upcoming and active calendar events for widgets (empty if permission is denied). */
    fun upcomingEvents(daysAhead: Int = 31): List<EventItem> {
        if (!hasPermission()) return emptyList()
        return runCatching {
            val now = System.currentTimeMillis()
            val startOfToday = now - (now % DAY)
            val uri = CalendarContract.Instances.CONTENT_URI.buildUpon()
            ContentUris.appendId(uri, startOfToday)
            ContentUris.appendId(uri, startOfToday + daysAhead * DAY)
            val out = ArrayList<EventItem>()
            context.contentResolver.query(
                uri.build(),
                arrayOf(
                    CalendarContract.Instances.EVENT_ID,
                    CalendarContract.Instances.TITLE,
                    CalendarContract.Instances.BEGIN,
                    CalendarContract.Instances.END,
                    CalendarContract.Instances.ALL_DAY,
                ),
                // Only calendars the user shows in their calendar app.
                "${CalendarContract.Instances.VISIBLE} = 1", null, CalendarContract.Instances.BEGIN,
            )?.use { c ->
                while (c.moveToNext()) {
                    out += EventItem(
                        id = c.getLong(0),
                        title = c.getString(1).orEmpty().ifBlank { "Event" },
                        beginMs = c.getLong(2),
                        endMs = c.getLong(3),
                        allDay = c.getInt(4) == 1,
                    )
                }
            }
            // The same event often exists in several calendars (e.g. holidays from two accounts): show it once.
            out.distinctBy { Triple(it.title.trim().lowercase(), it.beginMs, it.allDay) }
        }.getOrDefault(emptyList())
    }

    override fun openIntent(activityId: String): PendingIntent? = intents[activityId]

    companion object {
        private const val MINUTE = 60_000L
        private const val HOUR = 60 * MINUTE
        private const val DAY = 24 * HOUR
    }
}

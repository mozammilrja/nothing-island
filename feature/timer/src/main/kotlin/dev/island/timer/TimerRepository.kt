package dev.island.timer

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.SystemClock
import android.provider.Settings
import androidx.core.app.NotificationCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.island.data.LapEntity
import dev.island.data.StopwatchDao
import dev.island.data.StopwatchEntity
import dev.island.data.TimerDao
import dev.island.data.TimerEntity
import dev.island.data.TimerState
import javax.inject.Inject
import javax.inject.Singleton

/** Native timers and stopwatch. State lives in Room; completion is an exact alarm, so no service has to stay awake. */
@Singleton
class TimerRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val timers: TimerDao,
    private val stopwatchDao: StopwatchDao,
) {
    val timersFlow = timers.observe()
    val stopwatchFlow = stopwatchDao.observe()
    val lapsFlow = stopwatchDao.observeLaps()

    private fun now() = SystemClock.elapsedRealtime()
    private fun wall() = System.currentTimeMillis()
    private fun boot() = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)

    suspend fun create(label: String, durationMs: Long, start: Boolean = true): Long {
        val id = timers.insert(TimerEntity(label = label.ifBlank { "Timer" }, durationMs = durationMs))
        if (start) start(id)
        return id
    }

    suspend fun start(id: Long) = edit(id) { TimerMath.start(it, now(), wall(), boot()) }
    suspend fun pause(id: Long) = edit(id) { TimerMath.pause(it, now()) }
    suspend fun reset(id: Long) = edit(id) { TimerMath.reset(it) }
    suspend fun addMinute(id: Long) = edit(id) { TimerMath.addMinute(it, now(), wall(), boot()) }

    suspend fun delete(id: Long) {
        val t = timers.get(id) ?: return
        cancelAlarm(id); cancelNotification(id)
        timers.delete(t)
    }

    /** Called by the alarm. */
    suspend fun ring(id: Long) {
        val t = timers.get(id) ?: return
        if (t.state != TimerState.RUNNING) return
        timers.upsert(t.copy(state = TimerState.RINGING, remainingMs = 0))
        notifyDone(t)
    }

    suspend fun stopRinging(id: Long) = edit(id) { TimerMath.reset(it) }

    /** Re-arms alarms after a reboot. */
    suspend fun repairAll() {
        for (t in timers.all()) {
            val fixed = TimerMath.repairAfterBoot(t, now(), wall(), boot())
            if (fixed != t) timers.upsert(fixed)
            if (fixed.state == TimerState.RUNNING) {
                if (fixed.endAtElapsed <= now()) ring(fixed.id) else schedule(fixed)
            }
        }
        stopwatchDao.get()?.let { s -> if (s.running && s.bootCount != boot()) stopwatchDao.upsert(s.copy(running = false, accumulatedMs = s.accumulatedMs)) }
    }

    private suspend fun edit(id: Long, f: (TimerEntity) -> TimerEntity) {
        val t = timers.get(id) ?: return
        val n = f(t)
        timers.upsert(n)
        if (n.state == TimerState.RUNNING) schedule(n) else cancelAlarm(id)
        if (n.state != TimerState.RINGING) cancelNotification(id)
    }

    // ---- stopwatch ----

    suspend fun stopwatchToggle() {
        val s = stopwatchDao.get() ?: StopwatchEntity()
        stopwatchDao.upsert(
            if (s.running) s.copy(running = false, accumulatedMs = TimerMath.stopwatchElapsed(s, now()))
            else s.copy(running = true, startAtElapsed = now(), bootCount = boot())
        )
    }

    suspend fun stopwatchReset() {
        stopwatchDao.upsert(StopwatchEntity())
        stopwatchDao.clearLaps()
    }

    suspend fun lap() {
        val s = stopwatchDao.get() ?: return
        val total = TimerMath.stopwatchElapsed(s, now())
        val laps = stopwatchDao.laps()
        val prevTotal = laps.firstOrNull()?.totalMs ?: 0
        stopwatchDao.insertLap(LapEntity(number = laps.size + 1, lapMs = total - prevTotal, totalMs = total))
    }

    // ---- alarms & notifications ----

    private fun alarmIntent(id: Long, action: String) = PendingIntent.getBroadcast(
        context, id.toInt() * 10 + action.length,
        Intent(context, TimerReceiver::class.java).setAction(action).putExtra(TimerReceiver.EXTRA_ID, id),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun schedule(t: TimerEntity) {
        val am = context.getSystemService(AlarmManager::class.java)
        val pi = alarmIntent(t.id, TimerReceiver.ACTION_FIRE)
        if (am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, t.endAtElapsed, pi)
        else am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, t.endAtElapsed, pi)
    }

    private fun cancelAlarm(id: Long) = context.getSystemService(AlarmManager::class.java).cancel(alarmIntent(id, TimerReceiver.ACTION_FIRE))

    private fun notifyDone(t: TimerEntity) {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Timer finished", NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM), AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
                enableVibration(true)
            })
        }
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("${t.label} finished")
            .setContentText("Tap Stop to silence")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setOngoing(true)
            .setDeleteIntent(alarmIntent(t.id, TimerReceiver.ACTION_STOP))
            .addAction(0, "Stop", alarmIntent(t.id, TimerReceiver.ACTION_STOP))
            .addAction(0, "+1 min", alarmIntent(t.id, TimerReceiver.ACTION_ADD))
            .build()
        n.flags = n.flags or android.app.Notification.FLAG_INSISTENT
        runCatching { nm.notify(NOTIF_BASE + t.id.toInt(), n) }
    }

    private fun cancelNotification(id: Long) = context.getSystemService(NotificationManager::class.java).cancel(NOTIF_BASE + id.toInt())

    companion object {
        const val CHANNEL = "timer_done"
        const val NOTIF_BASE = 4000
    }
}

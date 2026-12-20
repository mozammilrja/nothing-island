package dev.island.integrations

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.island.data.DailyStepsDao
import dev.island.data.DailyStepsEntity
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.math.roundToInt

/** Battery-aware hardware step counter provider storing daily step deltas in Room. */
@Singleton
class FitnessProvider @Inject constructor(
    @ApplicationContext private val context: Context,
    private val stepsDao: DailyStepsDao,
) {
    enum class Availability { READY, PERMISSION_DENIED, SENSOR_UNAVAILABLE }

    data class DaySteps(val epochDay: Long, val steps: Int)

    data class Snapshot(
        val availability: Availability,
        val todaySteps: Int,
        val goal: Int,
        val week: List<DaySteps>,
    ) {
        val progress: Float get() = if (goal > 0) (todaySteps.toFloat() / goal).coerceIn(0f, 1f) else 0f
        val distanceKm: Float get() = todaySteps * 0.00076f
        val activeMinutes: Int get() = (todaySteps / 100f).roundToInt()
        val caloriesKcal: Int get() = (todaySteps * 0.04f).roundToInt()
    }

    fun hasPermission(): Boolean =
        context.checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED

    fun hasSensor(): Boolean =
        context.getSystemService(SensorManager::class.java)?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) != null

    suspend fun sampleAndSnapshot(
        goal: Int,
        sampleHardware: Boolean = true,
        rebootedToday: Boolean = false,
    ): Snapshot {
        val safeGoal = goal.coerceAtLeast(100)
        if (!hasPermission()) {
            return Snapshot(Availability.PERMISSION_DENIED, 0, safeGoal, emptyList())
        }
        if (!hasSensor()) {
            return Snapshot(Availability.SENSOR_UNAVAILABLE, 0, safeGoal, emptyList())
        }
        val today = LocalDate.now().toEpochDay()
        if (sampleHardware) {
            val raw = readRawCounterOnce()
            if (raw != null) recordRawSteps(today, raw, rebootedToday = rebootedToday)
        }
        val from = today - 6
        val saved = stepsDao.from(from).associateBy { it.epochDay }
        val week = (from..today).map { day -> DaySteps(day, saved[day]?.steps ?: 0) }
        val todaySteps = saved[today]?.steps ?: 0
        return Snapshot(Availability.READY, todaySteps, safeGoal, week)
    }

    suspend fun recordRawSteps(
        todayEpochDay: Long,
        rawCounter: Float,
        rebootedToday: Boolean = false,
    ): DailyStepsEntity {
        val existing = stepsDao.forDay(todayEpochDay)
        val next = if (existing == null) {
            val yesterday = stepsDao.forDay(todayEpochDay - 1)
            val baseline = when {
                yesterday != null && rebootedToday -> 0f
                yesterday != null && rawCounter >= yesterday.lastRaw -> yesterday.lastRaw
                else -> rawCounter
            }
            val delta = (rawCounter - baseline).toInt().coerceAtLeast(0)
            DailyStepsEntity(todayEpochDay, delta, baseline, rawCounter)
        } else if (rawCounter < existing.lastRaw) {
            // Device reboot reset the monotonic hardware counter.
            val total = existing.steps + rawCounter.toInt().coerceAtLeast(0)
            val newBaseline = rawCounter - total
            DailyStepsEntity(todayEpochDay, total, newBaseline, rawCounter)
        } else {
            val total = (rawCounter - existing.baselineRaw).toInt().coerceAtLeast(existing.steps)
            existing.copy(steps = total, lastRaw = rawCounter)
        }
        stepsDao.upsert(next)
        return next
    }

    suspend fun recordStepDelta(todayEpochDay: Long, delta: Int): DailyStepsEntity {
        val existing = stepsDao.forDay(todayEpochDay)
        val safeDelta = delta.coerceAtLeast(0)
        val next = if (existing == null) {
            DailyStepsEntity(todayEpochDay, safeDelta, 0f, safeDelta.toFloat())
        } else {
            existing.copy(steps = existing.steps + safeDelta)
        }
        stepsDao.upsert(next)
        return next
    }

    private suspend fun readRawCounterOnce(): Float? = withTimeoutOrNull(1_200L) {
        val sm = context.getSystemService(SensorManager::class.java) ?: return@withTimeoutOrNull null
        val sensor = sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) ?: return@withTimeoutOrNull null
        suspendCancellableCoroutine { cont ->
            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    sm.unregisterListener(this)
                    if (cont.isActive) cont.resume(event.values.firstOrNull())
                }
                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }
            val registered = sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL, Handler(Looper.getMainLooper()))
            if (!registered) {
                if (cont.isActive) cont.resume(null)
            }
            cont.invokeOnCancellation { sm.unregisterListener(listener) }
        }
    }
}

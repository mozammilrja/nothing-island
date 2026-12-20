package dev.island.fitness.sensors

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.island.data.ActivityDailyDao
import dev.island.data.ActivityDailyEntity
import dev.island.data.DailyStepsDao
import dev.island.data.DailyStepsEntity
import dev.island.data.FitnessProfileDao
import dev.island.data.FitnessProfileEntity
import dev.island.data.HourlyStepsDao
import dev.island.data.HourlyStepsEntity
import dev.island.data.WorkoutDao
import dev.island.integrations.FitnessProvider
import dev.island.model.RingGoals
import dev.island.model.WeekdayGoalOverride
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.TimeZone
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.math.roundToInt

data class SensorCapabilities(
    val stepCounterSupported: Boolean,
    val stepDetectorSupported: Boolean,
    val activityPermissionGranted: Boolean,
    val locationPermissionGranted: Boolean,
    val notificationPermissionGranted: Boolean,
    val healthConnectSupported: Boolean,
)

@Singleton
class FitnessTrackerEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val stepsDao: DailyStepsDao,
    private val hourlyDao: HourlyStepsDao,
    private val dailyDao: ActivityDailyDao,
    private val profileDao: FitnessProfileDao,
    private val workoutDao: WorkoutDao,
    private val fitnessProvider: FitnessProvider,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val syncMutex = Mutex()
    private val json = Json { ignoreUnknownKeys = true }
    @Volatile private var receiverRegistered = false
    @Volatile private var counterActive = false
    @Volatile private var detectorActive = false
    @Volatile private var lastSyncElapsedMs = 0L
    @Volatile private var lastSyncedRaw = -1f
    private var counterListener: SensorEventListener? = null
    private var detectorListener: SensorEventListener? = null
    var onStepsSynced: (() -> Unit)? = null
    var onWorkoutStepsDelta: ((Int) -> Unit)? = null
    var onDayRollover: ((Long) -> Unit)? = null

    fun capabilities(): SensorCapabilities {
        val sm = context.getSystemService(SensorManager::class.java)
        val actGranted = context.checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED
        val locGranted = context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val notifGranted = Build.VERSION.SDK_INT < 33 ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        val hcSupported = Build.VERSION.SDK_INT >= 34 && runCatching {
            context.getSystemService("healthconnect") != null
        }.getOrDefault(false)
        return SensorCapabilities(
            stepCounterSupported = sm?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) != null,
            stepDetectorSupported = sm?.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR) != null,
            activityPermissionGranted = actGranted,
            locationPermissionGranted = locGranted,
            notificationPermissionGranted = notifGranted,
            healthConnectSupported = hcSupported,
        )
    }

    /** Starts low-power hardware-batched step tracking & background sync whenever permitted. */
    fun startMonitoring() {
        if (!receiverRegistered) {
            receiverRegistered = true
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_DATE_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
                addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
            }
            ContextCompat.registerReceiver(
                context,
                object : BroadcastReceiver() {
                    override fun onReceive(c: Context, i: Intent) {
                        when (i.action) {
                            Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> syncIfStaleAsync(2_000L)
                            else -> {
                                onDayRollover?.invoke(LocalDate.now().toEpochDay())
                                scope.launch { syncTodayFromSensors() }
                            }
                        }
                    }
                },
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        }
        startHardwareCounterBatchIfPermitted()
        syncIfStaleAsync(5_000L)
    }

    /** Synchronizes hardware step counter in the background if enough time has elapsed. */
    fun syncIfStaleAsync(minIntervalMs: Long = 20_000L) {
        if (!fitnessProvider.hasPermission()) return
        startHardwareCounterBatchIfPermitted()
        val now = SystemClock.elapsedRealtime()
        if (lastSyncElapsedMs > 0L && now - lastSyncElapsedMs < minIntervalMs) return
        scope.launch { syncTodayFromSensors() }
    }

    private fun startHardwareCounterBatchIfPermitted() {
        if (!fitnessProvider.hasPermission()) return
        val sm = context.getSystemService(SensorManager::class.java) ?: return
        val counter = sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
        if (counter != null) {
            if (counterActive) return
            counterActive = true
            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    val raw = event.values.firstOrNull() ?: return
                    if (lastSyncedRaw < 0f || kotlin.math.abs(raw - lastSyncedRaw) >= 1f) {
                        scope.launch { syncWithRawLocked(raw) }
                    }
                }
                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }
            counterListener = listener
            // Zero batch latency delivers on-change step updates immediately without polling.
            val ok = sm.registerListener(listener, counter, SensorManager.SENSOR_DELAY_NORMAL, 0, Handler(Looper.getMainLooper()))
            if (!ok) {
                counterActive = false
                counterListener = null
                startStepDetectorIfPermitted()
            }
            return
        }
        startStepDetectorIfPermitted()
    }

    fun startStepDetectorIfPermitted() {
        if (detectorActive || !fitnessProvider.hasPermission()) return
        val sm = context.getSystemService(SensorManager::class.java) ?: return
        val detector = sm.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR) ?: return
        detectorActive = true
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val count = event.values.size.coerceAtLeast(1)
                scope.launch { recordDetectorStep(count) }
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        detectorListener = listener
        sm.registerListener(listener, detector, SensorManager.SENSOR_DELAY_NORMAL, 30_000_000, Handler(Looper.getMainLooper()))
    }

    fun stopStepDetector() {
        val sm = context.getSystemService(SensorManager::class.java) ?: return
        if (detectorActive) {
            detectorListener?.let { sm.unregisterListener(it) }
            detectorListener = null
            detectorActive = false
        }
        if (counterActive) {
            counterListener?.let { sm.unregisterListener(it) }
            counterListener = null
            counterActive = false
        }
    }

    suspend fun syncTodayFromSensors(): ActivityDailyEntity? = syncMutex.withLock {
        val profile = profileDao.get() ?: FitnessProfileEntity().also { profileDao.upsert(it) }
        val now = LocalDateTime.now()
        val epochDay = now.toLocalDate().toEpochDay()
        if (counterActive) {
            counterListener?.let { l ->
                runCatching { context.getSystemService(SensorManager::class.java)?.flush(l) }
            }
        }
        val prevSteps = stepsDao.forDay(epochDay)?.steps ?: -1
        val stepSnap = fitnessProvider.sampleAndSnapshot(
            goal = goalsForDate(profile, now.toLocalDate()).steps,
            sampleHardware = true,
            rebootedToday = isBootedToday(epochDay),
        )
        val todaySteps = stepSnap.todaySteps
        updateHourlyBucketLocked(epochDay, now.hour, todaySteps)
        lastSyncElapsedMs = SystemClock.elapsedRealtime()
        stepsDao.forDay(epochDay)?.let { lastSyncedRaw = it.lastRaw }
        if (prevSteps >= 0 && todaySteps > prevSteps) {
            onWorkoutStepsDelta?.invoke(todaySteps - prevSteps)
        }
        return@withLock recomputeDailyLocked(epochDay, profile, todaySteps).also {
            if (todaySteps != prevSteps) onStepsSynced?.invoke()
        }
    }

    private suspend fun syncWithRawLocked(raw: Float): ActivityDailyEntity? = syncMutex.withLock {
        if (!fitnessProvider.hasPermission()) return@withLock null
        val profile = profileDao.get() ?: FitnessProfileEntity().also { profileDao.upsert(it) }
        val now = LocalDateTime.now()
        val epochDay = now.toLocalDate().toEpochDay()
        val prevSteps = stepsDao.forDay(epochDay)?.steps ?: -1
        val updated = fitnessProvider.recordRawSteps(epochDay, raw, rebootedToday = isBootedToday(epochDay))
        updateHourlyBucketLocked(epochDay, now.hour, updated.steps)
        lastSyncedRaw = raw
        lastSyncElapsedMs = SystemClock.elapsedRealtime()
        if (prevSteps >= 0 && updated.steps > prevSteps) {
            onWorkoutStepsDelta?.invoke(updated.steps - prevSteps)
        }
        return@withLock recomputeDailyLocked(epochDay, profile, updated.steps).also {
            if (updated.steps != prevSteps || prevSteps < 0) onStepsSynced?.invoke()
        }
    }

    private fun isBootedToday(epochDay: Long): Boolean {
        val elapsed = SystemClock.elapsedRealtime()
        if (elapsed <= 0L) return false
        val bootWallMs = System.currentTimeMillis() - elapsed
        val todayStartMs = LocalDate.ofEpochDay(epochDay)
            .atStartOfDay(TimeZone.getDefault().toZoneId())
            .toInstant().toEpochMilli()
        return bootWallMs >= todayStartMs
    }

    private suspend fun updateHourlyBucketLocked(epochDay: Long, hour: Int, todaySteps: Int) {
        val prevHourly = hourlyDao.forDay(epochDay).sumOf { it.steps }
        if (todaySteps > prevHourly) {
            val existingHour = hourlyDao.forDay(epochDay).firstOrNull { it.hourOfDay == hour }?.steps ?: 0
            hourlyDao.upsert(HourlyStepsEntity(epochDay, hour, existingHour + (todaySteps - prevHourly)))
        }
    }

    suspend fun recomputeToday() = syncMutex.withLock {
        val profile = profileDao.get() ?: FitnessProfileEntity().also { profileDao.upsert(it) }
        val today = LocalDate.now().toEpochDay()
        val steps = stepsDao.forDay(today)?.steps ?: 0
        recomputeDailyLocked(today, profile, steps)
    }

    private suspend fun recordDetectorStep(delta: Int) = syncMutex.withLock {
        val profile = profileDao.get() ?: FitnessProfileEntity().also { profileDao.upsert(it) }
        val now = LocalDateTime.now()
        val day = now.toLocalDate().toEpochDay()
        val updated = fitnessProvider.recordStepDelta(day, delta)
        val curHour = hourlyDao.forDay(day).firstOrNull { it.hourOfDay == now.hour }?.steps ?: 0
        hourlyDao.upsert(HourlyStepsEntity(day, now.hour, curHour + delta))
        lastSyncElapsedMs = SystemClock.elapsedRealtime()
        recomputeDailyLocked(day, profile, updated.steps)
        onWorkoutStepsDelta?.invoke(delta)
        onStepsSynced?.invoke()
    }

    private suspend fun recomputeDailyLocked(
        epochDay: Long,
        profile: FitnessProfileEntity,
        todaySteps: Int,
    ): ActivityDailyEntity {
        val date = LocalDate.ofEpochDay(epochDay)
        val goals = goalsForDate(profile, date)
        val dayStartMs = date.atStartOfDay(TimeZone.getDefault().toZoneId()).toInstant().toEpochMilli()
        val dayEndMs = date.plusDays(1).atStartOfDay(TimeZone.getDefault().toZoneId()).toInstant().toEpochMilli()
        val dayWorkouts = workoutDao.completedFrom(dayStartMs).filter { it.startedAtWallMs < dayEndMs }

        val stepDistMeters = todaySteps * (profile.stepLengthCm / 100f)
        val workoutGpsMeters = dayWorkouts.filter { it.distanceMeters > 0f }.sumOf { it.distanceMeters.toDouble() }.toFloat()
        val totalDistance = maxOf(stepDistMeters, workoutGpsMeters)

        // Avoid double counting steps calories during recorded workouts
        val workoutSteps = dayWorkouts.sumOf { it.steps }
        val nonWorkoutSteps = (todaySteps - workoutSteps).coerceAtLeast(0)
        val stepCalories = nonWorkoutSteps * (profile.weightKg * 0.00057f)
        val workoutCalories = dayWorkouts.sumOf { it.activeCalories.toDouble() }.toFloat()
        val totalMoveKcal = stepCalories + workoutCalories

        val stepActiveMin = (nonWorkoutSteps / 115f).roundToInt()
        val workoutMin = dayWorkouts.sumOf { (it.activeElapsedMs / 60_000L).toInt() }
        val totalExerciseMin = stepActiveMin + workoutMin

        val restingKcal = estimateRestingBmrKcal(profile)
        val existing = dailyDao.forDay(epochDay)
        val entry = ActivityDailyEntity(
            epochDay = epochDay,
            moveKcal = totalMoveKcal,
            restingKcal = restingKcal,
            exerciseMinutes = totalExerciseMin,
            distanceMeters = totalDistance,
            workoutsCount = dayWorkouts.size,
            moveGoalKcal = goals.moveKcal,
            exerciseGoalMin = goals.exerciseMin,
            stepsGoal = goals.steps,
            paused = profile.goalsPaused,
            timezoneId = TimeZone.getDefault().id,
            updatedAtWallMs = System.currentTimeMillis(),
        )
        if (existing != entry) dailyDao.upsert(entry)
        return entry
    }

    fun goalsForDate(profile: FitnessProfileEntity, date: LocalDate): RingGoals {
        val overrides = parseWeekdayOverrides(profile.weekdayGoalsJson)
        val match = overrides.firstOrNull { it.isoDayOfWeek == date.dayOfWeek.value }
        return if (match != null) {
            RingGoals(match.moveKcal, match.exerciseMin, match.steps)
        } else {
            RingGoals(profile.moveGoalKcal, profile.exerciseGoalMin, profile.stepsGoal)
        }
    }

    private fun parseWeekdayOverrides(raw: String): List<WeekdayGoalOverride> {
        if (raw.isBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<WeekdayGoalOverride>>(raw) }.getOrDefault(emptyList())
    }

    companion object {
        /** Mifflin-St Jeor resting expenditure formula estimate based on profile height, weight & age. */
        fun estimateRestingBmrKcal(profile: FitnessProfileEntity): Float {
            val age = (LocalDate.now().year - profile.birthYear).coerceIn(14, 95)
            val base = 10f * profile.weightKg + 6.25f * profile.heightCm - 5f * age
            val sexOffset = when (profile.sex.lowercase()) {
                "male" -> 5f
                "female" -> -161f
                else -> -78f
            }
            return (base + sexOffset).coerceAtLeast(1000f)
        }

        fun estimateCalories(met: Float, weightKg: Float, durationMs: Long): Float {
            val hours = durationMs.coerceAtLeast(0L) / 3_600_000f
            return (met * weightKg * hours).coerceAtLeast(0f)
        }
    }
}

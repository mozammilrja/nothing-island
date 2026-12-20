package dev.island.fitness.workout

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.island.data.FitnessProfileDao
import dev.island.data.FitnessProfileEntity
import dev.island.data.GpsPointEntity
import dev.island.data.StrengthSetLogEntity
import dev.island.data.WorkoutDao
import dev.island.data.WorkoutSessionEntity
import dev.island.data.WorkoutSplitEntity
import dev.island.fitness.island.FitnessIslandProvider
import dev.island.fitness.sensors.FitnessTrackerEngine
import dev.island.model.SetType
import dev.island.model.WorkoutGoalType
import dev.island.model.WorkoutType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.Instant
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

data class LiveWorkoutUiState(
    val session: WorkoutSessionEntity? = null,
    val countdownSeconds: Int = 0,
    val elapsedMs: Long = 0L,
    val liveSpeedMps: Float = 0f,
    val currentPaceSecPerKm: Float = 0f,
    val autoPaused: Boolean = false,
    val gpsAccuracyMeters: Float? = null,
    val restRemainingSec: Int = 0,
    val restTotalSec: Int = 0,
    val restLabel: String = "Rest Timer",
    val hiitRound: Int = 1,
    val hiitWorkPhase: Boolean = true,
)

@Singleton
class WorkoutEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val workoutDao: WorkoutDao,
    private val profileDao: FitnessProfileDao,
    private val trackerEngine: FitnessTrackerEngine,
    private val islandProvider: FitnessIslandProvider,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _live = MutableStateFlow(LiveWorkoutUiState())
    val live: StateFlow<LiveWorkoutUiState> = _live.asStateFlow()

    private var tickJob: Job? = null
    private val starter: WorkoutStarter
    private var restJob: Job? = null
    private var gpsListener: LocationListener? = null
    private var lastLocation: Location? = null
    private var splitAnchorDistance = 0f
    private var splitAnchorElapsedMs = 0L
    private var splitCount = 0
    private var autoPauseTicks = 0

    init {
        trackerEngine.onWorkoutStepsDelta = { delta -> recordWorkoutSteps(delta) }
        islandProvider.onActionCallback = { action ->
            when (action) {
                "fit-pause" -> pause()
                "fit-resume" -> resume()
                "fit-finish" -> finishWorkout()
                "fit-rest-skip" -> skipRestTimer()
                "fit-mindful-stop" -> stopMindfulnessFromIsland()
            }
        }
        starter = WorkoutStarter(scope, _live, scope.launch { restoreInterruptedSession() })
    }

    var onMindfulStopRequested: (() -> Unit)? = null
    private fun stopMindfulnessFromIsland() {
        onMindfulStopRequested?.invoke()
        islandProvider.updateMindfulness(false, "", 0L, 0L)
    }

    private fun bootCount(): Int =
        runCatching { Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0) }.getOrDefault(0)

    suspend fun restoreInterruptedSession() {
        val active = workoutDao.getActive() ?: return
        val currentBoot = bootCount()
        val nowElapsed = SystemClock.elapsedRealtime()
        val session = if (active.status == "ACTIVE" && active.bootCount == currentBoot && active.lastResumeElapsedMs > 0L) {
            active
        } else if (active.status == "ACTIVE") {
            // Device rebooted mid-session: recover safely into PAUSED at accumulated activeElapsedMs.
            val recovered = active.copy(status = "PAUSED", bootCount = currentBoot, lastResumeElapsedMs = 0L)
            workoutDao.upsert(recovered)
            recovered
        } else {
            active
        }
        val splits = workoutDao.splitsFor(session.id)
        splitCount = splits.size
        splitAnchorDistance = splits.sumOf { it.distanceMeters.toDouble() }.toFloat()
        splitAnchorElapsedMs = splits.sumOf { it.durationMs }
        lastLocation = workoutDao.gpsFor(session.id).lastOrNull()?.let { pt ->
            Location("restore").apply {
                latitude = pt.latitude
                longitude = pt.longitude
                altitude = pt.altitudeM
                time = pt.timestampWallMs
            }
        }
        val elapsed = currentElapsedMs(session, nowElapsed)
        _live.value = LiveWorkoutUiState(session = session, elapsedMs = elapsed)
        if (session.status == "ACTIVE") {
            startTicker()
            val type = runCatching { WorkoutType.valueOf(session.type) }.getOrDefault(WorkoutType.CUSTOM)
            if (type.isOutdoorGps) startGps()
            startForegroundService(type)
        }
        syncIsland(session, elapsed)
    }

    fun startWithCountdown(
        type: WorkoutType,
        title: String = type.label,
        goalType: WorkoutGoalType = WorkoutGoalType.OPEN,
        goalTarget: Float = 0f,
        routineId: Long? = null,
        skipCountdown: Boolean = false,
        onStarted: ((Long) -> Unit)? = null,
    ) {
        starter.start(skipCountdown) {
            val nowWall = System.currentTimeMillis()
            val nowElapsed = SystemClock.elapsedRealtime()
            val entity = WorkoutSessionEntity(
                type = type.name,
                title = title,
                status = "ACTIVE",
                goalType = goalType.name,
                goalTarget = goalTarget,
                startedAtWallMs = nowWall,
                activeElapsedMs = 0L,
                lastResumeElapsedMs = nowElapsed,
                bootCount = bootCount(),
                isIndoor = !type.isOutdoorGps,
                routineId = routineId,
            )
            val id = workoutDao.insert(entity)
            val created = entity.copy(id = id)
            splitCount = 0
            splitAnchorDistance = 0f
            splitAnchorElapsedMs = 0L
            lastLocation = null
            autoPauseTicks = 0

            _live.value = LiveWorkoutUiState(session = created, elapsedMs = 0L)
            onStarted?.invoke(id)
            startTicker()
            if (type.isOutdoorGps) startGps()
            startForegroundService(type)
            syncIsland(created, 0L)
        }
    }

    fun cancelCountdown() = starter.cancelCountdown()

    fun pause(auto: Boolean = false) {
        val cur = _live.value.session ?: return
        if (cur.status != "ACTIVE") return
        val now = SystemClock.elapsedRealtime()
        val elapsed = currentElapsedMs(cur, now)
        val updated = cur.copy(
            status = "PAUSED",
            activeElapsedMs = elapsed,
            lastResumeElapsedMs = 0L,
        )
        scope.launch {
            workoutDao.upsert(updated)
            _live.value = _live.value.copy(session = updated, elapsedMs = elapsed, autoPaused = auto)
            syncIsland(updated, elapsed)
        }
    }

    fun resume() {
        val cur = _live.value.session ?: return
        if (cur.status != "PAUSED") return
        val now = SystemClock.elapsedRealtime()
        val updated = cur.copy(
            status = "ACTIVE",
            lastResumeElapsedMs = now,
            bootCount = bootCount(),
        )
        autoPauseTicks = 0
        scope.launch {
            workoutDao.upsert(updated)
            _live.value = _live.value.copy(session = updated, autoPaused = false)
            startTicker()
            syncIsland(updated, updated.activeElapsedMs)
        }
    }

    fun finishWorkout(notes: String = "", rpe: Int = 6) {
        val cur = _live.value.session ?: return
        tickJob?.cancel()
        restJob?.cancel()
        stopGps()
        stopForegroundService()
        scope.launch {
            val now = SystemClock.elapsedRealtime()
            val totalElapsed = currentElapsedMs(cur, now)
            val profile = profileDao.get() ?: FitnessProfileEntity()
            val type = runCatching { WorkoutType.valueOf(cur.type) }.getOrDefault(WorkoutType.CUSTOM)
            val cal = maxOf(
                cur.activeCalories,
                FitnessTrackerEngine.estimateCalories(type.metValue, profile.weightKg, totalElapsed),
            )
            val avgPace = if (cur.distanceMeters >= 50f && totalElapsed > 0L) {
                (totalElapsed / 1000f) / (cur.distanceMeters / 1000f)
            } else {
                0f
            }
            val finished = cur.copy(
                status = "COMPLETED",
                endedAtWallMs = System.currentTimeMillis(),
                activeElapsedMs = totalElapsed,
                lastResumeElapsedMs = 0L,
                activeCalories = cal,
                avgPaceSecPerKm = avgPace,
                rpe = rpe.coerceIn(1, 10),
                notes = notes.ifBlank { cur.notes },
            )
            workoutDao.upsert(finished)
            _live.value = LiveWorkoutUiState()
            islandProvider.updateWorkout(false, false, type, "", 0L, 0f, 0f)
            islandProvider.updateRestTimer(0L, 0L)
            islandProvider.postGoalCelebration("${type.label} saved", "${cal.toInt()} kcal · ${(totalElapsed / 60_000L).coerceAtLeast(1)} min")
            trackerEngine.recomputeToday()
        }
    }

    fun discardWorkout() {
        val cur = _live.value.session ?: return
        tickJob?.cancel()
        restJob?.cancel()
        stopGps()
        stopForegroundService()
        scope.launch {
            workoutDao.upsert(cur.copy(status = "DISCARDED", endedAtWallMs = System.currentTimeMillis()))
            _live.value = LiveWorkoutUiState()
            islandProvider.updateWorkout(false, false, WorkoutType.CUSTOM, "", 0L, 0f, 0f)
            islandProvider.updateRestTimer(0L, 0L)
        }
    }

    private fun recordWorkoutSteps(delta: Int) {
        if (delta <= 0) return
        scope.launch {
            val cur = _live.value.session ?: return@launch
            if (cur.status != "ACTIVE") return@launch
            val type = runCatching { WorkoutType.valueOf(cur.type) }.getOrDefault(WorkoutType.CUSTOM)
            if (type == WorkoutType.OUTDOOR_CYCLE ||
                type == WorkoutType.INDOOR_CYCLE ||
                type == WorkoutType.YOGA ||
                type == WorkoutType.PILATES ||
                type == WorkoutType.STRETCHING ||
                type == WorkoutType.MEDITATION
            ) {
                return@launch
            }
            val nextSteps = cur.steps + delta
            val nextDist = if (!type.isOutdoorGps && !type.isStrength) {
                val strideMeters = ((profileDao.get()?.stepLengthCm ?: 76f).coerceIn(45f, 115f)) / 100f
                cur.distanceMeters + (delta * strideMeters)
            } else {
                cur.distanceMeters
            }
            val updated = cur.copy(steps = nextSteps, distanceMeters = nextDist)
            workoutDao.upsert(updated)
            _live.value = _live.value.copy(session = updated)
        }
    }

    fun addManualMetrics(distanceMetersDelta: Float = 0f, stepsDelta: Int = 0) {
        val cur = _live.value.session ?: return
        val nextDist = (cur.distanceMeters + distanceMetersDelta).coerceAtLeast(0f)
        val nextSteps = (cur.steps + stepsDelta).coerceAtLeast(0)
        scope.launch {
            val updated = cur.copy(distanceMeters = nextDist, steps = nextSteps)
            workoutDao.upsert(updated)
            _live.value = _live.value.copy(session = updated)
        }
    }

    fun startRestTimer(seconds: Int, label: String = "Rest Timer") {
        restJob?.cancel()
        val total = seconds.coerceIn(5, 600)
        islandProvider.updateRestTimer(total * 1000L, total * 1000L, label)
        restJob = scope.launch {
            var rem = total
            while (rem >= 1) {
                _live.value = _live.value.copy(
                    restRemainingSec = rem,
                    restTotalSec = maxOf(rem, total),
                    restLabel = label,
                )
                delay(1000L)
                rem = _live.value.restRemainingSec - 1
            }
            _live.value = _live.value.copy(restRemainingSec = 0, restTotalSec = total, restLabel = label)
            islandProvider.updateRestTimer(0L, 0L)
        }
    }

    fun adjustRestTimer(deltaSec: Int) {
        val cur = _live.value
        val baseTotal = if (cur.restTotalSec > 0) cur.restTotalSec else 90
        if (cur.restRemainingSec <= 0) {
            val fresh = (baseTotal + deltaSec).coerceIn(15, 600)
            startRestTimer(fresh, cur.restLabel)
            return
        }
        val nextRem = (cur.restRemainingSec + deltaSec).coerceIn(5, 600)
        val nextTotal = maxOf(baseTotal, nextRem)
        _live.value = cur.copy(restRemainingSec = nextRem, restTotalSec = nextTotal)
        islandProvider.updateRestTimer(nextRem * 1000L, nextTotal * 1000L, cur.restLabel)
    }

    fun skipRestTimer() {
        restJob?.cancel()
        _live.value = _live.value.copy(restRemainingSec = 0)
        islandProvider.updateRestTimer(0L, 0L)
    }

    private fun startTicker() {
        tickJob?.cancel()
        tickJob = scope.launch {
            val profile = profileDao.get() ?: FitnessProfileEntity()
            while (true) {
                val cur = _live.value.session ?: break
                val now = SystemClock.elapsedRealtime()
                val elapsed = currentElapsedMs(cur, now)
                val type = runCatching { WorkoutType.valueOf(cur.type) }.getOrDefault(WorkoutType.CUSTOM)
                val estCal = FitnessTrackerEngine.estimateCalories(type.metValue, profile.weightKg, elapsed)
                val withCal = if (cur.status == "ACTIVE" && estCal > cur.activeCalories) {
                    cur.copy(activeCalories = estCal)
                } else {
                    cur
                }
                if (withCal !== cur && (elapsed / 5000L) != (cur.activeElapsedMs / 5000L)) {
                    workoutDao.upsert(withCal.copy(activeElapsedMs = elapsed, lastResumeElapsedMs = now))
                }
                _live.value = _live.value.copy(session = withCal, elapsedMs = elapsed)
                syncIsland(withCal, elapsed)
                delay(1000L)
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun startGps() {
        if (context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) return
        val lm = context.getSystemService(LocationManager::class.java) ?: return
        stopGps()
        val provider = when {
            lm.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
            lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
            else -> return
        }
        val listener = object : LocationListener {
            override fun onLocationChanged(loc: Location) {
                val cur = _live.value.session ?: return
                val acc = if (loc.hasAccuracy()) loc.accuracy else 99f
                _live.value = _live.value.copy(gpsAccuracyMeters = acc)
                if (acc > 35f) return

                val speed = if (loc.hasSpeed()) loc.speed else 0f
                if (cur.status == "ACTIVE" && speed < 0.35f) {
                    autoPauseTicks++
                    if (autoPauseTicks >= 8) {
                        pause(auto = true)
                        return
                    }
                } else if (cur.status == "PAUSED" && _live.value.autoPaused && speed >= 0.7f) {
                    resume()
                } else {
                    autoPauseTicks = 0
                }

                if (cur.status != "ACTIVE") return

                val prev = lastLocation
                var deltaM = 0f
                var elevGain = 0f
                if (prev != null) {
                    val d = prev.distanceTo(loc)
                    if (d in 1.5f..120f) deltaM = d
                    if (loc.hasAltitude() && prev.hasAltitude()) {
                        val altDiff = (loc.altitude - prev.altitude).toFloat()
                        if (altDiff in 0.8f..25f) elevGain = altDiff
                    }
                }
                lastLocation = loc
                val newDist = cur.distanceMeters + deltaM
                val newElev = cur.elevationGainM + elevGain
                val pace = if (speed > 0.3f) 1000f / speed else 0f
                val nowElapsed = currentElapsedMs(cur, SystemClock.elapsedRealtime())

                scope.launch {
                    workoutDao.insertGpsPoint(
                        GpsPointEntity(
                            workoutId = cur.id,
                            timestampWallMs = loc.time,
                            latitude = loc.latitude,
                            longitude = loc.longitude,
                            altitudeM = if (loc.hasAltitude()) loc.altitude else 0.0,
                            speedMps = speed,
                            accuracyM = acc,
                        ),
                    )
                    // Record per-km split
                    if (newDist - splitAnchorDistance >= 1000f) {
                        splitCount++
                        val splitDist = newDist - splitAnchorDistance
                        val splitDur = (nowElapsed - splitAnchorElapsedMs).coerceAtLeast(1000L)
                        val splitPace = (splitDur / 1000f) / (splitDist / 1000f)
                        workoutDao.insertSplit(
                            WorkoutSplitEntity(
                                workoutId = cur.id,
                                splitIndex = splitCount,
                                distanceMeters = splitDist,
                                durationMs = splitDur,
                                paceSecPerKm = splitPace,
                                elevationDeltaM = elevGain,
                            ),
                        )
                        splitAnchorDistance = newDist
                        splitAnchorElapsedMs = nowElapsed
                    }
                    val updated = cur.copy(distanceMeters = newDist, elevationGainM = newElev)
                    workoutDao.upsert(updated)
                    _live.value = _live.value.copy(
                        session = updated,
                        liveSpeedMps = speed,
                        currentPaceSecPerKm = pace,
                    )
                }
            }

            override fun onProviderDisabled(provider: String) = Unit
            override fun onProviderEnabled(provider: String) = Unit
            @Deprecated("Required on older API levels")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
        }
        gpsListener = listener
        runCatching {
            lm.requestLocationUpdates(provider, 2_000L, 3f, listener, Looper.getMainLooper())
        }
    }

    private fun stopGps() {
        val lm = context.getSystemService(LocationManager::class.java) ?: return
        gpsListener?.let { runCatching { lm.removeUpdates(it) } }
        gpsListener = null
    }

    private fun startForegroundService(type: WorkoutType) {
        if (context.workoutServiceType(type.isOutdoorGps) == null) return
        val intent = Intent(context, WorkoutTrackingService::class.java)
            .putExtra(WorkoutTrackingService.EXTRA_TITLE, type.label)
            .putExtra(WorkoutTrackingService.EXTRA_GPS, type.isOutdoorGps)
        runCatching { context.startForegroundService(intent) }
    }

    private fun stopForegroundService() {
        runCatching { context.stopService(Intent(context, WorkoutTrackingService::class.java)) }
    }

    private fun currentElapsedMs(session: WorkoutSessionEntity, nowElapsed: Long): Long =
        if (session.status == "ACTIVE" && session.lastResumeElapsedMs > 0L) {
            session.activeElapsedMs + (nowElapsed - session.lastResumeElapsedMs).coerceAtLeast(0L)
        } else {
            session.activeElapsedMs
        }

    private fun syncIsland(session: WorkoutSessionEntity, elapsed: Long) {
        val type = runCatching { WorkoutType.valueOf(session.type) }.getOrDefault(WorkoutType.CUSTOM)
        islandProvider.updateWorkout(
            active = session.status == "ACTIVE" || session.status == "PAUSED",
            paused = session.status == "PAUSED",
            type = type,
            title = session.title,
            elapsedMs = elapsed,
            distanceMeters = session.distanceMeters,
            calories = session.activeCalories,
        )
    }

    companion object {
        /** Epley 1RM formula: weight * (1 + reps / 30). */
        fun estimateOneRm(weightKg: Float, reps: Int): Float {
            if (weightKg <= 0f || reps <= 0) return 0f
            if (reps == 1) return weightKg
            return weightKg * (1f + reps / 30f)
        }

        /** Suggests conservative progressive overload if target sets hit clean reps at RPE <= 8. */
        fun progressiveOverloadHint(history: List<StrengthSetLogEntity>): String {
            val working = history.filter { it.completed && it.setType != SetType.WARMUP.name }
            val latest = working.firstOrNull() ?: return "Establish baseline working weight"
            val highRpe = (latest.rpe ?: 7f) >= 9f
            return if (!highRpe && latest.reps >= 8) {
                val nextW = (latest.weightKg + 2.5f)
                String.format(Locale.US, "Try %.1f kg × %d (RPE <= 8 last time)", nextW, latest.reps)
            } else {
                String.format(Locale.US, "Match %.1f kg × %d clean reps", latest.weightKg, latest.reps + 1)
            }
        }

        fun formatPace(secPerKm: Float): String {
            if (secPerKm <= 10f || secPerKm > 3600f) return "--'--\""
            val total = secPerKm.roundToInt()
            return String.format(Locale.US, "%d'%02d\"/km", total / 60, total % 60)
        }

        fun exportGpx(session: WorkoutSessionEntity, points: List<GpsPointEntity>): String = buildString {
            appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
            appendLine("""<gpx version="1.1" creator="Nothing Island Fitness" xmlns="http://www.topografix.com/GPX/1/1">""")
            appendLine("  <trk>")
            appendLine("    <name>${session.title.replace("<", "").replace(">", "")}</name>")
            appendLine("    <trkseg>")
            for (pt in points) {
                val iso = Instant.ofEpochMilli(pt.timestampWallMs).toString()
                appendLine("""      <trkpt lat="${pt.latitude}" lon="${pt.longitude}"><ele>${pt.altitudeM}</ele><time>$iso</time></trkpt>""")
            }
            appendLine("    </trkseg>")
            appendLine("  </trk>")
            appendLine("</gpx>")
        }
    }
}

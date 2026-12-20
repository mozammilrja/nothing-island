package dev.island.fitness.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.island.data.ActivityDailyEntity
import dev.island.data.AwardEntity
import dev.island.data.BodyMetricEntity
import dev.island.data.DailyStepsEntity
import dev.island.data.ExerciseDefinitionEntity
import dev.island.data.FitnessProfileEntity
import dev.island.data.FoodItemEntity
import dev.island.data.GpsPointEntity
import dev.island.data.HourlyStepsEntity
import dev.island.data.HydrationLogEntity
import dev.island.data.MealLogEntity
import dev.island.data.RecipeEntity
import dev.island.data.SleepLogEntity
import dev.island.data.StrengthSetLogEntity
import dev.island.data.WellnessCheckInEntity
import dev.island.data.WorkoutDao
import dev.island.data.WorkoutRoutineEntity
import dev.island.data.WorkoutSessionEntity
import dev.island.data.WorkoutSplitEntity
import dev.island.fitness.data.ActivityStreaks
import dev.island.fitness.data.FitnessRepository
import dev.island.fitness.data.RecoveryAssessment
import dev.island.fitness.design.WeeklyRingDay
import dev.island.fitness.island.FitnessIslandProvider
import dev.island.fitness.sensors.FitnessTrackerEngine
import dev.island.fitness.sensors.SensorCapabilities
import dev.island.fitness.workout.LiveWorkoutUiState
import dev.island.fitness.workout.WorkoutEngine
import dev.island.model.BeverageType
import dev.island.model.FitnessCardId
import dev.island.model.MealType
import dev.island.model.RingGoals
import dev.island.model.SetType
import dev.island.model.WeekdayGoalOverride
import dev.island.model.WorkoutGoalType
import dev.island.model.WorkoutType
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import javax.inject.Inject

data class FitnessUiState(
    val profile: FitnessProfileEntity = FitnessProfileEntity(),
    val todayEpochDay: Long = LocalDate.now().toEpochDay(),
    val selectedDay: Long = LocalDate.now().toEpochDay(),
    val capabilities: SensorCapabilities = SensorCapabilities(
        stepCounterSupported = false,
        stepDetectorSupported = false,
        activityPermissionGranted = false,
        locationPermissionGranted = false,
        notificationPermissionGranted = true,
        healthConnectSupported = false,
    ),
    val stepsHistory: List<DailyStepsEntity> = emptyList(),
    val dailyHistory: List<ActivityDailyEntity> = emptyList(),
    val hourlyToday: List<HourlyStepsEntity> = emptyList(),
    val workouts: List<WorkoutSessionEntity> = emptyList(),
    val exercises: List<ExerciseDefinitionEntity> = emptyList(),
    val routines: List<WorkoutRoutineEntity> = emptyList(),
    val allSets: List<StrengthSetLogEntity> = emptyList(),
    val foods: List<FoodItemEntity> = emptyList(),
    val todayMeals: List<MealLogEntity> = emptyList(),
    val mealsHistory: List<MealLogEntity> = emptyList(),
    val recipes: List<RecipeEntity> = emptyList(),
    val todayHydration: List<HydrationLogEntity> = emptyList(),
    val hydrationHistory: List<HydrationLogEntity> = emptyList(),
    val sleepLogs: List<SleepLogEntity> = emptyList(),
    val bodyMetrics: List<BodyMetricEntity> = emptyList(),
    val wellnessCheckIns: List<WellnessCheckInEntity> = emptyList(),
    val awards: List<AwardEntity> = emptyList(),
    val recovery: RecoveryAssessment = RecoveryAssessment(75, "Steady", 0f, 0, 1f, ""),
    val dashboardOrder: List<FitnessCardId> = FitnessCardId.entries.toList(),
    val liveWorkout: LiveWorkoutUiState = LiveWorkoutUiState(),
    val activeMindfulRemainingSec: Int = 0,
    val activeMindfulTotalSec: Int = 0,
    val activeMindfulLabel: String = "",
) {
    internal fun activityStreaks(): ActivityStreaks {
        val steps = stepsHistory.associate { it.epochDay to it.steps }
        return ActivityStreaks(dailyHistory, todayEpochDay) { steps[it] ?: 0 }
    }

    fun stepsFor(day: Long): Int = stepsHistory.firstOrNull { it.epochDay == day }?.steps ?: 0
    fun dailyFor(day: Long): ActivityDailyEntity? = dailyHistory.firstOrNull { it.epochDay == day }
    val todaySteps: Int get() = stepsFor(selectedDay)
    val todayDaily: ActivityDailyEntity? get() = dailyFor(selectedDay)
    val todayGoals: RingGoals
        get() = RingGoals(
            moveKcal = todayDaily?.moveGoalKcal ?: profile.moveGoalKcal,
            exerciseMin = todayDaily?.exerciseGoalMin ?: profile.exerciseGoalMin,
            steps = todayDaily?.stepsGoal ?: profile.stepsGoal,
        )
    val todayMoveKcal: Float get() = todayDaily?.moveKcal ?: 0f
    val todayExerciseMin: Int get() = todayDaily?.exerciseMinutes ?: 0
    val todayDistanceKm: Float get() = (todayDaily?.distanceMeters ?: 0f) / 1000f
    val todayWaterMl: Int get() = todayHydration.sumOf { it.effectiveMl }
    val todayCaloriesEaten: Int get() = todayMeals.sumOf { it.calories }
    val todayProteinG: Float get() = todayMeals.sumOf { it.proteinG.toDouble() }.toFloat()
    val todayCarbsG: Float get() = todayMeals.sumOf { it.carbsG.toDouble() }.toFloat()
    val todayFatG: Float get() = todayMeals.sumOf { it.fatG.toDouble() }.toFloat()

    val weeklyRings: List<WeeklyRingDay>
        get() {
            val today = LocalDate.ofEpochDay(todayEpochDay)
            val monday = today.with(DayOfWeek.MONDAY).toEpochDay()
            return (0L..6L).map { offset ->
                val day = monday + offset
                val d = dailyFor(day)
                val st = stepsFor(day)
                val g = RingGoals(
                    d?.moveGoalKcal ?: profile.moveGoalKcal,
                    d?.exerciseGoalMin ?: profile.exerciseGoalMin,
                    d?.stepsGoal ?: profile.stepsGoal,
                )
                WeeklyRingDay(
                    epochDay = day,
                    shortDay = LocalDate.ofEpochDay(day).dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()),
                    moveProgress = g.moveProgress(d?.moveKcal ?: 0f),
                    exerciseProgress = g.exerciseProgress((d?.exerciseMinutes ?: 0).toFloat()),
                    stepsProgress = g.stepsProgress(st),
                )
            }
        }
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class FitnessViewModel @Inject constructor(
    private val repo: FitnessRepository,
    private val trackerEngine: FitnessTrackerEngine,
    private val workoutEngine: WorkoutEngine,
    private val workoutDao: WorkoutDao,
    private val islandProvider: FitnessIslandProvider,
) : ViewModel() {

    private val currentDay = MutableStateFlow(LocalDate.now().toEpochDay())
    private val selectedDay = MutableStateFlow(currentDay.value)
    private val mindfulState = MutableStateFlow(Triple(0, 0, ""))
    private val caps = MutableStateFlow(trackerEngine.capabilities())
    private var mindfulJob: Job? = null

    init {
        trackerEngine.onDayRollover = { day -> advanceDayIfNeeded(day) }
        viewModelScope.launch {
            repo.ensureSeeded()
            trackerEngine.startMonitoring()
        }
        workoutEngine.onMindfulStopRequested = {
            mindfulJob?.cancel()
            mindfulState.value = Triple(0, 0, "")
        }
    }

    private val baseA = currentDay.flatMapLatest { day ->
        combine(
            repo.observeProfile(),
            repo.observeStepsFrom(day - 365),
            repo.observeDailyFrom(day - 365),
            repo.observeHourlyDay(day),
            repo.observeCompletedWorkouts(),
        ) { profile, steps, daily, hourly, workouts ->
            listOf(profile, steps, daily, hourly, workouts)
        }
    }

    private val baseB = currentDay.flatMapLatest { day ->
        combine(
            repo.observeExercises(),
            repo.observeRoutines(),
            repo.observeAllCompletedSets(),
            repo.observeFoods(),
            repo.observeMealsFrom(day - 90),
        ) { ex, rt, sets, foods, meals ->
            listOf(ex, rt, sets, foods, meals)
        }
    }

    private val baseC = currentDay.flatMapLatest { day ->
        combine(
            repo.observeRecipes(),
            repo.observeHydrationFrom(day - 90),
            repo.observeSleep(),
            repo.observeBodyMetrics(),
            repo.observeWellness(),
        ) { recipes, hyd, sleep, body, wellness ->
            listOf(recipes, hyd, sleep, body, wellness)
        }
    }

    @Suppress("UNCHECKED_CAST")
    val state: StateFlow<FitnessUiState> = combine(
        baseA,
        baseB,
        baseC,
        repo.observeAwards(),
        combine(selectedDay, caps, workoutEngine.live, mindfulState) { sd, cp, lw, mf -> listOf(sd, cp, lw, mf) },
    ) { a, b, c, awards, meta ->
        val profile = a[0] as FitnessProfileEntity
        val steps = a[1] as List<DailyStepsEntity>
        val daily = a[2] as List<ActivityDailyEntity>
        val hourly = a[3] as List<HourlyStepsEntity>
        val workouts = a[4] as List<WorkoutSessionEntity>
        val exercises = b[0] as List<ExerciseDefinitionEntity>
        val routines = b[1] as List<WorkoutRoutineEntity>
        val sets = b[2] as List<StrengthSetLogEntity>
        val foods = b[3] as List<FoodItemEntity>
        val mealsHistory = b[4] as List<MealLogEntity>
        val recipes = c[0] as List<RecipeEntity>
        val hydHistory = c[1] as List<HydrationLogEntity>
        val sleep = c[2] as List<SleepLogEntity>
        val body = c[3] as List<BodyMetricEntity>
        val wellness = c[4] as List<WellnessCheckInEntity>

        val selDay = meta[0] as Long
        val cp = meta[1] as SensorCapabilities
        val lw = meta[2] as LiveWorkoutUiState
        val mf = meta[3] as Triple<Int, Int, String>

        val today = LocalDate.now().toEpochDay()
        FitnessUiState(
            profile = profile,
            todayEpochDay = today,
            selectedDay = selDay,
            capabilities = cp,
            stepsHistory = steps,
            dailyHistory = daily,
            hourlyToday = hourly,
            workouts = workouts,
            exercises = exercises,
            routines = routines,
            allSets = sets,
            foods = foods,
            todayMeals = mealsHistory.filter { it.epochDay == selDay },
            mealsHistory = mealsHistory,
            recipes = recipes,
            todayHydration = hydHistory.filter { it.epochDay == selDay },
            hydrationHistory = hydHistory,
            sleepLogs = sleep,
            bodyMetrics = body,
            wellnessCheckIns = wellness,
            awards = awards,
            recovery = repo.computeRecoveryAssessment(sleep, workouts, wellness, profile.sleepGoalMin),
            dashboardOrder = repo.parseDashboardOrder(profile),
            liveWorkout = lw,
            activeMindfulRemainingSec = mf.first,
            activeMindfulTotalSec = mf.second,
            activeMindfulLabel = mf.third,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, FitnessUiState(capabilities = trackerEngine.capabilities()))

    private fun advanceDayIfNeeded(newDay: Long) {
        val prevToday = currentDay.value
        if (newDay != prevToday) {
            currentDay.value = newDay
            if (selectedDay.value == prevToday) {
                selectedDay.value = newDay
            }
        }
    }

    fun refreshSensors() {
        advanceDayIfNeeded(LocalDate.now().toEpochDay())
        caps.value = trackerEngine.capabilities()
        trackerEngine.startMonitoring()
        trackerEngine.syncIfStaleAsync(1_000L)
    }

    fun selectDay(epochDay: Long) {
        selectedDay.value = epochDay
    }

    fun updateGoals(moveKcal: Int, exerciseMin: Int, steps: Int) = viewModelScope.launch {
        repo.updateProfile { it.copy(moveGoalKcal = moveKcal, exerciseGoalMin = exerciseMin, stepsGoal = steps) }
    }

    fun togglePauseRings() = viewModelScope.launch {
        repo.updateProfile {
            val nextPaused = !it.goalsPaused
            it.copy(goalsPaused = nextPaused, pausedFromEpochDay = if (nextPaused) LocalDate.now().toEpochDay() else null)
        }
    }

    fun setWeekdayOverride(override: WeekdayGoalOverride) = viewModelScope.launch {
        repo.setWeekdayGoalOverride(override)
    }

    fun updateProfileMetrics(name: String, heightCm: Float, weightKg: Float, targetWeightKg: Float, birthYear: Int, sex: String, waterMl: Int, sleepMin: Int, calGoal: Int, proteinG: Int, carbsG: Int, fatG: Int) =
        viewModelScope.launch {
            repo.updateProfile {
                it.copy(
                    displayName = name.ifBlank { "Athlete" },
                    heightCm = heightCm,
                    weightKg = weightKg,
                    targetWeightKg = targetWeightKg,
                    birthYear = birthYear,
                    sex = sex,
                    waterGoalMl = waterMl,
                    sleepGoalMin = sleepMin,
                    calorieGoalKcal = calGoal,
                    proteinGoalG = proteinG,
                    carbsGoalG = carbsG,
                    fatGoalG = fatG,
                )
            }
        }

    fun saveDashboardOrder(order: List<FitnessCardId>) = viewModelScope.launch {
        repo.saveDashboardOrder(order)
    }

    fun resetDashboardDefault() = viewModelScope.launch {
        repo.saveDashboardOrder(FitnessCardId.entries.toList())
    }

    // ---- Workouts ----

    fun startWorkout(
        type: WorkoutType,
        title: String = type.label,
        goalType: WorkoutGoalType = WorkoutGoalType.OPEN,
        goalTarget: Float = 0f,
        routine: WorkoutRoutineEntity? = null,
        skipCountdown: Boolean = false,
    ) {
        workoutEngine.startWithCountdown(
            type = type,
            title = title,
            goalType = goalType,
            goalTarget = goalTarget,
            routineId = routine?.id,
            skipCountdown = skipCountdown,
        ) { wid ->
            if (routine != null) {
                viewModelScope.launch { repo.loadRoutineIntoWorkout(wid, routine) }
            }
        }
    }

    fun cancelCountdown() = workoutEngine.cancelCountdown()
    fun pauseWorkout() = workoutEngine.pause(auto = false)
    fun resumeWorkout() = workoutEngine.resume()
    fun finishWorkout(notes: String = "", rpe: Int = 6) = workoutEngine.finishWorkout(notes, rpe)
    fun discardWorkout() = workoutEngine.discardWorkout()
    fun deleteWorkout(id: Long) = viewModelScope.launch {
        workoutDao.deleteById(id)
        trackerEngine.recomputeToday()
    }
    fun addWorkoutDistance(deltaMeters: Float) = workoutEngine.addManualMetrics(distanceMetersDelta = deltaMeters)
    fun startRestTimer(seconds: Int, label: String = "Rest Timer") = workoutEngine.startRestTimer(seconds, label)
    fun adjustRestTimer(deltaSec: Int) = workoutEngine.adjustRestTimer(deltaSec)
    fun skipRestTimer() = workoutEngine.skipRestTimer()

    fun toggleHydrationReminders() = viewModelScope.launch {
        repo.updateProfile { it.copy(hydrationReminders = !it.hydrationReminders) }
    }

    fun applyGoalPreset(moveKcal: Int, exerciseMin: Int, stepsGoal: Int) = viewModelScope.launch {
        repo.updateProfile {
            it.copy(moveGoalKcal = moveKcal, exerciseGoalMin = exerciseMin, stepsGoal = stepsGoal)
        }
    }

    fun postIslandGoalCelebration() {
        val st = state.value
        islandProvider.postGoalCelebration(
            title = "Daily Ring Closed",
            subtitle = "${st.todaySteps} / ${st.profile.stepsGoal} steps today",
        )
    }

    fun postIslandHydrationPing() {
        val st = state.value
        islandProvider.postHydrationReminder(st.todayWaterMl, st.profile.waterGoalMl)
    }

    fun workoutById(id: Long): Flow<WorkoutSessionEntity?> = workoutDao.observeById(id)
    fun splitsForWorkout(id: Long): Flow<List<WorkoutSplitEntity>> = workoutDao.observeSplits(id)
    fun gpsForWorkout(id: Long): Flow<List<GpsPointEntity>> = workoutDao.observeGps(id)
    fun setsForWorkout(id: Long): Flow<List<StrengthSetLogEntity>> = repo.observeSetsForWorkout(id)

    // ---- Strength & Exercises ----

    fun addSet(workoutId: Long, exercise: ExerciseDefinitionEntity, setType: SetType, reps: Int, weightKg: Float, rpe: Float?, rir: Int?) =
        viewModelScope.launch {
            repo.addStrengthSet(workoutId, exercise, setType, reps, weightKg, rpe, rir)
        }

    fun toggleSet(set: StrengthSetLogEntity) = viewModelScope.launch { repo.toggleSetCompleted(set) }
    fun deleteSet(set: StrengthSetLogEntity) = viewModelScope.launch { repo.deleteStrengthSet(set) }
    fun toggleExerciseFav(item: ExerciseDefinitionEntity) = viewModelScope.launch { repo.toggleExerciseFavorite(item) }
    fun addCustomExercise(item: ExerciseDefinitionEntity) = viewModelScope.launch { repo.addCustomExercise(item) }
    fun createRoutine(name: String, program: String, exerciseIds: List<String>, sets: Int, reps: Int) =
        viewModelScope.launch { repo.createRoutine(name, program, exerciseIds, sets, reps) }

    // ---- Nutrition & Hydration ----

    fun logFood(food: FoodItemEntity, mealType: MealType, servings: Float) =
        viewModelScope.launch { repo.logFood(food, mealType, servings, state.value.selectedDay) }

    fun deleteMeal(log: MealLogEntity) = viewModelScope.launch { repo.deleteMealLog(log) }
    fun addCustomFood(food: FoodItemEntity) = viewModelScope.launch { repo.addCustomFood(food) }
    fun toggleFoodFavorite(food: FoodItemEntity) = viewModelScope.launch { repo.toggleFoodFavorite(food) }
    suspend fun findByBarcode(code: String): FoodItemEntity? = repo.findFoodByBarcode(code)
    fun saveRecipe(name: String, yield: Float, items: List<Pair<FoodItemEntity, Float>>) =
        viewModelScope.launch { repo.saveRecipe(name, yield, items) }

    fun addWater(ml: Int, beverage: BeverageType = BeverageType.WATER) =
        viewModelScope.launch { repo.addHydration(ml, beverage, state.value.selectedDay) }

    fun undoWater() = viewModelScope.launch { repo.undoLatestHydration(state.value.selectedDay) }
    fun deleteWater(log: HydrationLogEntity) = viewModelScope.launch { repo.deleteHydration(log) }

    // ---- Sleep, Body, Recovery & Mindfulness ----

    fun logSleep(bedMs: Long, wakeMs: Long, isNap: Boolean, quality: Int, notes: String = "") =
        viewModelScope.launch { repo.logSleep(bedMs, wakeMs, isNap, quality, notes) }

    fun logBodyMetric(weightKg: Float, bodyFat: Float?, waistCm: Float?, chestCm: Float?, armCm: Float?, notes: String = "") =
        viewModelScope.launch { repo.logBodyMetric(weightKg, bodyFat, null, waistCm, chestCm, armCm, null, null, notes) }

    fun logRecovery(fatigue: Int, soreness: Int, soreMuscles: Set<String>, mood: String, notes: String = "") =
        viewModelScope.launch { repo.logRecoveryCheckIn(fatigue, soreness, soreMuscles, mood, notes) }

    fun startMindfulnessSession(minutes: Int, label: String, mood: String) {
        mindfulJob?.cancel()
        val totalSec = (minutes * 60).coerceAtLeast(60)
        islandProvider.updateMindfulness(true, label, totalSec * 1000L, totalSec * 1000L)
        mindfulJob = viewModelScope.launch {
            for (rem in totalSec downTo 1) {
                mindfulState.value = Triple(rem, totalSec, label)
                delay(1000L)
            }
            mindfulState.value = Triple(0, 0, "")
            islandProvider.updateMindfulness(false, "", 0L, 0L)
            repo.logMindfulness(minutes, label, mood)
        }
    }

    fun stopAndSaveMindfulness(mood: String) {
        val (rem, total, label) = mindfulState.value
        mindfulJob?.cancel()
        mindfulState.value = Triple(0, 0, "")
        islandProvider.updateMindfulness(false, "", 0L, 0L)
        val elapsedMin = ((total - rem) / 60).coerceAtLeast(1)
        if (total > 0) viewModelScope.launch { repo.logMindfulness(elapsedMin, label, mood) }
    }

    fun healthConnectMessage(): String = repo.healthConnectAvailabilityMessage()
    suspend fun exportBackup(): String = repo.exportBackupJson()
    fun importBackup(raw: String, onResult: (Result<Unit>) -> Unit) = viewModelScope.launch {
        onResult(repo.importBackupJson(raw))
    }
    fun wipeAllData() = viewModelScope.launch { repo.clearAllFitnessData() }
}

package dev.island.fitness.data

import android.content.Context
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.island.data.ActivityDailyDao
import dev.island.data.ActivityDailyEntity
import dev.island.data.AwardDao
import dev.island.data.AwardEntity
import dev.island.data.BodyMetricDao
import dev.island.data.BodyMetricEntity
import dev.island.data.DailyStepsDao
import dev.island.data.DailyStepsEntity
import dev.island.data.ExerciseDefinitionEntity
import dev.island.data.FitnessProfileDao
import dev.island.data.FitnessProfileEntity
import dev.island.data.FoodItemEntity
import dev.island.data.HourlyStepsDao
import dev.island.data.HourlyStepsEntity
import dev.island.data.HydrationDao
import dev.island.data.HydrationLogEntity
import dev.island.data.MealLogEntity
import dev.island.data.MealPlanEntity
import dev.island.data.NutritionDao
import dev.island.data.RecipeEntity
import dev.island.data.SleepDao
import dev.island.data.SleepLogEntity
import dev.island.data.StrengthDao
import dev.island.data.StrengthSetLogEntity
import dev.island.data.WellnessCheckInEntity
import dev.island.data.WellnessDao
import dev.island.data.WorkoutDao
import dev.island.data.WorkoutRoutineEntity
import dev.island.data.WorkoutSessionEntity
import dev.island.fitness.catalog.AwardCatalog
import dev.island.fitness.catalog.ExerciseCatalog
import dev.island.fitness.catalog.FoodCatalog
import dev.island.fitness.island.FitnessIslandProvider
import dev.island.fitness.sensors.FitnessTrackerEngine
import dev.island.fitness.workout.WorkoutEngine
import dev.island.model.BeverageType
import dev.island.model.FitnessCardId
import dev.island.model.MealType
import dev.island.model.SetType
import dev.island.model.WeekdayGoalOverride
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

data class RecoveryAssessment(
    val score: Int, // 0..100
    val label: String,
    val sleepHours: Float,
    val weeklyWorkoutCount: Int,
    val acuteLoadRatio: Float,
    val explanation: String,
)

@Serializable
data class FitnessBackupPayload(
    val schemaVersion: Int = 1,
    val profileName: String,
    val heightCm: Float,
    val weightKg: Float,
    val targetWeightKg: Float,
    val moveGoalKcal: Int,
    val exerciseGoalMin: Int,
    val stepsGoal: Int,
    val waterGoalMl: Int,
    val sleepGoalMin: Int,
    val calorieGoalKcal: Int,
)

data class WidgetFitnessSummary(
    val moveKcal: Int,
    val moveGoalKcal: Int,
    val exerciseMin: Int,
    val exerciseGoalMin: Int,
    val distanceKm: Float,
    val waterMl: Int,
    val waterGoalMl: Int,
    val caloriesEaten: Int,
    val caloriesGoal: Int,
    val proteinG: Int,
    val carbsG: Int,
    val fatG: Int,
    val sleepHours: Float,
    val sleepGoalHours: Float,
    val weightKg: Float,
    val targetWeightKg: Float,
    val streakDays: Int,
    val recoveryScore: Int,
    val recoveryLabel: String,
    val activeWorkoutTitle: String?,
    val activeWorkoutMinutes: Int,
    val workoutsLast7d: Int = 0,
    val activeDaysThisWeek: List<Boolean> = emptyList(),
    val topPrLabel: String = "—",
    val topPrWeightKg: Float = 0f,
    val acuteLoadRatio: Float = 1.0f,
)

@Singleton
class FitnessRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val profileDao: FitnessProfileDao,
    private val stepsDao: DailyStepsDao,
    private val hourlyDao: HourlyStepsDao,
    private val dailyDao: ActivityDailyDao,
    private val workoutDao: WorkoutDao,
    private val strengthDao: StrengthDao,
    private val nutritionDao: NutritionDao,
    private val hydrationDao: HydrationDao,
    private val sleepDao: SleepDao,
    private val bodyDao: BodyMetricDao,
    private val wellnessDao: WellnessDao,
    private val awardDao: AwardDao,
    private val trackerEngine: FitnessTrackerEngine,
    private val islandProvider: FitnessIslandProvider,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun observeProfile(): Flow<FitnessProfileEntity> =
        profileDao.observe().map { it ?: FitnessProfileEntity() }

    fun observeStepsFrom(fromDay: Long): Flow<List<DailyStepsEntity>> = stepsDao.observeFrom(fromDay)
    fun observeDailyFrom(fromDay: Long): Flow<List<ActivityDailyEntity>> = dailyDao.observeFrom(fromDay)
    fun observeHourlyToday(): Flow<List<HourlyStepsEntity>> = hourlyDao.observeDay(LocalDate.now().toEpochDay())
    fun observeHourlyDay(epochDay: Long): Flow<List<HourlyStepsEntity>> = hourlyDao.observeDay(epochDay)
    fun observeCompletedWorkouts(): Flow<List<WorkoutSessionEntity>> = workoutDao.observeCompleted()
    fun observeExercises(): Flow<List<ExerciseDefinitionEntity>> = strengthDao.observeExercises()
    fun observeRoutines(): Flow<List<WorkoutRoutineEntity>> = strengthDao.observeRoutines()
    fun observeSetsForWorkout(workoutId: Long): Flow<List<StrengthSetLogEntity>> = strengthDao.observeSets(workoutId)
    fun observeAllCompletedSets(): Flow<List<StrengthSetLogEntity>> = strengthDao.observeAllCompletedSets()
    fun observeFoods(): Flow<List<FoodItemEntity>> = nutritionDao.observeFoods()
    fun observeDayMeals(epochDay: Long): Flow<List<MealLogEntity>> = nutritionDao.observeDayMeals(epochDay)
    fun observeMealsFrom(fromDay: Long): Flow<List<MealLogEntity>> = nutritionDao.observeMealsFrom(fromDay)
    fun observeRecipes(): Flow<List<RecipeEntity>> = nutritionDao.observeRecipes()
    fun observeMealPlans(fromDay: Long): Flow<List<MealPlanEntity>> = nutritionDao.observeMealPlansFrom(fromDay)
    fun observeHydrationDay(epochDay: Long): Flow<List<HydrationLogEntity>> = hydrationDao.observeDay(epochDay)
    fun observeHydrationFrom(fromDay: Long): Flow<List<HydrationLogEntity>> = hydrationDao.observeFrom(fromDay)
    fun observeSleep(): Flow<List<SleepLogEntity>> = sleepDao.observeAll()
    fun observeBodyMetrics(): Flow<List<BodyMetricEntity>> = bodyDao.observeAll()
    fun observeWellness(): Flow<List<WellnessCheckInEntity>> = wellnessDao.observeAll()
    fun observeAwards(): Flow<List<AwardEntity>> = awardDao.observeAll()

    suspend fun ensureSeeded() = withContext(Dispatchers.IO) {
        if (profileDao.get() == null) profileDao.upsert(FitnessProfileEntity())
        if (strengthDao.exerciseCount() == 0) strengthDao.upsertExercises(ExerciseCatalog.seedExercises)
        if (strengthDao.routineCount() == 0) strengthDao.upsertRoutines(ExerciseCatalog.seedRoutines)
        if (nutritionDao.foodCount() == 0) nutritionDao.upsertFoods(FoodCatalog.seedFoods)
        evaluateAwards()
    }

    suspend fun updateProfile(transform: (FitnessProfileEntity) -> FitnessProfileEntity) = withContext(Dispatchers.IO) {
        val cur = profileDao.get() ?: FitnessProfileEntity()
        val next = transform(cur)
        profileDao.upsert(next)
        trackerEngine.recomputeToday()
        evaluateAwards()
    }

    suspend fun saveDashboardOrder(visibleOrder: List<FitnessCardId>) {
        val all = FitnessCardId.entries.toSet()
        val hidden = (all - visibleOrder.toSet()).map { it.name }
        val order = visibleOrder.map { it.name }
        updateProfile {
            it.copy(
                dashboardOrderJson = json.encodeToString(order),
                hiddenCardsJson = json.encodeToString(hidden),
            )
        }
    }

    fun parseDashboardOrder(profile: FitnessProfileEntity): List<FitnessCardId> {
        val hidden = runCatching { json.decodeFromString<List<String>>(profile.hiddenCardsJson) }.getOrDefault(emptyList()).toSet()
        val order = runCatching { json.decodeFromString<List<String>>(profile.dashboardOrderJson) }.getOrDefault(emptyList())
            .mapNotNull { name -> FitnessCardId.entries.firstOrNull { it.name == name } }
        val missing = FitnessCardId.entries.filter { it !in order && it.name !in hidden }
        return (order.filter { it.name !in hidden } + missing).ifEmpty { emptyList() }
    }

    suspend fun setWeekdayGoalOverride(override: WeekdayGoalOverride) {
        updateProfile { cur ->
            val list = runCatching { json.decodeFromString<List<WeekdayGoalOverride>>(cur.weekdayGoalsJson) }
                .getOrDefault(emptyList())
                .filter { it.isoDayOfWeek != override.isoDayOfWeek } + override
            cur.copy(weekdayGoalsJson = json.encodeToString(list))
        }
    }

    // ---- Strength logging ----

    suspend fun loadRoutineIntoWorkout(workoutId: Long, routine: WorkoutRoutineEntity) = withContext(Dispatchers.IO) {
        val ids = routine.exerciseIdsCsv.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        val exList = ExerciseCatalog.seedExercises.associateBy { it.id }
        ids.forEachIndexed { exIdx, exId ->
            val history = strengthDao.historyForExercise(exId, limit = 10)
            val prevWeight = history.firstOrNull { it.setType != SetType.WARMUP.name }?.weightKg ?: 20f
            val name = exList[exId]?.name ?: exId
            for (setIdx in 1..routine.defaultSets) {
                strengthDao.insertSet(
                    StrengthSetLogEntity(
                        workoutId = workoutId,
                        exerciseId = exId,
                        exerciseName = name,
                        orderIndex = exIdx,
                        setIndex = setIdx,
                        setType = SetType.WORKING.name,
                        reps = routine.defaultReps,
                        weightKg = prevWeight,
                        restSec = routine.restSeconds,
                    ),
                )
            }
        }
    }

    suspend fun addStrengthSet(
        workoutId: Long,
        exercise: ExerciseDefinitionEntity,
        setType: SetType,
        reps: Int,
        weightKg: Float,
        rpe: Float?,
        rir: Int?,
        supersetGroup: Int? = null,
    ): StrengthSetLogEntity = withContext(Dispatchers.IO) {
        val existing = strengthDao.setsForWorkout(workoutId)
        val sameEx = existing.filter { it.exerciseId == exercise.id }
        val orderIdx = sameEx.firstOrNull()?.orderIndex ?: (existing.maxOfOrNull { it.orderIndex }?.plus(1) ?: 0)
        val setIdx = (sameEx.maxOfOrNull { it.setIndex } ?: 0) + 1
        val prevBest1Rm = strengthDao.historyForExercise(exercise.id, 50)
            .maxOfOrNull { WorkoutEngine.estimateOneRm(it.weightKg, it.reps) } ?: 0f
        val new1Rm = WorkoutEngine.estimateOneRm(weightKg, reps)
        val isPr = setType != SetType.WARMUP && new1Rm > prevBest1Rm && reps > 0 && weightKg > 0f
        val entry = StrengthSetLogEntity(
            workoutId = workoutId,
            exerciseId = exercise.id,
            exerciseName = exercise.name,
            orderIndex = orderIdx,
            setIndex = setIdx,
            supersetGroup = supersetGroup,
            setType = setType.name,
            reps = reps,
            weightKg = weightKg,
            rpe = rpe,
            rir = rir,
            completed = true,
            isPr = isPr,
            loggedAtWallMs = System.currentTimeMillis(),
        )
        val id = strengthDao.insertSet(entry)
        evaluateAwards()
        entry.copy(id = id)
    }

    suspend fun toggleSetCompleted(set: StrengthSetLogEntity) = withContext(Dispatchers.IO) {
        val prevBest1Rm = strengthDao.historyForExercise(set.exerciseId, 50)
            .filter { it.id != set.id }
            .maxOfOrNull { WorkoutEngine.estimateOneRm(it.weightKg, it.reps) } ?: 0f
        val completed = !set.completed
        val isPr = completed && set.setType != SetType.WARMUP.name &&
            WorkoutEngine.estimateOneRm(set.weightKg, set.reps) > prevBest1Rm
        strengthDao.upsertSet(set.copy(completed = completed, isPr = isPr, loggedAtWallMs = System.currentTimeMillis()))
        evaluateAwards()
    }

    suspend fun deleteStrengthSet(set: StrengthSetLogEntity) = withContext(Dispatchers.IO) {
        strengthDao.deleteSet(set)
    }

    suspend fun addCustomExercise(item: ExerciseDefinitionEntity) = withContext(Dispatchers.IO) {
        strengthDao.upsertExercise(item.copy(isCustom = true))
    }

    suspend fun toggleExerciseFavorite(item: ExerciseDefinitionEntity) = withContext(Dispatchers.IO) {
        strengthDao.upsertExercise(item.copy(isFavorite = !item.isFavorite))
    }

    suspend fun createRoutine(name: String, program: String, exerciseIds: List<String>, sets: Int, reps: Int) = withContext(Dispatchers.IO) {
        strengthDao.insertRoutine(
            WorkoutRoutineEntity(
                name = name,
                programName = program,
                exerciseIdsCsv = exerciseIds.joinToString(","),
                defaultSets = sets,
                defaultReps = reps,
            ),
        )
    }

    // ---- Nutrition ----

    suspend fun logFood(food: FoodItemEntity, mealType: MealType, servings: Float, epochDay: Long = LocalDate.now().toEpochDay()) =
        withContext(Dispatchers.IO) {
            val s = servings.coerceIn(0.1f, 20f)
            nutritionDao.upsertFood(food.copy(lastUsedAtMs = System.currentTimeMillis()))
            nutritionDao.insertMeal(
                MealLogEntity(
                    epochDay = epochDay,
                    mealType = mealType.name,
                    foodId = food.id,
                    foodName = food.name,
                    servings = s,
                    calories = (food.calories * s).roundToInt(),
                    proteinG = food.proteinG * s,
                    carbsG = food.carbsG * s,
                    fatG = food.fatG * s,
                    fiberG = food.fiberG * s,
                    sugarG = food.sugarG * s,
                    sodiumMg = food.sodiumMg * s,
                ),
            )
        }

    suspend fun deleteMealLog(log: MealLogEntity) = withContext(Dispatchers.IO) {
        nutritionDao.deleteMeal(log)
    }

    suspend fun addCustomFood(food: FoodItemEntity) = withContext(Dispatchers.IO) {
        nutritionDao.upsertFood(food.copy(isCustom = true, lastUsedAtMs = System.currentTimeMillis()))
    }

    suspend fun toggleFoodFavorite(food: FoodItemEntity) = withContext(Dispatchers.IO) {
        nutritionDao.upsertFood(food.copy(isFavorite = !food.isFavorite))
    }

    suspend fun findFoodByBarcode(barcode: String): FoodItemEntity? = withContext(Dispatchers.IO) {
        nutritionDao.findByBarcode(barcode.trim())
    }

    suspend fun saveRecipe(name: String, servingsYield: Float, items: List<Pair<FoodItemEntity, Float>>) = withContext(Dispatchers.IO) {
        val y = servingsYield.coerceAtLeast(1f)
        val totalCal = items.sumOf { (f, q) -> (f.calories * q).roundToInt() }
        val totalP = items.sumOf { (f, q) -> (f.proteinG * q).toDouble() }.toFloat()
        val totalC = items.sumOf { (f, q) -> (f.carbsG * q).toDouble() }.toFloat()
        val totalF = items.sumOf { (f, q) -> (f.fatG * q).toDouble() }.toFloat()
        val ingredientsSummary = items.joinToString("; ") { (f, q) -> "${f.name} × $q" }
        nutritionDao.insertRecipe(
            RecipeEntity(
                name = name,
                servingsYield = y,
                ingredientsJson = ingredientsSummary,
                caloriesPerServing = (totalCal / y).roundToInt(),
                proteinPerServingG = totalP / y,
                carbsPerServingG = totalC / y,
                fatPerServingG = totalF / y,
            ),
        )
    }

    // ---- Hydration ----

    suspend fun addHydration(amountMl: Int, beverage: BeverageType = BeverageType.WATER, epochDay: Long = LocalDate.now().toEpochDay()) =
        withContext(Dispatchers.IO) {
            val safe = amountMl.coerceIn(25, 3000)
            val eff = (safe * beverage.factor).roundToInt()
            hydrationDao.insert(
                HydrationLogEntity(
                    epochDay = epochDay,
                    beverageType = beverage.name,
                    amountMl = safe,
                    effectiveMl = eff,
                ),
            )
            evaluateAwards()
            val profile = profileDao.get() ?: FitnessProfileEntity()
            val todayTotal = hydrationDao.from(epochDay).filter { it.epochDay == epochDay }.sumOf { it.effectiveMl }
            if (todayTotal >= profile.waterGoalMl && todayTotal - eff < profile.waterGoalMl) {
                islandProvider.postGoalCelebration("Hydration Goal Reached", "${todayTotal} ml logged today")
            }
        }

    suspend fun undoLatestHydration(epochDay: Long = LocalDate.now().toEpochDay()) = withContext(Dispatchers.IO) {
        hydrationDao.latestForDay(epochDay)?.let { hydrationDao.delete(it) }
    }

    suspend fun deleteHydration(log: HydrationLogEntity) = withContext(Dispatchers.IO) {
        hydrationDao.delete(log)
    }

    // ---- Sleep, Body & Wellness ----

    suspend fun logSleep(
        bedtimeWallMs: Long,
        wakeTimeWallMs: Long,
        isNap: Boolean,
        qualityScore: Int,
        notes: String = "",
        sourceLabel: String = "Manual entry",
    ) = withContext(Dispatchers.IO) {
        val durMin = ((wakeTimeWallMs - bedtimeWallMs) / 60_000L).toInt().coerceIn(10, 960)
        val day = java.time.Instant.ofEpochMilli(wakeTimeWallMs).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toEpochDay()
        sleepDao.insert(
            SleepLogEntity(
                epochDay = day,
                bedtimeWallMs = bedtimeWallMs,
                wakeTimeWallMs = wakeTimeWallMs,
                durationMin = durMin,
                isNap = isNap,
                qualityScore = qualityScore.coerceIn(1, 5),
                sourceLabel = sourceLabel,
                notes = notes,
            ),
        )
    }

    suspend fun logBodyMetric(
        weightKg: Float,
        bodyFatPct: Float? = null,
        muscleMassKg: Float? = null,
        waistCm: Float? = null,
        chestCm: Float? = null,
        armCm: Float? = null,
        thighCm: Float? = null,
        photoUri: String? = null,
        notes: String = "",
    ) = withContext(Dispatchers.IO) {
        bodyDao.insert(
            BodyMetricEntity(
                epochDay = LocalDate.now().toEpochDay(),
                weightKg = weightKg,
                bodyFatPct = bodyFatPct,
                muscleMassKg = muscleMassKg,
                waistCm = waistCm,
                chestCm = chestCm,
                armCm = armCm,
                thighCm = thighCm,
                photoUri = photoUri,
                notes = notes,
            ),
        )
        updateProfile { it.copy(weightKg = weightKg) }
    }

    suspend fun logRecoveryCheckIn(
        fatigue: Int,
        soreness: Int,
        soreMuscles: Set<String>,
        mood: String,
        notes: String = "",
    ) = withContext(Dispatchers.IO) {
        wellnessDao.insert(
            WellnessCheckInEntity(
                epochDay = LocalDate.now().toEpochDay(),
                kind = "RECOVERY",
                fatigueLevel = fatigue.coerceIn(1, 5),
                sorenessLevel = soreness.coerceIn(1, 5),
                soreMusclesCsv = soreMuscles.joinToString(","),
                mood = mood,
                notes = notes,
            ),
        )
    }

    suspend fun logMindfulness(minutes: Int, sessionType: String, mood: String, notes: String = "") = withContext(Dispatchers.IO) {
        wellnessDao.insert(
            WellnessCheckInEntity(
                epochDay = LocalDate.now().toEpochDay(),
                kind = "MINDFULNESS",
                mindfulMinutes = minutes.coerceAtLeast(1),
                sessionType = sessionType,
                mood = mood,
                notes = notes,
            ),
        )
        evaluateAwards()
    }

    fun computeRecoveryAssessment(
        sleepLogs: List<SleepLogEntity>,
        workouts: List<WorkoutSessionEntity>,
        checkIns: List<WellnessCheckInEntity>,
        sleepGoalMin: Int,
    ): RecoveryAssessment {
        val now = System.currentTimeMillis()
        val weekMs = 7 * 86_400_000L
        val monthMs = 28 * 86_400_000L
        val weeklySessions = workouts.filter { it.startedAtWallMs >= now - weekMs }
        val acuteMinutes = weeklySessions.sumOf { (it.activeElapsedMs / 60_000L).toInt() }.toFloat()
        val chronicWeeklyAvg = (workouts.filter { it.startedAtWallMs >= now - monthMs }
            .sumOf { (it.activeElapsedMs / 60_000L).toInt() } / 4f).coerceAtLeast(30f)
        val ratio = (acuteMinutes / chronicWeeklyAvg).coerceIn(0f, 3f)

        val today = LocalDate.now().toEpochDay()
        val recentSleepMin = sleepLogs.filter { it.epochDay >= today - 1 }.sumOf { it.durationMin }
        val sleepHours = recentSleepMin / 60f
        val sleepFactor = if (sleepGoalMin > 0 && recentSleepMin > 0) (recentSleepMin.toFloat() / sleepGoalMin).coerceIn(0.4f, 1.15f) else 0.78f

        val latestCheck = checkIns.firstOrNull { it.kind == "RECOVERY" }
        val fatiguePenalty = if (latestCheck != null) (latestCheck.fatigueLevel - 1) * 5 else 8
        val sorenessPenalty = if (latestCheck != null) (latestCheck.sorenessLevel - 1) * 4 else 6
        val loadPenalty = if (ratio > 1.35f) ((ratio - 1.35f) * 28f).roundToInt() else 0

        val rawScore = (sleepFactor * 88f - fatiguePenalty - sorenessPenalty - loadPenalty + 12f).roundToInt().coerceIn(20, 99)
        val label = when {
            rawScore >= 75 -> "Ready to Push"
            rawScore >= 50 -> "Moderate Readiness"
            else -> "Prioritize Rest"
        }
        val explanation = "Estimated from local inputs only (not a medical metric): " +
            "recent sleep (${String.format("%.1f", sleepHours)}h vs ${(sleepGoalMin / 60f).toInt()}h goal), " +
            "7-day vs 28-day workout duration ratio (${String.format("%.2f", ratio)}×), " +
            "and your latest fatigue/soreness check-in."
        return RecoveryAssessment(rawScore, label, sleepHours, weeklySessions.size, ratio, explanation)
    }

    suspend fun evaluateAwards() = withContext(Dispatchers.IO) {
        val profile = profileDao.get() ?: FitnessProfileEntity()
        val existing = awardDao.all().associateBy { it.id }
        val evaluated = AwardCatalog.evaluate(
            existing = existing,
            steps = stepsDao.from(0),
            daily = dailyDao.from(0),
            workouts = workoutDao.completedFrom(0),
            sets = strengthDao.allCompletedSets(),
            hydration = hydrationDao.from(0),
            waterGoalMl = profile.waterGoalMl,
            wellness = wellnessDao.from(0),
            nowMs = System.currentTimeMillis(),
        )
        awardDao.upsertAll(evaluated)
    }

    fun healthConnectAvailabilityMessage(): String = when {
        Build.VERSION.SDK_INT < 34 -> "Health Connect platform service requires Android 14+ (API 34+)."
        context.getSystemService("healthconnect") != null -> "Android Health Connect service available (optional local import)."
        else -> "Health Connect service not present on this build; using on-device phone sensors."
    }

    suspend fun exportBackupJson(): String = withContext(Dispatchers.IO) {
        val p = profileDao.get() ?: FitnessProfileEntity()
        json.encodeToString(
            FitnessBackupPayload(
                profileName = p.displayName,
                heightCm = p.heightCm,
                weightKg = p.weightKg,
                targetWeightKg = p.targetWeightKg,
                moveGoalKcal = p.moveGoalKcal,
                exerciseGoalMin = p.exerciseGoalMin,
                stepsGoal = p.stepsGoal,
                waterGoalMl = p.waterGoalMl,
                sleepGoalMin = p.sleepGoalMin,
                calorieGoalKcal = p.calorieGoalKcal,
            ),
        )
    }

    suspend fun importBackupJson(raw: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = json.decodeFromString<FitnessBackupPayload>(raw)
            updateProfile { p ->
                p.copy(
                    displayName = payload.profileName,
                    heightCm = payload.heightCm,
                    weightKg = payload.weightKg,
                    targetWeightKg = payload.targetWeightKg,
                    moveGoalKcal = payload.moveGoalKcal,
                    exerciseGoalMin = payload.exerciseGoalMin,
                    stepsGoal = payload.stepsGoal,
                    waterGoalMl = payload.waterGoalMl,
                    sleepGoalMin = payload.sleepGoalMin,
                    calorieGoalKcal = payload.calorieGoalKcal,
                )
            }
        }
    }

    suspend fun widgetSummary(todaySteps: Int): WidgetFitnessSummary = withContext(Dispatchers.IO) {
        val today = LocalDate.now().toEpochDay()
        val now = System.currentTimeMillis()
        val p = profileDao.get() ?: FitnessProfileEntity()
        val daily = dailyDao.forDay(today)
        val goals = trackerEngine.goalsForDate(p, LocalDate.now())
        val meals = nutritionDao.mealsFrom(today).filter { it.epochDay == today }
        val hydration = hydrationDao.from(today).filter { it.epochDay == today }
        val sleep = sleepDao.from(today - 2)
        val latestSleepMin = sleep.filter { it.epochDay >= today - 1 }.sumOf { it.durationMin }
        val latestWeight = bodyDao.latest()?.weightKg ?: p.weightKg
        val workouts28 = workoutDao.completedFrom(now - 28 * 86_400_000L)
        val checkIns = wellnessDao.from(today - 7)
        val rec = computeRecoveryAssessment(sleep, workouts28, checkIns, p.sleepGoalMin)
        val activeWorkout = workoutDao.getActive()
        val elapsedNow = android.os.SystemClock.elapsedRealtime()
        val activeMins = if (activeWorkout != null) {
            val runningDelta = if (activeWorkout.status == "ACTIVE") (elapsedNow - activeWorkout.lastResumeElapsedMs).coerceAtLeast(0L) else 0L
            ((activeWorkout.activeElapsedMs + runningDelta) / 60_000L).toInt()
        } else {
            0
        }
        val dailyMap = dailyDao.from(today - 365).associateBy { it.epochDay }
        val stepMap = stepsDao.from(today - 365).associateBy { it.epochDay }
        val streak = ActivityStreaks(dailyMap.values, today) { day ->
            stepMap[day]?.steps ?: if (day == today) todaySteps else 0
        }.current
        val estDistKm = daily?.distanceMeters?.div(1000f)
            ?: ((todaySteps * p.stepLengthCm) / 100_000f)
        val workouts7d = workouts28.count { it.startedAtWallMs >= now - 7 * 86_400_000L }
        val activeWeek = (6 downTo 0).map { offset ->
            val d = dailyMap[today - offset]
            d != null && (d.exerciseMinutes > 0 || d.moveKcal >= d.moveGoalKcal)
        }
        val allSets = strengthDao.allCompletedSets()
        val topSet = allSets.maxByOrNull { WorkoutEngine.estimateOneRm(it.weightKg, it.reps) }
        val topOneRm = topSet?.let { WorkoutEngine.estimateOneRm(it.weightKg, it.reps) } ?: 0f
        WidgetFitnessSummary(
            moveKcal = daily?.moveKcal?.roundToInt() ?: (todaySteps * 0.04f).roundToInt(),
            moveGoalKcal = goals.moveKcal,
            exerciseMin = daily?.exerciseMinutes ?: 0,
            exerciseGoalMin = goals.exerciseMin,
            distanceKm = estDistKm,
            waterMl = hydration.sumOf { it.effectiveMl },
            waterGoalMl = p.waterGoalMl,
            caloriesEaten = meals.sumOf { it.calories },
            caloriesGoal = p.calorieGoalKcal,
            proteinG = meals.sumOf { it.proteinG.toDouble() }.roundToInt(),
            carbsG = meals.sumOf { it.carbsG.toDouble() }.roundToInt(),
            fatG = meals.sumOf { it.fatG.toDouble() }.roundToInt(),
            sleepHours = latestSleepMin / 60f,
            sleepGoalHours = p.sleepGoalMin / 60f,
            weightKg = latestWeight,
            targetWeightKg = p.targetWeightKg,
            streakDays = streak,
            recoveryScore = rec.score,
            recoveryLabel = rec.label,
            activeWorkoutTitle = activeWorkout?.title,
            activeWorkoutMinutes = activeMins,
            workoutsLast7d = workouts7d,
            activeDaysThisWeek = activeWeek,
            topPrLabel = topSet?.exerciseName ?: "No PR yet",
            topPrWeightKg = topOneRm,
            acuteLoadRatio = rec.acuteLoadRatio,
        )
    }

    suspend fun clearAllFitnessData() = withContext(Dispatchers.IO) {
        dailyDao.clear()
        workoutDao.clearSessions()
        nutritionDao.clearMeals()
        hydrationDao.clear()
        sleepDao.clear()
        bodyDao.clear()
        wellnessDao.clear()
        awardDao.clear()
        evaluateAwards()
    }
}

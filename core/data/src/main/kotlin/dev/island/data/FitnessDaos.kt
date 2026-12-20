package dev.island.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface FitnessProfileDao {
    @Query("SELECT * FROM fitness_profile WHERE id = 1") fun observe(): Flow<FitnessProfileEntity?>
    @Query("SELECT * FROM fitness_profile WHERE id = 1") suspend fun get(): FitnessProfileEntity?
    @Upsert suspend fun upsert(profile: FitnessProfileEntity)
}

@Dao
interface HourlyStepsDao {
    @Query("SELECT * FROM hourly_steps WHERE epochDay = :epochDay ORDER BY hourOfDay")
    fun observeDay(epochDay: Long): Flow<List<HourlyStepsEntity>>

    @Query("SELECT * FROM hourly_steps WHERE epochDay = :epochDay ORDER BY hourOfDay")
    suspend fun forDay(epochDay: Long): List<HourlyStepsEntity>

    @Upsert suspend fun upsert(entry: HourlyStepsEntity)
}

@Dao
interface ActivityDailyDao {
    @Query("SELECT * FROM activity_daily WHERE epochDay >= :fromDay ORDER BY epochDay")
    fun observeFrom(fromDay: Long): Flow<List<ActivityDailyEntity>>

    @Query("SELECT * FROM activity_daily WHERE epochDay >= :fromDay ORDER BY epochDay")
    suspend fun from(fromDay: Long): List<ActivityDailyEntity>

    @Query("SELECT * FROM activity_daily WHERE epochDay = :epochDay")
    fun observeDay(epochDay: Long): Flow<ActivityDailyEntity?>

    @Query("SELECT * FROM activity_daily WHERE epochDay = :epochDay")
    suspend fun forDay(epochDay: Long): ActivityDailyEntity?

    @Upsert suspend fun upsert(entry: ActivityDailyEntity)

    @Query("DELETE FROM activity_daily") suspend fun clear()
}

@Dao
interface WorkoutDao {
    @Query("SELECT * FROM workout_sessions WHERE status IN ('ACTIVE', 'PAUSED') ORDER BY startedAtWallMs DESC LIMIT 1")
    fun observeActive(): Flow<WorkoutSessionEntity?>

    @Query("SELECT * FROM workout_sessions WHERE status IN ('ACTIVE', 'PAUSED') ORDER BY startedAtWallMs DESC LIMIT 1")
    suspend fun getActive(): WorkoutSessionEntity?

    @Query("SELECT * FROM workout_sessions WHERE status = 'COMPLETED' ORDER BY startedAtWallMs DESC")
    fun observeCompleted(): Flow<List<WorkoutSessionEntity>>

    @Query("SELECT * FROM workout_sessions WHERE status = 'COMPLETED' AND startedAtWallMs >= :fromMs ORDER BY startedAtWallMs DESC")
    suspend fun completedFrom(fromMs: Long): List<WorkoutSessionEntity>

    @Query("SELECT * FROM workout_sessions WHERE id = :id")
    fun observeById(id: Long): Flow<WorkoutSessionEntity?>

    @Query("SELECT * FROM workout_sessions WHERE id = :id")
    suspend fun getById(id: Long): WorkoutSessionEntity?

    @Insert suspend fun insert(session: WorkoutSessionEntity): Long
    @Upsert suspend fun upsert(session: WorkoutSessionEntity)
    @Query("DELETE FROM workout_sessions WHERE id = :id") suspend fun deleteById(id: Long)

    @Query("SELECT * FROM workout_splits WHERE workoutId = :workoutId ORDER BY splitIndex")
    fun observeSplits(workoutId: Long): Flow<List<WorkoutSplitEntity>>

    @Query("SELECT * FROM workout_splits WHERE workoutId = :workoutId ORDER BY splitIndex")
    suspend fun splitsFor(workoutId: Long): List<WorkoutSplitEntity>

    @Insert suspend fun insertSplit(split: WorkoutSplitEntity): Long

    @Query("SELECT * FROM gps_points WHERE workoutId = :workoutId ORDER BY timestampWallMs")
    fun observeGps(workoutId: Long): Flow<List<GpsPointEntity>>

    @Query("SELECT * FROM gps_points WHERE workoutId = :workoutId ORDER BY timestampWallMs")
    suspend fun gpsFor(workoutId: Long): List<GpsPointEntity>

    @Insert suspend fun insertGpsPoint(point: GpsPointEntity): Long

    @Query("DELETE FROM workout_sessions") suspend fun clearSessions()
}

@Dao
interface StrengthDao {
    @Query("SELECT * FROM exercise_library ORDER BY isFavorite DESC, name")
    fun observeExercises(): Flow<List<ExerciseDefinitionEntity>>

    @Query("SELECT COUNT(*) FROM exercise_library")
    suspend fun exerciseCount(): Int

    @Upsert suspend fun upsertExercises(items: List<ExerciseDefinitionEntity>)
    @Upsert suspend fun upsertExercise(item: ExerciseDefinitionEntity)

    @Query("SELECT * FROM workout_routines ORDER BY targetWeekday, name")
    fun observeRoutines(): Flow<List<WorkoutRoutineEntity>>

    @Query("SELECT COUNT(*) FROM workout_routines")
    suspend fun routineCount(): Int

    @Insert suspend fun insertRoutine(r: WorkoutRoutineEntity): Long
    @Upsert suspend fun upsertRoutines(items: List<WorkoutRoutineEntity>)
    @Delete suspend fun deleteRoutine(r: WorkoutRoutineEntity)

    @Query("SELECT * FROM strength_sets WHERE workoutId = :workoutId ORDER BY orderIndex, setIndex")
    fun observeSets(workoutId: Long): Flow<List<StrengthSetLogEntity>>

    @Query("SELECT * FROM strength_sets WHERE workoutId = :workoutId ORDER BY orderIndex, setIndex")
    suspend fun setsForWorkout(workoutId: Long): List<StrengthSetLogEntity>

    @Query("SELECT * FROM strength_sets WHERE exerciseId = :exerciseId AND completed = 1 ORDER BY loggedAtWallMs DESC LIMIT :limit")
    suspend fun historyForExercise(exerciseId: String, limit: Int = 40): List<StrengthSetLogEntity>

    @Query("SELECT * FROM strength_sets WHERE completed = 1 ORDER BY loggedAtWallMs DESC")
    fun observeAllCompletedSets(): Flow<List<StrengthSetLogEntity>>

    @Query("SELECT * FROM strength_sets WHERE completed = 1")
    suspend fun allCompletedSets(): List<StrengthSetLogEntity>

    @Insert suspend fun insertSet(set: StrengthSetLogEntity): Long
    @Upsert suspend fun upsertSet(set: StrengthSetLogEntity)
    @Delete suspend fun deleteSet(set: StrengthSetLogEntity)
    @Query("DELETE FROM strength_sets WHERE workoutId = :workoutId") suspend fun deleteSetsForWorkout(workoutId: Long)
}

@Dao
interface NutritionDao {
    @Query("SELECT * FROM food_items ORDER BY isFavorite DESC, lastUsedAtMs DESC, name")
    fun observeFoods(): Flow<List<FoodItemEntity>>

    @Query("SELECT COUNT(*) FROM food_items")
    suspend fun foodCount(): Int

    @Query("SELECT * FROM food_items WHERE barcode = :barcode LIMIT 1")
    suspend fun findByBarcode(barcode: String): FoodItemEntity?

    @Upsert suspend fun upsertFoods(items: List<FoodItemEntity>)
    @Upsert suspend fun upsertFood(item: FoodItemEntity)

    @Query("SELECT * FROM meal_logs WHERE epochDay = :epochDay ORDER BY loggedAtWallMs")
    fun observeDayMeals(epochDay: Long): Flow<List<MealLogEntity>>

    @Query("SELECT * FROM meal_logs WHERE epochDay >= :fromDay ORDER BY epochDay, loggedAtWallMs")
    fun observeMealsFrom(fromDay: Long): Flow<List<MealLogEntity>>

    @Query("SELECT * FROM meal_logs WHERE epochDay >= :fromDay ORDER BY epochDay")
    suspend fun mealsFrom(fromDay: Long): List<MealLogEntity>

    @Insert suspend fun insertMeal(log: MealLogEntity): Long
    @Delete suspend fun deleteMeal(log: MealLogEntity)

    @Query("SELECT * FROM recipes ORDER BY name")
    fun observeRecipes(): Flow<List<RecipeEntity>>

    @Insert suspend fun insertRecipe(recipe: RecipeEntity): Long
    @Delete suspend fun deleteRecipe(recipe: RecipeEntity)

    @Query("SELECT * FROM meal_plans WHERE epochDay >= :fromDay ORDER BY epochDay")
    fun observeMealPlansFrom(fromDay: Long): Flow<List<MealPlanEntity>>

    @Upsert suspend fun upsertMealPlan(plan: MealPlanEntity)
    @Delete suspend fun deleteMealPlan(plan: MealPlanEntity)

    @Query("DELETE FROM meal_logs") suspend fun clearMeals()
}

@Dao
interface HydrationDao {
    @Query("SELECT * FROM hydration_logs WHERE epochDay = :epochDay ORDER BY loggedAtWallMs DESC")
    fun observeDay(epochDay: Long): Flow<List<HydrationLogEntity>>

    @Query("SELECT * FROM hydration_logs WHERE epochDay >= :fromDay ORDER BY epochDay, loggedAtWallMs")
    fun observeFrom(fromDay: Long): Flow<List<HydrationLogEntity>>

    @Query("SELECT * FROM hydration_logs WHERE epochDay >= :fromDay ORDER BY epochDay")
    suspend fun from(fromDay: Long): List<HydrationLogEntity>

    @Query("SELECT * FROM hydration_logs WHERE epochDay = :epochDay ORDER BY loggedAtWallMs DESC LIMIT 1")
    suspend fun latestForDay(epochDay: Long): HydrationLogEntity?

    @Insert suspend fun insert(log: HydrationLogEntity): Long
    @Upsert suspend fun upsert(log: HydrationLogEntity)
    @Delete suspend fun delete(log: HydrationLogEntity)
    @Query("DELETE FROM hydration_logs") suspend fun clear()
}

@Dao
interface SleepDao {
    @Query("SELECT * FROM sleep_logs ORDER BY wakeTimeWallMs DESC")
    fun observeAll(): Flow<List<SleepLogEntity>>

    @Query("SELECT * FROM sleep_logs WHERE epochDay >= :fromDay ORDER BY epochDay, wakeTimeWallMs")
    fun observeFrom(fromDay: Long): Flow<List<SleepLogEntity>>

    @Query("SELECT * FROM sleep_logs WHERE epochDay >= :fromDay ORDER BY epochDay")
    suspend fun from(fromDay: Long): List<SleepLogEntity>

    @Insert suspend fun insert(log: SleepLogEntity): Long
    @Delete suspend fun delete(log: SleepLogEntity)
    @Query("DELETE FROM sleep_logs") suspend fun clear()
}

@Dao
interface BodyMetricDao {
    @Query("SELECT * FROM body_metrics ORDER BY recordedAtWallMs DESC")
    fun observeAll(): Flow<List<BodyMetricEntity>>

    @Query("SELECT * FROM body_metrics ORDER BY recordedAtWallMs DESC LIMIT 1")
    suspend fun latest(): BodyMetricEntity?

    @Insert suspend fun insert(entry: BodyMetricEntity): Long
    @Delete suspend fun delete(entry: BodyMetricEntity)
    @Query("DELETE FROM body_metrics") suspend fun clear()
}

@Dao
interface WellnessDao {
    @Query("SELECT * FROM wellness_checkins ORDER BY recordedAtWallMs DESC")
    fun observeAll(): Flow<List<WellnessCheckInEntity>>

    @Query("SELECT * FROM wellness_checkins WHERE epochDay >= :fromDay ORDER BY recordedAtWallMs DESC")
    fun observeFrom(fromDay: Long): Flow<List<WellnessCheckInEntity>>

    @Query("SELECT * FROM wellness_checkins WHERE epochDay >= :fromDay")
    suspend fun from(fromDay: Long): List<WellnessCheckInEntity>

    @Insert suspend fun insert(entry: WellnessCheckInEntity): Long
    @Delete suspend fun delete(entry: WellnessCheckInEntity)
    @Query("DELETE FROM wellness_checkins") suspend fun clear()
}

@Dao
interface AwardDao {
    @Query("SELECT * FROM awards ORDER BY CASE WHEN unlockedAtWallMs IS NULL THEN 1 ELSE 0 END, unlockedAtWallMs DESC, category, title")
    fun observeAll(): Flow<List<AwardEntity>>

    @Query("SELECT * FROM awards")
    suspend fun all(): List<AwardEntity>

    @Upsert suspend fun upsertAll(items: List<AwardEntity>)
    @Query("DELETE FROM awards") suspend fun clear()
}

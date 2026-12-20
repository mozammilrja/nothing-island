package dev.island.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "fitness_profile")
data class FitnessProfileEntity(
    @PrimaryKey val id: Int = 1,
    val displayName: String = "Athlete",
    val heightCm: Float = 173f,
    val weightKg: Float = 70f,
    val targetWeightKg: Float = 68f,
    val birthYear: Int = 1998,
    val sex: String = "Unspecified",
    val stepLengthCm: Float = 76f,
    val moveGoalKcal: Int = 500,
    val exerciseGoalMin: Int = 30,
    val stepsGoal: Int = 8_000,
    val waterGoalMl: Int = 2_500,
    val sleepGoalMin: Int = 480,
    val calorieGoalKcal: Int = 2_200,
    val proteinGoalG: Int = 130,
    val carbsGoalG: Int = 240,
    val fatGoalG: Int = 70,
    val weekdayGoalsJson: String = "",
    val goalsPaused: Boolean = false,
    val pausedFromEpochDay: Long? = null,
    val dashboardOrderJson: String = "",
    val hiddenCardsJson: String = "",
    val healthConnectEnabled: Boolean = false,
    val hydrationReminders: Boolean = true,
    val bedtimeReminderMinutes: Int = 23 * 60, // 23:00
)

@Entity(tableName = "hourly_steps", primaryKeys = ["epochDay", "hourOfDay"])
data class HourlyStepsEntity(
    val epochDay: Long,
    val hourOfDay: Int,
    val steps: Int,
)

@Entity(tableName = "activity_daily")
data class ActivityDailyEntity(
    @PrimaryKey val epochDay: Long,
    val moveKcal: Float = 0f,
    val restingKcal: Float = 1550f,
    val exerciseMinutes: Int = 0,
    val distanceMeters: Float = 0f,
    val workoutsCount: Int = 0,
    val moveGoalKcal: Int = 500,
    val exerciseGoalMin: Int = 30,
    val stepsGoal: Int = 8_000,
    val paused: Boolean = false,
    val timezoneId: String = "",
    val updatedAtWallMs: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "workout_sessions",
    indices = [Index("status"), Index("startedAtWallMs")],
)
data class WorkoutSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String,
    val title: String,
    val status: String, // ACTIVE, PAUSED, COMPLETED, DISCARDED
    val goalType: String = "OPEN",
    val goalTarget: Float = 0f,
    val startedAtWallMs: Long,
    val endedAtWallMs: Long? = null,
    val activeElapsedMs: Long = 0L,
    val lastResumeElapsedMs: Long = 0L,
    val bootCount: Int = 0,
    val distanceMeters: Float = 0f,
    val activeCalories: Float = 0f,
    val steps: Int = 0,
    val elevationGainM: Float = 0f,
    val avgPaceSecPerKm: Float = 0f,
    val rpe: Int = 6,
    val isIndoor: Boolean = false,
    val routineId: Long? = null,
    val notes: String = "",
)

@Entity(
    tableName = "workout_splits",
    indices = [Index("workoutId")],
)
data class WorkoutSplitEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workoutId: Long,
    val splitIndex: Int,
    val distanceMeters: Float,
    val durationMs: Long,
    val paceSecPerKm: Float,
    val elevationDeltaM: Float = 0f,
)

@Entity(
    tableName = "gps_points",
    indices = [Index("workoutId")],
)
data class GpsPointEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workoutId: Long,
    val timestampWallMs: Long,
    val latitude: Double,
    val longitude: Double,
    val altitudeM: Double = 0.0,
    val speedMps: Float = 0f,
    val accuracyM: Float = 0f,
    val pausedSegment: Boolean = false,
)

@Entity(tableName = "exercise_library")
data class ExerciseDefinitionEntity(
    @PrimaryKey val id: String,
    val name: String,
    val primaryMuscle: String,
    val secondaryMuscles: String = "",
    val equipment: String,
    val instructions: String,
    val cues: String = "",
    val isCustom: Boolean = false,
    val isFavorite: Boolean = false,
)

@Entity(tableName = "workout_routines")
data class WorkoutRoutineEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val programName: String = "General Strength",
    val targetWeekday: Int = 0,
    val exerciseIdsCsv: String,
    val defaultSets: Int = 3,
    val defaultReps: Int = 10,
    val restSeconds: Int = 90,
    val createdAtWallMs: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "strength_sets",
    indices = [Index("workoutId"), Index("exerciseId")],
)
data class StrengthSetLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workoutId: Long,
    val exerciseId: String,
    val exerciseName: String,
    val orderIndex: Int = 0,
    val setIndex: Int = 1,
    val supersetGroup: Int? = null,
    val setType: String = "WORKING",
    val reps: Int = 0,
    val weightKg: Float = 0f,
    val rpe: Float? = null,
    val rir: Int? = null,
    val restSec: Int = 90,
    val completed: Boolean = false,
    val isPr: Boolean = false,
    val loggedAtWallMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "food_items")
data class FoodItemEntity(
    @PrimaryKey val id: String,
    val name: String,
    val category: String,
    val servingLabel: String,
    val servingGrams: Float,
    val calories: Int,
    val proteinG: Float,
    val carbsG: Float,
    val fatG: Float,
    val fiberG: Float = 0f,
    val sugarG: Float = 0f,
    val sodiumMg: Float = 0f,
    val potassiumMg: Float = 0f,
    val calciumMg: Float = 0f,
    val ironMg: Float = 0f,
    val barcode: String? = null,
    val isIndian: Boolean = false,
    val isCustom: Boolean = false,
    val isFavorite: Boolean = false,
    val lastUsedAtMs: Long = 0L,
)

@Entity(
    tableName = "meal_logs",
    indices = [Index("epochDay")],
)
data class MealLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val epochDay: Long,
    val mealType: String,
    val foodId: String,
    val foodName: String,
    val servings: Float,
    val calories: Int,
    val proteinG: Float,
    val carbsG: Float,
    val fatG: Float,
    val fiberG: Float = 0f,
    val sugarG: Float = 0f,
    val sodiumMg: Float = 0f,
    val loggedAtWallMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "recipes")
data class RecipeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val servingsYield: Float = 1f,
    val ingredientsJson: String,
    val caloriesPerServing: Int,
    val proteinPerServingG: Float,
    val carbsPerServingG: Float,
    val fatPerServingG: Float,
)

@Entity(
    tableName = "meal_plans",
    primaryKeys = ["epochDay", "mealType", "foodId"],
)
data class MealPlanEntity(
    val epochDay: Long,
    val mealType: String,
    val foodId: String,
    val foodName: String,
    val servings: Float,
)

@Entity(
    tableName = "hydration_logs",
    indices = [Index("epochDay")],
)
data class HydrationLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val epochDay: Long,
    val beverageType: String,
    val amountMl: Int,
    val effectiveMl: Int,
    val loggedAtWallMs: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "sleep_logs",
    indices = [Index("epochDay")],
)
data class SleepLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val epochDay: Long,
    val bedtimeWallMs: Long,
    val wakeTimeWallMs: Long,
    val durationMin: Int,
    val isNap: Boolean = false,
    val qualityScore: Int = 4, // 1..5
    val sourceLabel: String = "Manual entry",
    val notes: String = "",
)

@Entity(
    tableName = "body_metrics",
    indices = [Index("epochDay")],
)
data class BodyMetricEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val epochDay: Long,
    val recordedAtWallMs: Long = System.currentTimeMillis(),
    val weightKg: Float,
    val bodyFatPct: Float? = null,
    val muscleMassKg: Float? = null,
    val waistCm: Float? = null,
    val chestCm: Float? = null,
    val armCm: Float? = null,
    val thighCm: Float? = null,
    val photoUri: String? = null,
    val notes: String = "",
)

@Entity(
    tableName = "wellness_checkins",
    indices = [Index("epochDay")],
)
data class WellnessCheckInEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val epochDay: Long,
    val recordedAtWallMs: Long = System.currentTimeMillis(),
    val kind: String, // RECOVERY, MINDFULNESS
    val fatigueLevel: Int = 2, // 1..5
    val sorenessLevel: Int = 2, // 1..5
    val soreMusclesCsv: String = "",
    val mood: String = "GOOD",
    val mindfulMinutes: Int = 0,
    val sessionType: String = "",
    val notes: String = "",
)

@Entity(tableName = "awards")
data class AwardEntity(
    @PrimaryKey val id: String,
    val title: String,
    val description: String,
    val category: String,
    val unlockedAtWallMs: Long? = null,
    val progressValue: Float = 0f,
    val targetValue: Float = 1f,
)

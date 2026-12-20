package dev.island.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

class Converters {
    @TypeConverter fun fromState(s: TimerState): String = s.name
    @TypeConverter fun toState(s: String): TimerState = runCatching { TimerState.valueOf(s) }.getOrDefault(TimerState.IDLE)
}

@Database(
    entities = [
        AppRule::class, TimerEntity::class, StopwatchEntity::class, LapEntity::class,
        CountdownEntity::class, DiagnosticEvent::class,
        HabitEntity::class, HabitLogEntity::class, DailyStepsEntity::class,
        FitnessProfileEntity::class, HourlyStepsEntity::class, ActivityDailyEntity::class,
        WorkoutSessionEntity::class, WorkoutSplitEntity::class, GpsPointEntity::class,
        ExerciseDefinitionEntity::class, WorkoutRoutineEntity::class, StrengthSetLogEntity::class,
        FoodItemEntity::class, MealLogEntity::class, RecipeEntity::class, MealPlanEntity::class,
        HydrationLogEntity::class, SleepLogEntity::class, BodyMetricEntity::class,
        WellnessCheckInEntity::class, AwardEntity::class,
    ],
    version = 3,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class IslandDatabase : RoomDatabase() {
    abstract fun appRules(): AppRuleDao
    abstract fun timers(): TimerDao
    abstract fun stopwatch(): StopwatchDao
    abstract fun countdowns(): CountdownDao
    abstract fun diagnostics(): DiagnosticsDao
    abstract fun habits(): HabitDao
    abstract fun dailySteps(): DailyStepsDao
    abstract fun fitnessProfile(): FitnessProfileDao
    abstract fun hourlySteps(): HourlyStepsDao
    abstract fun activityDaily(): ActivityDailyDao
    abstract fun workouts(): WorkoutDao
    abstract fun strength(): StrengthDao
    abstract fun nutrition(): NutritionDao
    abstract fun hydration(): HydrationDao
    abstract fun sleep(): SleepDao
    abstract fun bodyMetrics(): BodyMetricDao
    abstract fun wellness(): WellnessDao
    abstract fun awards(): AwardDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `habits` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `habit_logs` (`habitId` INTEGER NOT NULL, `epochDay` INTEGER NOT NULL, `completed` INTEGER NOT NULL, PRIMARY KEY(`habitId`, `epochDay`))")
                db.execSQL("CREATE TABLE IF NOT EXISTS `daily_steps` (`epochDay` INTEGER PRIMARY KEY NOT NULL, `steps` INTEGER NOT NULL, `baselineRaw` REAL NOT NULL, `lastRaw` REAL NOT NULL)")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `fitness_profile` (`id` INTEGER NOT NULL, `displayName` TEXT NOT NULL, `heightCm` REAL NOT NULL, `weightKg` REAL NOT NULL, `targetWeightKg` REAL NOT NULL, `birthYear` INTEGER NOT NULL, `sex` TEXT NOT NULL, `stepLengthCm` REAL NOT NULL, `moveGoalKcal` INTEGER NOT NULL, `exerciseGoalMin` INTEGER NOT NULL, `stepsGoal` INTEGER NOT NULL, `waterGoalMl` INTEGER NOT NULL, `sleepGoalMin` INTEGER NOT NULL, `calorieGoalKcal` INTEGER NOT NULL, `proteinGoalG` INTEGER NOT NULL, `carbsGoalG` INTEGER NOT NULL, `fatGoalG` INTEGER NOT NULL, `weekdayGoalsJson` TEXT NOT NULL, `goalsPaused` INTEGER NOT NULL, `pausedFromEpochDay` INTEGER, `dashboardOrderJson` TEXT NOT NULL, `hiddenCardsJson` TEXT NOT NULL, `healthConnectEnabled` INTEGER NOT NULL, `hydrationReminders` INTEGER NOT NULL, `bedtimeReminderMinutes` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                db.execSQL("CREATE TABLE IF NOT EXISTS `hourly_steps` (`epochDay` INTEGER NOT NULL, `hourOfDay` INTEGER NOT NULL, `steps` INTEGER NOT NULL, PRIMARY KEY(`epochDay`, `hourOfDay`))")
                db.execSQL("CREATE TABLE IF NOT EXISTS `activity_daily` (`epochDay` INTEGER NOT NULL, `moveKcal` REAL NOT NULL, `restingKcal` REAL NOT NULL, `exerciseMinutes` INTEGER NOT NULL, `distanceMeters` REAL NOT NULL, `workoutsCount` INTEGER NOT NULL, `moveGoalKcal` INTEGER NOT NULL, `exerciseGoalMin` INTEGER NOT NULL, `stepsGoal` INTEGER NOT NULL, `paused` INTEGER NOT NULL, `timezoneId` TEXT NOT NULL, `updatedAtWallMs` INTEGER NOT NULL, PRIMARY KEY(`epochDay`))")
                db.execSQL("CREATE TABLE IF NOT EXISTS `workout_sessions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `type` TEXT NOT NULL, `title` TEXT NOT NULL, `status` TEXT NOT NULL, `goalType` TEXT NOT NULL, `goalTarget` REAL NOT NULL, `startedAtWallMs` INTEGER NOT NULL, `endedAtWallMs` INTEGER, `activeElapsedMs` INTEGER NOT NULL, `lastResumeElapsedMs` INTEGER NOT NULL, `bootCount` INTEGER NOT NULL, `distanceMeters` REAL NOT NULL, `activeCalories` REAL NOT NULL, `steps` INTEGER NOT NULL, `elevationGainM` REAL NOT NULL, `avgPaceSecPerKm` REAL NOT NULL, `rpe` INTEGER NOT NULL, `isIndoor` INTEGER NOT NULL, `routineId` INTEGER, `notes` TEXT NOT NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_workout_sessions_status` ON `workout_sessions` (`status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_workout_sessions_startedAtWallMs` ON `workout_sessions` (`startedAtWallMs`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `workout_splits` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `workoutId` INTEGER NOT NULL, `splitIndex` INTEGER NOT NULL, `distanceMeters` REAL NOT NULL, `durationMs` INTEGER NOT NULL, `paceSecPerKm` REAL NOT NULL, `elevationDeltaM` REAL NOT NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_workout_splits_workoutId` ON `workout_splits` (`workoutId`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `gps_points` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `workoutId` INTEGER NOT NULL, `timestampWallMs` INTEGER NOT NULL, `latitude` DOUBLE NOT NULL, `longitude` DOUBLE NOT NULL, `altitudeM` DOUBLE NOT NULL, `speedMps` REAL NOT NULL, `accuracyM` REAL NOT NULL, `pausedSegment` INTEGER NOT NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_gps_points_workoutId` ON `gps_points` (`workoutId`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `exercise_library` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `primaryMuscle` TEXT NOT NULL, `secondaryMuscles` TEXT NOT NULL, `equipment` TEXT NOT NULL, `instructions` TEXT NOT NULL, `cues` TEXT NOT NULL, `isCustom` INTEGER NOT NULL, `isFavorite` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                db.execSQL("CREATE TABLE IF NOT EXISTS `workout_routines` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `programName` TEXT NOT NULL, `targetWeekday` INTEGER NOT NULL, `exerciseIdsCsv` TEXT NOT NULL, `defaultSets` INTEGER NOT NULL, `defaultReps` INTEGER NOT NULL, `restSeconds` INTEGER NOT NULL, `createdAtWallMs` INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `strength_sets` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `workoutId` INTEGER NOT NULL, `exerciseId` TEXT NOT NULL, `exerciseName` TEXT NOT NULL, `orderIndex` INTEGER NOT NULL, `setIndex` INTEGER NOT NULL, `supersetGroup` INTEGER, `setType` TEXT NOT NULL, `reps` INTEGER NOT NULL, `weightKg` REAL NOT NULL, `rpe` REAL, `rir` INTEGER, `restSec` INTEGER NOT NULL, `completed` INTEGER NOT NULL, `isPr` INTEGER NOT NULL, `loggedAtWallMs` INTEGER NOT NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_strength_sets_workoutId` ON `strength_sets` (`workoutId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_strength_sets_exerciseId` ON `strength_sets` (`exerciseId`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `food_items` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `category` TEXT NOT NULL, `servingLabel` TEXT NOT NULL, `servingGrams` REAL NOT NULL, `calories` INTEGER NOT NULL, `proteinG` REAL NOT NULL, `carbsG` REAL NOT NULL, `fatG` REAL NOT NULL, `fiberG` REAL NOT NULL, `sugarG` REAL NOT NULL, `sodiumMg` REAL NOT NULL, `potassiumMg` REAL NOT NULL, `calciumMg` REAL NOT NULL, `ironMg` REAL NOT NULL, `barcode` TEXT, `isIndian` INTEGER NOT NULL, `isCustom` INTEGER NOT NULL, `isFavorite` INTEGER NOT NULL, `lastUsedAtMs` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                db.execSQL("CREATE TABLE IF NOT EXISTS `meal_logs` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `epochDay` INTEGER NOT NULL, `mealType` TEXT NOT NULL, `foodId` TEXT NOT NULL, `foodName` TEXT NOT NULL, `servings` REAL NOT NULL, `calories` INTEGER NOT NULL, `proteinG` REAL NOT NULL, `carbsG` REAL NOT NULL, `fatG` REAL NOT NULL, `fiberG` REAL NOT NULL, `sugarG` REAL NOT NULL, `sodiumMg` REAL NOT NULL, `loggedAtWallMs` INTEGER NOT NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_meal_logs_epochDay` ON `meal_logs` (`epochDay`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `recipes` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `servingsYield` REAL NOT NULL, `ingredientsJson` TEXT NOT NULL, `caloriesPerServing` INTEGER NOT NULL, `proteinPerServingG` REAL NOT NULL, `carbsPerServingG` REAL NOT NULL, `fatPerServingG` REAL NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `meal_plans` (`epochDay` INTEGER NOT NULL, `mealType` TEXT NOT NULL, `foodId` TEXT NOT NULL, `foodName` TEXT NOT NULL, `servings` REAL NOT NULL, PRIMARY KEY(`epochDay`, `mealType`, `foodId`))")
                db.execSQL("CREATE TABLE IF NOT EXISTS `hydration_logs` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `epochDay` INTEGER NOT NULL, `beverageType` TEXT NOT NULL, `amountMl` INTEGER NOT NULL, `effectiveMl` INTEGER NOT NULL, `loggedAtWallMs` INTEGER NOT NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_hydration_logs_epochDay` ON `hydration_logs` (`epochDay`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `sleep_logs` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `epochDay` INTEGER NOT NULL, `bedtimeWallMs` INTEGER NOT NULL, `wakeTimeWallMs` INTEGER NOT NULL, `durationMin` INTEGER NOT NULL, `isNap` INTEGER NOT NULL, `qualityScore` INTEGER NOT NULL, `sourceLabel` TEXT NOT NULL, `notes` TEXT NOT NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_sleep_logs_epochDay` ON `sleep_logs` (`epochDay`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `body_metrics` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `epochDay` INTEGER NOT NULL, `recordedAtWallMs` INTEGER NOT NULL, `weightKg` REAL NOT NULL, `bodyFatPct` REAL, `muscleMassKg` REAL, `waistCm` REAL, `chestCm` REAL, `armCm` REAL, `thighCm` REAL, `photoUri` TEXT, `notes` TEXT NOT NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_body_metrics_epochDay` ON `body_metrics` (`epochDay`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `wellness_checkins` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `epochDay` INTEGER NOT NULL, `recordedAtWallMs` INTEGER NOT NULL, `kind` TEXT NOT NULL, `fatigueLevel` INTEGER NOT NULL, `sorenessLevel` INTEGER NOT NULL, `soreMusclesCsv` TEXT NOT NULL, `mood` TEXT NOT NULL, `mindfulMinutes` INTEGER NOT NULL, `sessionType` TEXT NOT NULL, `notes` TEXT NOT NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_wellness_checkins_epochDay` ON `wellness_checkins` (`epochDay`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `awards` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `description` TEXT NOT NULL, `category` TEXT NOT NULL, `unlockedAtWallMs` INTEGER, `progressValue` REAL NOT NULL, `targetValue` REAL NOT NULL, PRIMARY KEY(`id`))")
            }
        }

        fun build(context: Context): IslandDatabase =
            Room.databaseBuilder(context.applicationContext, IslandDatabase::class.java, "island.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .build()
    }
}

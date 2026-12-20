package dev.island.data

import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DatabaseTest {
    private lateinit var db: IslandDatabase

    @Before fun open() {
        db = Room.inMemoryDatabaseBuilder(InstrumentationRegistry.getInstrumentation().targetContext, IslandDatabase::class.java).build()
    }

    @After fun close() = db.close()

    @Test fun timersRoundTrip() = runTest {
        val id = db.timers().insert(TimerEntity(label = "Tea", durationMs = 180_000))
        db.timers().upsert(db.timers().get(id)!!.copy(state = TimerState.RUNNING, endAtElapsed = 5))
        assertEquals(TimerState.RUNNING, db.timers().get(id)!!.state)
    }

    @Test fun diagnosticsAreBounded() = runTest {
        repeat(20) { db.diagnostics().insert(DiagnosticEvent(time = it.toLong(), kind = "k")) }
        db.diagnostics().keepLatest(5)
        db.diagnostics().insert(DiagnosticEvent(time = 100, kind = "last"))
        assertEquals(6, db.query("SELECT * FROM diagnostics", null).use { it.count })
    }

    @Test fun lapsAndRules() = runTest {
        db.stopwatch().insertLap(LapEntity(number = 1, lapMs = 1000, totalMs = 1000))
        db.stopwatch().insertLap(LapEntity(number = 2, lapMs = 900, totalMs = 1900))
        assertEquals(2, db.stopwatch().laps().first().number)
        db.appRules().upsert(AppRule("com.whatsapp", blocked = true))
        assertEquals(true, db.appRules().all().single().blocked)
    }

    @Test fun habitsAndDailyStepsRoundTrip() = runTest {
        val id = db.habits().insertHabit(HabitEntity(title = "Read"))
        db.habits().upsertLog(HabitLogEntity(habitId = id, epochDay = 20_000, completed = true))
        assertEquals(true, db.habits().logFor(id, 20_000)?.completed)
        db.dailySteps().upsert(DailyStepsEntity(epochDay = 20_000, steps = 4200, baselineRaw = 100f, lastRaw = 4300f))
        assertEquals(4200, db.dailySteps().forDay(20_000)?.steps)
    }

    @Test fun fitnessEntitiesRoundTrip() = runTest {
        db.fitnessProfile().upsert(FitnessProfileEntity(displayName = "Runner", moveGoalKcal = 600))
        assertEquals(600, db.fitnessProfile().get()?.moveGoalKcal)
        val wid = db.workouts().insert(WorkoutSessionEntity(type = "OUTDOOR_RUN", title = "Evening Run", status = "COMPLETED", startedAtWallMs = 1000L, distanceMeters = 5000f))
        db.workouts().insertSplit(WorkoutSplitEntity(workoutId = wid, splitIndex = 1, distanceMeters = 1000f, durationMs = 300_000L, paceSecPerKm = 300f))
        assertEquals(1, db.workouts().splitsFor(wid).size)
        db.hydration().insert(HydrationLogEntity(epochDay = 20_000, beverageType = "WATER", amountMl = 300, effectiveMl = 300))
        assertEquals(300, db.hydration().latestForDay(20_000)?.amountMl)

        db.nutrition().upsertFoods(
            listOf(FoodItemEntity(id = "test_oats", name = "Oats", category = "Breakfast", servingLabel = "40g", servingGrams = 40f, calories = 152, proteinG = 5.4f, carbsG = 27f, fatG = 2.6f, barcode = "89012345")),
        )
        assertEquals("Oats", db.nutrition().findByBarcode("89012345")?.name)
        db.nutrition().insertMeal(MealLogEntity(epochDay = 20_000, mealType = "BREAKFAST", foodId = "test_oats", foodName = "Oats", servings = 1.5f, calories = 228, proteinG = 8.1f, carbsG = 40.5f, fatG = 3.9f))
        assertEquals(228, db.nutrition().mealsFrom(20_000).single().calories)

        db.sleep().insert(SleepLogEntity(epochDay = 20_000, bedtimeWallMs = 1000L, wakeTimeWallMs = 28_801_000L, durationMin = 480))
        assertEquals(480, db.sleep().from(20_000).single().durationMin)

        db.bodyMetrics().insert(BodyMetricEntity(epochDay = 20_000, weightKg = 71.2f, waistCm = 80f))
        assertEquals(71.2f, db.bodyMetrics().latest()?.weightKg ?: 0f, 0.01f)

        db.wellness().insert(WellnessCheckInEntity(epochDay = 20_000, kind = "MINDFULNESS", mindfulMinutes = 10, sessionType = "Box Breathing"))
        assertEquals(10, db.wellness().from(20_000).single().mindfulMinutes)

        db.strength().insertSet(StrengthSetLogEntity(workoutId = wid, exerciseId = "squat", exerciseName = "Squat", orderIndex = 0, setIndex = 1, reps = 5, weightKg = 100f, completed = true, isPr = true))
        assertEquals(1, db.strength().allCompletedSets().size)

        db.awards().upsertAll(listOf(AwardEntity(id = "first_workout", title = "First Workout", description = "Done", category = "Workouts", unlockedAtWallMs = 1234L, progressValue = 1f, targetValue = 1f)))
        assertEquals(1234L, db.awards().all().single().unlockedAtWallMs)
    }

    @Test fun migration2To3CreatesAllFitnessTables() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val cfg = SupportSQLiteOpenHelper.Configuration.builder(ctx)
            .name(null) // in-memory SQLite
            .callback(
                object : SupportSQLiteOpenHelper.Callback(2) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE IF NOT EXISTS habits (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, title TEXT NOT NULL, createdAt INTEGER NOT NULL)")
                    }
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                },
            )
            .build()
        FrameworkSQLiteOpenHelperFactory().create(cfg).use { helper ->
            val sqlDb = helper.writableDatabase
            IslandDatabase.MIGRATION_2_3.migrate(sqlDb)
            val expected = listOf(
                "fitness_profile", "hourly_steps", "activity_daily", "workout_sessions",
                "workout_splits", "gps_points", "exercise_library", "workout_routines",
                "strength_sets", "food_items", "meal_logs", "recipes", "meal_plans",
                "hydration_logs", "sleep_logs", "body_metrics", "wellness_checkins", "awards",
            )
            sqlDb.query("SELECT name FROM sqlite_master WHERE type='table'").use { cursor ->
                val tables = buildSet { while (cursor.moveToNext()) add(cursor.getString(0)) }
                expected.forEach { tbl -> assertEquals("Missing table $tbl after MIGRATION_2_3", true, tbl in tables) }
            }
        }
    }
}

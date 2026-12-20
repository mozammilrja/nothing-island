package dev.island.fitness

import android.content.Context
import dev.island.data.ActivityDailyEntity
import dev.island.data.DailyStepsDao
import dev.island.data.DailyStepsEntity
import dev.island.data.FitnessProfileEntity
import dev.island.data.GpsPointEntity
import dev.island.data.HydrationLogEntity
import dev.island.data.StrengthSetLogEntity
import dev.island.data.WellnessCheckInEntity
import dev.island.data.WorkoutSessionEntity
import dev.island.fitness.catalog.AwardCatalog
import dev.island.fitness.catalog.ExerciseCatalog
import dev.island.fitness.catalog.FoodCatalog
import dev.island.fitness.sensors.FitnessTrackerEngine
import dev.island.fitness.workout.WorkoutEngine
import dev.island.integrations.FitnessProvider
import dev.island.model.EquipmentType
import dev.island.model.FitnessCardId
import dev.island.model.MuscleGroup
import dev.island.model.SetType
import dev.island.model.WidgetCategory
import dev.island.model.WidgetKind
import dev.island.model.WorkoutType
import io.mockk.mockk
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FitnessEngineTest {
    @Test
    fun restingBmrReflectsProfileAndBiologicalOffset() {
        val male = FitnessProfileEntity(weightKg = 75f, heightCm = 178f, birthYear = 1995, sex = "Male")
        val female = male.copy(sex = "Female")
        val maleBmr = FitnessTrackerEngine.estimateRestingBmrKcal(male)
        val femaleBmr = FitnessTrackerEngine.estimateRestingBmrKcal(female)
        assertTrue(maleBmr > femaleBmr)
        assertTrue(maleBmr >= 1400f)
    }

    @Test
    fun metCalorieEstimationScalesWithDurationAndWeight() {
        val oneHour70Kg = FitnessTrackerEngine.estimateCalories(met = 8.0f, weightKg = 70f, durationMs = 3_600_000L)
        assertEquals(560f, oneHour70Kg, 0.5f)
        assertEquals(0f, FitnessTrackerEngine.estimateCalories(8.0f, 70f, 0L), 0.01f)
    }

    @Test
    fun epleyOneRmAndOverloadHintsCalculateAccurately() {
        assertEquals(100f, WorkoutEngine.estimateOneRm(100f, 1), 0.01f)
        assertEquals(133.33f, WorkoutEngine.estimateOneRm(100f, 10), 0.1f)
        assertEquals(0f, WorkoutEngine.estimateOneRm(0f, 8), 0.01f)

        val cleanHistory = listOf(
            StrengthSetLogEntity(
                workoutId = 1L,
                exerciseId = "bench_press",
                exerciseName = "Barbell Bench Press",
                orderIndex = 0,
                setIndex = 1,
                setType = SetType.WORKING.name,
                reps = 10,
                weightKg = 60f,
                rpe = 7.5f,
                completed = true,
            ),
        )
        assertTrue(WorkoutEngine.progressiveOverloadHint(cleanHistory).contains("62.5 kg"))
        assertEquals("5'00\"/km", WorkoutEngine.formatPace(300f))
        assertEquals("--'--\"", WorkoutEngine.formatPace(0f))
    }

    @Test
    fun gpxExportProducesValidXmlTrackPoints() {
        val session = WorkoutSessionEntity(
            id = 12L,
            type = WorkoutType.OUTDOOR_RUN.name,
            title = "Morning <Run>",
            status = "COMPLETED",
            startedAtWallMs = 1_700_000_000_000L,
        )
        val gpx = WorkoutEngine.exportGpx(
            session,
            listOf(
                GpsPointEntity(workoutId = 12L, latitude = 12.9716, longitude = 77.5946, altitudeM = 920.0, speedMps = 3.1f, accuracyM = 5f, timestampWallMs = 1_700_000_005_000L),
            ),
        )
        assertTrue(gpx.contains("<gpx"))
        assertTrue(gpx.contains("lat=\"12.9716\""))
        assertTrue(gpx.contains("Morning Run"))
    }

    @Test
    fun awardCatalogEvaluatesRealActivityAndStreaks() {
        val baseDay = 20_000L
        val steps = (0L..6L).map { DailyStepsEntity(epochDay = baseDay + it, steps = 10_200, baselineRaw = 0f, lastRaw = 10_200f) }
        val daily = (0L..6L).map {
            ActivityDailyEntity(epochDay = baseDay + it, moveKcal = 620f, exerciseMinutes = 35, moveGoalKcal = 500, exerciseGoalMin = 30, stepsGoal = 8_000)
        }
        val workouts = listOf(
            WorkoutSessionEntity(
                id = 1L,
                type = WorkoutType.OUTDOOR_RUN.name,
                title = "5K Tempo",
                status = "COMPLETED",
                startedAtWallMs = 1000L,
                distanceMeters = 5200f,
                activeElapsedMs = 1_800_000L,
            ),
        )
        val sets = listOf(
            StrengthSetLogEntity(workoutId = 2L, exerciseId = "squat", exerciseName = "Squat", orderIndex = 0, setIndex = 1, reps = 5, weightKg = 100f, completed = true, isPr = true),
        )
        val hydration = (0L..6L).map {
            HydrationLogEntity(epochDay = baseDay + it, beverageType = "WATER", amountMl = 2500, effectiveMl = 2500)
        }
        val wellness = listOf(
            WellnessCheckInEntity(epochDay = baseDay, kind = "MINDFULNESS", mindfulMinutes = 10),
        )
        val awards = AwardCatalog.evaluate(
            existing = emptyMap(),
            steps = steps,
            daily = daily,
            workouts = workouts,
            sets = sets,
            hydration = hydration,
            waterGoalMl = 2500,
            wellness = wellness,
            nowMs = 999_999L,
        ).associateBy { it.id }

        assertNotNull(awards["first_workout"]?.unlockedAtWallMs)
        assertNotNull(awards["steps_10k"]?.unlockedAtWallMs)
        assertNotNull(awards["first_5k_run"]?.unlockedAtWallMs)
        assertNotNull(awards["perfect_week"]?.unlockedAtWallMs)
        assertNotNull(awards["hydration_7"]?.unlockedAtWallMs)
        assertNotNull(awards["personal_best"]?.unlockedAtWallMs)
        assertEquals(19, awards.size)
    }

    @Test
    fun catalogsCoverExpectedDomainsAndWidgetInventory() {
        assertTrue(ExerciseCatalog.seedExercises.size >= 25)
        assertTrue(ExerciseCatalog.seedRoutines.size >= 3)
        assertTrue(MuscleGroup.entries.all { mg -> ExerciseCatalog.seedExercises.any { it.primaryMuscle == mg.name } })
        assertTrue(EquipmentType.DUMBBELL.name in ExerciseCatalog.seedExercises.map { it.equipment })

        assertTrue(FoodCatalog.seedFoods.size >= 35)
        assertTrue(FoodCatalog.seedFoods.any { it.isIndian })
        assertTrue(FoodCatalog.seedFoods.any { !it.isIndian })
        assertTrue(FoodCatalog.seedFoods.any { !it.barcode.isNullOrBlank() })

        assertEquals(21, WorkoutType.entries.size)
        assertEquals(20, WidgetKind.entries.count { it.category == WidgetCategory.FITNESS })
        assertEquals(59, WidgetKind.entries.size)
        assertTrue(FitnessCardId.entries.size >= 10)
    }

    @Test
    fun hardwareStepCounterHandlesMidnightAndRebootWithoutLosingSteps() = runTest {
        val store = mutableMapOf<Long, DailyStepsEntity>()
        val fakeDao = object : DailyStepsDao {
            override fun observeFrom(fromDay: Long): Flow<List<DailyStepsEntity>> = flowOf(store.values.filter { it.epochDay >= fromDay })
            override suspend fun from(fromDay: Long): List<DailyStepsEntity> = store.values.filter { it.epochDay >= fromDay }
            override suspend fun forDay(epochDay: Long): DailyStepsEntity? = store[epochDay]
            override suspend fun upsert(entry: DailyStepsEntity) { store[entry.epochDay] = entry }
        }
        val provider = FitnessProvider(mockk<Context>(relaxed = true), fakeDao)
        // Day 1 baseline at hardware raw=10_000, then +350 steps accumulated in background
        provider.recordRawSteps(20_000L, 10_000f)
        val day1 = provider.recordRawSteps(20_000L, 10_350f)
        assertEquals(350, day1.steps)

        // Midnight rollover on Day 2: hardware raw reached 10_500 -> picks up +150 new steps since Day 1's 10_350
        val day2Morning = provider.recordRawSteps(20_001L, 10_500f)
        assertEquals(150, day2Morning.steps)

        // Device reboot resets hardware counter to 40 -> keeps 150 + 40 = 190 steps
        val day2AfterReboot = provider.recordRawSteps(20_001L, 40f)
        assertEquals(190, day2AfterReboot.steps)

        // Small single/few-step increments accumulate cleanly without dropping <10-step walks
        val step1 = provider.recordRawSteps(20_001L, 41f)
        val step4 = provider.recordRawSteps(20_001L, 44f)
        assertEquals(191, step1.steps)
        assertEquals(194, step4.steps)

        // Day 3 where device rebooted before app opened (rebootedToday = true) preserves all morning steps even when raw > yesterday.lastRaw
        val day3RebootMorning = provider.recordRawSteps(20_002L, 180f, rebootedToday = true)
        assertEquals(180, day3RebootMorning.steps)

        // Day 4 where yesterday ended high (180 -> 500) and morning reboot reset counter low (120 < 500)
        provider.recordRawSteps(20_002L, 500f)
        val day4RebootLow = provider.recordRawSteps(20_003L, 120f, rebootedToday = true)
        assertEquals(120, day4RebootLow.steps)
    }
}

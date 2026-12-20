package dev.island

import android.graphics.Bitmap
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.island.data.ActivityDailyEntity
import dev.island.data.DailyStepsEntity
import dev.island.data.FitnessProfileEntity
import dev.island.data.HydrationLogEntity
import dev.island.data.StrengthSetLogEntity
import dev.island.data.WorkoutSessionEntity
import dev.island.designsystem.IslandTheme
import dev.island.designsystem.NavTab
import dev.island.designsystem.NothingNavigationBar
import dev.island.fitness.catalog.ExerciseCatalog
import dev.island.fitness.catalog.FoodCatalog
import dev.island.fitness.design.ProvideFitnessTheme
import dev.island.fitness.ui.FitnessUiState
import dev.island.fitness.ui.screens.FitnessActiveWorkoutContent
import dev.island.fitness.ui.screens.FitnessCategoriesScreen
import dev.island.fitness.ui.screens.FitnessFocusSelectionScreen
import dev.island.fitness.ui.screens.FitnessGoalSetupScreen
import dev.island.fitness.ui.screens.FitnessHydrationScreen
import dev.island.fitness.ui.screens.FitnessIslandStatesScreen
import dev.island.fitness.ui.screens.FitnessNutritionScreen
import dev.island.fitness.ui.screens.FitnessRestTimerScreen
import dev.island.fitness.ui.screens.FitnessSummaryScreen
import dev.island.fitness.ui.screens.FitnessWorkoutsHubScreen
import dev.island.fitness.workout.LiveWorkoutUiState
import dev.island.model.BeverageType
import dev.island.model.FitnessCardId
import dev.island.model.WorkoutType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
class FitnessScreenUiTest {
    @get:Rule val rule = createComposeRule()

    private fun sampleState(): FitnessUiState {
        val today = LocalDate.now().toEpochDay()
        return FitnessUiState(
            profile = FitnessProfileEntity(displayName = "Alex", moveGoalKcal = 500, exerciseGoalMin = 30, stepsGoal = 8000, waterGoalMl = 2500),
            todayEpochDay = today,
            selectedDay = today,
            stepsHistory = listOf(DailyStepsEntity(epochDay = today, steps = 6200, baselineRaw = 0f, lastRaw = 6200f)),
            dailyHistory = listOf(ActivityDailyEntity(epochDay = today, moveKcal = 340f, exerciseMinutes = 24, distanceMeters = 4800f)),
            workouts = listOf(
                WorkoutSessionEntity(id = 1L, type = WorkoutType.OUTDOOR_RUN.name, title = "Morning Tempo", status = "COMPLETED", startedAtWallMs = System.currentTimeMillis() - 3_600_000L, activeElapsedMs = 1_500_000L, distanceMeters = 4200f, activeCalories = 290f),
            ),
            exercises = ExerciseCatalog.seedExercises,
            routines = ExerciseCatalog.seedRoutines,
            foods = FoodCatalog.seedFoods,
            todayHydration = listOf(HydrationLogEntity(epochDay = today, beverageType = BeverageType.WATER.name, amountMl = 750, effectiveMl = 750)),
            dashboardOrder = FitnessCardId.entries.toList(),
        )
    }

    @Test
    fun navigationBarShowsSingleFitnessPrimaryTab() {
        var selected by mutableStateOf("dashboard")
        val tabs = listOf(
            NavTab("dashboard", "Home", Icons.Default.Home),
            NavTab("activities", "Activities", Icons.Default.Bolt),
            NavTab("fitness", "Fitness", Icons.Default.FitnessCenter),
            NavTab("widgets", "Widgets", Icons.Default.Widgets),
            NavTab("settings", "Settings", Icons.Default.Settings),
        )
        rule.setContent {
            IslandTheme(dark = true) {
                NothingNavigationBar(tabs = tabs, selected = selected, onSelect = { selected = it })
            }
        }
        rule.onNodeWithText("Home").assertIsDisplayed()
        rule.onNodeWithText("Appearance").assertDoesNotExist()
        rule.onNodeWithText("Fitness").assertIsDisplayed().performClick()
        assertEquals("fitness", selected)
    }

    @Test
    fun fitnessSummaryDisplaysRingsMetricsAndEditSheet() {
        var openedCategories = false
        var savedOrder by mutableStateOf<List<FitnessCardId>?>(null)
        val initial = sampleState()

        rule.setContent {
            IslandTheme(dark = true) {
                ProvideFitnessTheme(dark = true) {
                    FitnessSummaryScreen(
                        state = initial.copy(dashboardOrder = savedOrder ?: initial.dashboardOrder),
                        onSelectDay = {},
                        onRequestActivityPermission = {},
                        onQuickAddWater = {},
                        onSaveDashboardOrder = { savedOrder = it },
                        onResetDashboard = {},
                        onOpenCalendar = {},
                        onOpenProfile = {},
                        onOpenMetricDetail = {},
                        onOpenWorkouts = {},
                        onOpenActiveWorkout = {},
                        onOpenWorkoutDetail = {},
                        onOpenExercises = {},
                        onOpenNutrition = {},
                        onOpenHydration = {},
                        onOpenSleep = {},
                        onOpenBody = {},
                        onOpenRecovery = {},
                        onOpenTrends = {},
                        onOpenAwards = {},
                        onOpenAllCategories = { openedCategories = true },
                    )
                }
            }
        }

        rule.onNodeWithText("FITNESS").assertIsDisplayed()
        rule.onNodeWithContentDescription("Fitness Calendar").assertIsDisplayed()
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("EDIT"))
        rule.onNodeWithText("EDIT").performClick()
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Move Weekly Rings up").performClick()
        rule.onNodeWithText("Done").assertIsDisplayed().performClick()
        rule.waitForIdle()
        assertEquals(FitnessCardId.WEEKLY_RINGS, savedOrder?.first())
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("WEEKLY ACTIVITY"))
        val weekly = rule.onNodeWithText("WEEKLY ACTIVITY").fetchSemanticsNode().boundsInRoot
        val daily = rule.onNodeWithText("DAILY ACTIVITY").fetchSemanticsNode().boundsInRoot
        assertTrue(weekly.top < daily.top)
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("ALL FITNESS CATEGORIES"))
        rule.onNodeWithText("ALL FITNESS CATEGORIES").performClick()
        assertTrue(openedCategories)
    }

    @Test
    fun hydrationQuickAddLogsRequestedVolume() {
        var addedMl = 0
        rule.setContent {
            IslandTheme(dark = true) {
                ProvideFitnessTheme(dark = true) {
                    FitnessHydrationScreen(
                        state = sampleState(),
                        onAddWater = { ml, _ -> addedMl = ml },
                        onUndo = {},
                        onDeleteLog = {},
                        onBack = {},
                    )
                }
            }
        }
        rule.onNodeWithText("HYDRATION").assertIsDisplayed()
        rule.onNodeWithText("+250 ML").performScrollTo().performClick()
        assertEquals(250, addedMl)
    }

    @Test
    fun nutritionFiltersIndianFoodsAndLogsMeal() {
        var loggedName: String? = null
        rule.setContent {
            IslandTheme(dark = true) {
                ProvideFitnessTheme(dark = true) {
                    FitnessNutritionScreen(
                        state = sampleState(),
                        onLogFood = { food, _, _ -> loggedName = food.name },
                        onDeleteMeal = {},
                        onAddCustomFood = {},
                        onToggleFavorite = {},
                        onFindBarcode = { null },
                        onSaveRecipe = { _, _, _ -> },
                        onBack = {},
                    )
                }
            }
        }
        rule.onNodeWithText("NUTRITION").assertIsDisplayed()
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Search Dal, Roti, Oats..."))
        rule.onNodeWithText("Search Dal, Roti, Oats...").performTextInput("Idli")
        rule.waitForIdle()
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Steamed Idli"))
        rule.onNodeWithText("Steamed Idli").assertIsDisplayed()
        rule.onNodeWithText("+ Add").performScrollTo().performClick()
        assertEquals("Steamed Idli", loggedName)
    }

    @Test
    fun workoutsHubShowsExerciseLibraryAndStartsSession() {
        var startedType: WorkoutType? = null
        var target: Float? = null
        rule.setContent {
            IslandTheme(dark = true) {
                ProvideFitnessTheme(dark = true) {
                    FitnessWorkoutsHubScreen(
                        state = sampleState(),
                        onRequestLocation = {},
                        onStartWorkout = { type, _, _, value, _ -> startedType = type; target = value },
                        onOpenActiveWorkout = {},
                        onOpenWorkoutDetail = {},
                        onOpenExercises = {},
                        onBack = {},
                    )
                }
            }
        }
        rule.onNodeWithText("WORKOUTS").assertIsDisplayed()
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Start Outdoor Run", substring = true))
        rule.onNodeWithText("Start Outdoor Run", substring = true).performClick()
        assertEquals(WorkoutType.OUTDOOR_RUN, startedType)
        assertEquals(0f, target)
    }

    private fun saveRootPng(name: String, node: androidx.compose.ui.test.SemanticsNodeInteraction = rule.onRoot()) {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val dir = File(ctx.filesDir, "stitch_screens").apply { mkdirs() }
        val bmp = node.captureToImage().asAndroidBitmap()
        FileOutputStream(File(dir, "$name.png")).use { out ->
            bmp.compress(Bitmap.CompressFormat.PNG, 95, out)
        }
        bmp.recycle()
    }

    @Test
    fun stitchFocusSelectionAndGoalSetupScreensWorkAndRender() {
        var chosenSteps = 0
        rule.setContent {
            IslandTheme(dark = true) {
                ProvideFitnessTheme(dark = true) {
                    FitnessFocusSelectionScreen(
                        onSelectFocus = { _, _, st -> chosenSteps = st },
                        onSkip = {},
                        onBack = {},
                    )
                }
            }
        }
        rule.onNodeWithText("CHOOSE YOUR FOCUS").assertIsDisplayed()
        rule.onNodeWithText("RUNNING & CARDIO").performClick()
        rule.waitForIdle()
        saveRootPng("fitness_goal_selection_nothing_island")
        rule.onNodeWithText("Continue to daily targets").performClick()
        assertEquals(10_000, chosenSteps)
    }

    @Test
    fun stitchGoalSetupRestTimerCategoriesAndIslandStatesWork() {
        var savedMove = 0
        rule.setContent {
            IslandTheme(dark = true) {
                ProvideFitnessTheme(dark = true) {
                    FitnessGoalSetupScreen(
                        state = sampleState(),
                        onSaveGoals = { mv, _, _ -> savedMove = mv },
                        onBack = {},
                    )
                }
            }
        }
        rule.onNodeWithText("SET DAILY RINGS").assertIsDisplayed()
        rule.onNodeWithText("ATHLETIC").performScrollTo().performClick()
        rule.waitForIdle()
        saveRootPng("daily_activity_goal_setup_nothing_island")
        rule.onNodeWithText("Save & continue").assertIsDisplayed().performClick()
        assertEquals(750, savedMove)
    }

    @Test
    fun stitchRestTimerAndCategoriesAndIslandStatesCapture() {
        var skipped = false
        var deltaApplied = 0
        rule.setContent {
            IslandTheme(dark = true) {
                ProvideFitnessTheme(dark = true) {
                    FitnessRestTimerScreen(
                        state = sampleState().copy(
                            liveWorkout = LiveWorkoutUiState(restRemainingSec = 65, restTotalSec = 90, restLabel = "Bench Press Rest"),
                        ),
                        onStartRest = { _, _ -> },
                        onAdjustRest = { deltaApplied = it },
                        onSkipRest = { skipped = true },
                        onOpenExercises = {},
                        onBack = {},
                    )
                }
            }
        }
        rule.onNodeWithText("01:05").assertIsDisplayed()
        rule.onNodeWithText("+15s").performClick()
        assertEquals(15, deltaApplied)
        saveRootPng("strength_rest_timer_nothing_island")
        rule.onNodeWithText("Skip rest", substring = true).performClick()
        assertTrue(skipped)
    }

    @Test
    fun stitchCategoriesSearchWorksAndCaptures() {
        rule.setContent {
            IslandTheme(dark = true) {
                ProvideFitnessTheme(dark = true) {
                    FitnessCategoriesScreen(
                        onOpenMetricDetail = {}, onOpenWorkouts = {}, onOpenExercises = {},
                        onOpenNutrition = {}, onOpenHydration = {}, onOpenSleep = {},
                        onOpenBody = {}, onOpenRecovery = {}, onOpenTrends = {},
                        onOpenAwards = {}, onOpenCalendar = {}, onBack = {},
                    )
                }
            }
        }
        rule.waitForIdle()
        saveRootPng("all_fitness_categories_nothing_island")
        rule.onNodeWithText("Search workouts, nutrition, sleep, trends...").performTextInput("Rest")
        rule.waitForIdle()
        rule.onNodeWithText("Rest Timer").assertIsDisplayed()
    }

    @Test
    fun stitchIslandStatesWorkAndCapture() {
        var clickedWalk = false
        rule.setContent {
            IslandTheme(dark = true) {
                ProvideFitnessTheme(dark = true) {
                    FitnessIslandStatesScreen(
                        state = sampleState(),
                        onStartWorkout = { if (it == WorkoutType.OUTDOOR_WALK) clickedWalk = true },
                        onStartRest = { _, _ -> },
                        onStartMindfulness = { _, _ -> },
                        onPostGoal = {},
                        onPostHydration = {},
                        onPauseWorkout = {},
                        onResumeWorkout = {},
                        onFinishWorkout = {},
                        onSkipRest = {},
                        onStopMindful = {},
                        onOpenActiveWorkout = {},
                        onBack = {},
                    )
                }
            }
        }
        rule.waitForIdle()
        saveRootPng("nothing_island_live_fitness_states")
        val list = rule.onNode(hasScrollToNodeAction())
        list.performScrollToNode(hasText("Outdoor Walking"))
        rule.onNodeWithText("Outdoor Walking").performClick()
        rule.runOnIdle { assertTrue(!clickedWalk) }
        list.performScrollToNode(hasText("START"))
        rule.onNodeWithText("START").performClick()
        assertTrue(clickedWalk)
    }

    @Test
    fun recentActivityShowsRunAndStrengthMetricsAndOpensWorkouts() {
        val base = sampleState()
        val today = LocalDate.ofEpochDay(base.todayEpochDay)
        fun noon(day: LocalDate) = day.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val run = WorkoutSessionEntity(
            id = 3L, type = WorkoutType.OUTDOOR_RUN.name, title = "Outdoor Run", status = "COMPLETED",
            startedAtWallMs = noon(today), activeElapsedMs = 1_720_000L, distanceMeters = 5240f, activeCalories = 342f,
        )
        val strength = WorkoutSessionEntity(
            id = 2L, type = WorkoutType.STRENGTH.name, title = "Strength Circuit", status = "COMPLETED",
            startedAtWallMs = noon(today.minusDays(1)), activeElapsedMs = 2_712_000L, activeCalories = 218f,
        )
        val sample = base.copy(
            workouts = listOf(run, strength) + base.workouts,
            allSets = List(18) {
                StrengthSetLogEntity(workoutId = strength.id, exerciseId = "bench", exerciseName = "Bench Press",
                    setIndex = it + 1, completed = true)
            },
        )
        var selectedId = 0L
        var openedHistory = false
        rule.setContent {
            IslandTheme(dark = true) {
                ProvideFitnessTheme(dark = true) {
                    FitnessSummaryScreen(
                        state = sample,
                        onSelectDay = {}, onRequestActivityPermission = {}, onQuickAddWater = {},
                        onSaveDashboardOrder = {}, onResetDashboard = {}, onOpenCalendar = {},
                        onOpenProfile = {}, onOpenMetricDetail = {}, onOpenWorkouts = { openedHistory = true },
                        onOpenActiveWorkout = {}, onOpenWorkoutDetail = { selectedId = it }, onOpenExercises = {},
                        onOpenNutrition = {}, onOpenHydration = {}, onOpenSleep = {},
                        onOpenBody = {}, onOpenRecovery = {}, onOpenTrends = {},
                        onOpenAwards = {}, onOpenAllCategories = {},
                    )
                }
            }
        }
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("RECENT ACTIVITY"))
        val recent = rule.onNodeWithTag("recentActivity").performScrollTo()
        rule.onNodeWithText("5.24 km · 28:40 · 342 kcal").assertIsDisplayed()
        rule.onNodeWithText("45:12 · 218 kcal · 18 sets").assertIsDisplayed()
        rule.onNodeWithText("Today").assertIsDisplayed()
        rule.onNodeWithText("Yesterday").assertIsDisplayed()
        rule.onNodeWithText("Morning Tempo").assertDoesNotExist()
        val runBounds = rule.onNodeWithText("Outdoor Run").fetchSemanticsNode().boundsInRoot
        val strengthBounds = rule.onNodeWithText("Strength Circuit").fetchSemanticsNode().boundsInRoot
        assertEquals(runBounds.height, strengthBounds.height, 1f)
        saveRootPng("recent_activity", recent)
        rule.onNodeWithText("Outdoor Run").performClick()
        assertEquals(run.id, selectedId)
        rule.onNodeWithText("Strength Circuit").performClick()
        assertEquals(strength.id, selectedId)
        rule.onNodeWithText("ALL WORKOUTS").performClick()
        assertTrue(openedHistory)
    }

    @Test
    fun stitchSummaryScreenCapture() {
        val sample = sampleState()
        rule.setContent {
            IslandTheme(dark = true) {
                ProvideFitnessTheme(dark = true) {
                    FitnessSummaryScreen(
                        state = sample,
                        onSelectDay = {}, onRequestActivityPermission = {}, onQuickAddWater = {},
                        onSaveDashboardOrder = {}, onResetDashboard = {}, onOpenCalendar = {},
                        onOpenProfile = {}, onOpenMetricDetail = {}, onOpenWorkouts = {},
                        onOpenActiveWorkout = {}, onOpenWorkoutDetail = {}, onOpenExercises = {},
                        onOpenNutrition = {}, onOpenHydration = {}, onOpenSleep = {},
                        onOpenBody = {}, onOpenRecovery = {}, onOpenTrends = {},
                        onOpenAwards = {}, onOpenAllCategories = {},
                    )
                }
            }
        }
        rule.waitForIdle()
        saveRootPng("fitness_summary_nothing_island")
    }

    @Test
    fun stitchNutritionScreenCapture() {
        val sample = sampleState()
        rule.setContent {
            IslandTheme(dark = true) {
                ProvideFitnessTheme(dark = true) {
                    FitnessNutritionScreen(
                        state = sample,
                        onLogFood = { _, _, _ -> }, onDeleteMeal = {}, onAddCustomFood = {},
                        onToggleFavorite = {}, onFindBarcode = { null }, onSaveRecipe = { _, _, _ -> },
                        onBack = {},
                    )
                }
            }
        }
        rule.waitForIdle()
        saveRootPng("nutrition_dashboard_nothing_island")
    }

    @Test
    fun stitchHydrationScreenCapture() {
        val sample = sampleState()
        rule.setContent {
            IslandTheme(dark = true) {
                ProvideFitnessTheme(dark = true) {
                    FitnessHydrationScreen(
                        state = sample,
                        onAddWater = { _, _ -> }, onUndo = {}, onDeleteLog = {},
                        onBack = {},
                    )
                }
            }
        }
        rule.waitForIdle()
        saveRootPng("hydration_dashboard_nothing_island")
    }

    @Test
    fun stitchActiveWorkoutScreenCapture() {
        val sample = sampleState()
        val activeSample = sample.copy(
            liveWorkout = LiveWorkoutUiState(
                session = WorkoutSessionEntity(
                    id = 42L,
                    type = WorkoutType.OUTDOOR_RUN.name,
                    title = "Morning Run",
                    status = "ACTIVE",
                    startedAtWallMs = System.currentTimeMillis() - 18 * 60_000L,
                    distanceMeters = 3_420f,
                    activeCalories = 286f,
                ),
                elapsedMs = 18 * 60_000L + 42_060L,
                currentPaceSecPerKm = 318f,
            ),
        )
        rule.setContent {
            IslandTheme(dark = true) {
                ProvideFitnessTheme(dark = true) {
                    FitnessActiveWorkoutContent(
                        state = activeSample,
                        activeSets = emptyList(),
                        onCancelCountdown = {}, onPause = {}, onResume = {},
                        onFinish = {}, onDiscard = {}, onStartRest = {},
                        onSkipRest = {}, onAddSet = { _, _, _, _, _ -> },
                        onToggleSet = {}, onDeleteSet = {},
                        onOpenExercises = {}, onOpenRestTimer = {}, onBack = {},
                    )
                }
            }
        }
        rule.waitForIdle()
        saveRootPng("active_workout_nothing_island")
    }
}

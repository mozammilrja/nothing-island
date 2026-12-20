package dev.island.fitness.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.island.fitness.design.ProvideFitnessTheme
import dev.island.fitness.ui.screens.FitnessActiveWorkoutScreen
import dev.island.fitness.ui.screens.FitnessAwardsScreen
import dev.island.fitness.ui.screens.FitnessBodyScreen
import dev.island.fitness.ui.screens.FitnessCalendarScreen
import dev.island.fitness.ui.screens.FitnessCategoriesScreen
import dev.island.fitness.ui.screens.FitnessExerciseLibraryScreen
import dev.island.fitness.ui.screens.FitnessFocusSelectionScreen
import dev.island.fitness.ui.screens.FitnessGoalSetupScreen
import dev.island.fitness.ui.screens.FitnessHydrationScreen
import dev.island.fitness.ui.screens.FitnessIslandStatesScreen
import dev.island.fitness.ui.screens.FitnessMetricDetailScreen
import dev.island.fitness.ui.screens.FitnessNutritionScreen
import dev.island.fitness.ui.screens.FitnessOsWidgetsScreen
import dev.island.fitness.ui.screens.FitnessProfileScreen
import dev.island.fitness.ui.screens.FitnessRecoveryScreen
import dev.island.fitness.ui.screens.FitnessRestTimerScreen
import dev.island.fitness.ui.screens.FitnessSleepScreen
import dev.island.fitness.ui.screens.FitnessSummaryScreen
import dev.island.fitness.ui.screens.FitnessTrendsScreen
import dev.island.fitness.ui.screens.FitnessWorkoutDetailScreen
import dev.island.fitness.ui.screens.FitnessWorkoutsHubScreen
import dev.island.model.ThemeMode
import dev.island.model.ThemeResolver
import dev.island.model.WorkoutType

internal fun fitnessPermissions(gpsOnly: Boolean, sdk: Int = Build.VERSION.SDK_INT): Array<String> =
    buildList {
        // Android 12+ can ignore a precise-location request made without approximate location.
        add(Manifest.permission.ACCESS_COARSE_LOCATION)
        add(Manifest.permission.ACCESS_FINE_LOCATION)
        if (!gpsOnly) {
            add(Manifest.permission.ACTIVITY_RECOGNITION)
            if (sdk >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
        }
    }.toTypedArray()

object FitnessRoutes {
    const val SUMMARY = "fitness"
    const val DETAIL = "fitness/detail/{metric}"
    const val CALENDAR = "fitness/calendar"
    const val WORKOUTS = "fitness/workouts"
    const val WORKOUT_PRESET = "$WORKOUTS/{type}"
    const val ACTIVE_WORKOUT = "fitness/active_workout"
    const val WORKOUT_DETAIL = "fitness/workout/{id}"
    const val EXERCISES = "fitness/exercises"
    const val NUTRITION = "fitness/nutrition"
    const val HYDRATION = "fitness/hydration"
    const val SLEEP = "fitness/sleep"
    const val BODY = "fitness/body"
    const val RECOVERY = "fitness/recovery"
    const val TRENDS = "fitness/trends"
    const val AWARDS = "fitness/awards"
    const val CATEGORIES = "fitness/categories"
    const val PROFILE = "fitness/profile"
    const val FOCUS_SETUP = "fitness/focus_setup"
    const val GOAL_SETUP = "fitness/goal_setup"
    const val REST_TIMER = "fitness/rest_timer"
    const val ISLAND_STATES = "fitness/island_states"
    const val OS_WIDGETS = "fitness/os_widgets"

    fun detail(metric: String) = "fitness/detail/$metric"
    fun workouts(type: WorkoutType) = "$WORKOUTS/${type.name}"
    fun workoutDetail(id: Long) = "fitness/workout/$id"
}

@Composable
fun FitnessTabScreen(
    themeMode: ThemeMode,
    onNavigate: (String) -> Unit,
    onToggleTheme: () -> Unit = {},
    vm: FitnessViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val dark = ThemeResolver.isDark(themeMode, isSystemInDarkTheme())
    val actLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        vm.refreshSensors()
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) vm.refreshSensors()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(Unit) { vm.refreshSensors() }

    ProvideFitnessTheme(dark, onToggleTheme = onToggleTheme) {
        FitnessSummaryScreen(
            state = state,
            onSelectDay = vm::selectDay,
            onRequestActivityPermission = { actLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION) },
            onQuickAddWater = { ml -> vm.addWater(ml) },
            onSaveDashboardOrder = vm::saveDashboardOrder,
            onResetDashboard = vm::resetDashboardDefault,
            onOpenCalendar = { onNavigate(FitnessRoutes.CALENDAR) },
            onOpenProfile = { onNavigate(FitnessRoutes.PROFILE) },
            onOpenMetricDetail = { onNavigate(FitnessRoutes.detail(it)) },
            onOpenWorkouts = { onNavigate(FitnessRoutes.WORKOUTS) },
            onOpenActiveWorkout = { onNavigate(FitnessRoutes.ACTIVE_WORKOUT) },
            onOpenWorkoutDetail = { onNavigate(FitnessRoutes.workoutDetail(it)) },
            onOpenExercises = { onNavigate(FitnessRoutes.EXERCISES) },
            onOpenNutrition = { onNavigate(FitnessRoutes.NUTRITION) },
            onOpenHydration = { onNavigate(FitnessRoutes.HYDRATION) },
            onOpenSleep = { onNavigate(FitnessRoutes.SLEEP) },
            onOpenBody = { onNavigate(FitnessRoutes.BODY) },
            onOpenRecovery = { onNavigate(FitnessRoutes.RECOVERY) },
            onOpenTrends = { onNavigate(FitnessRoutes.TRENDS) },
            onOpenAwards = { onNavigate(FitnessRoutes.AWARDS) },
            onOpenAllCategories = { onNavigate(FitnessRoutes.CATEGORIES) },
            onOpenFocusSetup = { onNavigate(FitnessRoutes.FOCUS_SETUP) },
            onOpenGoalSetup = { onNavigate(FitnessRoutes.GOAL_SETUP) },
            onOpenRestTimer = { onNavigate(FitnessRoutes.REST_TIMER) },
            onOpenIslandStates = { onNavigate(FitnessRoutes.ISLAND_STATES) },
            onOpenOsWidgets = { onNavigate(FitnessRoutes.OS_WIDGETS) },
        )
    }
}

@Composable
fun FitnessSubDestination(
    route: String,
    themeMode: ThemeMode,
    arg: String = "",
    onNavigate: (String) -> Unit,
    onBack: () -> Unit,
    onOpenWidgetStudio: () -> Unit = {},
    onToggleTheme: () -> Unit = {},
    vm: FitnessViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val dark = ThemeResolver.isDark(themeMode, isSystemInDarkTheme())
    val multiPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { vm.refreshSensors() }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) vm.refreshSensors()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    ProvideFitnessTheme(dark, onToggleTheme = onToggleTheme) {
        when (route) {
            FitnessRoutes.DETAIL -> FitnessMetricDetailScreen(arg.ifBlank { "STEPS" }, state, onBack, vm::selectDay)
            FitnessRoutes.CALENDAR -> FitnessCalendarScreen(state, vm::selectDay, onBack)
            FitnessRoutes.WORKOUTS, FitnessRoutes.WORKOUT_PRESET -> FitnessWorkoutsHubScreen(
                state = state,
                initialType = WorkoutType.entries.find { it.name == arg } ?: WorkoutType.OUTDOOR_RUN,
                onRequestLocation = { multiPermLauncher.launch(fitnessPermissions(gpsOnly = true)) },
                onStartWorkout = { type, title, goalType, target, routine ->
                    vm.startWorkout(type, title, goalType, target, routine)
                },
                onOpenActiveWorkout = { onNavigate(FitnessRoutes.ACTIVE_WORKOUT) },
                onOpenWorkoutDetail = { onNavigate(FitnessRoutes.workoutDetail(it)) },
                onOpenExercises = { onNavigate(FitnessRoutes.EXERCISES) },
                onOpenRestTimer = { onNavigate(FitnessRoutes.REST_TIMER) },
                onBack = onBack,
            )
            FitnessRoutes.ACTIVE_WORKOUT -> FitnessActiveWorkoutScreen(
                vm = vm,
                state = state,
                onOpenExercises = { onNavigate(FitnessRoutes.EXERCISES) },
                onOpenRestTimer = { onNavigate(FitnessRoutes.REST_TIMER) },
                onBack = onBack,
            )
            FitnessRoutes.WORKOUT_DETAIL -> FitnessWorkoutDetailScreen(arg.toLongOrNull() ?: 0L, vm, onBack)
            FitnessRoutes.EXERCISES -> FitnessExerciseLibraryScreen(
                state = state,
                onToggleFav = vm::toggleExerciseFav,
                onAddCustomExercise = vm::addCustomExercise,
                onCreateRoutine = vm::createRoutine,
                onBack = onBack,
            )
            FitnessRoutes.NUTRITION -> FitnessNutritionScreen(
                state = state,
                onLogFood = vm::logFood,
                onDeleteMeal = vm::deleteMeal,
                onAddCustomFood = vm::addCustomFood,
                onToggleFavorite = vm::toggleFoodFavorite,
                onFindBarcode = vm::findByBarcode,
                onSaveRecipe = vm::saveRecipe,
                onBack = onBack,
            )
            FitnessRoutes.HYDRATION -> FitnessHydrationScreen(
                state = state,
                onAddWater = vm::addWater,
                onUndo = vm::undoWater,
                onDeleteLog = vm::deleteWater,
                onToggleReminders = vm::toggleHydrationReminders,
                onTriggerReminderPing = vm::postIslandHydrationPing,
                onBack = onBack,
            )
            FitnessRoutes.SLEEP -> FitnessSleepScreen(
                state = state,
                healthConnectStatus = vm.healthConnectMessage(),
                onLogSleep = vm::logSleep,
                onBack = onBack,
            )
            FitnessRoutes.BODY -> FitnessBodyScreen(
                state = state,
                onLogBody = vm::logBodyMetric,
                onBack = onBack,
            )
            FitnessRoutes.RECOVERY -> FitnessRecoveryScreen(
                state = state,
                onLogRecovery = vm::logRecovery,
                onStartMindful = vm::startMindfulnessSession,
                onStopMindful = vm::stopAndSaveMindfulness,
                onBack = onBack,
            )
            FitnessRoutes.TRENDS -> FitnessTrendsScreen(
                state = state,
                onOpenMetricDetail = { onNavigate(FitnessRoutes.detail(it)) },
                onBack = onBack,
            )
            FitnessRoutes.AWARDS -> FitnessAwardsScreen(state, onBack)
            FitnessRoutes.CATEGORIES -> FitnessCategoriesScreen(
                onOpenMetricDetail = { onNavigate(FitnessRoutes.detail(it)) },
                onOpenWorkouts = { onNavigate(FitnessRoutes.WORKOUTS) },
                onOpenExercises = { onNavigate(FitnessRoutes.EXERCISES) },
                onOpenNutrition = { onNavigate(FitnessRoutes.NUTRITION) },
                onOpenHydration = { onNavigate(FitnessRoutes.HYDRATION) },
                onOpenSleep = { onNavigate(FitnessRoutes.SLEEP) },
                onOpenBody = { onNavigate(FitnessRoutes.BODY) },
                onOpenRecovery = { onNavigate(FitnessRoutes.RECOVERY) },
                onOpenTrends = { onNavigate(FitnessRoutes.TRENDS) },
                onOpenAwards = { onNavigate(FitnessRoutes.AWARDS) },
                onOpenCalendar = { onNavigate(FitnessRoutes.CALENDAR) },
                onOpenRestTimer = { onNavigate(FitnessRoutes.REST_TIMER) },
                onOpenIslandStates = { onNavigate(FitnessRoutes.ISLAND_STATES) },
                onOpenGoalSetup = { onNavigate(FitnessRoutes.GOAL_SETUP) },
                onOpenFocusSetup = { onNavigate(FitnessRoutes.FOCUS_SETUP) },
                onOpenActiveWorkout = { onNavigate(FitnessRoutes.ACTIVE_WORKOUT) },
                onOpenProfile = { onNavigate(FitnessRoutes.PROFILE) },
                onOpenOsWidgets = { onNavigate(FitnessRoutes.OS_WIDGETS) },
                onBack = onBack,
            )
            FitnessRoutes.PROFILE -> FitnessProfileScreen(
                state = state,
                healthConnectStatus = vm.healthConnectMessage(),
                onUpdateGoals = vm::updateGoals,
                onTogglePauseRings = vm::togglePauseRings,
                onUpdateMetrics = vm::updateProfileMetrics,
                onOpenFocusSetup = { onNavigate(FitnessRoutes.FOCUS_SETUP) },
                onOpenGoalSetup = { onNavigate(FitnessRoutes.GOAL_SETUP) },
                onOpenIslandStates = { onNavigate(FitnessRoutes.ISLAND_STATES) },
                onRequestPermissions = { multiPermLauncher.launch(fitnessPermissions(gpsOnly = false)) },
                onExportBackup = vm::exportBackup,
                onWipeAll = vm::wipeAllData,
                onBack = onBack,
            )
            FitnessRoutes.FOCUS_SETUP -> FitnessFocusSelectionScreen(
                onSelectFocus = { move, ex, steps ->
                    vm.applyGoalPreset(move, ex, steps)
                    onNavigate(FitnessRoutes.GOAL_SETUP)
                },
                onSkip = onBack,
                onBack = onBack,
            )
            FitnessRoutes.GOAL_SETUP -> FitnessGoalSetupScreen(
                state = state,
                onSaveGoals = { move, ex, steps ->
                    vm.updateGoals(move, ex, steps)
                    onBack()
                },
                onBack = onBack,
            )
            FitnessRoutes.REST_TIMER -> FitnessRestTimerScreen(
                state = state,
                onStartRest = vm::startRestTimer,
                onAdjustRest = vm::adjustRestTimer,
                onSkipRest = vm::skipRestTimer,
                onOpenExercises = { onNavigate(FitnessRoutes.EXERCISES) },
                onBack = onBack,
            )
            FitnessRoutes.ISLAND_STATES -> FitnessIslandStatesScreen(
                state = state,
                onStartWorkout = { type ->
                    vm.startWorkout(type, type.label, skipCountdown = true)
                },
                onStartRest = { sec, lbl -> vm.startRestTimer(sec, lbl) },
                onStartMindfulness = { mins, lbl -> vm.startMindfulnessSession(mins, lbl, "Calm") },
                onPostGoal = vm::postIslandGoalCelebration,
                onPostHydration = vm::postIslandHydrationPing,
                onPauseWorkout = vm::pauseWorkout,
                onResumeWorkout = vm::resumeWorkout,
                onFinishWorkout = { vm.finishWorkout("Island Quick Session", 6) },
                onSkipRest = vm::skipRestTimer,
                onStopMindful = { vm.stopAndSaveMindfulness("Calm") },
                onOpenActiveWorkout = { onNavigate(FitnessRoutes.ACTIVE_WORKOUT) },
                onBack = onBack,
            )
            FitnessRoutes.OS_WIDGETS -> FitnessOsWidgetsScreen(
                state = state,
                onOpenSteps = { onNavigate(FitnessRoutes.detail("STEPS")) },
                onOpenHydration = { onNavigate(FitnessRoutes.HYDRATION) },
                onOpenSleep = { onNavigate(FitnessRoutes.SLEEP) },
                onOpenWorkouts = { onNavigate(FitnessRoutes.WORKOUTS) },
                onOpenWidgetStudio = onOpenWidgetStudio,
                onBack = onBack,
            )
        }
    }
}

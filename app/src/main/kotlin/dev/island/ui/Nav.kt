package dev.island.ui

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.ui.unit.IntOffset
import androidx.navigation.NavBackStackEntry
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.currentBackStackEntryAsState
import dev.island.designsystem.NavTab
import dev.island.designsystem.NothingNavigationBar
import androidx.compose.runtime.LaunchedEffect
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.NavGraphBuilder
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.navigation.compose.rememberNavController
import dev.island.AppViewModel
import dev.island.fitness.ui.FitnessRoutes
import dev.island.fitness.ui.FitnessSubDestination
import dev.island.fitness.ui.FitnessTabScreen
import dev.island.model.ThemeMode
import dev.island.timer.TimerScreen
import dev.island.ui.screens.*

/** Every screen in the app. */
object Routes {
    // Onboarding
    const val WELCOME = "welcome"
    const val INTRO = "intro"
    const val COMPATIBILITY = "compatibility"
    const val PERMISSIONS = "permissions"
    const val NOTIFICATION_ACCESS = "notification_access"
    const val OVERLAY_SETUP = "overlay_setup"
    const val BATTERY_OPTIMIZATION = "battery_optimization"
    const val CALIBRATION = "calibration"
    // Main
    const val DASHBOARD = "dashboard"
    const val ACTIVITIES = "activities"
    const val APPEARANCE_HUB = "appearance_hub"
    const val SETTINGS = "settings"
    const val PREVIEW = "preview"
    const val APPEARANCE = "appearance"
    const val POSITION = "position"
    const val ANIMATION = "animation"
    const val GESTURES = "gestures"
    const val NOTIFICATIONS = "notifications"
    const val APPS = "apps"
    const val MUSIC = "music"
    const val CALLS = "calls"
    const val BATTERY = "battery"
    const val BLUETOOTH = "bluetooth"
    const val TIMER = "timer"
    const val NAVIGATION = "navigation"
    const val LIVE = "live"
    const val SYSTEM = "system"
    const val COUNTDOWNS = "countdowns"
    const val PRIORITY = "priority"
    const val PRIVACY = "privacy"
    const val LOCK_SCREEN = "lock_screen"
    const val DND = "dnd"
    const val PERFORMANCE = "performance"
    const val FITNESS = FitnessRoutes.SUMMARY
    const val WIDGETS = "widgets"
    const val DAILY_WEATHER = "daily_weather"
    const val DAILY_AQI = "daily_aqi"
    const val WIDGET_DETAIL = "widget_detail/{kind}/{id}"
    fun widgetDetail(kind: dev.island.model.WidgetKind, appWidgetId: Int? = null) =
        "widget_detail/${kind.name}/${appWidgetId ?: -1}"
    const val ACCESSIBILITY = "accessibility"
    const val TROUBLESHOOTING = "troubleshooting"
    const val ABOUT = "about"
    const val LICENSES = "licenses"
    const val RESET = "reset"
    const val BACKUP = "backup"
}

@Composable
fun IslandNavHost(vm: AppViewModel, onboarded: Boolean, deepLink: String?, onDeepLinkHandled: () -> Unit) {
    val nav = rememberNavController()
    LaunchedEffect(deepLink, onboarded) {
        if (deepLink != null && onboarded) {
            // A pinned widget may outlive the destination it was created for.
            if (deepLink.isNotBlank() && nav.graph.findNode(deepLink) != null) {
                nav.navigate(deepLink) { launchSingleTop = true }
            }
            onDeepLinkHandled()
        }
    }
    val back: () -> Unit = { nav.popBackStack() }
    val go: (String) -> Unit = { nav.navigate(it) { launchSingleTop = true } }
    val current by nav.currentBackStackEntryAsState()
    val route = current?.destination?.route
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            AnimatedVisibility(route in TAB_ROUTES, enter = slideInVertically(tween(220)) { it } + fadeIn(tween(220)),
                exit = slideOutVertically(tween(180)) { it } + fadeOut(tween(180))) {
            NothingNavigationBar(TABS, route ?: Routes.DASHBOARD) { r ->
                nav.navigate(r) {
                    popUpTo(Routes.DASHBOARD) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            }
            }
        },
    ) { pad ->
    NavHost(nav, startDestination = if (onboarded) Routes.DASHBOARD else Routes.WELCOME,
        modifier = Modifier.padding(bottom = pad.calculateBottomPadding()).consumeWindowInsets(pad),
        // Push/pop like a native settings app: the new page slides in from the right while the
        // page underneath drifts a little to the left; back (and the predictive back gesture,
        // which scrubs these same transitions with the finger) reverses it. Tabs just cross-fade.
        enterTransition = { if (isTabSwitch()) fadeIn(tween(TAB_MS)) else slideInHorizontally(pushSpec) { it } },
        exitTransition = { if (isTabSwitch()) fadeOut(tween(TAB_MS)) else slideOutHorizontally(pushSpec) { -it / 4 } + fadeOut(tween(PUSH_MS), 0.6f) },
        popEnterTransition = { if (isTabSwitch()) fadeIn(tween(TAB_MS)) else slideInHorizontally(pushSpec) { -it / 4 } + fadeIn(tween(PUSH_MS), 0.6f) },
        popExitTransition = { if (isTabSwitch()) fadeOut(tween(TAB_MS)) else slideOutHorizontally(pushSpec) { it } },
        // The back gesture uses these (scrubbed by the finger) instead of the library's default shrink.
        predictivePopEnterTransition = { slideInHorizontally(backSpec) { -it / 4 } + fadeIn(backFade, 0.6f) },
        predictivePopExitTransition = { slideOutHorizontally(backSpec) { it } },
    ) {
        page(Routes.WELCOME) { WelcomeScreen(next = { go(Routes.INTRO) }) }
        page(Routes.INTRO) { IntroScreen(back, next = { go(Routes.COMPATIBILITY) }) }
        page(Routes.COMPATIBILITY) { CompatibilityScreen(vm, back, next = { go(Routes.PERMISSIONS) }) }
        page(Routes.PERMISSIONS) { PermissionsScreen(vm, back, go, next = { go(Routes.CALIBRATION) }) }
        page(Routes.NOTIFICATION_ACCESS) { NotificationAccessScreen(vm, back) }
        page(Routes.OVERLAY_SETUP) { OverlaySetupScreen(vm, back) }
        page(Routes.BATTERY_OPTIMIZATION) { BatteryOptimizationScreen(vm, back) }
        page(Routes.CALIBRATION) {
            CalibrationScreen(vm, back, done = if (onboarded) null else { { finishOnboarding(vm, nav) } })
        }
        page(Routes.DASHBOARD) { DashboardScreen(vm, go) }
        page(Routes.ACTIVITIES) { ActivitiesHubScreen(go) }
        page(Routes.APPEARANCE_HUB) { AppearanceHubScreen(go, back) }
        page(Routes.SETTINGS) { SettingsHubScreen(go) }
        page(Routes.PREVIEW) { PreviewScreen(vm, back) }
        page(Routes.APPEARANCE) { AppearanceScreen(vm, back) }
        page(Routes.POSITION) { PositionScreen(vm, back, go) }
        page(Routes.ANIMATION) { AnimationScreen(vm, back) }
        page(Routes.GESTURES) { GesturesScreen(vm, back) }
        page(Routes.NOTIFICATIONS) { NotificationsScreen(vm, back, go) }
        page(Routes.APPS) { AppsScreen(vm, back) }
        page(Routes.MUSIC) { MusicScreen(vm, back) }
        page(Routes.CALLS) { CallsScreen(vm, back) }
        page(Routes.BATTERY) { BatteryScreen(vm, back) }
        page(Routes.BLUETOOTH) { BluetoothScreen(vm, back) }
        page(Routes.TIMER) { TimerScreen(back) }
        page(Routes.NAVIGATION) { NavigationScreen(vm, back) }
        page(Routes.LIVE) { LiveActivitiesScreen(vm, back, go) }
        page(Routes.SYSTEM) { SystemActivitiesScreen(vm, back) }
        page(Routes.COUNTDOWNS) { CountdownsScreen(vm, back) }
        page(Routes.PRIORITY) { PriorityScreen(vm, back) }
        page(Routes.PRIVACY) { PrivacyScreen(vm, back) }
        page(Routes.LOCK_SCREEN) { LockScreenSettings(vm, back) }
        page(Routes.DND) { DndScreen(vm, back) }
        page(Routes.PERFORMANCE) { PerformanceScreen(vm, back) }
        page(Routes.ACCESSIBILITY) { AccessibilityScreen(vm, back) }
        page(Routes.TROUBLESHOOTING) { TroubleshootingScreen(vm, back, go) }
        page(Routes.FITNESS) {
            val s by vm.settings.collectAsStateWithLifecycle()
            val sysDark = androidx.compose.foundation.isSystemInDarkTheme()
            FitnessTabScreen(
                themeMode = s?.themeMode ?: ThemeMode.SYSTEM,
                onNavigate = go,
                onToggleTheme = {
                    vm.update {
                        val isDark = dev.island.model.ThemeResolver.isDark(it.themeMode, sysDark)
                        it.copy(themeMode = if (isDark) ThemeMode.LIGHT else ThemeMode.DARK)
                    }
                },
            )
        }
        listOf(
            FitnessRoutes.DETAIL, FitnessRoutes.WORKOUT_DETAIL, FitnessRoutes.WORKOUT_PRESET,
            FitnessRoutes.CALENDAR, FitnessRoutes.WORKOUTS, FitnessRoutes.ACTIVE_WORKOUT,
            FitnessRoutes.EXERCISES, FitnessRoutes.NUTRITION, FitnessRoutes.HYDRATION,
            FitnessRoutes.SLEEP, FitnessRoutes.BODY, FitnessRoutes.RECOVERY,
            FitnessRoutes.TRENDS, FitnessRoutes.AWARDS, FitnessRoutes.CATEGORIES,
            FitnessRoutes.PROFILE, FitnessRoutes.FOCUS_SETUP, FitnessRoutes.GOAL_SETUP,
            FitnessRoutes.REST_TIMER, FitnessRoutes.ISLAND_STATES, FitnessRoutes.OS_WIDGETS,
        ).forEach { fitRoute ->
            composable(fitRoute) { entry ->
                val s by vm.settings.collectAsStateWithLifecycle()
                val sysDark = androidx.compose.foundation.isSystemInDarkTheme()
                val arg = when (fitRoute) {
                    FitnessRoutes.DETAIL -> entry.arguments?.getString("metric")
                    FitnessRoutes.WORKOUT_DETAIL -> entry.arguments?.getString("id")
                    FitnessRoutes.WORKOUT_PRESET -> entry.arguments?.getString("type")
                    else -> null
                }
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    FitnessSubDestination(
                        fitRoute, s?.themeMode ?: ThemeMode.SYSTEM, arg.orEmpty(), go, back,
                        onOpenWidgetStudio = { go(Routes.WIDGETS) },
                        onToggleTheme = {
                            vm.update {
                                val isDark = dev.island.model.ThemeResolver.isDark(it.themeMode, sysDark)
                                it.copy(themeMode = if (isDark) ThemeMode.LIGHT else ThemeMode.DARK)
                            }
                        },
                    )
                }
            }
        }
        page(Routes.WIDGETS) {
            WidgetsScreen(vm, onCustomize = { kind, id -> go(Routes.widgetDetail(kind, id)) })
        }
        page(Routes.DAILY_WEATHER) { DailyWeatherDetailScreen(onBack = back) }
        page(Routes.DAILY_AQI) { DailyAqiDetailScreen(onBack = back) }
        composable(Routes.WIDGET_DETAIL) { entry ->
            val kind = entry.arguments?.getString("kind").orEmpty()
            val id = entry.arguments?.getString("id")?.toIntOrNull()?.takeIf { it > 0 }
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                WidgetCustomizerScreen(vm, kind, id, onBack = back)
            }
        }
        page(Routes.ABOUT) { AboutScreen(vm, back, go) }
        page(Routes.LICENSES) { LicensesScreen(back) }
        page(Routes.RESET) { ResetScreen(vm, back) }
        page(Routes.BACKUP) { BackupScreen(vm, back) }
    }
    }
}

private val TABS = listOf(
    NavTab(Routes.DASHBOARD, "Home", Icons.Default.Home),
    NavTab(Routes.ACTIVITIES, "Activities", Icons.Default.Bolt),
    NavTab(Routes.FITNESS, "Fitness", Icons.Default.FitnessCenter),
    NavTab(Routes.WIDGETS, "Widgets", Icons.Default.Widgets),
    NavTab(Routes.SETTINGS, "Settings", Icons.Default.Settings),
)
private val TAB_ROUTES = TABS.map { it.route }.toSet()

private const val PUSH_MS = 340
private const val TAB_MS = 160
private val pushSpec = tween<IntOffset>(PUSH_MS, easing = CubicBezierEasing(0.2f, 0.9f, 0.25f, 1f))

// Linear while the finger drives it, so the page tracks the finger exactly.
private val backSpec = tween<IntOffset>(PUSH_MS, easing = LinearEasing)
private val backFade = tween<Float>(PUSH_MS, easing = LinearEasing)

private fun AnimatedContentTransitionScope<NavBackStackEntry>.isTabSwitch() =
    initialState.destination.route in TAB_ROUTES && targetState.destination.route in TAB_ROUTES

private fun finishOnboarding(vm: AppViewModel, nav: NavHostController) {
    vm.update { it.copy(onboardingDone = true) }
    nav.navigate(Routes.DASHBOARD) { popUpTo(0) { inclusive = true } }
}

/** A destination drawn on an opaque page, so two pages never show through each other mid-transition. */
private fun NavGraphBuilder.page(route: String, content: @Composable () -> Unit) =
    composable(route) { Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { content() } }

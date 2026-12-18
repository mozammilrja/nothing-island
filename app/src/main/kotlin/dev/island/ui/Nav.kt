package dev.island.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.compose.currentBackStackEntryAsState
import dev.island.designsystem.NavTab
import dev.island.designsystem.NothingNavigationBar
import androidx.compose.runtime.LaunchedEffect
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import dev.island.AppViewModel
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
    const val ACCESSIBILITY = "accessibility"
    const val TROUBLESHOOTING = "troubleshooting"
    const val DIAGNOSTICS = "diagnostics"
    const val ABOUT = "about"
    const val LICENSES = "licenses"
    const val RESET = "reset"
    const val BACKUP = "backup"
}

@Composable
fun IslandNavHost(vm: AppViewModel, onboarded: Boolean, deepLink: String?, onDeepLinkHandled: () -> Unit) {
    val nav = rememberNavController()
    LaunchedEffect(deepLink) {
        if (deepLink != null && onboarded) {
            nav.navigate(deepLink) { launchSingleTop = true }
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
            if (route in TAB_ROUTES) NothingNavigationBar(TABS, route) { r ->
                nav.navigate(r) {
                    popUpTo(Routes.DASHBOARD) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            }
        },
    ) { pad ->
    NavHost(nav, startDestination = if (onboarded) Routes.DASHBOARD else Routes.WELCOME,
        modifier = Modifier.padding(bottom = pad.calculateBottomPadding()).consumeWindowInsets(pad)) {
        composable(Routes.WELCOME) { WelcomeScreen(next = { go(Routes.INTRO) }) }
        composable(Routes.INTRO) { IntroScreen(back, next = { go(Routes.COMPATIBILITY) }) }
        composable(Routes.COMPATIBILITY) { CompatibilityScreen(vm, back, next = { go(Routes.PERMISSIONS) }) }
        composable(Routes.PERMISSIONS) { PermissionsScreen(vm, back, go, next = { go(Routes.CALIBRATION) }) }
        composable(Routes.NOTIFICATION_ACCESS) { NotificationAccessScreen(vm, back) }
        composable(Routes.OVERLAY_SETUP) { OverlaySetupScreen(vm, back) }
        composable(Routes.BATTERY_OPTIMIZATION) { BatteryOptimizationScreen(vm, back) }
        composable(Routes.CALIBRATION) {
            CalibrationScreen(vm, back, done = if (onboarded) null else { { finishOnboarding(vm, nav) } })
        }
        composable(Routes.DASHBOARD) { DashboardScreen(vm, go) }
        composable(Routes.ACTIVITIES) { ActivitiesHubScreen(go) }
        composable(Routes.APPEARANCE_HUB) { AppearanceHubScreen(go) }
        composable(Routes.SETTINGS) { SettingsHubScreen(go) }
        composable(Routes.PREVIEW) { PreviewScreen(vm, back) }
        composable(Routes.APPEARANCE) { AppearanceScreen(vm, back) }
        composable(Routes.POSITION) { PositionScreen(vm, back, go) }
        composable(Routes.ANIMATION) { AnimationScreen(vm, back) }
        composable(Routes.GESTURES) { GesturesScreen(vm, back) }
        composable(Routes.NOTIFICATIONS) { NotificationsScreen(vm, back, go) }
        composable(Routes.APPS) { AppsScreen(vm, back) }
        composable(Routes.MUSIC) { MusicScreen(vm, back) }
        composable(Routes.CALLS) { CallsScreen(vm, back) }
        composable(Routes.BATTERY) { BatteryScreen(vm, back) }
        composable(Routes.BLUETOOTH) { BluetoothScreen(vm, back) }
        composable(Routes.TIMER) { TimerScreen(back) }
        composable(Routes.NAVIGATION) { NavigationScreen(vm, back) }
        composable(Routes.LIVE) { LiveActivitiesScreen(vm, back, go) }
        composable(Routes.SYSTEM) { SystemActivitiesScreen(vm, back) }
        composable(Routes.COUNTDOWNS) { CountdownsScreen(vm, back) }
        composable(Routes.PRIORITY) { PriorityScreen(vm, back) }
        composable(Routes.PRIVACY) { PrivacyScreen(vm, back) }
        composable(Routes.LOCK_SCREEN) { LockScreenSettings(vm, back) }
        composable(Routes.DND) { DndScreen(vm, back) }
        composable(Routes.PERFORMANCE) { PerformanceScreen(vm, back) }
        composable(Routes.ACCESSIBILITY) { AccessibilityScreen(vm, back) }
        composable(Routes.TROUBLESHOOTING) { TroubleshootingScreen(vm, back, go) }
        composable(Routes.DIAGNOSTICS) { DiagnosticsScreen(vm, back) }
        composable(Routes.ABOUT) { AboutScreen(back, go) }
        composable(Routes.LICENSES) { LicensesScreen(back) }
        composable(Routes.RESET) { ResetScreen(vm, back) }
        composable(Routes.BACKUP) { BackupScreen(vm, back) }
    }
    }
}

private val TABS = listOf(
    NavTab(Routes.DASHBOARD, "Home", Icons.Default.Home),
    NavTab(Routes.ACTIVITIES, "Activities", Icons.Default.Bolt),
    NavTab(Routes.APPEARANCE_HUB, "Appearance", Icons.Default.Palette),
    NavTab(Routes.SETTINGS, "Settings", Icons.Default.Settings),
)
private val TAB_ROUTES = TABS.map { it.route }.toSet()

private fun finishOnboarding(vm: AppViewModel, nav: NavHostController) {
    vm.update { it.copy(onboardingDone = true) }
    nav.navigate(Routes.DASHBOARD) { popUpTo(0) { inclusive = true } }
}

package dev.island

import androidx.compose.ui.graphics.toArgb
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.hardware.biometrics.BiometricManager.Authenticators
import android.hardware.biometrics.BiometricPrompt
import android.os.Bundle
import android.os.CancellationSignal
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import android.graphics.drawable.ColorDrawable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint
import dev.island.designsystem.IslandTheme
import dev.island.designsystem.PillButton
import dev.island.fitness.sensors.FitnessTrackerEngine
import dev.island.model.ThemeResolver
import dev.island.ui.IslandNavHost
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var trackerEngine: FitnessTrackerEngine
    private val vm: AppViewModel by viewModels()
    private val unlocked = mutableStateOf(false)
    private var prompting = false
    private val startRoute = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        splash.setKeepOnScreenCondition { vm.settings.value == null }
        enableEdgeToEdge()
        // Navigation restores its own back stack. Only restore a link still waiting for setup or unlock.
        startRoute.value = if (savedInstanceState == null) intent.getStringExtra(EXTRA_ROUTE)
            else savedInstanceState.getString(EXTRA_ROUTE)
        setContent {
            val settings by vm.settings.collectAsStateWithLifecycle()
            val s = settings ?: return@setContent
            val isDark = ThemeResolver.isDark(s.themeMode, isSystemInDarkTheme())
            // Status and navigation bar icons follow the app's theme, not the system's, so they stay readable.
            val view = LocalView.current
            SideEffect {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !isDark
                    isAppearanceLightNavigationBars = !isDark
                }
            }
            IslandTheme(s.themeMode, s.customAccent, largeText = s.largeText) {
                val bg = MaterialTheme.colorScheme.background
                SideEffect { window.setBackgroundDrawable(ColorDrawable(bg.toArgb())) }
                val isUnlocked by unlocked
                Surface(color = MaterialTheme.colorScheme.background, contentColor = MaterialTheme.colorScheme.onBackground) {
                    if (s.appLock && !isUnlocked) LockedScreen {
                        if (SystemStatus.hasDeviceLock(this)) authenticate()
                        else openSettings(SystemStatus.securitySettings())
                    }
                    else IslandNavHost(vm, onboarded = s.onboardingDone, deepLink = startRoute.value) { startRoute.value = null }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra(EXTRA_ROUTE)?.let { startRoute.value = it }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString(EXTRA_ROUTE, startRoute.value)
        super.onSaveInstanceState(outState)
    }

    override fun onResume() {
        super.onResume()
        vm.refreshStatus()
        trackerEngine.startMonitoring()
        dev.island.widgets.WidgetUpdater.syncWeatherOnForeground(this)
        if (vm.settings.value?.appLock == true && !unlocked.value && SystemStatus.hasDeviceLock(this)) authenticate()
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) unlocked.value = false
    }

    /** System biometric / device-credential prompt; the app never draws its own security UI. */
    private fun authenticate() {
        if (prompting) return
        prompting = true
        val prompt = BiometricPrompt.Builder(this)
            .setTitle("Unlock Nothing Island")
            .setAllowedAuthenticators(Authenticators.BIOMETRIC_WEAK or Authenticators.DEVICE_CREDENTIAL)
            .build()
        prompt.authenticate(CancellationSignal(), mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                prompting = false
                unlocked.value = true
                vm.runtime.showAuthenticated()
            }
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                prompting = false
                // Cancelling is not a failure; lockout and unavailable hardware are reported as the system worded them.
                if (errorCode != BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED && errorCode != BiometricPrompt.BIOMETRIC_ERROR_CANCELED) {
                    vm.runtime.showAuthenticationError(errString?.toString().orEmpty())
                }
            }
        })
    }

    companion object {
        const val EXTRA_ROUTE = "route"
        const val ROUTE_TIMER = "timer"
        const val ROUTE_FITNESS = "fitness"
        const val ROUTE_TROUBLESHOOTING = "troubleshooting"

        fun intent(c: Context, route: String) = Intent(c, MainActivity::class.java)
            .putExtra(EXTRA_ROUTE, route).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)

        fun pendingIntent(c: Context, route: String): PendingIntent = PendingIntent.getActivity(
            c, route.hashCode(), intent(c, route), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}

@Composable
private fun LockedScreen(onUnlock: () -> Unit) {
    val hasDeviceLock = SystemStatus.hasDeviceLock(androidx.compose.ui.platform.LocalContext.current)
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Text("LOCKED", style = MaterialTheme.typography.displayLarge)
            PillButton(if (hasDeviceLock) "Unlock" else "Set up screen lock", primary = true, onClick = onUnlock)
        }
    }
}

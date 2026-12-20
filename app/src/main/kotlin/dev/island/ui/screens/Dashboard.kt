package dev.island.ui.screens

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.NotificationCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.island.AppViewModel
import dev.island.IslandAccessibilityService
import dev.island.R
import dev.island.designsystem.Gap
import dev.island.designsystem.InfoRow
import dev.island.designsystem.IslandScreen
import dev.island.designsystem.NavRow
import dev.island.designsystem.PillButton
import dev.island.designsystem.RowCard
import dev.island.designsystem.StatusRow
import dev.island.designsystem.SwitchRow
import dev.island.designsystem.section
import dev.island.integrations.NotificationProvider
import dev.island.model.IslandMode
import dev.island.overlay.CutoutGeometry
import dev.island.overlay.IslandRenderer
import dev.island.ui.Routes
import kotlinx.coroutines.delay

@Composable
fun DashboardScreen(vm: AppViewModel, go: (String) -> Unit) {
    val s = vm.settingsOrNull() ?: return
    val st by vm.status.collectAsStateWithLifecycle()
    val state by vm.runtime.state.collectAsStateWithLifecycle()
    PollWhileResumed(3000) { vm.refreshStatus() }
    IslandScreen("Island", onBack = null) {
        item {
            val (title, detail, ok) = when {
                !st.accessibility -> Triple("Overlay is off", "Turn on the accessibility service to show the island", false)
                !st.overlayRunning -> Triple("Overlay disconnected", "Turn the accessibility service off and on to reconnect", false)
                !st.notificationAccess -> Triple("Notification access is off", "Music, calls and alerts won't appear", false)
                !st.notificationListenerConnected -> Triple("Notification listener disconnected", "Reconnect to receive music, calls and alerts", false)
                !s.enabled -> Triple("Paused", "The island is switched off", false)
                else -> Triple("Running", "Showing: ${state.mode.name.lowercase().replace('_', ' ')}" + (state.hideReason.takeIf { it.name != "NONE" }?.let { " · hidden (${it.name.lowercase().replace('_', ' ')})" } ?: ""), true)
            }
            StatusRow(title, ok, detail, "Fix") { go(Routes.TROUBLESHOOTING) }
        }
        // Settings that silently stop every notification: say so here instead of leaving the island quiet.
        if (!s.notificationsEnabled) item {
            StatusRow("Notifications are off", false, "New messages won't appear in the island", "Fix") { go(Routes.NOTIFICATIONS) }
        }
        item { SwitchRow("Island", s.enabled, { v -> vm.update { it.copy(enabled = v) } }, "Show the island around the camera") }
        item { NavRow("Live preview & tests", "See the current state and try alerts", Icons.Default.Visibility) { go(Routes.PREVIEW) } }
        if (state.stack.isNotEmpty()) {
            section("Live now", "Activities the island is tracking, most important first")
            state.stack.forEach { a ->
                item(key = "live-${a.id}") { InfoRow(a.title.ifBlank { a.appName }, a.appName.ifBlank { a.type.name.lowercase().replace('_', ' ') }) }
            }
        }
        section("Quick access")
        item { NavRow("Timer & stopwatch", null, Icons.Default.Timer) { go(Routes.TIMER) } }
        item { NavRow("Troubleshooting", null, Icons.Default.Build) { go(Routes.TROUBLESHOOTING) } }
    }
}

/** Tab: every kind of activity the island can show, plus how they rank. */
@Composable
fun ActivitiesHubScreen(go: (String) -> Unit) {
    IslandScreen("Activities", onBack = null) {
        section("Communication")
        item { NavRow("Notifications", "Previews, quick reply, filters", Icons.AutoMirrored.Filled.Message) { go(Routes.NOTIFICATIONS) } }
        item { NavRow("Calls", "Incoming, ongoing and missed", Icons.Default.Call) { go(Routes.CALLS) } }
        section("Media & devices")
        item { NavRow("Music", "Artwork, controls, waveform", Icons.Default.MusicNote) { go(Routes.MUSIC) } }
        item { NavRow("Bluetooth", "Accessories and battery", Icons.Default.Headphones) { go(Routes.BLUETOOTH) } }
        item { NavRow("Battery & charging", null, Icons.Default.BatteryChargingFull) { go(Routes.BATTERY) } }
        section("Live activities")
        item { NavRow("Timer & stopwatch", null, Icons.Default.Timer) { go(Routes.TIMER) } }
        item { NavRow("Navigation", "Maps and other navigation apps", Icons.Default.Navigation) { go(Routes.NAVIGATION) } }
        item { NavRow("Live updates", "Deliveries, rides, downloads, countdowns", Icons.Default.Bolt) { go(Routes.LIVE) } }
        item { NavRow("System events", "Ringer, flashlight, network, recording", Icons.Default.Tune) { go(Routes.SYSTEM) } }
        section("When several are active")
        item { NavRow("Priority", "Which activity wins", Icons.Default.Sort) { go(Routes.PRIORITY) } }
    }
}

/** How the island and the app look and move (opened from Settings). */
@Composable
fun AppearanceHubScreen(go: (String) -> Unit, back: () -> Unit) {
    IslandScreen("Appearance", back) {
        section("Look")
        item { NavRow("Theme & colours", "App theme, island cards, accent", Icons.Default.Palette) { go(Routes.APPEARANCE) } }
        item { NavRow("Position & size", null, Icons.Default.CropFree) { go(Routes.POSITION) } }
        item { NavRow("Camera calibration", null, Icons.Default.CenterFocusStrong) { go(Routes.CALIBRATION) } }
        section("Feel")
        item { NavRow("Animation", "Speed, bounce, reduced motion", Icons.Default.Animation) { go(Routes.ANIMATION) } }
        item { NavRow("Gestures & haptics", null, Icons.Default.TouchApp) { go(Routes.GESTURES) } }
        item { NavRow("Live preview", null, Icons.Default.Visibility) { go(Routes.PREVIEW) } }
    }
}

/** Tab: appearance, privacy, behaviour, help and about. */
@Composable
fun SettingsHubScreen(go: (String) -> Unit) {
    IslandScreen("Settings", onBack = null) {
        section("Appearance")
        item { NavRow("Appearance", "Theme, position, calibration, animation, preview", Icons.Default.Palette) { go(Routes.APPEARANCE_HUB) } }
        section("Privacy & behaviour")
        item { NavRow("Privacy", null, Icons.Default.Shield) { go(Routes.PRIVACY) } }
        item { NavRow("Lock screen", null, Icons.Default.Lock) { go(Routes.LOCK_SCREEN) } }
        item { NavRow("Do Not Disturb", null, Icons.Default.DoNotDisturbOn) { go(Routes.DND) } }
        item { NavRow("Accessibility", null, Icons.Default.Accessibility) { go(Routes.ACCESSIBILITY) } }
        item { NavRow("Behaviour", null, Icons.Default.Tune) { go(Routes.PERFORMANCE) } }
        section("Help")
        item { NavRow("Setup & permissions", null, Icons.Default.Checklist) { go(Routes.PERMISSIONS) } }
        item { NavRow("Troubleshooting", null, Icons.Default.Build) { go(Routes.TROUBLESHOOTING) } }
        section("App")
        item { NavRow("About", null, Icons.Default.Info) { go(Routes.ABOUT) } }
        item { NavRow("Backup & restore", "Export or import settings", Icons.Default.SaveAlt) { go(Routes.BACKUP) } }
        item { NavRow("Reset", null, Icons.Default.RestartAlt) { go(Routes.RESET) } }
    }
}

@Composable
fun PreviewScreen(vm: AppViewModel, back: () -> Unit) {
    val context = LocalContext.current
    val s = vm.settingsOrNull() ?: return
    val state by vm.runtime.state.collectAsStateWithLifecycle()
    val density = LocalDensity.current
    IslandScreen("Live preview", back) {
        section("Current island", "Mirrors what is on screen now. Gestures here work like on the real island.")
        item {
            BoxWithConstraints(Modifier.fillMaxWidth().height(300.dp).clip(RoundedCornerShape(28.dp)).background(Color(0xFF2A2A2A))) {
                val images = vm.images
                val wPx = constraints.maxWidth
                val hPx = constraints.maxHeight
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx -> IslandRenderer(ctx, images).apply {
                        screenSpace = false
                        listener = object : IslandRenderer.Listener {
                            override fun onWindow(screenRect: android.graphics.Rect, touchable: Boolean) {}
                            override fun onGesture(gesture: dev.island.model.Gesture, target: dev.island.model.IslandActivity?, zone: String?) {
                                val fx = vm.runtime.onGesture(gesture, target, zone)
                                val service = IslandAccessibilityService.instance
                                if (service != null) service.perform(fx)
                                else if (fx is dev.island.HostEffect.Launch) runCatching { fx.intent.send() }
                            }
                        }
                    } },
                    update = { v ->
                        val real = IslandAccessibilityService.instance?.detectedGeometry()
                        val r = real?.r ?: with(density) { 12.dp.toPx() }
                        v.geometry = CutoutGeometry(wPx / 2f, r + with(density) { 18.dp.toPx() }, r, wPx, hPx, real != null)
                        v.config = vm.runtime.renderConfig(s)
                        val shown = if (state.mode == IslandMode.HIDDEN) state.copy(mode = if (state.primary != null) IslandMode.COMPACT else IslandMode.IDLE) else state
                        v.render(shown)
                    },
                )
            }
        }
        item { InfoRow("Mode", state.mode.name.lowercase()) }
        if (state.hideReason.name != "NONE") item { InfoRow("Hidden on phone because", state.hideReason.name.lowercase().replace('_', ' ')) }
        item { InfoRow("Activities", (listOfNotNull(state.primary, state.secondary) + state.stack).distinctBy { it.id }.size.toString()) }
        section("Try it", "These trigger real events through the same path as the system ones.")
        item {
            RowCard {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PillButton("Notification", onClick = { postTestNotification(context) })
                    PillButton("Charging", onClick = { vm.runtime.battery.preview() })
                    PillButton("Earbuds", onClick = { vm.runtime.bluetooth.preview() })
                    PillButton("Silent mode", onClick = { vm.runtime.system.previewRinger() })
                }
            }
        }
        item { Gap(8.dp) }
        item {
            Text(
                "Music, calls, navigation and timers appear when a real app is playing, calling, navigating or timing.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Posts a real notification from this app so the user can see how alerts look. */
private fun postTestNotification(c: Context) {
    val nm = c.getSystemService(NotificationManager::class.java)
    nm.createNotificationChannel(NotificationChannel(NotificationProvider.TEST_CHANNEL, "Test alerts", NotificationManager.IMPORTANCE_DEFAULT))
    val n = NotificationCompat.Builder(c, NotificationProvider.TEST_CHANNEL)
        .setSmallIcon(R.drawable.ic_splash)
        .setContentTitle("Nothing Island")
        .setContentText("This is how notifications look in the island.")
        .setAutoCancel(true)
        .build()
    runCatching { nm.notify(7001, n) }
}


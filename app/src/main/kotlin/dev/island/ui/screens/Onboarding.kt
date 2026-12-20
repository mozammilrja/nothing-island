package dev.island.ui.screens

import androidx.compose.runtime.remember
import androidx.compose.runtime.DisposableEffect
import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.island.AppViewModel
import dev.island.IslandAccessibilityService
import dev.island.SystemStatus
import dev.island.designsystem.DotField
import dev.island.designsystem.Gap
import dev.island.designsystem.InfoRow
import dev.island.designsystem.IslandColors
import dev.island.designsystem.IslandScreen
import dev.island.designsystem.NavRow
import dev.island.designsystem.PillButton
import dev.island.designsystem.RowCard
import dev.island.designsystem.StatusRow
import dev.island.designsystem.SwitchRow
import dev.island.designsystem.section
import dev.island.model.WidgetCategory
import dev.island.openSettings
import dev.island.ui.Routes
import dev.island.widgets.WidgetUpdater
import kotlinx.coroutines.delay

@Composable
fun WelcomeScreen(next: () -> Unit) {
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        DotField(Modifier.fillMaxSize(), highlight = 0.6f)
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().padding(28.dp),
            verticalArrangement = Arrangement.Bottom,
        ) {
            Box(Modifier.width(132.dp).height(38.dp).clip(RoundedCornerShape(50)).background(Color.Black).border(1.dp, Color(0xFF3A3A3A), RoundedCornerShape(50)), contentAlignment = Alignment.CenterEnd) {
                Box(Modifier.padding(end = 12.dp).width(10.dp).height(10.dp).clip(RoundedCornerShape(50)).background(IslandColors.Red))
            }
            Gap(28.dp)
            Text("NOTHING\nISLAND", style = MaterialTheme.typography.displayLarge)
            Gap(12.dp)
            Text(
                "Live activities, music, calls and alerts around your front camera. Independent app; not affiliated with Nothing Technology.",
                style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Gap(28.dp)
            PillButton("Get started", primary = true, onClick = next, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
fun IntroScreen(back: () -> Unit, next: () -> Unit) {
    IslandScreen("What it does", back) {
        section("The island")
        item { InfoText("A black pill sits over the camera hole. It grows to show what is happening, and shrinks back when it's done.") }
        section("Features")
        val features = listOf(
            "Music" to "Artwork, waveform, progress and controls from any media app.",
            "Calls" to "Incoming and ongoing calls with answer, decline and hang-up.",
            "Timers" to "Its own timers and stopwatch, plus timers from Clock apps.",
            "Notifications" to "Short previews with actions and quick reply.",
            "Live activities" to "Android Live Updates, navigation, downloads, meetings and countdowns.",
            "System" to "Charging, earbuds, silent mode, flashlight, recording and more.",
        )
        features.forEach { (t, d) -> item(key = t) { InfoTile(t, d) } }
        section("Gestures", "Tap to open, long-press to expand, swipe sideways to switch, swipe up to dismiss. All configurable.")
        item { Gap(16.dp); PillButton("Continue", primary = true, onClick = next, modifier = Modifier.fillMaxWidth()) }
    }
}

@Composable
fun CompatibilityScreen(vm: AppViewModel, back: () -> Unit, next: () -> Unit) {
    val context = LocalContext.current
    val wm = context.getSystemService(android.view.WindowManager::class.java)
    val cutout = wm.maximumWindowMetrics.windowInsets.displayCutout
    val hole = cutout?.boundingRectTop?.takeIf { !it.isEmpty }
    IslandScreen("Compatibility", back) {
        section("This device")
        item { InfoRow("Model", "${Build.MANUFACTURER} ${Build.MODEL}") }
        item { InfoRow("Android", "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})") }
        item { StatusRow("Android 12 or newer", Build.VERSION.SDK_INT >= 31) }
        item {
            StatusRow(
                "Camera cutout detected", hole != null,
                if (hole != null) "Centre ${hole.centerX()}, ${hole.centerY()} · ${hole.width()}×${hole.height()} px"
                else "No cutout reported. The island will be centred at the top; you can calibrate it.",
            )
        }
        item { StatusRow("Nothing phone", Build.MANUFACTURER.equals("Nothing", true), "Works on other phones too; tuned for Nothing OS.") }
        section("What Android allows")
        item { InfoText("Android has no public Dynamic Island API. The island is drawn by an accessibility overlay, and content comes from notifications and media sessions that apps publish. Some things, like reading other apps' private state, are not possible and are not faked.") }
        item { Gap(16.dp); PillButton("Continue", primary = true, onClick = next, modifier = Modifier.fillMaxWidth()) }
    }
}

@Composable
fun PermissionsScreen(vm: AppViewModel, back: () -> Unit, go: (String) -> Unit, next: () -> Unit) {
    val st by vm.status.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        vm.onPermissionsChanged()
        if (result[Manifest.permission.ACTIVITY_RECOGNITION] == true) WidgetUpdater.updateFitnessDisplay(context)
        if (result[Manifest.permission.READ_CALENDAR] == true) WidgetUpdater.updateCategory(context, WidgetCategory.CALENDAR)
    }
    PollWhileResumed(1500) { vm.refreshStatus() }
    IslandScreen("Permissions", back) {
        section("Required")
        item { StatusRow("Island overlay", st.accessibility, "Accessibility service that draws the island", "Set up") { go(Routes.OVERLAY_SETUP) } }
        item { StatusRow("Notification access", st.notificationAccess, "Music, calls, timers, live updates and alerts", "Set up") { go(Routes.NOTIFICATION_ACCESS) } }
        section("Recommended")
        item { StatusRow("Run in background", st.batteryUnrestricted, "Keeps the island alive", "Set up") { go(Routes.BATTERY_OPTIMIZATION) } }
        item {
            StatusRow("Island notifications", st.postNotifications, "Timer alarms", "Allow") {
                if (Build.VERSION.SDK_INT >= 33 && !st.postNotifications) {
                    request.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
                } else {
                    context.openSettings(
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                    )
                }
            }
        }
        section("Optional", "Each one only turns on the feature named.")
        item {
            StatusRow("Physical activity", st.physicalActivity, "Step counts in Fitness and home screen widgets", "Allow") {
                request.launch(arrayOf(Manifest.permission.ACTIVITY_RECOGNITION))
            }
        }
        item {
            StatusRow("Bluetooth", st.bluetooth, "Earbud connect, disconnect and battery", "Allow") {
                request.launch(arrayOf(Manifest.permission.BLUETOOTH_CONNECT))
            }
        }
        item {
            StatusRow("Phone", st.phone && st.answerCalls, "Call state, missed calls, answer and end calls", "Allow") {
                request.launch(arrayOf(Manifest.permission.READ_PHONE_STATE, Manifest.permission.ANSWER_PHONE_CALLS))
            }
        }
        item {
            StatusRow("Calendar", st.calendar, "Upcoming meetings", "Allow") {
                request.launch(arrayOf(Manifest.permission.READ_CALENDAR))
            }
        }
        item {
            NavRow("App info", "Manage permissions if Android no longer asks") {
                context.openSettings(SystemStatus.appDetails(context))
            }
        }
        item {
            Gap(16.dp)
            PillButton(if (st.essentialsReady) "Continue" else "Continue without all", primary = st.essentialsReady, onClick = next, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
fun NotificationAccessScreen(vm: AppViewModel, back: () -> Unit) {
    val context = LocalContext.current
    val st by vm.status.collectAsStateWithLifecycle()
    PollWhileResumed(1000) { vm.refreshStatus() }
    IslandScreen("Notification access", back) {
        item { StatusRow("Notification access", st.notificationAccess, if (st.notificationAccess) "Granted" else "Not granted") }
        section("Why")
        item { InfoText("Music, calls, Clock timers, navigation, Live Updates and notification previews all come from notifications and media sessions. Android only shares these with apps that have notification access.") }
        section("Privacy")
        item { InfoText("Notification text is used in memory to draw the island and is never stored, logged or sent anywhere. Nothing Island has no servers and no analytics.") }
        item {
            Gap(16.dp)
            PillButton(
                if (st.notificationAccess) "Open settings" else "Grant access", primary = !st.notificationAccess,
                onClick = { context.openSettings(SystemStatus.notificationAccessSettings(context), android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) },
                modifier = Modifier.fillMaxWidth(),
            )
            if (!st.notificationAccess) Text(
                "If the switch is greyed out, open App info › ⋮ › Allow restricted settings first.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 10.dp),
            )
        }
    }
}

@Composable
fun OverlaySetupScreen(vm: AppViewModel, back: () -> Unit) {
    val context = LocalContext.current
    val st by vm.status.collectAsStateWithLifecycle()
    PollWhileResumed(1000) { vm.refreshStatus() }
    IslandScreen("Island overlay", back) {
        item { StatusRow("Accessibility service", st.accessibility, if (st.overlayRunning) "Running" else "Not running") }
        section("Why accessibility")
        item {
            InfoText(
                "Normal app overlays are drawn under the status bar, so taps on the camera area would open the notification shade. " +
                    "An accessibility overlay is the only public way to sit above it. Nothing Island uses the service only to draw the island and to see " +
                    "whether the status bar, shade or a fullscreen app is showing. It never reads screen text or performs actions for you."
            )
        }
        item {
            Gap(16.dp)
            PillButton(
                if (st.accessibility) "Open settings" else "Turn on", primary = !st.accessibility,
                onClick = { context.openSettings(SystemStatus.accessibilityDetails(context), SystemStatus.accessibilitySettings()) },
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                "Find \"Nothing Island\" under Downloaded apps and turn it on. If it is greyed out, allow restricted settings in App info first.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 10.dp),
            )
        }
    }
}

@Composable
fun BatteryOptimizationScreen(vm: AppViewModel, back: () -> Unit) {
    val context = LocalContext.current
    val st by vm.status.collectAsStateWithLifecycle()
    PollWhileResumed(1000) { vm.refreshStatus() }
    IslandScreen("Background", back) {
        item { StatusRow("Unrestricted battery use", st.batteryUnrestricted) }
        section("Why")
        item { InfoText("Some phones stop background services to save battery. Allowing unrestricted use keeps the island and timers reliable. The island itself idles at near-zero CPU when nothing is animating.") }
        item {
            Gap(16.dp)
            PillButton("Allow", primary = !st.batteryUnrestricted, enabled = !st.batteryUnrestricted, onClick = {
                context.openSettings(SystemStatus.batteryOptimizationRequest(context))
            }, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
fun CalibrationScreen(vm: AppViewModel, back: () -> Unit, done: (() -> Unit)?) {
    val s = vm.settingsOrNull() ?: return
    val detected = IslandAccessibilityService.instance?.detectedGeometry()
    // The outline here is only a calibration aid: put the user's own Appearance setting back when leaving.
    val userOutline = remember { s.outline }
    DisposableEffect(Unit) { onDispose { vm.update { it.copy(outline = userOutline) } } }
    IslandScreen("Calibration", back) {
        section("Detected cutout", "Read from Android's display cutout. Adjust if the island doesn't sit evenly around the camera.")
        item {
            if (detected != null) InfoRow("Camera", "x ${detected.cx.toInt()} · y ${detected.cy.toInt()} · r ${detected.r.toInt()} px")
            else StatusRow("Island overlay is off", false, "Turn it on to see the island while calibrating")
        }
        item { SwitchRow("Show outline while calibrating", s.outline, { v -> vm.update { it.copy(outline = v) } }) }
        section("Fine-tune")
        item { dev.island.designsystem.IntSliderRow("Horizontal offset", s.offsetX, -40..40, { v -> vm.update { it.copy(offsetX = v) } }, " px") }
        item { dev.island.designsystem.IntSliderRow("Vertical offset", s.offsetY, -40..40, { v -> vm.update { it.copy(offsetY = v) } }, " px") }
        section("Manual cutout", "Only needed if Android reports no cutout or a wrong one.")
        item { SwitchRow("Automatic", s.autoCalibrate, { v -> vm.update { it.copy(autoCalibrate = v, manualCenterX = detected?.cx?.toInt() ?: it.manualCenterX, manualCenterY = detected?.cy?.toInt() ?: it.manualCenterY, manualRadius = detected?.r?.toInt() ?: it.manualRadius) } }) }
        if (!s.autoCalibrate) {
            val w = detected?.screenW ?: 1080
            item { dev.island.designsystem.IntSliderRow("Centre X", s.manualCenterX, 0..w, { v -> vm.update { it.copy(manualCenterX = v) } }, " px") }
            item { dev.island.designsystem.IntSliderRow("Centre Y", s.manualCenterY, 0..200, { v -> vm.update { it.copy(manualCenterY = v) } }, " px") }
            item { dev.island.designsystem.IntSliderRow("Radius", s.manualRadius, 8..80, { v -> vm.update { it.copy(manualRadius = v) } }, " px") }
        }
        item {
            Gap(16.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillButton("Reset", onClick = { vm.update { it.copy(offsetX = 0, offsetY = 0, autoCalibrate = true) } })
                if (done != null) PillButton("Finish", primary = true, onClick = done, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
internal fun InfoText(text: String) {
    RowCard { Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
}

@Composable
internal fun InfoTile(title: String, text: String) {
    RowCard {
        Column {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Start)
        }
    }
}

@Composable
internal fun AppViewModel.settingsOrNull(): dev.island.model.IslandSettings? {
    val s by settings.collectAsStateWithLifecycle()
    return s
}

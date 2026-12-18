package dev.island.ui.screens

import android.os.Debug
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.content.ComponentName
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.island.AppViewModel
import dev.island.IslandNotificationListener
import dev.island.SystemStatus
import dev.island.Updater
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import dev.island.designsystem.Gap
import dev.island.designsystem.InfoRow
import dev.island.designsystem.IslandScreen
import dev.island.designsystem.NavRow
import dev.island.designsystem.PillButton
import dev.island.designsystem.RowCard
import dev.island.designsystem.StatusRow
import dev.island.designsystem.SwitchRow
import dev.island.designsystem.IntSliderRow
import dev.island.designsystem.section
import dev.island.openSettings
import dev.island.ui.Routes
import kotlinx.coroutines.delay
import java.text.DateFormat
import java.util.Date

@Composable
fun PerformanceScreen(vm: AppViewModel, back: () -> Unit) {
    val s = vm.settingsOrNull() ?: return
    IslandScreen("Behaviour", back) {
        item { SwitchRow("Save power when battery saver is on", s.lowPowerAnimations, { v -> vm.update { it.copy(lowPowerAnimations = v) } }, "30 fps and no bounce") }
        item {
            IntSliderRow("Animation frame cap", s.maxAnimationFps, 0..120, { v -> vm.update { it.copy(maxAnimationFps = (v / 30) * 30) } },
                subtitle = if (s.maxAnimationFps == 0) "0 = match the display" else null)
        }
        item { SwitchRow("Unlock animation", s.unlockAnimation, { v -> vm.update { it.copy(unlockAnimation = v) } }, "A padlock opens on the island when you unlock the phone") }
        item { SwitchRow("Hide when the shade is open", s.hideInShade, { v -> vm.update { it.copy(hideInShade = v) } }, "Off: the island stays on top of the notification shade, like on iPhone") }
        item { SwitchRow("Alerts over fullscreen apps", s.alertsOverFullscreen, { v -> vm.update { it.copy(alertsOverFullscreen = v) } }, "Calls and alerts still appear over videos and games") }
    }
}

@Composable
fun AboutScreen(vm: AppViewModel, back: () -> Unit, go: (String) -> Unit) {
    val context = LocalContext.current
    val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
    val settings by vm.settings.collectAsStateWithLifecycle()
    val update by Updater.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { if (update is Updater.State.Idle || update is Updater.State.UpToDate) Updater.check(context) }
    IslandScreen("About", back) {
        item { InfoRow("Version", version ?: "?") }
        section("Updates")
        item {
            val u = update
            val (title, detail) = when (u) {
                is Updater.State.Available -> "Build ${u.release.build} is available" to u.release.name
                is Updater.State.Downloading -> "Downloading build ${u.release.build}" to "${u.percent}%"
                is Updater.State.Installing -> "Installing build ${u.release.build}" to "The app restarts when it's done"
                is Updater.State.Failed -> "Update problem" to u.reason
                Updater.State.Checking -> "Checking GitHub…" to null
                Updater.State.UpToDate -> "Up to date" to "You have the newest build"
                Updater.State.Idle -> "Updates" to null
            }
            val action: Pair<String, () -> Unit>? = when {
                u is Updater.State.Available && !Updater.canInstall(context) ->
                    "Allow" to { context.startActivity(Updater.installPermissionIntent(context)) }
                u is Updater.State.Available -> "Update" to { scope.launch { Updater.downloadAndInstall(context, u.release) }; Unit }
                u is Updater.State.Downloading || u is Updater.State.Installing || u is Updater.State.Checking -> null
                else -> "Check" to { scope.launch { Updater.check(context) }; Unit }
            }
            StatusRow(title, ok = u !is Updater.State.Failed, detail = detail, actionLabel = action?.first, onAction = action?.second)
        }
        item {
            SwitchRow("Update automatically", settings?.autoUpdate ?: true, { on -> vm.update { it.copy(autoUpdate = on) } },
                subtitle = "Checks GitHub every few hours and installs new builds")
        }
        section("Disclaimer")
        item { InfoText("Nothing Island is an independent app. It is not made by, affiliated with or endorsed by Nothing Technology Limited or Apple Inc. \"Nothing\" and \"Dynamic Island\" are trademarks of their owners.") }
        section("How it works")
        item { InfoText("Uses only public Android APIs: an accessibility overlay to draw, notifications and media sessions for content, and system broadcasts for battery, Bluetooth and ringer. No root, no hidden APIs, no accounts or analytics. The only network use is downloading album art from the address the music app provides (only while album art is on) and checking the project's GitHub releases for new builds (only while updates are on).") }
        item { NavRow("Open-source licenses") { go(Routes.LICENSES) } }
    }
}

@Composable
fun LicensesScreen(back: () -> Unit) {
    val context = LocalContext.current
    val ofl = remember { runCatching { context.assets.open("OFL-Doto.txt").bufferedReader().readText() }.getOrDefault("") }
    val libs = listOf(
        "AndroidX (Core, Activity, Compose, Material 3, Navigation, Lifecycle, Room, DataStore, WorkManager, Hilt)" to "Apache License 2.0",
        "Dagger / Hilt" to "Apache License 2.0",
        "Kotlin, kotlinx.coroutines, kotlinx.serialization" to "Apache License 2.0",
        "Doto typeface by Óliver Lalan" to "SIL Open Font License 1.1",
    )
    IslandScreen("Licenses", back) {
        libs.forEach { (n, l) -> item(key = n) { InfoTile(n, l) } }
        section("Doto — SIL Open Font License")
        item { RowCard { Text(ofl, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace) } }
    }
}

@Composable
fun ResetScreen(vm: AppViewModel, back: () -> Unit) {
    var confirm by remember { mutableStateOf<String?>(null) }
    IslandScreen("Reset", back) {
        section("Reset")
        item { NavRow("Reset all settings", "Appearance, gestures, filters, priority…") { confirm = "settings" } }
        item { NavRow("Clear app rules", "Allow and block lists") { confirm = "rules" } }
        item { NavRow("Clear event log") { confirm = "diag" } }
    }
    confirm?.let { what ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text("Are you sure?") },
            text = { Text("This can't be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    when (what) { "settings" -> vm.reset(); "rules" -> vm.clearRules(); else -> vm.clearDiagnostics() }
                    confirm = null
                }) { Text("Reset") }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Cancel") } },
        )
    }
}


@Composable
fun BackupScreen(vm: AppViewModel, back: () -> Unit) {
    var message by remember { mutableStateOf<String?>(null) }
    val exporter = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/json"),
    ) { uri -> if (uri != null) vm.exportSettings(uri) { err -> message = err ?: "Settings exported" } }
    val importer = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
    ) { uri -> if (uri != null) vm.importSettings(uri) { err -> message = err ?: "Settings imported" } }
    IslandScreen("Backup", back) {
        section("Settings file", "Appearance, gestures, activities, priority and privacy choices. " +
            "Messages, app rules and diagnostics are not included. The file stays wherever you save it.")
        item { NavRow("Export settings", "Save a .json file") { exporter.launch("nothing-island-settings.json") } }
        item { NavRow("Import settings", "Replace current settings with a saved file") { importer.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) } }
        message?.let { m -> item { Gap(8.dp); StatusRow(m, ok = m.startsWith("Settings ")) } }
    }
}

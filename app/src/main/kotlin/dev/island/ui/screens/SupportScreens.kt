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
    var tick by remember { mutableLongStateOf(0L) }
    PollWhileResumed(2000) { tick++ }
    val mem = remember(tick) { Debug.MemoryInfo().also { Debug.getMemoryInfo(it) } }
    val (posted, dropped) = remember(tick) { vm.runtime.counters() }
    val up = remember(tick) { vm.runtime.startedAt.takeIf { it > 0 }?.let { (SystemClock.elapsedRealtime() - it) / 60_000 } }
    IslandScreen("Performance", back) {
        section("Settings")
        item { SwitchRow("Save power when battery saver is on", s.lowPowerAnimations, { v -> vm.update { it.copy(lowPowerAnimations = v) } }, "30 fps and no bounce") }
        item {
            IntSliderRow("Animation frame cap", s.maxAnimationFps, 0..120, { v -> vm.update { it.copy(maxAnimationFps = (v / 30) * 30) } },
                subtitle = if (s.maxAnimationFps == 0) "0 = match the display" else null)
        }
        item { SwitchRow("Unlock animation", s.unlockAnimation, { v -> vm.update { it.copy(unlockAnimation = v) } }, "A padlock opens on the island when you unlock the phone") }
        item { SwitchRow("Hide when the shade is open", s.hideInShade, { v -> vm.update { it.copy(hideInShade = v) } }, "Off: the island stays on top of the notification shade, like on iPhone") }
        item { SwitchRow("Alerts over fullscreen apps", s.alertsOverFullscreen, { v -> vm.update { it.copy(alertsOverFullscreen = v) } }, "Calls and alerts still appear over videos and games") }
        section("Measured now", "Read from this process; updates every 2 seconds.")
        item { InfoRow("Memory (PSS)", "${mem.totalPss / 1024} MB") }
        item { InfoRow("Island running for", up?.let { "$it min" } ?: "not running") }
        item { InfoRow("Events shown / dropped", "$posted / $dropped") }
        item { InfoRow("State updates", vm.runtime.stateUpdates.toString()) }
        item { InfoText("The island only redraws while something animates (music waveform, timers, transitions). Static states cost no CPU.") }
    }
}

@Composable
fun DiagnosticsScreen(vm: AppViewModel, back: () -> Unit) {
    val events by vm.diagnostics.collectAsStateWithLifecycle()
    val env = vm.runtime.environment()
    val fmt = remember { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.MEDIUM) }
    IslandScreen("Diagnostics", back) {
        section("Environment")
        item { InfoRow("Screen on / locked", "${env.screenOn} / ${env.locked}") }
        item { InfoRow("Status bar / shade", "${env.statusBarVisible} / ${env.shadeOpen}") }
        item { InfoRow("Landscape / secure screen", "${env.landscape} / ${env.secureScreen}") }
        item { InfoRow("Error", env.error ?: "none") }
        section("Events", "Content-free log kept on this phone (max 500, pruned after 7 days).")
        if (events.isEmpty()) item { RowCard { Text("No events.") } }
        items(events, key = { it.id }) { e ->
            RowCard {
                Text("${fmt.format(Date(e.time))}  ${e.kind}${if (e.detail.isNotBlank()) " · " + e.detail else ""}", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
            }
        }
        item { Gap(8.dp); PillButton("Clear", onClick = { vm.clearDiagnostics() }) }
    }
}

@Composable
fun AboutScreen(back: () -> Unit, go: (String) -> Unit) {
    val context = LocalContext.current
    val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
    IslandScreen("About", back) {
        item { InfoRow("Version", version ?: "?") }
        section("Disclaimer")
        item { InfoText("Nothing Island is an independent app. It is not made by, affiliated with or endorsed by Nothing Technology Limited or Apple Inc. \"Nothing\" and \"Dynamic Island\" are trademarks of their owners.") }
        section("How it works")
        item { InfoText("Uses only public Android APIs: an accessibility overlay to draw, notifications and media sessions for content, and system broadcasts for battery, Bluetooth and ringer. No root, no hidden APIs, no accounts or analytics. The only network use is downloading album art from the address the music app provides, and only while album art is on.") }
        item { NavRow("Open-source licenses") { go(Routes.LICENSES) } }
        item { NavRow("Reset") { go(Routes.RESET) } }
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
        item { NavRow("Clear diagnostics") { confirm = "diag" } }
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

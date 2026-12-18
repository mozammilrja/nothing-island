package dev.island.ui.screens

import androidx.compose.foundation.layout.Arrangement
import dev.island.designsystem.SearchField
import dev.island.designsystem.SegmentedControl
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.island.AppViewModel
import dev.island.designsystem.IslandScreen
import dev.island.designsystem.RowCard
import dev.island.designsystem.section
import dev.island.model.AppFilterMode
import dev.island.model.PriorityOrder
import java.text.DateFormat
import java.util.Calendar
import java.util.Date
import java.util.TimeZone

@Composable
fun AppsScreen(vm: AppViewModel, back: () -> Unit) {
    val s = vm.settingsOrNull() ?: return
    val apps by vm.apps.collectAsStateWithLifecycle()
    val rules by vm.rules.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { vm.loadApps() }
    val mode = s.appFilterMode
    val allow = mode == AppFilterMode.ALLOWLIST
    val byPkg = rules.associateBy { it.packageName }
    fun picked(pkg: String) = if (allow) byPkg[pkg]?.allowed == true else byPkg[pkg]?.blocked == true
    IslandScreen("Apps", back) {
        item(key = "mode") {
            Column(Modifier.padding(top = 8.dp)) {
                SegmentedControl(
                    listOf("All apps", "Allow list", "Block list"),
                    selected = when (mode) { AppFilterMode.ALL -> 0; AppFilterMode.ALLOWLIST -> 1; AppFilterMode.BLOCKLIST -> 2 },
                    onSelect = { i -> vm.update { it.copy(appFilterMode = listOf(AppFilterMode.ALL, AppFilterMode.ALLOWLIST, AppFilterMode.BLOCKLIST)[i]) } },
                )
                Text(
                    when (mode) {
                        AppFilterMode.ALL -> "Every app can appear in the island. Choose Allow list or Block list to pick apps."
                        AppFilterMode.ALLOWLIST -> "Only the apps you switch on appear in the island. Until you switch one on, every app is allowed."
                        AppFilterMode.BLOCKLIST -> "Apps you switch on never appear in the island."
                    },
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, top = 12.dp, bottom = 8.dp),
                )
            }
        }
        if (mode == AppFilterMode.ALL) return@IslandScreen
        item(key = "search") { SearchField(query, { query = it }, "Search apps") }
        val list = apps
        if (list == null) { item(key = "loading") { RowCard { Text("Loading apps…") } }; return@IslandScreen }
        val shown = list.filter { query.isBlank() || it.label.contains(query, true) }
        val (on, off) = shown.partition { picked(it.packageName) }
        val verb = if (allow) "Allowed" else "Blocked"
        section("$verb · ${on.size}")
        if (on.isEmpty()) item(key = "none") {
            RowCard { Text(if (allow) "No apps picked yet, so every app is allowed." else "No apps blocked.",
                color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        items(on, key = { "on-" + it.packageName }) { app -> AppRuleRow(vm, app, true, allow) }
        section("All apps")
        items(off, key = { "off-" + it.packageName }) { app -> AppRuleRow(vm, app, false, allow) }
    }
}

@Composable
private fun AppRuleRow(vm: AppViewModel, app: dev.island.InstalledApp, checked: Boolean, allow: Boolean) {
    val toggle = { if (allow) vm.setRule(app.packageName, allowed = !checked) else vm.setRule(app.packageName, blocked = !checked) }
    RowCard(onClick = { toggle() }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            AppIcon(app.packageName, Modifier.size(36.dp))
            Text(app.label, style = MaterialTheme.typography.bodyLarge, maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Switch(checked, onCheckedChange = { toggle() })
        }
    }
}

/** The app's launcher icon, loaded off the main thread. */
@Composable
private fun AppIcon(pkg: String, modifier: Modifier) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val bmp by androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, pkg) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                val px = (36 * ctx.resources.displayMetrics.density).toInt()
                ctx.packageManager.getApplicationIcon(pkg).let { d ->
                    android.graphics.Bitmap.createBitmap(px, px, android.graphics.Bitmap.Config.ARGB_8888).also { b ->
                        val c = android.graphics.Canvas(b); d.setBounds(0, 0, px, px); d.draw(c)
                    }
                }.asImageBitmap()
            }.getOrNull()
        }
    }
    val b = bmp
    if (b != null) androidx.compose.foundation.Image(b, contentDescription = null, modifier = modifier)
    else androidx.compose.foundation.layout.Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant, androidx.compose.foundation.shape.CircleShape))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CountdownsScreen(vm: AppViewModel, back: () -> Unit) {
    val list by vm.countdowns.collectAsStateWithLifecycle()
    var adding by remember { mutableStateOf(false) }
    val fmt = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }
    IslandScreen("Countdowns", back, actions = { IconButton(onClick = { adding = true }) { Icon(Icons.Default.Add, "Add countdown") } }) {
        section("Countdowns", "Shown in the island during the last 24 hours before each one.")
        if (list.isEmpty()) item { RowCard { Text("No countdowns. Tap + to add one.", color = MaterialTheme.colorScheme.onSurfaceVariant) } }
        items(list, key = { it.id }) { c ->
            RowCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(c.title)
                        Text(fmt.format(Date(c.targetWall)) + if (c.targetWall < System.currentTimeMillis()) " · passed" else "",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(c.showInIsland, { vm.updateCountdown(c.copy(showInIsland = it)) })
                    IconButton(onClick = { vm.deleteCountdown(c) }) { Icon(Icons.Default.Delete, "Delete ${c.title}") }
                }
            }
        }
    }
    if (adding) AddCountdownDialog(onDismiss = { adding = false }) { t, at -> vm.addCountdown(t, at); adding = false }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddCountdownDialog(onDismiss: () -> Unit, onAdd: (String, Long) -> Unit) {
    var title by remember { mutableStateOf("") }
    var step by remember { mutableStateOf(0) }
    val date = rememberDatePickerState(initialSelectedDateMillis = System.currentTimeMillis())
    val time = rememberTimePickerState(initialHour = 9, initialMinute = 0)
    when (step) {
        0 -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("New countdown") },
            text = { OutlinedTextField(title, { title = it }, placeholder = { Text("Title") }, singleLine = true) },
            confirmButton = { TextButton(enabled = title.isNotBlank(), onClick = { step = 1 }) { Text("Next") } },
            dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        )
        1 -> DatePickerDialog(
            onDismissRequest = onDismiss,
            confirmButton = { TextButton(enabled = date.selectedDateMillis != null, onClick = { step = 2 }) { Text("Next") } },
            dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        ) { DatePicker(date) }
        else -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Time") },
            text = { TimePicker(time) },
            confirmButton = {
                TextButton(onClick = {
                    // The date picker returns UTC midnight; rebuild the local date and time from it.
                    val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = date.selectedDateMillis!! }
                    val local = Calendar.getInstance().apply {
                        clear()
                        set(utc.get(Calendar.YEAR), utc.get(Calendar.MONTH), utc.get(Calendar.DAY_OF_MONTH), time.hour, time.minute)
                    }
                    onAdd(title.trim(), local.timeInMillis)
                }) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        )
    }
}

@Composable
fun PriorityScreen(vm: AppViewModel, back: () -> Unit) {
    val s = vm.settingsOrNull() ?: return
    val order = PriorityOrder.parse(s.priorityOrder).order
    fun move(i: Int, d: Int) {
        val j = i + d
        if (j !in order.indices) return
        val m = order.toMutableList(); val t = m[i]; m[i] = m[j]; m[j] = t
        vm.update { it.copy(priorityOrder = PriorityOrder(m).serialize()) }
    }
    IslandScreen("Priority", back) {
        section("Most important first", "When several things happen at once, the higher one takes the island and the next one shows beside it.")
        order.forEachIndexed { i, p ->
            item(key = p.name) {
                RowCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("${i + 1}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(0.12f))
                        Text(p.label, modifier = Modifier.weight(1f))
                        IconButton(onClick = { move(i, -1) }, enabled = i > 0) { Icon(Icons.Default.KeyboardArrowUp, "Move ${p.label} up") }
                        IconButton(onClick = { move(i, 1) }, enabled = i < order.lastIndex) { Icon(Icons.Default.KeyboardArrowDown, "Move ${p.label} down") }
                    }
                }
            }
        }
        item { TextButton(onClick = { vm.update { it.copy(priorityOrder = PriorityOrder().serialize()) } }) { Text("Restore default order") } }
    }
}


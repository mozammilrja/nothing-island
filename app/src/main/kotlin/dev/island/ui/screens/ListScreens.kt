package dev.island.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
    val allow = s.appFilterMode == AppFilterMode.ALLOWLIST
    IslandScreen("Apps", back) {
        section(
            if (allow) "Allowed apps" else "Blocked apps",
            when (s.appFilterMode) {
                AppFilterMode.ALL -> "Filtering is off; every app is shown. Pick a mode in Notifications to use this list."
                AppFilterMode.ALLOWLIST -> "Only checked apps appear in the island."
                AppFilterMode.BLOCKLIST -> "Checked apps never appear in the island."
            },
        )
        item { OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), placeholder = { Text("Search") }, singleLine = true) }
        val list = apps
        if (list == null) item { RowCard { Text("Loading apps…") } }
        else {
            val byPkg = rules.associateBy { it.packageName }
            items(list.filter { query.isBlank() || it.label.contains(query, true) }, key = { it.packageName }) { app ->
                val r = byPkg[app.packageName]
                val checked = if (allow) r?.allowed == true else r?.blocked == true
                RowCard(onClick = { if (allow) vm.setRule(app.packageName, allowed = !checked) else vm.setRule(app.packageName, blocked = !checked) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(app.label)
                            Text(app.packageName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Checkbox(checked, onCheckedChange = null)
                    }
                }
            }
        }
    }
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


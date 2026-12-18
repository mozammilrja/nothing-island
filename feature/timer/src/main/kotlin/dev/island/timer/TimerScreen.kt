package dev.island.timer

import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.island.data.LapEntity
import dev.island.data.StopwatchEntity
import dev.island.data.TimerEntity
import dev.island.data.TimerState
import dev.island.designsystem.DotMatrix
import dev.island.designsystem.PillButton
import dev.island.designsystem.IslandScreen
import dev.island.designsystem.RowCard
import dev.island.designsystem.section
import dev.island.model.formatDuration
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class TimerViewModel @Inject constructor(private val repo: TimerRepository) : ViewModel() {
    val timers = repo.timersFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val stopwatch = repo.stopwatchFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val laps = repo.lapsFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private fun go(f: suspend TimerRepository.() -> Unit) { viewModelScope.launch { repo.f() } }
    fun create(label: String, ms: Long) = go { create(label, ms) }
    fun toggle(t: TimerEntity) = go { if (t.state == TimerState.RUNNING) pause(t.id) else if (t.state == TimerState.RINGING) stopRinging(t.id) else start(t.id) }
    fun addMinute(t: TimerEntity) = go { addMinute(t.id) }
    fun reset(t: TimerEntity) = go { reset(t.id) }
    fun delete(t: TimerEntity) = go { delete(t.id) }
    fun swToggle() = go { stopwatchToggle() }
    fun swLap() = go { lap() }
    fun swReset() = go { stopwatchReset() }
}

private val PRESETS = listOf(1, 3, 5, 10, 15, 25, 30, 60)

@Composable
fun TimerScreen(onBack: () -> Unit, vm: TimerViewModel = hiltViewModel()) {
    val timers by vm.timers.collectAsStateWithLifecycle()
    val sw by vm.stopwatch.collectAsStateWithLifecycle()
    val laps by vm.laps.collectAsStateWithLifecycle()
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(Unit) { while (true) { now = SystemClock.elapsedRealtime(); delay(100) } }
    var label by remember { mutableStateOf("") }
    var minutes by remember { mutableStateOf("") }

    IslandScreen(title = "Timer & stopwatch", onBack = onBack) {
        section("Stopwatch", "Shows in the island while running or paused.")
        item { StopwatchCard(sw, laps, now, vm) }
        if (laps.isNotEmpty()) items(laps, key = { "lap${it.id}" }) { l ->
            RowCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Lap ${l.number}")
                    Text(formatDuration(l.lapMs), fontFamily = DotMatrix)
                    Text(formatDuration(l.totalMs), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        section("New timer", "Rings with your alarm sound even if Island is closed.")
        item {
            RowCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(label, { label = it }, Modifier.fillMaxWidth(), label = { Text("Label") }, singleLine = true)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(minutes, { minutes = it.filter(Char::isDigit).take(4) }, Modifier.weight(1f), label = { Text("Minutes") }, singleLine = true)
                        PillButton("Start", primary = true, enabled = (minutes.toIntOrNull() ?: 0) > 0, onClick = {
                            vm.create(label, minutes.toLong() * 60_000); minutes = ""; label = ""
                        })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PRESETS.take(4).forEach { m -> PillButton("${m}m", onClick = { vm.create(label, m * 60_000L) }) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PRESETS.drop(4).forEach { m -> PillButton("${m}m", onClick = { vm.create(label, m * 60_000L) }) }
                    }
                }
            }
        }

        section("Timers")
        if (timers.isEmpty()) item { RowCard { Text("No timers yet.", color = MaterialTheme.colorScheme.onSurfaceVariant) } }
        items(timers, key = { "t${it.id}" }) { t -> TimerCard(t, now, vm) }
    }
}

@Composable
private fun StopwatchCard(sw: StopwatchEntity?, laps: List<LapEntity>, now: Long, vm: TimerViewModel) {
    val s = sw ?: StopwatchEntity()
    val ms = TimerMath.stopwatchElapsed(s, now)
    RowCard {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            Text(formatStopwatch(ms), fontFamily = DotMatrix, fontSize = 48.sp, modifier = Modifier.padding(vertical = 8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillButton(if (s.running) "Pause" else if (ms > 0) "Resume" else "Start", primary = true, onClick = vm::swToggle)
                if (s.running) PillButton("Lap", onClick = vm::swLap)
                else PillButton("Reset", enabled = ms > 0 || laps.isNotEmpty(), onClick = vm::swReset)
            }
        }
    }
}

@Composable
private fun TimerCard(t: TimerEntity, now: Long, vm: TimerViewModel) {
    val left = TimerMath.remaining(t, now)
    RowCard {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text(t.label, style = MaterialTheme.typography.titleMedium)
                    Text(
                        when (t.state) { TimerState.RUNNING -> "Running"; TimerState.PAUSED -> "Paused"; TimerState.RINGING -> "Time's up"; TimerState.IDLE -> formatDuration(t.durationMs) },
                        color = if (t.state == TimerState.RINGING) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(formatDuration(left, roundUp = true), fontFamily = DotMatrix, fontSize = 32.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PillButton(
                    when (t.state) { TimerState.RUNNING -> "Pause"; TimerState.RINGING -> "Stop"; TimerState.PAUSED -> "Resume"; TimerState.IDLE -> "Start" },
                    primary = true, onClick = { vm.toggle(t) },
                )
                if (t.state != TimerState.IDLE) PillButton("+1 min", onClick = { vm.addMinute(t) })
                if (t.state == TimerState.RUNNING || t.state == TimerState.PAUSED) PillButton("Reset", onClick = { vm.reset(t) })
                PillButton("Delete", onClick = { vm.delete(t) })
            }
        }
    }
}

internal fun formatStopwatch(ms: Long): String {
    val cs = (ms / 10) % 100
    val s = (ms / 1000) % 60
    val m = (ms / 60_000) % 60
    val h = ms / 3_600_000
    return if (h > 0) "%d:%02d:%02d.%02d".format(h, m, s, cs) else "%02d:%02d.%02d".format(m, s, cs)
}

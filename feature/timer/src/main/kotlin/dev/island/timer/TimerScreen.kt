package dev.island.timer

import android.os.SystemClock
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.core.content.res.ResourcesCompat
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import android.graphics.Paint
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.island.data.LapEntity
import dev.island.data.StopwatchEntity
import dev.island.data.TimerEntity
import dev.island.data.TimerState
import dev.island.designsystem.DotMatrix
import dev.island.designsystem.IslandColors
import dev.island.designsystem.IslandScreen
import dev.island.designsystem.section
import dev.island.model.formatDuration
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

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

private val Accent = IslandColors.Orange
private val PRESETS = listOf(1, 3, 5, 10, 15, 30, 45, 60)

@Composable
fun TimerScreen(onBack: () -> Unit, vm: TimerViewModel = hiltViewModel()) {
    val timers by vm.timers.collectAsStateWithLifecycle()
    val sw by vm.stopwatch.collectAsStateWithLifecycle()
    val laps by vm.laps.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }

    // Clock for the digits: 20 updates a second, only while something runs and the screen is visible.
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    val clock = remember { { now } }
    val ticking = sw?.running == true || timers.any { it.state == TimerState.RUNNING }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(ticking, lifecycle) {
        now = SystemClock.elapsedRealtime()
        // A plain delay (not the frame clock) so idle frames are not requested at the display's 120 Hz.
        if (ticking) lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) { now = SystemClock.elapsedRealtime(); delay(50) }
        }
    }

    IslandScreen(title = if (tab == 0) "Timer" else "Stopwatch", onBack = onBack) {
        item { Segmented(listOf("Timer", "Stopwatch"), tab) { tab = it } }
        if (tab == 0) timerTab(timers, clock, vm) else stopwatchTab(sw, laps, clock, vm)
    }
}

// ---------------- timer ----------------

private fun androidx.compose.foundation.lazy.LazyListScope.timerTab(timers: List<TimerEntity>, clock: () -> Long, vm: TimerViewModel) {
    val active = timers.filter { it.state != TimerState.IDLE }
    val idle = timers.filter { it.state == TimerState.IDLE }
    if (active.isNotEmpty()) {
        section("Running")
        items(active, key = { "a${it.id}" }) { t -> ActiveTimer(t, clock, vm) }
    }
    section("New timer", "Rings with your alarm sound, even if the app is closed.")
    item { NewTimer(vm) }
    if (idle.isNotEmpty()) {
        section("Recent")
        items(idle, key = { "i${it.id}" }) { t -> RecentTimer(t, vm) }
    }
}

@Composable
private fun NewTimer(vm: TimerViewModel) {
    var h by rememberSaveable { mutableIntStateOf(0) }
    var m by rememberSaveable { mutableIntStateOf(5) }
    var s by rememberSaveable { mutableIntStateOf(0) }
    var label by rememberSaveable { mutableStateOf("") }
    val total = (h * 3600L + m * 60L + s) * 1000L
    Card {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center, modifier = Modifier.fillMaxWidth()) {
                Stepper("HR", h, 0..23) { h = it }
                Colon()
                Stepper("MIN", m, 0..59) { m = it }
                Colon()
                Stepper("SEC", s, 0..59) { s = it }
            }
            ChipGrid(PRESETS.map { "$it min" }) { i -> h = PRESETS[i] / 60; m = PRESETS[i] % 60; s = 0 }
            OutlinedTextField(
                label, { label = it.take(30) }, Modifier.fillMaxWidth(), singleLine = true,
                placeholder = { Text("Label (optional)") }, shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Accent, cursorColor = Accent),
            )
            RoundButton(Icons.Default.PlayArrow, "Start", filled = true, size = 76.dp, enabled = total > 0) {
                vm.create(label, total); label = ""
            }
        }
    }
}

@Composable
private fun Stepper(unit: String, value: Int, range: IntRange, onChange: (Int) -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        SmallIcon(Icons.Default.Add, "More $unit") { onChange(if (value >= range.last) range.first else value + 1) }
        Text("%02d".format(value), fontFamily = DotMatrix, fontSize = 46.sp, color = MaterialTheme.colorScheme.onSurface)
        SmallIcon(Icons.Default.Remove, "Less $unit") { onChange(if (value <= range.first) range.last else value - 1) }
        Text(unit, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Colon() = Text(":", fontFamily = DotMatrix, fontSize = 40.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 6.dp, vertical = 0.dp))

@Composable
private fun ActiveTimer(t: TimerEntity, clock: () -> Long, vm: TimerViewModel) {
    val left = TimerMath.remaining(t, clock())
    val total = maxOf(t.durationMs, left).coerceAtLeast(1)
    val ringing = t.state == TimerState.RINGING
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(132.dp), contentAlignment = Alignment.Center) {
                DotRing(progress = { if (ringing) 1f else left.toFloat() / total }, color = if (ringing) IslandColors.Red else Accent, modifier = Modifier.size(132.dp))
                Text(
                    if (ringing) "0:00" else formatDuration(left, roundUp = true),
                    fontFamily = DotMatrix, fontSize = if (left >= 3_600_000) 20.sp else 26.sp,
                    color = if (ringing) IslandColors.Red else MaterialTheme.colorScheme.onSurface,
                )
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Column {
                    Text(t.label, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    Text(
                        when (t.state) { TimerState.RUNNING -> "of ${formatDuration(t.durationMs)}"; TimerState.PAUSED -> "Paused"; else -> "Time's up" },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (ringing) IslandColors.Red else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    RoundButton(
                        when (t.state) { TimerState.RUNNING -> Icons.Default.Pause; TimerState.RINGING -> Icons.Default.Stop; else -> Icons.Default.PlayArrow },
                        when (t.state) { TimerState.RUNNING -> "Pause"; TimerState.RINGING -> "Stop"; else -> "Resume" },
                        filled = true, size = 48.dp,
                    ) { vm.toggle(t) }
                    TextRound("+1", "Add one minute", 48.dp) { vm.addMinute(t) }
                    RoundButton(Icons.Default.Close, "Cancel", size = 48.dp) { vm.reset(t) }
                }
            }
        }
    }
}

@Composable
private fun RecentTimer(t: TimerEntity, vm: TimerViewModel) {
    Card(padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(formatDuration(t.durationMs), fontFamily = DotMatrix, fontSize = 26.sp, color = MaterialTheme.colorScheme.onSurface)
                Text(t.label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            RoundButton(Icons.Default.Close, "Delete ${t.label}", size = 40.dp) { vm.delete(t) }
            Spacer(Modifier.width(10.dp))
            RoundButton(Icons.Default.PlayArrow, "Start ${t.label}", filled = true, size = 48.dp) { vm.toggle(t) }
        }
    }
}

// ---------------- stopwatch ----------------

private fun androidx.compose.foundation.lazy.LazyListScope.stopwatchTab(sw: StopwatchEntity?, laps: List<LapEntity>, clock: () -> Long, vm: TimerViewModel) {
    item { StopwatchDial(sw, laps, clock, vm) }
    if (laps.isNotEmpty()) {
        section("Laps")
        val best = laps.minByOrNull { it.lapMs }?.id
        val worst = laps.maxByOrNull { it.lapMs }?.id.takeIf { laps.size > 1 }
        item {
            Card(padding = 6.dp) {
                Column {
                    laps.forEachIndexed { i, l ->
                        if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                        val c = when (l.id) { best -> IslandColors.Green; worst -> IslandColors.Red; else -> MaterialTheme.colorScheme.onSurface }
                        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Lap ${l.number}", color = c, modifier = Modifier.weight(1f))
                            Text(formatStopwatch(l.lapMs), color = c, fontWeight = FontWeight.Medium)
                            Text(formatStopwatch(l.totalMs), color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.End, modifier = Modifier.width(96.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StopwatchDial(sw: StopwatchEntity?, laps: List<LapEntity>, clock: () -> Long, vm: TimerViewModel) {
    val s = sw ?: StopwatchEntity()
    // The clock is read only inside draw lambdas below, so a tick redraws the dial without recomposing the card.
    val elapsed = { TimerMath.stopwatchElapsed(s, clock()) }
    Card {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            Box(Modifier.fillMaxWidth(0.82f).aspectRatio(1f), contentAlignment = Alignment.Center) {
                // One dot per second around the dial; the current second is lit.
                DotRing(progress = { (elapsed() % 60_000) / 60_000f }, color = Accent, modifier = Modifier.fillMaxWidth().aspectRatio(1f), head = s.running)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CanvasDigits(
                        elapsed, MaterialTheme.colorScheme.onSurface, Accent,
                        // Read when the state changes (start, pause), not on every tick.
                        description = if (s.running) "Stopwatch running" else "Stopwatch " + formatStopwatch(s.accumulatedMs),
                    )
                    if (laps.isNotEmpty()) Text("Lap ${laps.size + 1}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(40.dp), verticalAlignment = Alignment.CenterVertically) {
                if (s.running) TextRound("Lap", "Lap", 64.dp) { vm.swLap() }
                else TextRound("Reset", "Reset", 64.dp, enabled = s.running || s.accumulatedMs > 0 || laps.isNotEmpty()) { vm.swReset() }
                RoundButton(if (s.running) Icons.Default.Pause else Icons.Default.PlayArrow, if (s.running) "Pause" else "Start", filled = true, size = 76.dp) { vm.swToggle() }
            }
        }
    }
}

// ---------------- building blocks ----------------

@Composable
private fun Card(padding: Dp = 20.dp, content: @Composable () -> Unit) {
    Box(
        Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer).padding(padding),
    ) { content() }
}

@Composable
private fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp).clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.surfaceContainer).padding(4.dp),
    ) {
        options.forEachIndexed { i, o ->
            val on = i == selected
            val bg by animateColorAsState(if (on) MaterialTheme.colorScheme.onBackground else Color.Transparent, label = "seg")
            Box(
                Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(50)).background(bg)
                    .clickable(role = Role.Tab) { onSelect(i) },
                contentAlignment = Alignment.Center,
            ) {
                Text(o.uppercase(), style = MaterialTheme.typography.labelLarge,
                    color = if (on) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun ChipGrid(labels: List<String>, onClick: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        labels.chunked(4).forEachIndexed { r, row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEachIndexed { c, l ->
                    Box(
                        Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(50))
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(50))
                            .clickable { onClick(r * 4 + c) },
                        contentAlignment = Alignment.Center,
                    ) { Text(l, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface) }
                }
            }
        }
    }
}

@Composable
private fun RoundButton(icon: ImageVector, desc: String, filled: Boolean = false, size: Dp = 56.dp, enabled: Boolean = true, onClick: () -> Unit) {
    val bg = if (filled) Accent else MaterialTheme.colorScheme.surfaceContainerHighest
    val fg = if (filled) Color.Black else MaterialTheme.colorScheme.onSurface
    Box(
        Modifier.size(size).clip(CircleShape).background(bg.copy(alpha = if (enabled) 1f else 0.35f))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, desc, tint = fg.copy(alpha = if (enabled) 1f else 0.5f), modifier = Modifier.size(size * 0.45f)) }
}

@Composable
private fun TextRound(text: String, desc: String, size: Dp, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier.size(size).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = desc, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.4f))
    }
}

@Composable
private fun SmallIcon(icon: ImageVector, desc: String, onClick: () -> Unit) {
    Box(Modifier.size(36.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, desc, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
    }
}

/** Nothing-style ring of 60 dots; [progress] of them are lit in [color], with an optional bright head dot. */
@Composable
private fun DotRing(progress: () -> Float, color: Color, modifier: Modifier, head: Boolean = false) {
    val dim = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f)
    Canvas(modifier) {
        val n = 60
        val r = size.minDimension / 2 - 6.dp.toPx()
        val dot = 2.6.dp.toPx()
        val lit = (progress().coerceIn(0f, 1f) * n).toInt()
        for (i in 0 until n) {
            val a = -PI / 2 + 2 * PI * i / n
            val p = Offset(center.x + r * cos(a).toFloat(), center.y + r * sin(a).toFloat())
            val isHead = head && i == lit % n
            drawCircle(if (i < lit || isHead) color else dim, if (isHead) dot * 1.7f else dot, p)
        }
    }
}

/**
 * Stopwatch digits drawn with a platform Paint: the dot-matrix face is configured once and each tick only redraws,
 * instead of recomposing and re-measuring two Compose Text nodes 20 times a second.
 */
@Composable
private fun CanvasDigits(elapsed: () -> Long, main: Color, accent: Color, description: String) {
    val ctx = LocalContext.current
    val density = LocalDensity.current
    val paint = remember(ctx) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = ResourcesCompat.getFont(ctx, dev.island.designsystem.R.font.doto)
            fontVariationSettings = "'wght' 700, 'ROND' 100"
            textAlign = Paint.Align.CENTER
        }
    }
    val big = with(density) { 52.sp.toPx() }
    val small = with(density) { 28.sp.toPx() }
    val height = with(density) { (big * 1.15f + small * 1.2f).toDp() }
    Canvas(Modifier.width(240.dp).height(height).semantics { contentDescription = description }) {
        val text = formatStopwatch(elapsed())
        val x = size.width / 2
        drawIntoCanvas { c ->
            paint.textSize = big; paint.color = main.toArgb()
            c.nativeCanvas.drawText(text.substringBeforeLast('.'), x, big * 0.95f, paint)
            paint.textSize = small; paint.color = accent.toArgb()
            c.nativeCanvas.drawText("." + text.substringAfterLast('.'), x, big * 1.15f + small * 0.95f, paint)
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

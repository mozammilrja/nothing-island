package dev.island.fitness.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material.icons.filled.DirectionsWalk
import androidx.compose.material.icons.filled.EventNote
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.MilitaryTech
import androidx.compose.material.icons.filled.MonitorWeight
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.island.fitness.design.FitnessAwardCard
import dev.island.fitness.design.FitnessBarChart
import dev.island.fitness.design.FitnessEmptyState
import dev.island.fitness.design.FitnessGoalEditor
import dev.island.fitness.design.FitnessLineChart
import dev.island.fitness.design.FitnessLiveTimer
import dev.island.fitness.design.FitnessMetricCard
import dev.island.fitness.design.FitnessMuscleMap
import dev.island.fitness.design.FitnessSectionHeader
import dev.island.fitness.design.FitnessSegmentedProgressBar
import dev.island.fitness.design.FitnessTrendCard
import dev.island.fitness.design.FitnessTypography
import dev.island.fitness.design.LocalFitnessColors
import dev.island.fitness.ui.FitnessUiState
import dev.island.model.MoodLevel
import dev.island.model.MuscleGroup
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun FitnessSleepScreen(
    state: FitnessUiState,
    healthConnectStatus: String,
    onLogSleep: (Long, Long, Boolean, Int, String) -> Unit,
    onBack: () -> Unit,
) {
    val fc = LocalFitnessColors.current
    var hoursFloat by remember { mutableFloatStateOf(7.5f) }
    var isNap by remember { mutableStateOf(false) }
    var quality by remember { mutableIntStateOf(4) }
    var notes by remember { mutableStateOf("") }
    val fmt = remember { SimpleDateFormat("MMM d · h:mm a", Locale.getDefault()) }

    val weekSeries = remember(state.sleepLogs, state.todayEpochDay) {
        (state.todayEpochDay - 6..state.todayEpochDay).map { day ->
            val lbl = LocalDate.ofEpochDay(day).format(DateTimeFormatter.ofPattern("E", Locale.getDefault())).take(1)
            val hrs = state.sleepLogs.filter { it.epochDay == day }.sumOf { it.durationMin } / 60f
            lbl to hrs
        }
    }

    FitnessScaffold(title = "Sleep & Health", onBack = onBack) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                val latest = state.sleepLogs.firstOrNull()
                FitnessMetricCard(
                    title = "Latest Sleep Log",
                    value = if (latest != null) String.format(Locale.US, "%.1f", latest.durationMin / 60f) else "--",
                    unit = if (latest != null) "hours" else "no entry",
                    accentColor = fc.sleepMetric,
                    subtitle = latest?.let { "${it.sourceLabel} · Quality ${it.qualityScore}/5" }
                        ?: "Sleep stages & biometric vitals unavailable without manual log or Health Connect",
                )
            }
            item {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(fc.cardBg)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text("Health Data Source & Transparency", style = MaterialTheme.typography.titleSmall, color = fc.textPrimary)
                    Text(healthConnectStatus, style = MaterialTheme.typography.bodySmall, color = fc.textSecondary)
                    Text(
                        "Phone sensors cannot measure blood oxygen, ECG or heart rate; unavailable vitals are never fabricated.",
                        style = MaterialTheme.typography.labelSmall,
                        color = fc.stepsRing,
                    )
                }
            }
            item {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(fc.cardBg)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("Log Sleep / Nap", style = MaterialTheme.typography.titleSmall, color = fc.textPrimary)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0.5f to "30m Nap", 6f to "6.0h", 7f to "7.0h", 7.5f to "7.5h", 8f to "8.0h", 9f to "9.0h").forEach { (h, lbl) ->
                            val sel = kotlin.math.abs(hoursFloat - h) < 0.05f
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(if (sel) fc.nothingRed else fc.secondarySurface)
                                    .clickable(role = Role.Button) { hoursFloat = h; isNap = h < 2f }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                            ) { Text(lbl, style = MaterialTheme.typography.labelSmall, color = if (sel) fc.onNothingRed else fc.textPrimary) }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        (1..5).forEach { q ->
                            val sel = q == quality
                            Box(
                                Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (sel) fc.nothingRed else fc.secondarySurface)
                                    .clickable(role = Role.Button) { quality = q }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) { Text("Q$q", style = MaterialTheme.typography.labelSmall, color = if (sel) fc.onNothingRed else fc.textPrimary) }
                        }
                    }
                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes (optional)") }, modifier = Modifier.fillMaxWidth())
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(50))
                            .background(fc.textPrimary)
                            .clickable(role = Role.Button) {
                                val wake = System.currentTimeMillis()
                                val bed = wake - (hoursFloat * 3_600_000L).toLong()
                                onLogSleep(bed, wake, isNap, quality, notes)
                                notes = ""
                            }
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text("Save Sleep Entry", style = MaterialTheme.typography.labelLarge, color = fc.onPrimaryButton) }
                }
            }
            item {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(fc.cardBg)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("7-Day Sleep Duration", style = MaterialTheme.typography.titleSmall, color = fc.textPrimary)
                    FitnessBarChart(
                        labels = weekSeries.map { it.first },
                        values = weekSeries.map { it.second },
                        barColor = fc.sleepMetric,
                        height = 100.dp,
                        unitSuffix = "hrs",
                        goalLine = state.profile.sleepGoalMin / 60f,
                    )
                }
            }
            items(state.sleepLogs, key = { it.id }) { s ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(fc.cardBg)
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text(
                            if (s.isNap) "Nap · ${s.durationMin} min" else "Sleep · ${String.format(Locale.US, "%.1f", s.durationMin / 60f)} hrs",
                            style = MaterialTheme.typography.titleSmall,
                            color = fc.textPrimary,
                        )
                        Text("${s.sourceLabel} · ${fmt.format(Date(s.wakeTimeWallMs))}", style = MaterialTheme.typography.labelSmall, color = fc.textSecondary)
                    }
                    Text("Q${s.qualityScore}/5", style = MaterialTheme.typography.labelMedium, color = fc.sleepMetric)
                }
            }
        }
    }
}

@Composable
fun FitnessBodyScreen(
    state: FitnessUiState,
    onLogBody: (Float, Float?, Float?, Float?, Float?, String) -> Unit,
    onBack: () -> Unit,
) {
    val fc = LocalFitnessColors.current
    val latest = state.bodyMetrics.firstOrNull()
    var weightText by remember(latest) { mutableStateOf(String.format(Locale.US, "%.1f", latest?.weightKg ?: state.profile.weightKg)) }
    var bfText by remember { mutableStateOf("") }
    var waistText by remember { mutableStateOf("") }
    var chestText by remember { mutableStateOf("") }
    var armText by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }

    val curWeight = latest?.weightKg ?: state.profile.weightKg
    val hM = (state.profile.heightCm / 100f).coerceAtLeast(1f)
    val bmi = curWeight / (hM * hM)
    val fmt = remember { SimpleDateFormat("MMM d", Locale.getDefault()) }

    FitnessScaffold(title = "Body Measurements", onBack = onBack) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FitnessMetricCard(
                        title = "Weight",
                        value = String.format(Locale.US, "%.1f", curWeight),
                        unit = "kg",
                        accentColor = fc.distanceMetric,
                        subtitle = "Goal ${String.format(Locale.US, "%.1f", state.profile.targetWeightKg)} kg",
                        modifier = Modifier.weight(1f),
                    )
                    FitnessMetricCard(
                        title = "BMI",
                        value = String.format(Locale.US, "%.1f", bmi),
                        unit = "kg/m²",
                        accentColor = fc.stepMetric,
                        subtitle = "Height ${state.profile.heightCm.roundToInt()} cm",
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            if (state.bodyMetrics.size >= 2) {
                item {
                    val ordered = state.bodyMetrics.reversed()
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(fc.cardBg)
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("Weight Trend", style = MaterialTheme.typography.titleSmall, color = fc.textPrimary)
                        FitnessLineChart(
                            labels = ordered.map { fmt.format(Date(it.recordedAtWallMs)) },
                            values = ordered.map { it.weightKg },
                            lineColor = fc.distanceMetric,
                            unitSuffix = "kg",
                        )
                    }
                }
            }
            item {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(fc.cardBg)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("Log Private Measurement (Local Only)", style = MaterialTheme.typography.titleSmall, color = fc.textPrimary)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = weightText, onValueChange = { weightText = it }, label = { Text("Weight kg") }, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = bfText, onValueChange = { bfText = it }, label = { Text("Body Fat %") }, modifier = Modifier.weight(1f))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = waistText, onValueChange = { waistText = it }, label = { Text("Waist cm") }, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = chestText, onValueChange = { chestText = it }, label = { Text("Chest cm") }, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = armText, onValueChange = { armText = it }, label = { Text("Arm cm") }, modifier = Modifier.weight(1f))
                    }
                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes") }, modifier = Modifier.fillMaxWidth())
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(50))
                            .background(fc.textPrimary)
                            .clickable(role = Role.Button) {
                                val w = weightText.toFloatOrNull() ?: return@clickable
                                onLogBody(w, bfText.toFloatOrNull(), waistText.toFloatOrNull(), chestText.toFloatOrNull(), armText.toFloatOrNull(), notes)
                                notes = ""
                            }
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text("Save Measurement", style = MaterialTheme.typography.labelLarge, color = fc.onPrimaryButton) }
                }
            }
            items(state.bodyMetrics, key = { it.id }) { m ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(fc.cardBg)
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(fmt.format(Date(m.recordedAtWallMs)), style = MaterialTheme.typography.bodySmall, color = fc.textSecondary)
                    Text(
                        listOfNotNull(
                            "${m.weightKg} kg",
                            m.bodyFatPct?.let { "${it}% BF" },
                            m.waistCm?.let { "${it}cm W" },
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = FitnessTypography.NumericFont),
                        color = fc.distanceMetric,
                    )
                }
            }
        }
    }
}

@Composable
fun FitnessRecoveryScreen(
    state: FitnessUiState,
    onLogRecovery: (Int, Int, Set<String>, String, String) -> Unit,
    onStartMindful: (Int, String, String) -> Unit,
    onStopMindful: (String) -> Unit,
    onBack: () -> Unit,
) {
    val fc = LocalFitnessColors.current
    var fatigue by remember { mutableIntStateOf(2) }
    var soreness by remember { mutableIntStateOf(2) }
    var soreMuscles by remember { mutableStateOf(emptySet<MuscleGroup>()) }
    var selectedMood by remember { mutableStateOf(MoodLevel.GOOD) }
    var mindfulMinutes by remember { mutableIntStateOf(5) }
    var sessionLabel by remember { mutableStateOf("Box Breathing (4-4-4-4)") }

    FitnessScaffold(title = "Recovery & Mindfulness", onBack = onBack) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                FitnessMetricCard(
                    title = "Readiness & Training Load",
                    value = "${state.recovery.score}",
                    unit = "/ 100 · ${state.recovery.label}",
                    accentColor = if (state.recovery.score >= 70) fc.recoveryGood else fc.recoveryCaution,
                    subtitle = state.recovery.explanation,
                )
            }
            item {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(fc.cardBg)
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("Meditation & Breathing", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = fc.textPrimary)
                    if (state.activeMindfulRemainingSec > 0) {
                        val elapsedDone = state.activeMindfulTotalSec - state.activeMindfulRemainingSec
                        val phaseIdx = (elapsedDone / 4) % 4
                        val phaseName = listOf("Inhale · 4s", "Hold · 4s", "Exhale · 4s", "Hold · 4s")[phaseIdx]
                        FitnessLiveTimer(
                            elapsedMs = state.activeMindfulRemainingSec * 1000L,
                            accentColor = fc.stepsRing,
                            label = if (state.activeMindfulLabel.contains("Box")) phaseName else state.activeMindfulLabel,
                        )
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(50))
                                .background(fc.nothingRed)
                                .clickable(role = Role.Button) { onStopMindful(selectedMood.label) }
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) { Text("End & Log Session", style = MaterialTheme.typography.labelLarge, color = fc.onNothingRed) }
                    } else {
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("Box Breathing (4-4-4-4)", "Mindful Meditation", "Deep Focus").forEach { lbl ->
                                val sel = lbl == sessionLabel
                                Box(
                                    Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(if (sel) fc.textPrimary else fc.secondarySurface)
                                        .clickable(role = Role.Button) { sessionLabel = lbl }
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                ) { Text(lbl, style = MaterialTheme.typography.labelSmall, color = if (sel) fc.onPrimaryButton else fc.textPrimary) }
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(2, 5, 10, 15).forEach { m ->
                                val sel = m == mindfulMinutes
                                Box(
                                    Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (sel) fc.nothingRed else fc.secondarySurface)
                                        .clickable(role = Role.Button) { mindfulMinutes = m }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center,
                                ) { Text("${m}m", style = MaterialTheme.typography.labelMedium, color = if (sel) fc.onNothingRed else fc.textPrimary) }
                            }
                        }
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(50))
                                .background(fc.nothingRed)
                                .clickable(role = Role.Button) { onStartMindful(mindfulMinutes, sessionLabel, selectedMood.label) }
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) { Text("Start on Nothing Island", style = MaterialTheme.typography.labelLarge, color = fc.onNothingRed) }
                    }
                }
            }
            item {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(fc.cardBg)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("Recovery & Soreness Check-in", style = MaterialTheme.typography.titleSmall, color = fc.textPrimary)
                    FitnessGoalEditor("Fatigue Level", fatigue, "/ 5", 1f..5f, 1, fc.recoveryCaution, { fatigue = it })
                    FitnessGoalEditor("Soreness Level", soreness, "/ 5", 1f..5f, 1, fc.moveRing, { soreness = it })
                    FitnessMuscleMap(
                        highlighted = soreMuscles,
                        onToggleMuscle = { m -> soreMuscles = if (m in soreMuscles) soreMuscles - m else soreMuscles + m },
                    )
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        MoodLevel.entries.forEach { mood ->
                            val sel = mood == selectedMood
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(if (sel) fc.textPrimary else fc.secondarySurface)
                                    .clickable(role = Role.Button) { selectedMood = mood }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                            ) { Text(mood.label, style = MaterialTheme.typography.labelSmall, color = if (sel) fc.onPrimaryButton else fc.textPrimary) }
                        }
                    }
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(50))
                            .background(fc.textPrimary)
                            .clickable(role = Role.Button) {
                                onLogRecovery(fatigue, soreness, soreMuscles.map { it.name }.toSet(), selectedMood.label, "")
                            }
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text("Log Check-in", style = MaterialTheme.typography.labelLarge, color = fc.onPrimaryButton) }
                }
            }
            items(state.wellnessCheckIns, key = { it.id }) { c ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(fc.cardBg)
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(if (c.kind == "MINDFULNESS") "${c.sessionType} · ${c.mindfulMinutes} min" else "Check-in · Fatigue ${c.fatigueLevel}/5 · Soreness ${c.sorenessLevel}/5", style = MaterialTheme.typography.bodySmall, color = fc.textPrimary)
                    Text(c.mood, style = MaterialTheme.typography.labelSmall, color = fc.stepsRing)
                }
            }
        }
    }
}

@Composable
fun FitnessTrendsScreen(
    state: FitnessUiState,
    onOpenMetricDetail: (String) -> Unit,
    onBack: () -> Unit,
) {
    val fc = LocalFitnessColors.current
    val today = state.todayEpochDay
    val recentSteps = state.stepsHistory.filter { it.epochDay >= today - 6 }.map { it.steps }.average().takeIf { !it.isNaN() } ?: 0.0
    val olderSteps = state.stepsHistory.filter { it.epochDay < today - 6 }.map { it.steps }.average().takeIf { !it.isNaN() } ?: recentSteps
    val recentMove = state.dailyHistory.filter { it.epochDay >= today - 6 }.map { it.moveKcal }.average().takeIf { !it.isNaN() } ?: 0.0
    val recentEx = state.dailyHistory.filter { it.epochDay >= today - 6 }.map { it.exerciseMinutes }.average().takeIf { !it.isNaN() } ?: 0.0
    val recentDist = state.dailyHistory.filter { it.epochDay >= today - 6 }.map { it.distanceMeters / 1000f }.average().takeIf { !it.isNaN() } ?: 0.0

    FitnessScaffold(title = "Activity Trends", onBack = onBack) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                FitnessTrendCard("Steps", "${recentSteps.roundToInt()} / day", "7d avg vs prior baseline (${olderSteps.roundToInt()})", recentSteps >= olderSteps, fc.stepMetric, onClick = { onOpenMetricDetail("STEPS") })
            }
            item {
                FitnessTrendCard("Move Energy", "${recentMove.roundToInt()} kcal", "Goal ${state.profile.moveGoalKcal} kcal/day", recentMove >= state.profile.moveGoalKcal, fc.moveRing, onClick = { onOpenMetricDetail("MOVE") })
            }
            item {
                FitnessTrendCard("Exercise Minutes", "${recentEx.roundToInt()} min", "Goal ${state.profile.exerciseGoalMin} min/day", recentEx >= state.profile.exerciseGoalMin, fc.exerciseRing, onClick = { onOpenMetricDetail("EXERCISE") })
            }
            item {
                FitnessTrendCard("Distance", "${String.format(Locale.US, "%.2f", recentDist)} km", "Daily step + GPS workout distance", recentDist >= 3.0, fc.distanceMetric, onClick = { onOpenMetricDetail("DISTANCE") })
            }
            item {
                FitnessTrendCard("Workout Frequency", "${state.workouts.size} total", "Tap for frequency breakdown", state.workouts.isNotEmpty(), fc.exerciseRing, onClick = { onOpenMetricDetail("WORKOUT_FREQ") })
            }
            item {
                FitnessTrendCard("Training Volume", "${state.allSets.sumOf { (it.reps * it.weightKg).toDouble() }.roundToInt()} kg", "Total recorded strength volume", state.allSets.isNotEmpty(), fc.stepMetric, onClick = { onOpenMetricDetail("VOLUME") })
            }
        }
    }
}

@Composable
fun FitnessAwardsScreen(
    state: FitnessUiState,
    onBack: () -> Unit,
) {
    val fc = LocalFitnessColors.current
    val unlocked = state.awards.filter { it.unlockedAtWallMs != null }
    val total = state.awards.size.coerceAtLeast(1)
    FitnessScaffold(title = "Awards (${unlocked.size}/${state.awards.size})", onBack = onBack) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(fc.cardBg)
                        .border(1.dp, fc.border, RoundedCornerShape(22.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "BADGES UNLOCKED",
                            fontFamily = FitnessTypography.NumericFont,
                            fontSize = 10.sp,
                            letterSpacing = 1.5.sp,
                            color = fc.textSecondary,
                        )
                        Text(
                            "${((unlocked.size.toFloat() / total) * 100).roundToInt()}% COMPLETE",
                            fontFamily = FitnessTypography.NumericFont,
                            fontSize = 10.sp,
                            color = fc.nothingRed,
                        )
                    }
                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "${unlocked.size}",
                            fontFamily = FitnessTypography.DisplayFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 34.sp,
                            color = fc.textPrimary,
                        )
                        Text(
                            "/ ${state.awards.size} MILESTONES",
                            fontFamily = FitnessTypography.NumericFont,
                            fontSize = 11.sp,
                            color = fc.textSecondary,
                            modifier = Modifier.padding(bottom = 5.dp),
                        )
                    }
                    FitnessSegmentedProgressBar(
                        segments = state.awards.size.coerceIn(6, 19),
                        progress = unlocked.size.toFloat() / total,
                        activeColor = fc.nothingRed,
                        height = 6.dp,
                    )
                }
            }
            if (unlocked.isEmpty()) {
                item {
                    FitnessEmptyState(
                        title = "Start Earning Awards",
                        message = "Awards unlock automatically from real steps, workouts, strength PRs, closed rings, hydration & mindfulness sessions.",
                    )
                }
            }
            items(state.awards.chunked(2)) { pair ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    pair.forEach { a ->
                        FitnessAwardCard(
                            title = a.title,
                            description = a.description,
                            unlocked = a.unlockedAtWallMs != null,
                            progress = if (a.targetValue > 0f) a.progressValue / a.targetValue else 0f,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        )
                    }
                    if (pair.size == 1) Box(Modifier.weight(1f))
                }
            }
        }
    }
}

private data class CategoryTileSpec(
    val title: String,
    val sub: String,
    val icon: ImageVector,
    val showRedDot: Boolean = false,
    val keywords: String = "",
    val onClick: () -> Unit,
)

@Composable
fun FitnessCategoriesScreen(
    onOpenMetricDetail: (String) -> Unit,
    onOpenWorkouts: () -> Unit,
    onOpenExercises: () -> Unit,
    onOpenNutrition: () -> Unit,
    onOpenHydration: () -> Unit,
    onOpenSleep: () -> Unit,
    onOpenBody: () -> Unit,
    onOpenRecovery: () -> Unit,
    onOpenTrends: () -> Unit,
    onOpenAwards: () -> Unit,
    onOpenCalendar: () -> Unit,
    onOpenRestTimer: () -> Unit = onOpenWorkouts,
    onOpenIslandStates: () -> Unit = onOpenRecovery,
    onOpenGoalSetup: () -> Unit = onOpenCalendar,
    onOpenFocusSetup: () -> Unit = onOpenGoalSetup,
    onOpenActiveWorkout: () -> Unit = onOpenWorkouts,
    onOpenProfile: () -> Unit = onOpenGoalSetup,
    onOpenOsWidgets: () -> Unit = onOpenWorkouts,
    onBack: () -> Unit,
) {
    val fc = LocalFitnessColors.current
    var query by remember { mutableStateOf("") }
    val allCategories = remember {
        listOf(
            CategoryTileSpec("Activity", "Rings & steps", Icons.Default.DirectionsWalk, keywords = "daily steps distance calories") { onOpenMetricDetail("MOVE") },
            CategoryTileSpec("Workouts", "GPS & indoor", Icons.Default.DirectionsRun, showRedDot = true, keywords = "running cycling hiit yoga") { onOpenWorkouts() },
            CategoryTileSpec("Active Session", "Live GPS & pace", Icons.Default.RadioButtonChecked, showRedDot = true, keywords = "live recording workout") { onOpenActiveWorkout() },
            CategoryTileSpec("Rest Timer", "36-dot countdown", Icons.Default.HourglassTop, keywords = "strength recovery interval") { onOpenRestTimer() },
            CategoryTileSpec("Primary Focus", "Step 04 / 07 track", Icons.Default.CenterFocusStrong, keywords = "onboarding focus setup") { onOpenFocusSetup() },
            CategoryTileSpec("Daily Targets", "Step 05 / 07 rings", Icons.Default.TrackChanges, keywords = "steps kcal exercise goals") { onOpenGoalSetup() },
            CategoryTileSpec("Strength", "Sets & rest timer", Icons.Default.FitnessCenter, keywords = "gym exercises muscle map") { onOpenExercises() },
            CategoryTileSpec("Planner", "Weekly routines", Icons.Default.EventNote, keywords = "training plans programs") { onOpenExercises() },
            CategoryTileSpec("Nutrition", "Macros & scanner", Icons.Default.Restaurant, keywords = "food calories barcode meal") { onOpenNutrition() },
            CategoryTileSpec("Hydration", "Daily intake", Icons.Default.WaterDrop, keywords = "water drinks ml") { onOpenHydration() },
            CategoryTileSpec("Sleep & Health", "Manual & Connect", Icons.Default.Bedtime, keywords = "schedule health connect") { onOpenSleep() },
            CategoryTileSpec("Body", "Weight & metrics", Icons.Default.MonitorWeight, keywords = "bmi measurements weight") { onOpenBody() },
            CategoryTileSpec("Recovery", "Breath & readiness", Icons.Default.Air, keywords = "meditation breathing stress") { onOpenRecovery() },
            CategoryTileSpec("Trends", "Dot-matrix charts", Icons.Default.ShowChart, keywords = "analytics comparisons 7d 30d") { onOpenTrends() },
            CategoryTileSpec("Achievements", "Goals & streaks", Icons.Default.MilitaryTech, keywords = "awards badges milestones") { onOpenAwards() },
            CategoryTileSpec("Preferences", "Units & Connect", Icons.Default.Tune, keywords = "profile settings permissions") { onOpenProfile() },
            CategoryTileSpec("Island Live", "12 Pill activities", Icons.Default.ViewAgenda, keywords = "dynamic island cutout") { onOpenIslandStates() },
            CategoryTileSpec("OS Widgets", "Launcher widgets", Icons.Default.Widgets, keywords = "home screen 2x2 4x2") { onOpenOsWidgets() },
            CategoryTileSpec("Calendar", "Monthly dot-rings", Icons.Default.CalendarToday, keywords = "history streak calendar") { onOpenCalendar() },
        )
    }
    val filtered = remember(query) {
        if (query.isBlank()) allCategories else allCategories.filter {
            it.title.contains(query, ignoreCase = true) ||
                it.sub.contains(query, ignoreCase = true) ||
                it.keywords.contains(query, ignoreCase = true)
        }
    }

    FitnessScaffold(title = "CATEGORIES", onBack = onBack) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = fc.textSecondary) },
                    placeholder = { Text("Search workouts, nutrition, sleep, trends...", style = MaterialTheme.typography.bodyMedium, color = fc.textSecondary) },
                    singleLine = true,
                    shape = RoundedCornerShape(99.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = fc.cardBg,
                        unfocusedContainerColor = fc.cardBg,
                        focusedBorderColor = fc.textPrimary,
                        unfocusedBorderColor = fc.border,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item {
                Row(
                    Modifier.fillMaxWidth().padding(top = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "ALL MODULES · PHONE ONLY",
                        fontFamily = FitnessTypography.NumericFont,
                        fontSize = 11.sp,
                        letterSpacing = 1.sp,
                        color = fc.textSecondary,
                    )
                    Text(
                        "${filtered.size} SECTIONS",
                        fontFamily = FitnessTypography.NumericFont,
                        fontSize = 11.sp,
                        color = fc.textSecondary,
                    )
                }
            }
            items(filtered.chunked(2)) { pair ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    pair.forEach { cat ->
                        Column(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(24.dp))
                                .background(fc.cardBg)
                                .border(1.dp, fc.border, RoundedCornerShape(24.dp))
                                .clickable(role = Role.Button, onClick = cat.onClick)
                                .padding(16.dp),
                            verticalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(cat.icon, contentDescription = null, tint = fc.textPrimary, modifier = Modifier.size(20.dp))
                                if (cat.showRedDot) {
                                    Box(Modifier.size(8.dp).clip(CircleShape).background(fc.nothingRed))
                                }
                            }
                            Spacer(Modifier.height(14.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    cat.title,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = fc.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    cat.sub,
                                    fontFamily = FitnessTypography.NumericFont,
                                    fontSize = 11.sp,
                                    color = fc.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
fun FitnessProfileScreen(
    state: FitnessUiState,
    healthConnectStatus: String,
    onUpdateGoals: (Int, Int, Int) -> Unit,
    onTogglePauseRings: () -> Unit,
    onUpdateMetrics: (String, Float, Float, Float, Int, String, Int, Int, Int, Int, Int, Int) -> Unit,
    onRequestPermissions: () -> Unit,
    onExportBackup: suspend () -> String,
    onWipeAll: () -> Unit,
    onOpenFocusSetup: () -> Unit = {},
    onOpenGoalSetup: () -> Unit = {},
    onOpenIslandStates: () -> Unit = {},
    onBack: () -> Unit,
) {
    val fc = LocalFitnessColors.current
    val scope = rememberCoroutineScope()
    val p = state.profile
    var moveGoal by remember(p) { mutableIntStateOf(p.moveGoalKcal) }
    var exGoal by remember(p) { mutableIntStateOf(p.exerciseGoalMin) }
    var stepsGoal by remember(p) { mutableIntStateOf(p.stepsGoal) }
    var name by remember(p) { mutableStateOf(p.displayName) }
    var height by remember(p) { mutableStateOf(p.heightCm.roundToInt().toString()) }
    var weight by remember(p) { mutableStateOf(p.weightKg.toString()) }
    var targetW by remember(p) { mutableStateOf(p.targetWeightKg.toString()) }
    var waterGoal by remember(p) { mutableStateOf(p.waterGoalMl.toString()) }
    var calGoal by remember(p) { mutableStateOf(p.calorieGoalKcal.toString()) }
    var backupPreview by remember { mutableStateOf<String?>(null) }

    FitnessScaffold(title = "Fitness Profile & Goals", onBack = onBack) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                FitnessSectionHeader("Daily Activity Ring Goals")
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FitnessGoalEditor("Move Goal", moveGoal, "kcal", 150f..2000f, 50, fc.moveRing, onValueChange = { moveGoal = it })
                    FitnessGoalEditor("Exercise Goal", exGoal, "min", 10f..180f, 5, fc.exerciseRing, onValueChange = { exGoal = it })
                    FitnessGoalEditor("Steps Goal", stepsGoal, "steps", 2000f..25000f, 500, fc.stepsRing, onValueChange = { stepsGoal = it })
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(50))
                                .background(fc.nothingRed)
                                .clickable(role = Role.Button) { onUpdateGoals(moveGoal, exGoal, stepsGoal) }
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) { Text("Save Ring Goals", fontFamily = FitnessTypography.NumericFont, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = fc.onNothingRed) }
                        Box(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(50))
                                .background(fc.cardBg)
                                .border(1.dp, fc.border, RoundedCornerShape(50))
                                .clickable(role = Role.Button, onClick = onTogglePauseRings)
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(if (p.goalsPaused) "Resume Rings" else "Pause Rings", fontFamily = FitnessTypography.NumericFont, fontSize = 12.sp, color = fc.textPrimary)
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(50))
                                .background(fc.elevatedSurface)
                                .border(1.dp, fc.border, RoundedCornerShape(50))
                                .clickable(role = Role.Button, onClick = onOpenFocusSetup)
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) { Text("Focus Wizard", fontFamily = FitnessTypography.NumericFont, fontSize = 11.sp, color = fc.textPrimary) }
                        Box(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(50))
                                .background(fc.elevatedSurface)
                                .border(1.dp, fc.border, RoundedCornerShape(50))
                                .clickable(role = Role.Button, onClick = onOpenGoalSetup)
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) { Text("Ring Studio", fontFamily = FitnessTypography.NumericFont, fontSize = 11.sp, color = fc.textPrimary) }
                        Box(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(50))
                                .background(fc.elevatedSurface)
                                .border(1.dp, fc.border, RoundedCornerShape(50))
                                .clickable(role = Role.Button, onClick = onOpenIslandStates)
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) { Text("Island States", fontFamily = FitnessTypography.NumericFont, fontSize = 11.sp, color = fc.nothingRed) }
                    }
                }
            }

            item { FitnessSectionHeader("Personal Metrics & Targets") }
            item {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(fc.cardBg)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Display Name") }, modifier = Modifier.fillMaxWidth())
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = height, onValueChange = { height = it }, label = { Text("Height cm") }, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = weight, onValueChange = { weight = it }, label = { Text("Weight kg") }, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = targetW, onValueChange = { targetW = it }, label = { Text("Target kg") }, modifier = Modifier.weight(1f))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = waterGoal, onValueChange = { waterGoal = it }, label = { Text("Water ml") }, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = calGoal, onValueChange = { calGoal = it }, label = { Text("Calories kcal") }, modifier = Modifier.weight(1f))
                    }
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(50))
                            .background(fc.textPrimary)
                            .clickable(role = Role.Button) {
                                onUpdateMetrics(
                                    name,
                                    height.toFloatOrNull() ?: p.heightCm,
                                    weight.toFloatOrNull() ?: p.weightKg,
                                    targetW.toFloatOrNull() ?: p.targetWeightKg,
                                    p.birthYear,
                                    p.sex,
                                    waterGoal.toIntOrNull() ?: p.waterGoalMl,
                                    p.sleepGoalMin,
                                    calGoal.toIntOrNull() ?: p.calorieGoalKcal,
                                    p.proteinGoalG,
                                    p.carbsGoalG,
                                    p.fatGoalG,
                                )
                            }
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text("Update Profile", fontFamily = FitnessTypography.NumericFont, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = fc.onPrimaryButton) }
                }
            }

            item { FitnessSectionHeader("Sensors, Privacy & Health Connect") }
            item {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(fc.cardBg)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        "Step Counter: ${if (state.capabilities.stepCounterSupported) "Supported" else "Unavailable"} · " +
                            "Step Detector: ${if (state.capabilities.stepDetectorSupported) "Supported" else "Unavailable"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = fc.textPrimary,
                    )
                    Text(
                        "Activity Permission: ${state.capabilities.activityPermissionGranted} · GPS Permission: ${state.capabilities.locationPermissionGranted}",
                        style = MaterialTheme.typography.bodySmall,
                        color = fc.textSecondary,
                    )
                    Text(healthConnectStatus, style = MaterialTheme.typography.bodySmall, color = fc.stepsRing)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(50))
                                .background(fc.secondarySurface)
                                .clickable(role = Role.Button, onClick = onRequestPermissions)
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) { Text("Grant Permissions", style = MaterialTheme.typography.labelMedium, color = fc.textPrimary) }
                        Box(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(50))
                                .background(fc.secondarySurface)
                                .clickable(role = Role.Button) { scope.launch { backupPreview = onExportBackup() } }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) { Text("Export JSON", style = MaterialTheme.typography.labelMedium, color = fc.stepsRing) }
                    }
                    backupPreview?.let {
                        Text(it, style = MaterialTheme.typography.labelSmall.copy(fontFamily = FitnessTypography.NumericFont), color = fc.textSecondary)
                    }
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(50))
                            .background(fc.moveRing.copy(alpha = 0.2f))
                            .clickable(role = Role.Button, onClick = onWipeAll)
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text("Delete Local Fitness Logs", style = MaterialTheme.typography.labelMedium, color = fc.moveRing) }
                }
            }
        }
    }
}

package dev.island.fitness.ui.screens

import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.island.data.ExerciseDefinitionEntity
import dev.island.data.GpsPointEntity
import dev.island.data.StrengthSetLogEntity
import dev.island.data.WorkoutRoutineEntity
import dev.island.data.WorkoutSessionEntity
import dev.island.data.WorkoutSplitEntity
import dev.island.fitness.design.FitnessEmptyState
import dev.island.fitness.design.FitnessLiveTimer
import dev.island.fitness.design.FitnessMetricCard
import dev.island.fitness.design.FitnessPermissionState
import dev.island.fitness.design.FitnessRestCountdownRing
import dev.island.fitness.design.FitnessSectionHeader
import dev.island.fitness.design.FitnessSegmentedProgressBar
import dev.island.fitness.design.FitnessTypography
import dev.island.fitness.design.FitnessWorkoutCard
import dev.island.fitness.design.LocalFitnessColors
import dev.island.fitness.design.LocalFitnessThemeToggle
import dev.island.fitness.design.workoutTypeIcon
import dev.island.fitness.design.workoutRowScale
import dev.island.fitness.ui.FitnessUiState
import dev.island.fitness.ui.rememberLocale
import dev.island.fitness.ui.FitnessViewModel
import dev.island.fitness.workout.WorkoutEngine
import dev.island.model.SetType
import dev.island.model.WorkoutGoalType
import dev.island.model.WorkoutType
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun FitnessWorkoutsHubScreen(
    state: FitnessUiState,
    onRequestLocation: () -> Unit,
    onStartWorkout: (WorkoutType, String, WorkoutGoalType, Float, WorkoutRoutineEntity?) -> Unit,
    onOpenActiveWorkout: () -> Unit,
    onOpenWorkoutDetail: (Long) -> Unit,
    onOpenExercises: () -> Unit,
    onOpenRestTimer: () -> Unit = {},
    onBack: () -> Unit,
    initialType: WorkoutType = WorkoutType.OUTDOOR_RUN,
) {
    val fc = LocalFitnessColors.current
    var filterCat by remember(initialType) { mutableStateOf(if (initialType.isStrength) "Strength" else "All") }
    var selectedType by remember(initialType) { mutableStateOf(initialType) }
    var selectedGoal by remember { mutableStateOf(WorkoutGoalType.OPEN) }
    var goalTarget by remember { mutableIntStateOf(0) }
    val inProgress = state.liveWorkout.session != null || state.liveWorkout.countdownSeconds > 0
    var showAllTypes by remember { mutableStateOf(false) }
    var selectedRoutine by remember(selectedType) { mutableStateOf<WorkoutRoutineEntity?>(null) }
    var customTitle by remember(selectedType) { mutableStateOf("") }

    val visibleTypes = remember(filterCat) {
        when (filterCat) {
            "Outdoor" -> WorkoutType.entries.filter { it.isOutdoorGps }
            "Strength" -> WorkoutType.entries.filter { it.isStrength }
            "Cardio" -> WorkoutType.entries.filter { !it.isStrength && !it.isOutdoorGps && it != WorkoutType.MEDITATION }
            else -> WorkoutType.entries.toList()
        }
    }
    val displayedTypes = remember(visibleTypes, showAllTypes) {
        if (showAllTypes || visibleTypes.size <= 6) visibleTypes else visibleTypes.take(6)
    }

    FitnessScaffold(
        title = "Workouts",
        onBack = onBack,
    ) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (state.liveWorkout.session != null) {
                item {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(fc.elevatedSurface)
                            .border(1.dp, fc.nothingRed, RoundedCornerShape(20.dp))
                            .clickable(role = Role.Button, onClick = onOpenActiveWorkout)
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Box(Modifier.size(7.dp).clip(CircleShape).background(fc.nothingRed))
                                Text("LIVE WORKOUT ACTIVE", fontFamily = FitnessTypography.NumericFont, fontSize = 10.sp, letterSpacing = 1.2.sp, color = fc.nothingRed)
                            }
                            Text(state.liveWorkout.session.title, fontFamily = FitnessTypography.DisplayFont, fontSize = 20.sp, color = fc.textPrimary)
                        }
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(99.dp))
                                .background(fc.nothingRed)
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            Text("Open →", fontFamily = FitnessTypography.NumericFont, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = fc.onNothingRed)
                        }
                    }
                }
            }

            if (!state.capabilities.locationPermissionGranted) {
                item {
                    FitnessPermissionState(
                        title = "GPS Route Permission",
                        rationale = "Needed only during outdoor runs, walks, hikes & rides to measure route distance and pace.",
                        buttonLabel = "Enable GPS",
                        onGrant = onRequestLocation,
                    )
                }
            }

            // 1. Quick Strength & Library Utilities Row (Stitch 2-column cards)
            item {
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(20.dp))
                            .background(fc.cardBg)
                            .border(1.dp, fc.border, RoundedCornerShape(20.dp))
                            .clickable(role = Role.Button, onClick = onOpenRestTimer)
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.HourglassTop, contentDescription = null, tint = fc.nothingRed, modifier = Modifier.size(18.dp))
                            Box(Modifier.size(6.dp).clip(CircleShape).background(fc.nothingRed))
                        }
                        Text("Rest Timer", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = fc.textPrimary)
                        Text("36-dot countdown", fontFamily = FitnessTypography.NumericFont, fontSize = 11.sp, color = fc.textSecondary)
                    }
                    Column(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(20.dp))
                            .background(fc.cardBg)
                            .border(1.dp, fc.border, RoundedCornerShape(20.dp))
                            .clickable(role = Role.Button, onClick = onOpenExercises)
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.FitnessCenter, contentDescription = null, tint = fc.textPrimary, modifier = Modifier.size(18.dp))
                            Text("${state.exercises.size}", fontFamily = FitnessTypography.NumericFont, fontSize = 11.sp, color = fc.textSecondary)
                        }
                        Text("Exercises", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = fc.textPrimary)
                        Text("Library · Routines", fontFamily = FitnessTypography.NumericFont, fontSize = 11.sp, color = fc.textSecondary)
                    }
                }
            }

            // 2. Category Filter Segments
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("All", "Outdoor", "Strength", "Cardio").forEach { cat ->
                        val sel = cat == filterCat
                        Row(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(99.dp))
                                .background(if (sel) fc.textPrimary else fc.cardBg)
                                .border(1.dp, if (sel) fc.textPrimary else fc.border, RoundedCornerShape(99.dp))
                                .clickable(role = Role.Button) {
                                    filterCat = cat
                                    val firstMatch = when (cat) {
                                        "Outdoor" -> WorkoutType.entries.first { it.isOutdoorGps }
                                        "Strength" -> WorkoutType.entries.first { it.isStrength }
                                        "Cardio" -> WorkoutType.entries.first { !it.isStrength && !it.isOutdoorGps && it != WorkoutType.MEDITATION }
                                        else -> selectedType
                                    }
                                    selectedType = firstMatch
                                }
                                .padding(vertical = 10.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (sel) {
                                Box(Modifier.size(5.dp).clip(CircleShape).background(fc.nothingRed))
                                Spacer(Modifier.width(5.dp))
                            }
                            Text(
                                cat.uppercase(Locale.US),
                                fontFamily = FitnessTypography.NumericFont,
                                fontSize = 11.sp,
                                fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                color = if (sel) fc.onPrimaryButton else fc.textSecondary,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            // 3. Stitch Session Launcher Card
            item {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(fc.cardBg)
                        .border(1.dp, fc.border, RoundedCornerShape(24.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("SESSION LAUNCHER", fontFamily = FitnessTypography.NumericFont, fontSize = 11.sp, letterSpacing = 1.sp, color = fc.textSecondary)
                            Text(
                                "${selectedType.metValue} MET · ${if (selectedType.isOutdoorGps) "GPS + SENSOR" else "PHONE SENSORS"}",
                                fontFamily = FitnessTypography.NumericFont,
                                fontSize = 10.sp,
                                color = fc.textSecondary,
                            )
                        }
                        Text(
                            selectedType.label.uppercase(Locale.US),
                            fontFamily = FitnessTypography.DisplayFont,
                            fontSize = 24.sp,
                            color = fc.textPrimary,
                        )
                    }

                    FlowRow(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        displayedTypes.forEach { t ->
                            val sel = t == selectedType
                            Row(
                                Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (sel) fc.elevatedSurface else fc.secondaryBg)
                                    .border(1.dp, if (sel) fc.nothingRed else fc.border, RoundedCornerShape(14.dp))
                                    .clickable(role = Role.Button) { selectedType = t }
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    workoutTypeIcon(t),
                                    contentDescription = null,
                                    tint = if (sel) fc.nothingRed else fc.textSecondary,
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    t.label,
                                    fontSize = 12.sp,
                                    fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (sel) fc.textPrimary else fc.textSecondary,
                                )
                            }
                        }
                        if (visibleTypes.size > 6) {
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(fc.secondaryBg)
                                    .border(1.dp, fc.border, RoundedCornerShape(14.dp))
                                    .clickable(role = Role.Button) { showAllTypes = !showAllTypes }
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                            ) {
                                Text(
                                    if (showAllTypes) "LESS" else "+${visibleTypes.size - 6} MORE",
                                    fontFamily = FitnessTypography.NumericFont,
                                    fontSize = 11.sp,
                                    color = fc.textPrimary,
                                )
                            }
                        }
                    }

                    if (selectedType == WorkoutType.CUSTOM) {
                        OutlinedTextField(
                            value = customTitle,
                            onValueChange = { customTitle = it },
                            label = { Text("Custom workout name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("TARGET GOAL", fontFamily = FitnessTypography.NumericFont, fontSize = 11.sp, letterSpacing = 1.sp, color = fc.textSecondary)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            WorkoutGoalType.entries.forEach { g ->
                                val sel = g == selectedGoal
                                val shortLabel = when (g) {
                                    WorkoutGoalType.OPEN -> "OPEN"
                                    WorkoutGoalType.TIME -> "TIME"
                                    WorkoutGoalType.DISTANCE -> "DIST"
                                    WorkoutGoalType.CALORIES -> "KCAL"
                                }
                                Row(
                                    Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(if (sel) fc.textPrimary else fc.secondaryBg)
                                        .border(1.dp, if (sel) fc.textPrimary else fc.border, RoundedCornerShape(14.dp))
                                        .clickable(role = Role.Button) {
                                            selectedGoal = g
                                            goalTarget = when (g) {
                                                WorkoutGoalType.TIME -> 30
                                                WorkoutGoalType.DISTANCE -> 5000
                                                WorkoutGoalType.CALORIES -> 300
                                                WorkoutGoalType.OPEN -> 0
                                            }
                                        }
                                        .padding(vertical = 9.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (sel) {
                                        Box(Modifier.size(5.dp).clip(CircleShape).background(fc.nothingRed))
                                        Spacer(Modifier.width(4.dp))
                                    }
                                    Text(
                                        shortLabel,
                                        fontFamily = FitnessTypography.NumericFont,
                                        fontSize = 11.sp,
                                        fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                        color = if (sel) fc.onPrimaryButton else fc.textSecondary,
                                    )
                                }
                            }
                        }

                        if (selectedGoal != WorkoutGoalType.OPEN) {
                            val (stepVal, minVal, unitText) = when (selectedGoal) {
                                WorkoutGoalType.TIME -> Triple(5, 5, "min")
                                WorkoutGoalType.DISTANCE -> Triple(500, 500, "m")
                                WorkoutGoalType.CALORIES -> Triple(50, 50, "kcal")
                                WorkoutGoalType.OPEN -> Triple(0, 0, "")
                            }
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(fc.secondaryBg)
                                    .border(1.dp, fc.border, RoundedCornerShape(18.dp))
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(fc.elevatedSurface)
                                        .border(1.dp, fc.border, CircleShape)
                                        .clickable(role = Role.Button) { goalTarget = (goalTarget - stepVal).coerceAtLeast(minVal) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Default.Remove, contentDescription = "Decrease goal", tint = fc.textPrimary, modifier = Modifier.size(16.dp))
                                }
                                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("$goalTarget", fontFamily = FitnessTypography.DisplayFont, fontSize = 24.sp, color = fc.textPrimary)
                                    Text(unitText, fontFamily = FitnessTypography.NumericFont, fontSize = 12.sp, color = fc.textSecondary)
                                }
                                Box(
                                    Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(fc.nothingRed)
                                        .clickable(role = Role.Button) { goalTarget += stepVal },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = "Increase goal", tint = fc.onNothingRed, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }

                    if (selectedType.isStrength && state.routines.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("ROUTINE TEMPLATE (OPTIONAL)", fontFamily = FitnessTypography.NumericFont, fontSize = 11.sp, letterSpacing = 1.sp, color = fc.textSecondary)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                state.routines.forEach { r ->
                                    val sel = selectedRoutine?.id == r.id
                                    Box(
                                        Modifier
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(if (sel) fc.textPrimary else fc.secondaryBg)
                                            .border(1.dp, if (sel) fc.textPrimary else fc.border, RoundedCornerShape(14.dp))
                                            .clickable(role = Role.Button) { selectedRoutine = if (sel) null else r }
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                    ) {
                                        Text(r.name, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = if (sel) fc.onPrimaryButton else fc.textPrimary)
                                    }
                                }
                            }
                        }
                    }

                    Box(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(99.dp))
                            .background(fc.nothingRed)
                            .clickable(role = Role.Button) {
                                if (!inProgress) {
                                    val title = customTitle.ifBlank { selectedRoutine?.name ?: selectedType.label }
                                    onStartWorkout(selectedType, title, selectedGoal, goalTarget.toFloat(), selectedRoutine)
                                }
                                onOpenActiveWorkout()
                            }
                            .padding(vertical = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            if (inProgress) "Open current workout" else "Start ${selectedType.label}  →",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = fc.onNothingRed,
                        )
                    }
                }
            }

            // 4. Workout History (Stitch Recent Activity style)
            item {
                val scale = workoutRowScale()
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "WORKOUT HISTORY",
                        fontFamily = FitnessTypography.NumericFont,
                        fontSize = 12.sp * scale,
                        lineHeight = 14.sp * scale,
                        letterSpacing = 0.8.sp * scale,
                        fontWeight = FontWeight.Medium,
                        color = fc.textSecondary,
                    )
                    Text(
                        if (state.workouts.size == 1) "1 SESSION" else "${state.workouts.size} SESSIONS",
                        fontFamily = FitnessTypography.NumericFont,
                        fontSize = 12.sp * scale,
                        lineHeight = 14.sp * scale,
                        letterSpacing = 0.2.sp * scale,
                        color = fc.textSecondary,
                    )
                }
            }
            if (state.workouts.isEmpty()) {
                item {
                    FitnessEmptyState(
                        title = "No Completed Workouts Yet",
                        message = "Pick any of the 21 workout types above to start tracking real time, GPS route, calories & strength sets.",
                    )
                }
            } else {
                items(state.workouts, key = { it.id }) { w ->
                    WorkoutHistoryRow(w, state, onOpenWorkoutDetail)
                }
            }
        }
    }
}

/** Shared formatting keeps a completed workout identical in Recent Activity and All Workouts. */
@Composable
internal fun WorkoutHistoryRow(
    workout: WorkoutSessionEntity,
    state: FitnessUiState,
    onOpenWorkoutDetail: (Long) -> Unit,
) {
    val type = WorkoutType.entries.find { it.name == workout.type } ?: WorkoutType.CUSTOM
    val seconds = workout.activeElapsedMs.coerceAtLeast(0L) / 1000L
    val duration = String.format(Locale.US, "%d:%02d", seconds / 60L, seconds % 60L)
    val calories = "${workout.activeCalories.roundToInt()} kcal"
    val metrics = when {
        type.isStrength -> {
            val count = state.allSets.count { it.workoutId == workout.id && it.completed }
            "$duration · $calories · $count ${if (count == 1) "set" else "sets"}"
        }
        workout.distanceMeters > 0f || type.isOutdoorGps || workout.steps > 0 -> {
            val meters = workout.distanceMeters.takeIf { it > 0f } ?: (workout.steps * state.profile.stepLengthCm / 100f)
            val distance = String.format(Locale.US, "%.2f km", meters / 1000f)
            "$distance · $duration · $calories"
        }
        else -> "$duration · $calories"
    }
    val date = Instant.ofEpochMilli(workout.startedAtWallMs).atZone(ZoneId.systemDefault()).toLocalDate()
    val dayLabel = when (date.toEpochDay()) {
        state.todayEpochDay -> "Today"
        state.todayEpochDay - 1 -> "Yesterday"
        else -> date.format(DateTimeFormatter.ofPattern("d MMM", rememberLocale()))
    }
    FitnessWorkoutCard(
        title = workout.title.ifBlank { type.label },
        type = type,
        summaryLine = metrics,
        dateText = dayLabel,
        onClick = { onOpenWorkoutDetail(workout.id) },
    )
}

@Composable
fun FitnessActiveWorkoutScreen(
    vm: FitnessViewModel,
    state: FitnessUiState,
    onOpenExercises: () -> Unit,
    onOpenRestTimer: () -> Unit = {},
    onBack: () -> Unit,
) {
    val session = state.liveWorkout.session
    val activeSets by if (session != null) {
        vm.setsForWorkout(session.id).collectAsStateWithLifecycle(emptyList())
    } else {
        remember { mutableStateOf(emptyList()) }
    }
    FitnessActiveWorkoutContent(
        state = state,
        activeSets = activeSets,
        onQuickStartOutdoorRun = {
            vm.startWorkout(
                type = WorkoutType.OUTDOOR_RUN,
                title = "Outdoor Run",
                goalType = WorkoutGoalType.DISTANCE,
                goalTarget = 5_000f,
                skipCountdown = true,
            )
        },
        onCancelCountdown = vm::cancelCountdown,
        onPause = vm::pauseWorkout,
        onResume = vm::resumeWorkout,
        onFinish = { notes -> vm.finishWorkout(notes) },
        onDiscard = vm::discardWorkout,
        onStartRest = { sec -> vm.startRestTimer(sec) },
        onSkipRest = vm::skipRestTimer,
        onAddSet = { sid, ex, st, reps, weight -> vm.addSet(sid, ex, st, reps, weight, rpe = 8f, rir = 2) },
        onToggleSet = vm::toggleSet,
        onDeleteSet = vm::deleteSet,
        onOpenExercises = onOpenExercises,
        onOpenRestTimer = onOpenRestTimer,
        onBack = onBack,
    )
}

@Composable
fun FitnessActiveWorkoutContent(
    state: FitnessUiState,
    activeSets: List<StrengthSetLogEntity>,
    onQuickStartOutdoorRun: () -> Unit = {},
    onCancelCountdown: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onFinish: (notes: String) -> Unit,
    onDiscard: () -> Unit,
    onStartRest: (seconds: Int) -> Unit,
    onSkipRest: () -> Unit,
    onAddSet: (workoutId: Long, ex: ExerciseDefinitionEntity, setType: SetType, reps: Int, weightKg: Float) -> Unit,
    onToggleSet: (StrengthSetLogEntity) -> Unit,
    onDeleteSet: (StrengthSetLogEntity) -> Unit,
    onOpenExercises: () -> Unit,
    onOpenRestTimer: () -> Unit = {},
    onBack: () -> Unit,
) {
    val fc = LocalFitnessColors.current
    val toggleTheme = LocalFitnessThemeToggle.current
    val lw = state.liveWorkout
    val session = lw.session

    var notes by remember { mutableStateOf("") }
    var screenLocked by remember { mutableStateOf(false) }
    var metricsExpanded by remember { mutableStateOf(false) }
    var selectedEx by remember(state.exercises) { mutableStateOf(state.exercises.firstOrNull()) }
    var repsText by remember { mutableStateOf("10") }
    var weightText by remember { mutableStateOf("40") }
    var setType by remember { mutableStateOf(SetType.WORKING) }

    if (lw.countdownSeconds > 0) {
        FitnessScaffold(title = session?.title ?: "WORKOUT", onBack = onBack) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text("${lw.countdownSeconds}", fontSize = 96.sp, color = fc.nothingRed, fontFamily = FitnessTypography.DisplayFont)
                    Text("GET READY", fontFamily = FitnessTypography.NumericFont, letterSpacing = 2.sp, color = fc.textSecondary)
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(fc.cardBg)
                            .border(1.dp, fc.border, RoundedCornerShape(50))
                            .clickable(role = Role.Button) { onCancelCountdown(); onBack() }
                            .padding(horizontal = 24.dp, vertical = 12.dp),
                    ) {
                        Text("Cancel", fontFamily = FitnessTypography.NumericFont, color = fc.nothingRed)
                    }
                }
            }
        }
        return
    }

    if (session == null) {
        FitnessScaffold(title = "WORKOUT", onBack = onBack) {
            Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                FitnessEmptyState(
                    title = "No Active Workout",
                    message = "Start an outdoor run now or configure any of the 21 workouts.",
                    actionLabel = "Start Outdoor Run",
                    onAction = onQuickStartOutdoorRun,
                )
            }
        }
        return
    }

    val type = runCatching { WorkoutType.valueOf(session.type) }.getOrDefault(WorkoutType.CUSTOM)
    val openGoal = session.goalType == WorkoutGoalType.OPEN.name || session.goalTarget <= 0f
    val goalProgress = when {
        openGoal -> 0f
        session.goalType == WorkoutGoalType.DISTANCE.name -> (session.distanceMeters / session.goalTarget).coerceIn(0f, 1f)
        session.goalType == WorkoutGoalType.CALORIES.name -> (session.activeCalories / session.goalTarget).coerceIn(0f, 1f)
        else -> ((lw.elapsedMs / 60_000f) / session.goalTarget).coerceIn(0f, 1f)
    }
    val pctDone = (goalProgress * 100f).roundToInt().coerceIn(0, 999)
    val targetText = when {
        openGoal -> "OPEN GOAL"
        session.goalType == WorkoutGoalType.DISTANCE.name -> String.format(Locale.US, "TARGET: %.2f KM", session.goalTarget / 1000f)
        session.goalType == WorkoutGoalType.CALORIES.name -> "TARGET: ${session.goalTarget.roundToInt()} KCAL"
        else -> "TARGET: ${session.goalTarget.roundToInt()} MIN"
    }
    val elapsedMinutes = (lw.elapsedMs / 60_000f).coerceAtLeast(0.01f)
    val avgPaceSec = if (session.distanceMeters >= 50f) (lw.elapsedMs / 1000f) / (session.distanceMeters / 1000f) else 0f

    Column(
        Modifier
            .fillMaxSize()
            .background(fc.screenBg)
            .statusBarsPadding(),
    ) {
        // Stitch Top Instrument Bar: Back + LIVE pill + Workout Type + Lock + Contrast Theme Toggle
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(fc.cardBg)
                        .border(1.dp, fc.border, CircleShape)
                        .clickable(role = Role.Button, onClick = onBack),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = fc.textPrimary, modifier = Modifier.size(18.dp))
                }
                Row(
                    Modifier
                        .clip(RoundedCornerShape(99.dp))
                        .background(fc.nothingRed)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Box(Modifier.size(6.dp).clip(CircleShape).background(fc.onNothingRed))
                    Text(
                        when {
                            lw.autoPaused -> "AUTO"
                            session.status == "PAUSED" -> "PAUSED"
                            else -> "LIVE"
                        },
                        fontFamily = FitnessTypography.NumericFont,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = fc.onNothingRed,
                    )
                }
                Text(
                    type.label.uppercase(Locale.US),
                    fontFamily = FitnessTypography.NumericFont,
                    fontSize = 11.sp,
                    letterSpacing = 0.8.sp,
                    color = fc.textPrimary,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(if (screenLocked) fc.nothingRed else fc.cardBg)
                        .border(1.dp, if (screenLocked) fc.nothingRed else fc.border, CircleShape)
                        .clickable(role = Role.Button) { screenLocked = !screenLocked },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (screenLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                        contentDescription = if (screenLocked) "Unlock controls" else "Lock screen",
                        tint = if (screenLocked) fc.onNothingRed else fc.textPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                }
                if (toggleTheme != null) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(fc.cardBg)
                            .border(1.dp, fc.border, CircleShape)
                            .clickable(role = Role.Button, onClick = toggleTheme),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Default.Contrast, contentDescription = "Toggle theme", tint = fc.textPrimary, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
        HorizontalDivider(thickness = 1.dp, color = fc.border)

        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Centered Elapsed Timer Card matching Stitch active_workout_nothing_island
            item {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(fc.cardBg)
                        .border(1.dp, fc.border, RoundedCornerShape(24.dp))
                        .padding(horizontal = 20.dp, vertical = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    FitnessLiveTimer(
                        elapsedMs = lw.elapsedMs,
                        accentColor = if (session.status == "PAUSED") fc.textSecondary else fc.textPrimary,
                        label = if (lw.gpsAccuracyMeters != null) "ELAPSED TIME · GPS LOCKED" else "ELAPSED TIME · PHONE SENSORS",
                        centered = true,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(targetText, fontFamily = FitnessTypography.NumericFont, fontSize = 11.sp, color = fc.textSecondary)
                        if (!openGoal) Text("$pctDone% COMPLETE", fontFamily = FitnessTypography.NumericFont, fontSize = 11.sp, color = fc.textPrimary)
                    }
                    if (!openGoal) FitnessSegmentedProgressBar(
                        segments = 12,
                        progress = goalProgress,
                        activeColor = fc.nothingRed,
                        height = 6.dp,
                    )
                }
            }

            // 2x2 Telemetry Grid matching Stitch active_workout_nothing_island
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        FitnessMetricCard(
                            title = if (type.isStrength) "SETS" else "DISTANCE",
                            value = if (type.isStrength) "${activeSets.count { it.completed }}" else String.format(Locale.US, "%.2f", session.distanceMeters / 1000f),
                            unit = if (type.isStrength) "logged" else "km",
                            accentColor = fc.textPrimary,
                            showDot = false,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                        FitnessMetricCard(
                            title = if (type.isStrength) "REST TIMER" else "CURRENT PACE",
                            value = if (type.isStrength) {
                                if (lw.restRemainingSec > 0) "${lw.restRemainingSec}s" else "90s"
                            } else {
                                if (lw.currentPaceSecPerKm > 0f) WorkoutEngine.formatPace(lw.currentPaceSecPerKm).removeSuffix("/km") else "--'--"
                            },
                            unit = if (type.isStrength) "ready" else "/km",
                            accentColor = fc.nothingRed,
                            showDot = true,
                            onClick = if (type.isStrength) onOpenRestTimer else null,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        FitnessMetricCard(
                            title = "ACTIVE KCAL",
                            value = "${session.activeCalories.roundToInt()}",
                            unit = "kcal",
                            accentColor = fc.nothingRed,
                            showDot = false,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                        val volumeKg = remember(activeSets) { activeSets.sumOf { (it.weightKg * it.reps).toDouble() }.roundToInt() }
                        FitnessMetricCard(
                            title = if (type.isStrength) "VOLUME" else "AVG PACE",
                            value = if (type.isStrength) "$volumeKg" else {
                                if (avgPaceSec > 0f) WorkoutEngine.formatPace(avgPaceSec).removeSuffix("/km") else "--'--"
                            },
                            unit = if (type.isStrength) "kg" else "/km",
                            accentColor = fc.textPrimary,
                            showDot = false,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                }
            }

            // Expandable Metrics · Splits, Elevation & Set Logger
            item {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(fc.cardBg)
                        .border(1.dp, fc.border, RoundedCornerShape(24.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.Button) { metricsExpanded = !metricsExpanded },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "EXPANDABLE METRICS · SPLITS & ELEVATION",
                            fontFamily = FitnessTypography.NumericFont,
                            fontSize = 11.sp,
                            letterSpacing = 0.8.sp,
                            color = fc.textPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            if (metricsExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                            contentDescription = null,
                            tint = fc.textSecondary,
                        )
                    }
                    if (metricsExpanded || type.isStrength) {
                        HorizontalDivider(thickness = 1.dp, color = fc.border)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("ELEVATION GAIN", fontFamily = FitnessTypography.NumericFont, fontSize = 10.sp, color = fc.textSecondary)
                                Text("+${session.elevationGainM.roundToInt()} m", fontFamily = FitnessTypography.DisplayFont, fontSize = 20.sp, color = fc.textPrimary)
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("GPS ACCURACY", fontFamily = FitnessTypography.NumericFont, fontSize = 10.sp, color = fc.textSecondary)
                                Text(
                                    lw.gpsAccuracyMeters?.let { "±${it.roundToInt()} m" } ?: "Indoor / Passive",
                                    fontFamily = FitnessTypography.DisplayFont,
                                    fontSize = 20.sp,
                                    color = fc.textPrimary,
                                )
                            }
                        }
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(fc.elevatedSurface)
                                .border(1.dp, fc.border, RoundedCornerShape(14.dp))
                                .clickable(role = Role.Button, onClick = onOpenRestTimer)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                if (lw.restRemainingSec > 0) "Rest: ${lw.restRemainingSec}s" else "Open 36-Dot Rest Timer",
                                fontFamily = FitnessTypography.NumericFont,
                                fontSize = 11.sp,
                                color = fc.textPrimary,
                            )
                            Text("OPEN →", fontFamily = FitnessTypography.NumericFont, fontSize = 11.sp, color = fc.nothingRed)
                        }
                    }
                }
            }

            if (type.isStrength || type == WorkoutType.CUSTOM) {
                item {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(fc.cardBg)
                            .border(1.dp, fc.border, RoundedCornerShape(20.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Strength Sets", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = fc.textPrimary)
                            Text("Library →", fontFamily = FitnessTypography.NumericFont, fontSize = 11.sp, color = fc.nothingRed, modifier = Modifier.clickable(role = Role.Button, onClick = onOpenExercises))
                        }
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            state.exercises.take(12).forEach { ex ->
                                val sel = selectedEx?.id == ex.id
                                Box(
                                    Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (sel) fc.textPrimary else fc.secondarySurface)
                                        .clickable(role = Role.Button) { selectedEx = ex }
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                ) {
                                    Text(ex.name, style = MaterialTheme.typography.labelSmall, color = if (sel) fc.onPrimaryButton else fc.textPrimary)
                                }
                            }
                        }
                        selectedEx?.let { ex ->
                            val history = state.allSets.filter { it.exerciseId == ex.id }
                            Text(
                                WorkoutEngine.progressiveOverloadHint(history),
                                fontFamily = FitnessTypography.NumericFont,
                                fontSize = 11.sp,
                                color = fc.textSecondary,
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = weightText,
                                onValueChange = { weightText = it },
                                label = { Text("kg") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                value = repsText,
                                onValueChange = { repsText = it },
                                label = { Text("reps") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            Box(
                                Modifier
                                    .align(Alignment.CenterVertically)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(fc.nothingRed)
                                    .clickable(role = Role.Button) {
                                        val ex = selectedEx ?: return@clickable
                                        val w = weightText.toFloatOrNull() ?: 0f
                                        val r = repsText.toIntOrNull() ?: 0
                                        if (r > 0) onAddSet(session.id, ex, setType, r, w)
                                    }
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "Log set", tint = fc.onNothingRed)
                            }
                        }
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            SetType.entries.forEach { st ->
                                val sel = st == setType
                                Box(
                                    Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(if (sel) fc.nothingRed else fc.secondarySurface)
                                        .clickable(role = Role.Button) { setType = st }
                                        .padding(horizontal = 10.dp, vertical = 5.dp),
                                ) { Text(st.label, style = MaterialTheme.typography.labelSmall, color = if (sel) fc.onNothingRed else fc.textPrimary) }
                            }
                        }
                    }
                }
                items(activeSets, key = { it.id }) { s ->
                    val oneRm = WorkoutEngine.estimateOneRm(s.weightKg, s.reps)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(fc.cardBg)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "${s.exerciseName} · Set ${s.setIndex} (${s.setType})",
                                style = MaterialTheme.typography.titleSmall,
                                color = fc.textPrimary,
                            )
                            Text(
                                "${s.weightKg} kg × ${s.reps} reps · est 1RM ${oneRm.roundToInt()} kg" + if (s.isPr) " · PR!" else "",
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FitnessTypography.NumericFont),
                                color = if (s.isPr) fc.moveRing else fc.exerciseRing,
                            )
                        }
                        IconButton(onClick = { onToggleSet(s) }) {
                            Icon(Icons.Default.Check, contentDescription = "Complete set", tint = if (s.completed) fc.exerciseRing else fc.textSecondary)
                        }
                        IconButton(onClick = { onDeleteSet(s) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete set", tint = fc.textSecondary)
                        }
                    }
                }
            } else {
                item {
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Workout notes") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        // Sticky Stitch Workout Controls Footer
        HorizontalDivider(thickness = 1.dp, color = fc.border)
        Column(
            Modifier
                .fillMaxWidth()
                .background(fc.screenBg)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (!screenLocked) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        Modifier
                            .weight(1f)
                            .height(52.dp)
                            .clip(RoundedCornerShape(99.dp))
                            .background(fc.textPrimary)
                            .clickable(role = Role.Button) {
                                if (session.status == "PAUSED") onResume() else onPause()
                            },
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            if (session.status == "PAUSED") Icons.Default.PlayArrow else Icons.Default.Pause,
                            contentDescription = null,
                            tint = fc.onPrimaryButton,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (session.status == "PAUSED") "Resume" else "Pause",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = fc.onPrimaryButton,
                        )
                    }
                    Row(
                        Modifier
                            .weight(1f)
                            .height(52.dp)
                            .clip(RoundedCornerShape(99.dp))
                            .background(fc.nothingRed)
                            .clickable(role = Role.Button) {
                                onFinish(notes)
                                onBack()
                            },
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = null, tint = fc.onNothingRed, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "Finish",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = fc.onNothingRed,
                        )
                    }
                }
                if (session.status == "PAUSED") {
                    Text(
                        "Discard Workout",
                        fontFamily = FitnessTypography.NumericFont,
                        fontSize = 11.sp,
                        color = fc.textSecondary,
                        modifier = Modifier.clickable(role = Role.Button) {
                            onDiscard()
                            onBack()
                        },
                    )
                }
            } else {
                Text(
                    "Screen lock active · Tap lock icon at top to unlock controls.",
                    fontFamily = FitnessTypography.NumericFont,
                    fontSize = 11.sp,
                    color = fc.nothingRed,
                )
            }
        }
    }
}

@Composable
fun FitnessWorkoutDetailScreen(
    workoutId: Long,
    vm: FitnessViewModel,
    onBack: () -> Unit,
) {
    val fc = LocalFitnessColors.current
    val context = LocalContext.current
    val session by vm.workoutById(workoutId).collectAsStateWithLifecycle(null)
    val splits by vm.splitsForWorkout(workoutId).collectAsStateWithLifecycle(emptyList())
    val gpsPoints by vm.gpsForWorkout(workoutId).collectAsStateWithLifecycle(emptyList())
    val sets by vm.setsForWorkout(workoutId).collectAsStateWithLifecycle(emptyList())
    var replayProgress by remember { mutableFloatStateOf(1f) }
    var replaying by remember { mutableStateOf(false) }

    LaunchedEffect(replaying) {
        if (replaying) {
            replayProgress = 0f
            while (replayProgress < 1f && replaying) {
                delay(40L)
                replayProgress = (replayProgress + 0.025f).coerceAtMost(1f)
            }
            replaying = false
        }
    }

    FitnessScaffold(
        title = session?.title ?: "Workout Summary",
        onBack = onBack,
        trailing = {
            val s = session
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (s != null && gpsPoints.isNotEmpty()) {
                    Box(
                        Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(fc.cardBg)
                            .border(1.dp, fc.border, CircleShape)
                            .clickable(role = Role.Button) {
                                val gpx = WorkoutEngine.exportGpx(s, gpsPoints)
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "application/gpx+xml"
                                    putExtra(Intent.EXTRA_SUBJECT, "${s.title}.gpx")
                                    putExtra(Intent.EXTRA_TEXT, gpx)
                                }
                                context.startActivity(Intent.createChooser(shareIntent, "Export GPX Route"))
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Default.Share, contentDescription = "Export GPX", tint = fc.distanceMetric, modifier = Modifier.size(18.dp))
                    }
                }
                if (s != null) {
                    Box(
                        Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(fc.cardBg)
                            .border(1.dp, fc.border, CircleShape)
                            .clickable(role = Role.Button) {
                                vm.deleteWorkout(workoutId)
                                onBack()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete Workout", tint = fc.nothingRed, modifier = Modifier.size(18.dp))
                    }
                } else {
                    Spacer(Modifier.size(40.dp))
                }
            }
        },
    ) {
        val s = session
        if (s == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Loading workout...", color = fc.textSecondary)
            }
            return@FitnessScaffold
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FitnessMetricCard(
                        title = "Duration",
                        value = "${(s.activeElapsedMs / 60_000L).coerceAtLeast(1)}",
                        unit = "min",
                        accentColor = fc.exerciseRing,
                        modifier = Modifier.weight(1f),
                    )
                    FitnessMetricCard(
                        title = "Active Energy",
                        value = "${s.activeCalories.roundToInt()}",
                        unit = "kcal",
                        accentColor = fc.moveRing,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            if (s.distanceMeters > 0f || gpsPoints.isNotEmpty()) {
                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FitnessMetricCard(
                            title = "Distance",
                            value = String.format(Locale.US, "%.2f", s.distanceMeters / 1000f),
                            unit = "km",
                            accentColor = fc.distanceMetric,
                            modifier = Modifier.weight(1f),
                        )
                        FitnessMetricCard(
                            title = "Avg Pace · Elev",
                            value = WorkoutEngine.formatPace(s.avgPaceSecPerKm),
                            unit = "+${s.elevationGainM.roundToInt()}m",
                            accentColor = fc.stepsRing,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
            if (gpsPoints.size >= 2) {
                item {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(fc.cardBg)
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("GPS Route & Replay (${gpsPoints.size} pts)", style = MaterialTheme.typography.titleSmall, color = fc.textPrimary)
                            Text(
                                if (replaying) "Stop" else "Replay",
                                style = MaterialTheme.typography.labelLarge,
                                color = fc.distanceMetric,
                                modifier = Modifier.clickable(role = Role.Button) { replaying = !replaying },
                            )
                        }
                        GpsRouteCanvas(points = gpsPoints, progress = replayProgress)
                        Slider(value = replayProgress, onValueChange = { replaying = false; replayProgress = it })
                    }
                }
            }
            if (splits.isNotEmpty()) {
                item { FitnessSectionHeader("Kilometer Splits") }
                items(splits, key = { it.id }) { sp ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(fc.cardBg)
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("KM ${sp.splitIndex}", style = MaterialTheme.typography.titleSmall, color = fc.textPrimary)
                        Text(WorkoutEngine.formatPace(sp.paceSecPerKm), style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FitnessTypography.NumericFont), color = fc.distanceMetric)
                    }
                }
            }
            if (sets.isNotEmpty()) {
                val vol = sets.sumOf { (it.reps * it.weightKg).toDouble() }
                item {
                    FitnessSectionHeader("Strength Volume (${vol.roundToInt()} kg)")
                }
                items(sets, key = { it.id }) { set ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(fc.cardBg)
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("${set.exerciseName} · #${set.setIndex}", style = MaterialTheme.typography.bodyMedium, color = fc.textPrimary)
                        Text(
                            "${set.weightKg} kg × ${set.reps}" + if (set.isPr) " PR" else "",
                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FitnessTypography.NumericFont),
                            color = if (set.isPr) fc.moveRing else fc.exerciseRing,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GpsRouteCanvas(points: List<GpsPointEntity>, progress: Float) {
    val fc = LocalFitnessColors.current
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(190.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(fc.screenBg),
    ) {
        val minLat = points.minOf { it.latitude }
        val maxLat = points.maxOf { it.latitude }
        val minLon = points.minOf { it.longitude }
        val maxLon = points.maxOf { it.longitude }
        val latSpan = (maxLat - minLat).coerceAtLeast(0.0002)
        val lonSpan = (maxLon - minLon).coerceAtLeast(0.0002)
        val pad = 24f
        val mapped = points.map { pt ->
            val x = pad + (((pt.longitude - minLon) / lonSpan) * (size.width - pad * 2f)).toFloat()
            val y = pad + ((1.0 - (pt.latitude - minLat) / latSpan) * (size.height - pad * 2f)).toFloat()
            Offset(x, y)
        }
        val visibleCount = (mapped.size * progress).roundToInt().coerceIn(1, mapped.size)
        val path = Path().apply {
            moveTo(mapped.first().x, mapped.first().y)
            for (i in 1 until visibleCount) lineTo(mapped[i].x, mapped[i].y)
        }
        drawPath(path, color = fc.distanceMetric, style = Stroke(width = 7f, cap = StrokeCap.Round))
        drawCircle(color = fc.exerciseRing, radius = 10f, center = mapped.first())
        drawCircle(color = fc.moveRing, radius = 11f, center = mapped[visibleCount - 1])
    }
}

/**
 * Stitch `strength_rest_timer_nothing_island`: 36-dot rest countdown ring with set context & +/-15s adjustment.
 */
@Composable
fun FitnessRestTimerScreen(
    state: FitnessUiState,
    onStartRest: (seconds: Int, label: String) -> Unit,
    onAdjustRest: (deltaSec: Int) -> Unit,
    onSkipRest: () -> Unit,
    onOpenExercises: () -> Unit,
    onBack: () -> Unit,
) {
    val fc = LocalFitnessColors.current
    val lw = state.liveWorkout
    val active = lw.restRemainingSec > 0
    val displayTotal = if (lw.restTotalSec > 0) lw.restTotalSec else 90
    val displayRem = if (active) lw.restRemainingSec else displayTotal
    val lastSet = state.allSets.lastOrNull()
    val nextExercise = state.exercises.firstOrNull { it.id != lastSet?.exerciseId } ?: state.exercises.firstOrNull()
    val setIdx = lastSet?.setIndex ?: 1

    FitnessScaffold(
        title = lastSet?.exerciseName ?: "Dumbbell Bench Press",
        subtitle = "STRENGTH · SET $setIdx OF 4",
        onBack = onBack,
    ) {
        Column(Modifier.fillMaxSize()) {
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                item {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .background(fc.cardBg)
                            .border(1.dp, fc.border, RoundedCornerShape(24.dp))
                            .padding(horizontal = 20.dp, vertical = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Text(
                            "RECOVERY INTERVAL",
                            fontFamily = FitnessTypography.NumericFont,
                            fontSize = 11.sp,
                            letterSpacing = 1.sp,
                            color = fc.textSecondary,
                        )
                        FitnessRestCountdownRing(remainingSec = displayRem, totalSec = displayTotal)
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(fc.elevatedSurface)
                                    .border(1.dp, fc.border, RoundedCornerShape(99.dp))
                                    .clickable(role = Role.Button) { onAdjustRest(-15) }
                                    .padding(horizontal = 22.dp, vertical = 12.dp),
                                contentAlignment = Alignment.Center,
                            ) { Text("-15s", fontFamily = FitnessTypography.NumericFont, fontSize = 12.sp, color = fc.textPrimary) }
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(fc.elevatedSurface)
                                    .border(1.dp, fc.border, RoundedCornerShape(99.dp))
                                    .clickable(role = Role.Button) { onAdjustRest(15) }
                                    .padding(horizontal = 22.dp, vertical = 12.dp),
                                contentAlignment = Alignment.Center,
                            ) { Text("+15s", fontFamily = FitnessTypography.NumericFont, fontSize = 12.sp, color = fc.textPrimary) }
                        }
                        if (!active) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(45, 60, 90, 120).forEach { sec ->
                                    val sel = displayTotal == sec
                                    Box(
                                        Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(99.dp))
                                            .background(if (sel) fc.textPrimary else fc.secondaryBg)
                                            .border(1.dp, fc.border, RoundedCornerShape(99.dp))
                                            .clickable(role = Role.Button) { onStartRest(sec, "Rest Timer") }
                                            .padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            "${sec}s",
                                            fontFamily = FitnessTypography.NumericFont,
                                            fontSize = 11.sp,
                                            color = if (sel) fc.onPrimaryButton else fc.textPrimary,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Completed Set & Previous Performance 3-tile card
                item {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .background(fc.cardBg)
                            .border(1.dp, fc.border, RoundedCornerShape(24.dp))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("SET $setIdx LOGGED", fontFamily = FitnessTypography.NumericFont, fontSize = 11.sp, letterSpacing = 1.sp, color = fc.textSecondary)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                Box(Modifier.size(7.dp).clip(CircleShape).background(fc.nothingRed))
                                Text("COMPLETED", fontFamily = FitnessTypography.NumericFont, fontSize = 11.sp, color = fc.textPrimary)
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Column(
                                Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(fc.elevatedSurface)
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Text("WEIGHT", fontFamily = FitnessTypography.NumericFont, fontSize = 10.sp, color = fc.textSecondary)
                                Text(
                                    lastSet?.let { "${it.weightKg.roundToInt()} kg" } ?: "—",
                                    fontFamily = FitnessTypography.DisplayFont,
                                    fontSize = 20.sp,
                                    color = fc.textPrimary,
                                )
                            }
                            Column(
                                Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(fc.elevatedSurface)
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Text("REPS", fontFamily = FitnessTypography.NumericFont, fontSize = 10.sp, color = fc.textSecondary)
                                Text(
                                    lastSet?.let { "${it.reps}" } ?: "—",
                                    fontFamily = FitnessTypography.DisplayFont,
                                    fontSize = 20.sp,
                                    color = fc.textPrimary,
                                )
                            }
                            Column(
                                Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(fc.elevatedSurface)
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Text("PREV", fontFamily = FitnessTypography.NumericFont, fontSize = 10.sp, color = fc.textSecondary)
                                val prevText = lastSet?.let { "${WorkoutEngine.estimateOneRm(it.weightKg, it.reps).roundToInt()}kg" } ?: "—"
                                Text(
                                    prevText,
                                    fontFamily = FitnessTypography.DisplayFont,
                                    fontSize = 20.sp,
                                    color = fc.textSecondary,
                                )
                            }
                        }
                    }
                }

                if (nextExercise != null) {
                    item {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(24.dp))
                                .background(fc.cardBg)
                                .border(1.dp, fc.border, RoundedCornerShape(24.dp))
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("NEXT UP · SET ${setIdx + 1} / 4", fontFamily = FitnessTypography.NumericFont, fontSize = 10.sp, letterSpacing = 1.sp, color = fc.textSecondary)
                                Text(nextExercise.name, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = fc.textPrimary)
                                Text("${nextExercise.primaryMuscle} · ${nextExercise.equipment}", fontFamily = FitnessTypography.NumericFont, fontSize = 11.sp, color = fc.textSecondary)
                            }
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(fc.elevatedSurface)
                                    .border(1.dp, fc.border, RoundedCornerShape(99.dp))
                                    .clickable(role = Role.Button, onClick = onOpenExercises)
                                    .padding(horizontal = 14.dp, vertical = 9.dp),
                            ) { Text("Replace", fontFamily = FitnessTypography.NumericFont, fontSize = 11.sp, color = fc.textPrimary) }
                        }
                    }
                }
            }

            // Sticky Bottom Primary CTA
            HorizontalDivider(thickness = 1.dp, color = fc.border)
            Box(
                Modifier
                    .fillMaxWidth()
                    .background(fc.screenBg)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(fc.textPrimary)
                        .clickable(role = Role.Button) {
                            if (active) onSkipRest() else onStartRest(displayTotal, "Rest Timer")
                        },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (active) "Skip rest · Start Set ${setIdx + 1}" else "Start ${displayTotal}s Rest",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = fc.onPrimaryButton,
                    )
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = fc.onPrimaryButton, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

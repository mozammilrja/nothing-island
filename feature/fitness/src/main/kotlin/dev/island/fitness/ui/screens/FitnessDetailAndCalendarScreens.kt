package dev.island.fitness.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import dev.island.fitness.design.LocalFitnessThemeToggle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.island.fitness.design.FitnessActivityRings
import dev.island.fitness.design.FitnessBarChart
import dev.island.fitness.design.FitnessCalendar
import dev.island.fitness.design.FitnessLineChart
import dev.island.fitness.design.FitnessMetricCard
import dev.island.fitness.design.FitnessTypography
import dev.island.fitness.design.FitnessWeeklyRings
import dev.island.fitness.design.LocalFitnessColors
import dev.island.fitness.design.WeeklyRingDay
import dev.island.fitness.ui.FitnessUiState
import dev.island.fitness.ui.rememberLocale
import dev.island.fitness.workout.WorkoutEngine
import dev.island.model.RingGoals
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun FitnessScaffold(
    title: String,
    onBack: () -> Unit,
    subtitle: String? = null,
    centerContent: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val fc = LocalFitnessColors.current
    val toggleTheme = LocalFitnessThemeToggle.current
    Column(
        Modifier
            .fillMaxSize()
            .background(fc.screenBg)
            .statusBarsPadding(),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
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
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                when {
                    centerContent != null -> centerContent()
                    subtitle != null -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            subtitle.uppercase(Locale.US),
                            fontFamily = FitnessTypography.NumericFont,
                            fontSize = 10.sp,
                            letterSpacing = 1.1.sp,
                            color = fc.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            title,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = fc.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    else -> Text(
                        title.uppercase(Locale.US),
                        fontFamily = FitnessTypography.DisplayFont,
                        fontSize = 24.sp,
                        letterSpacing = 0.5.sp,
                        color = fc.textPrimary,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (trailing != null) {
                    trailing()
                } else if (toggleTheme != null) {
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
                } else {
                    Spacer(Modifier.size(40.dp))
                }
            }
        }
        HorizontalDivider(thickness = 1.dp, color = fc.border)
        content()
    }
}

@Composable
fun FitnessMetricDetailScreen(
    metric: String,
    state: FitnessUiState,
    onBack: () -> Unit,
    onSelectDay: (Long) -> Unit,
) {
    val fc = LocalFitnessColors.current
    var rangeIdx by remember { mutableIntStateOf(1) } // 0=D, 1=W, 2=M, 3=Y
    val rangeLabels = listOf("D", "W", "M", "Y")
    val daysWindow = when (rangeIdx) {
        0 -> 1
        1 -> 7
        2 -> 30
        else -> 365
    }
    val today = LocalDate.ofEpochDay(state.todayEpochDay)
    val startDay = state.todayEpochDay - (daysWindow - 1)
    val stepsMap = remember(state.stepsHistory) { state.stepsHistory.associateBy { it.epochDay } }
    val dailyMap = remember(state.dailyHistory) { state.dailyHistory.associateBy { it.epochDay } }

    val (title, unit, accent) = when (metric.uppercase()) {
        "DISTANCE" -> Triple("Distance", "km", fc.distanceMetric)
        "MOVE" -> Triple("Move Calories", "kcal", fc.moveRing)
        "EXERCISE" -> Triple("Exercise Minutes", "min", fc.exerciseRing)
        "WORKOUT_FREQ" -> Triple("Workout Frequency", "workouts", fc.exerciseRing)
        "WALK_PACE" -> Triple("Walking Pace", "sec/km", fc.distanceMetric)
        "RUN_PACE" -> Triple("Running Pace", "sec/km", fc.moveRing)
        "VOLUME" -> Triple("Training Volume", "kg", fc.stepMetric)
        "STREAKS" -> Triple("Activity Streaks", "days", fc.stepsRing)
        else -> Triple("Step Count", "steps", fc.stepMetric)
    }

    val streaks = remember(state.dailyHistory, state.stepsHistory, state.todayEpochDay) { state.activityStreaks() }
    val series: List<Pair<String, Float>> = remember(metric, rangeIdx, state.todayEpochDay, state.stepsHistory, state.dailyHistory, state.hourlyToday, state.workouts, state.allSets) {
        if (rangeIdx == 0 && metric.uppercase() == "STEPS") {
            (0..23).map { h ->
                val v = state.hourlyToday.firstOrNull { it.hourOfDay == h }?.steps?.toFloat() ?: 0f
                String.format(Locale.US, "%02d", h) to v
            }
        } else {
            val bucketDays = if (daysWindow > 60) 30 else 1
            val buckets = (startDay..state.todayEpochDay).chunked(bucketDays)
            buckets.map { group ->
                val label = LocalDate.ofEpochDay(group.first()).format(DateTimeFormatter.ofPattern(if (daysWindow > 60) "MMM" else "d", Locale.getDefault()))
                val v = when (metric.uppercase()) {
                    "DISTANCE" -> group.map { (dailyMap[it]?.distanceMeters ?: 0f) / 1000f }.sum()
                    "MOVE" -> group.map { dailyMap[it]?.moveKcal ?: 0f }.average().toFloat()
                    "EXERCISE" -> group.map { dailyMap[it]?.exerciseMinutes?.toFloat() ?: 0f }.average().toFloat()
                    "STREAKS" -> group.maxOf { streaks.lengthOn(it) }.toFloat()
                    "RUN_PACE", "WALK_PACE" -> {
                        val run = metric.equals("RUN_PACE", ignoreCase = true)
                        val matching = state.workouts.filter {
                            val day = java.time.Instant.ofEpochMilli(it.startedAtWallMs)
                                .atZone(java.time.ZoneId.systemDefault()).toLocalDate().toEpochDay()
                            day in group && it.avgPaceSecPerKm > 0f &&
                                (if (run) it.type.contains("RUN") else it.type.contains("WALK") || it.type == "HIKING")
                        }
                        if (matching.isEmpty()) 0f else matching.map { it.avgPaceSecPerKm }.average().toFloat()
                    }
                    "WORKOUT_FREQ" -> group.map { dailyMap[it]?.workoutsCount?.toFloat() ?: 0f }.sum()
                    "VOLUME" -> {
                        val sMs = LocalDate.ofEpochDay(group.first()).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
                        val eMs = LocalDate.ofEpochDay(group.last()).plusDays(1).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
                        state.allSets.filter { it.loggedAtWallMs in sMs until eMs }.sumOf { (it.reps * it.weightKg).toDouble() }.toFloat()
                    }
                    else -> group.map { (stepsMap[it]?.steps ?: 0).toFloat() }.average().toFloat()
                }
                label to v
            }
        }
    }

    val samples = if (metric.endsWith("_PACE", ignoreCase = true)) series.filter { it.second > 0f } else series
    val avgVal = if (samples.isEmpty()) 0f else samples.map { it.second }.average().toFloat()
    val maxVal = series.maxOfOrNull { it.second } ?: 0f

    FitnessScaffold(title = title, onBack = onBack) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (metric.uppercase() in setOf("MOVE", "EXERCISE", "STEPS", "DISTANCE")) {
                item {
                    FitnessWeeklyRings(days = state.weeklyRings, selectedEpochDay = state.selectedDay, onSelectDay = onSelectDay)
                }
                item {
                    val goals = state.todayGoals
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(fc.cardBg)
                            .border(1.dp, fc.border, RoundedCornerShape(22.dp))
                            .padding(16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        FitnessActivityRings(
                            moveProgress = goals.moveProgress(state.todayMoveKcal),
                            exerciseProgress = goals.exerciseProgress(state.todayExerciseMin.toFloat()),
                            stepsProgress = goals.stepsProgress(state.todaySteps),
                            size = 178.dp,
                            strokeWidth = 18.dp,
                        )
                    }
                }
            }

            item {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(fc.cardBg)
                        .border(1.dp, fc.border, RoundedCornerShape(14.dp))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    rangeLabels.forEachIndexed { idx, lbl ->
                        val sel = idx == rangeIdx
                        Box(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (sel) fc.nothingRed else Color.Transparent)
                                .clickable(role = Role.Button) { rangeIdx = idx }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                lbl,
                                fontFamily = FitnessTypography.NumericFont,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (sel) fc.onNothingRed else fc.textSecondary,
                            )
                        }
                    }
                }
            }

            item {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(fc.cardBg)
                        .border(1.dp, fc.border, RoundedCornerShape(22.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        "${if (avgVal >= 100f) avgVal.roundToInt() else String.format(Locale.US, "%.1f", avgVal)} $unit",
                        fontFamily = FitnessTypography.DisplayFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 28.sp,
                        color = accent,
                    )
                    Text(
                        "Range average (${today.minusDays((daysWindow - 1).toLong())} – $today)".uppercase(Locale.US),
                        fontFamily = FitnessTypography.NumericFont,
                        fontSize = 10.sp,
                        color = fc.textSecondary,
                    )
                    if (metric.uppercase() == "VOLUME" || metric.uppercase() == "DISTANCE") {
                        FitnessLineChart(
                            labels = series.map { it.first },
                            values = series.map { it.second },
                            lineColor = accent,
                            unitSuffix = unit,
                        )
                    } else {
                        FitnessBarChart(
                            labels = series.map { it.first },
                            values = series.map { it.second },
                            barColor = accent,
                            unitSuffix = unit,
                        )
                    }
                }
            }

            item {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    FitnessMetricCard(
                        title = "Peak Value",
                        value = if (maxVal >= 100f) "${maxVal.roundToInt()}" else String.format(Locale.US, "%.1f", maxVal),
                        unit = unit,
                        accentColor = accent,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                    FitnessMetricCard(
                        title = "Best Streak",
                        value = "${streaks.best}",
                        unit = "days",
                        accentColor = fc.stepsRing,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                }
            }

            if (metric.uppercase() == "RUN_PACE" || metric.uppercase() == "WALK_PACE") {
                val filtered = state.workouts.filter {
                    if (metric.uppercase() == "RUN_PACE") it.type.contains("RUN") else it.type.contains("WALK") || it.type == "HIKING"
                }
                item {
                    val bestPace = filtered.filter { it.avgPaceSecPerKm > 0f }.minOfOrNull { it.avgPaceSecPerKm } ?: 0f
                    FitnessMetricCard(
                        title = "Best Pace Record",
                        value = WorkoutEngine.formatPace(bestPace),
                        unit = "",
                        accentColor = accent,
                        subtitle = "${filtered.size} recorded sessions in database",
                    )
                }
            }
        }
    }
}

@Composable
fun FitnessCalendarScreen(
    state: FitnessUiState,
    onSelectDay: (Long) -> Unit,
    onBack: () -> Unit,
) {
    val fc = LocalFitnessColors.current
    var monthOffset by remember { mutableIntStateOf(0) }
    val ym = remember(monthOffset) { YearMonth.now().plusMonths(monthOffset.toLong()) }
    val firstOfMonth = ym.atDay(1)
    val offset = firstOfMonth.dayOfWeek.value - 1 // Monday=0..Sunday=6
    val stepsMap = remember(state.stepsHistory) { state.stepsHistory.associateBy { it.epochDay } }
    val dailyMap = remember(state.dailyHistory) { state.dailyHistory.associateBy { it.epochDay } }

    val monthDays = remember(ym, state.stepsHistory, state.dailyHistory, state.profile) {
        (1..ym.lengthOfMonth()).map { dom ->
            val day = ym.atDay(dom).toEpochDay()
            val d = dailyMap[day]
            val st = stepsMap[day]?.steps ?: 0
            val g = RingGoals(
                d?.moveGoalKcal ?: state.profile.moveGoalKcal,
                d?.exerciseGoalMin ?: state.profile.exerciseGoalMin,
                d?.stepsGoal ?: state.profile.stepsGoal,
            )
            WeeklyRingDay(
                epochDay = day,
                shortDay = dom.toString(),
                moveProgress = g.moveProgress(d?.moveKcal ?: 0f),
                exerciseProgress = g.exerciseProgress((d?.exerciseMinutes ?: 0).toFloat()),
                stepsProgress = g.stepsProgress(st),
            )
        }
    }

    val selDaily = dailyMap[state.selectedDay]
    val selSteps = stepsMap[state.selectedDay]?.steps ?: 0
    val selDate = LocalDate.ofEpochDay(state.selectedDay)

    FitnessScaffold(title = "Activity Calendar", onBack = onBack) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        "< Previous",
                        style = MaterialTheme.typography.labelLarge,
                        color = fc.moveRing,
                        modifier = Modifier.clickable(role = Role.Button) { monthOffset-- }.padding(6.dp),
                    )
                    Text(
                        "Next >",
                        style = MaterialTheme.typography.labelLarge,
                        color = fc.moveRing,
                        modifier = Modifier.clickable(role = Role.Button) { if (monthOffset < 0) monthOffset++ }.padding(6.dp),
                    )
                }
            }
            item {
                FitnessCalendar(
                    monthTitle = ym.format(DateTimeFormatter.ofPattern("MMMM yyyy", rememberLocale())),
                    firstDayOffset = offset,
                    days = monthDays,
                    selectedEpochDay = state.selectedDay,
                    onSelectDay = onSelectDay,
                )
            }
            item {
                val g = RingGoals(
                    selDaily?.moveGoalKcal ?: state.profile.moveGoalKcal,
                    selDaily?.exerciseGoalMin ?: state.profile.exerciseGoalMin,
                    selDaily?.stepsGoal ?: state.profile.stepsGoal,
                )
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(fc.cardBg)
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    FitnessActivityRings(
                        moveProgress = g.moveProgress(selDaily?.moveKcal ?: 0f),
                        exerciseProgress = g.exerciseProgress((selDaily?.exerciseMinutes ?: 0).toFloat()),
                        stepsProgress = g.stepsProgress(selSteps),
                        size = 92.dp,
                        strokeWidth = 10.dp,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(selDate.format(DateTimeFormatter.ofPattern("EEE, MMM d", rememberLocale())), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = fc.textPrimary)
                        Text("Move: ${(selDaily?.moveKcal ?: 0f).roundToInt()} / ${g.moveKcal} kcal", style = MaterialTheme.typography.bodySmall, color = fc.moveRing)
                        Text("Exercise: ${selDaily?.exerciseMinutes ?: 0} / ${g.exerciseMin} min", style = MaterialTheme.typography.bodySmall, color = fc.exerciseRing)
                        Text("Steps: $selSteps / ${g.steps}", style = MaterialTheme.typography.bodySmall, color = fc.stepsRing)
                    }
                }
            }
        }
    }
}

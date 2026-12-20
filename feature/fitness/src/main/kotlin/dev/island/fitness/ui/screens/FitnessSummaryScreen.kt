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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material.icons.filled.DirectionsWalk
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.MilitaryTech
import androidx.compose.material.icons.filled.MonitorWeight
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.island.fitness.design.FitnessActivityRings
import dev.island.fitness.design.FitnessBottomSheet
import dev.island.fitness.design.FitnessMetricCard
import dev.island.fitness.design.FitnessPermissionState
import dev.island.fitness.design.FitnessSegmentedProgressBar
import dev.island.fitness.design.FitnessTypography
import dev.island.fitness.design.FitnessWeeklyRings
import dev.island.fitness.design.LocalFitnessColors
import dev.island.fitness.design.LocalFitnessThemeToggle
import dev.island.fitness.design.workoutRowScale
import dev.island.fitness.ui.FitnessUiState
import dev.island.model.FitnessCardId
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

// Summary sections and two-column metric tiles are independently reorderable.
private val sections = listOf(
    FitnessCardId.RINGS, FitnessCardId.WEEKLY_RINGS, FitnessCardId.TRAINING_LOAD,
    FitnessCardId.RECENT_WORKOUTS, FitnessCardId.AWARDS, FitnessCardId.MINDFULNESS,
)
private val metrics = listOf(
    FitnessCardId.STEPS_DISTANCE, FitnessCardId.HYDRATION, FitnessCardId.SLEEP,
    FitnessCardId.BODY_WEIGHT, FitnessCardId.RECOVERY, FitnessCardId.NUTRITION,
)

private fun summaryOrder(saved: List<FitnessCardId>): List<FitnessCardId> {
    // The original profile stores all enum entries in declaration order for an unedited dashboard.
    if (saved == FitnessCardId.entries) return sections + metrics + FitnessCardId.TRENDS
    return saved.distinct().sortedBy { cardGroup(it) }
}

private fun cardGroup(card: FitnessCardId) = when (card) {
    in sections -> 0
    in metrics -> 1
    else -> 2
}

/**
 * Stitch `fitness_summary_nothing_island`: Main Fitness Summary Tab.
 */
@Composable
fun FitnessSummaryScreen(
    state: FitnessUiState,
    onSelectDay: (Long) -> Unit,
    onRequestActivityPermission: () -> Unit,
    onQuickAddWater: (Int) -> Unit,
    onSaveDashboardOrder: (List<FitnessCardId>) -> Unit,
    onResetDashboard: () -> Unit,
    onOpenCalendar: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenMetricDetail: (String) -> Unit,
    onOpenWorkouts: () -> Unit,
    onOpenActiveWorkout: () -> Unit,
    onOpenWorkoutDetail: (Long) -> Unit,
    onOpenExercises: () -> Unit,
    onOpenNutrition: () -> Unit,
    onOpenHydration: () -> Unit,
    onOpenSleep: () -> Unit,
    onOpenBody: () -> Unit,
    onOpenRecovery: () -> Unit,
    onOpenTrends: () -> Unit,
    onOpenAwards: () -> Unit,
    onOpenAllCategories: () -> Unit,
    onOpenFocusSetup: () -> Unit = onOpenProfile,
    onOpenGoalSetup: () -> Unit = onOpenProfile,
    onOpenRestTimer: () -> Unit = onOpenWorkouts,
    onOpenIslandStates: () -> Unit = onOpenProfile,
    onOpenOsWidgets: () -> Unit = onOpenAllCategories,
) {
    val fc = LocalFitnessColors.current
    val order = remember(state.dashboardOrder) { summaryOrder(state.dashboardOrder) }
    val toggleTheme = LocalFitnessThemeToggle.current
    var showEditSheet by remember { mutableStateOf(false) }
    var showMoreSheet by remember { mutableStateOf(false) }

    val selectedDate = remember(state.selectedDay) { LocalDate.ofEpochDay(state.selectedDay) }
    val dateHeader = remember(selectedDate) {
        selectedDate.format(DateTimeFormatter.ofPattern("EEE · d MMM yyyy", Locale.US)).uppercase(Locale.US)
    }

    val numFmt = remember { NumberFormat.getIntegerInstance(Locale.US) }
    val steps = state.todaySteps
    val moveKcal = state.todayMoveKcal
    val exerciseMin = state.todayExerciseMin
    val distanceKm = state.todayDistanceKm
    val goals = state.todayGoals

    val moveProgress = goals.moveProgress(moveKcal)
    val exProgress = goals.exerciseProgress(exerciseMin.toFloat())
    val stepsProgress = goals.stepsProgress(steps)

    val streaks = remember(state.dailyHistory, state.stepsHistory, state.todayEpochDay) { state.activityStreaks() }
    val streakDays = streaks.current
    val bestStreakDays = streaks.best

    val weeklyGoalsMet = remember(state.weeklyRings) {
        state.weeklyRings.count { d ->
            d.moveProgress >= 1f && d.exerciseProgress >= 1f && d.stepsProgress >= 1f
        }
    }

    val todayWorkouts = remember(state.workouts, state.selectedDay) {
        val zone = java.time.ZoneId.systemDefault()
        state.workouts.filter { w ->
            java.time.Instant.ofEpochMilli(w.startedAtWallMs).atZone(zone).toLocalDate().toEpochDay() == state.selectedDay
        }
    }
    val todayWorkoutMinutes = remember(todayWorkouts) {
        (todayWorkouts.sumOf { it.activeElapsedMs } / 60_000L).toInt()
    }
    val latestSleep = state.sleepLogs.firstOrNull { !it.isNap }
    val latestWeight = state.bodyMetrics.firstOrNull()
    val firstRoutine = state.routines.firstOrNull()
    val unlockedAwards = remember(state.awards) { state.awards.count { it.unlockedAtWallMs != null } }
    val latestAward = remember(state.awards) { state.awards.firstOrNull { it.unlockedAtWallMs != null } }

    Column(
        Modifier
            .fillMaxSize()
            .background(fc.screenBg)
            .statusBarsPadding(),
    ) {
        // Stitch Header: Date + DotGothic16 "FITNESS" + Theme / Calendar / More circular controls
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    dateHeader,
                    fontFamily = FitnessTypography.NumericFont,
                    fontSize = 11.sp,
                    letterSpacing = 1.sp,
                    color = fc.textSecondary,
                    maxLines = 1,
                )
                Text(
                    "FITNESS",
                    fontFamily = FitnessTypography.DisplayFont,
                    fontSize = 32.sp,
                    color = fc.textPrimary,
                    maxLines = 1,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                CircleHeaderButton(
                    icon = Icons.Default.Contrast,
                    description = "Toggle Theme",
                    onClick = { toggleTheme?.invoke() ?: onOpenProfile() },
                )
                CircleHeaderButton(
                    icon = Icons.Default.CalendarToday,
                    description = "Fitness Calendar",
                    onClick = onOpenCalendar,
                )
                CircleHeaderButton(
                    icon = Icons.Default.MoreVert,
                    description = "Fitness Options",
                    onClick = { showMoreSheet = true },
                )
            }
        }
        HorizontalDivider(thickness = 1.dp, color = fc.border)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            if (!state.capabilities.activityPermissionGranted) {
                item {
                    FitnessPermissionState(
                        title = "Enable Physical Activity Sensor",
                        rationale = "Tracks steps in real time using your Nothing Phone step counter without fabricating data.",
                        buttonLabel = "Allow",
                        onGrant = onRequestActivityPermission,
                    )
                }
            }

            if (state.liveWorkout.session != null) {
                val active = state.liveWorkout.session
                item {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(fc.elevatedSurface)
                            .border(1.dp, fc.nothingRed, RoundedCornerShape(20.dp))
                            .clickable(role = Role.Button, onClick = onOpenActiveWorkout)
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Box(Modifier.size(7.dp).clip(CircleShape).background(fc.nothingRed))
                                Text("LIVE WORKOUT ACTIVE", fontFamily = FitnessTypography.NumericFont, fontSize = 10.sp, letterSpacing = 1.4.sp, color = fc.nothingRed)
                            }
                            Text(active.title, fontFamily = FitnessTypography.DisplayFont, fontSize = 20.sp, color = fc.textPrimary)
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

            val renderSection = mutableMapOf<FitnessCardId, LazyListScope.() -> Unit>()
            // 1. Daily Activity — Nothing Dot-Matrix Concentric Rings
            renderSection[FitnessCardId.RINGS] = {
                item(key = FitnessCardId.RINGS.name) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .background(fc.cardBg)
                            .border(1.dp, fc.border, RoundedCornerShape(24.dp))
                            .clickable(role = Role.Button) { onOpenMetricDetail("MOVE") }
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("DAILY ACTIVITY", fontFamily = FitnessTypography.NumericFont, fontSize = 11.sp, letterSpacing = 1.sp, color = fc.textSecondary)
                            Text(
                                when {
                                    state.profile.goalsPaused -> "RINGS PAUSED"
                                    streakDays > 0 -> "${streakDays}D STREAK"
                                    else -> "PHONE SENSORS"
                                },
                                fontFamily = FitnessTypography.NumericFont,
                                fontSize = 11.sp,
                                color = if (streakDays > 0) fc.nothingRed else fc.textSecondary,
                            )
                        }
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            FitnessActivityRings(
                                moveProgress = moveProgress,
                                exerciseProgress = exProgress,
                                stepsProgress = stepsProgress,
                                size = 144.dp,
                                strokeWidth = 14.dp,
                            )
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                RingBreakdownRow(
                                    label = "STEPS",
                                    dotColor = fc.stepsRing,
                                    remaining = "${numFmt.format((goals.steps - steps).coerceAtLeast(0))} left",
                                    current = numFmt.format(steps),
                                    target = "/ ${numFmt.format(goals.steps)}",
                                )
                                RingBreakdownRow(
                                    label = "ACTIVE KCAL",
                                    dotColor = fc.nothingRed,
                                    remaining = "${(goals.moveKcal - moveKcal.roundToInt()).coerceAtLeast(0)} left",
                                    current = numFmt.format(moveKcal.roundToInt()),
                                    target = "/ ${numFmt.format(goals.moveKcal)}",
                                )
                                RingBreakdownRow(
                                    label = "EXERCISE",
                                    dotColor = fc.exerciseRing,
                                    remaining = "${(goals.exerciseMin - exerciseMin).coerceAtLeast(0)}m left",
                                    current = "$exerciseMin",
                                    target = "/ ${goals.exerciseMin} min",
                                )
                            }
                        }
                    }
                }
            }

            // 2. Weekly Activity Card
            renderSection[FitnessCardId.WEEKLY_RINGS] = {
                item(key = FitnessCardId.WEEKLY_RINGS.name) {
                    FitnessWeeklyRings(
                        days = state.weeklyRings,
                        selectedEpochDay = state.selectedDay,
                        onSelectDay = onSelectDay,
                        headerTitle = "WEEKLY ACTIVITY",
                        headerTrailing = "$weeklyGoalsMet / 7 GOALS",
                        onHeaderClick = onOpenCalendar,
                    )
                }
            }

            // 5. Today's Training Plan & Load
            renderSection[FitnessCardId.TRAINING_LOAD] = {
                item(key = FitnessCardId.TRAINING_LOAD.name) {
                    val loadStatus = when {
                        state.recovery.acuteLoadRatio >= 1.35f -> "HIGH"
                        state.recovery.weeklyWorkoutCount == 0 -> "READY"
                        else -> "OPTIMAL"
                    }
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .background(fc.cardBg)
                            .border(1.dp, fc.border, RoundedCornerShape(24.dp))
                            .clickable(role = Role.Button, onClick = onOpenExercises)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("TODAY'S TRAINING PLAN", fontFamily = FitnessTypography.NumericFont, fontSize = 11.sp, letterSpacing = 1.sp, color = fc.textSecondary)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                Box(Modifier.size(6.dp).clip(CircleShape).background(fc.nothingRed))
                                Text("LOAD: $loadStatus", fontFamily = FitnessTypography.NumericFont, fontSize = 11.sp, color = fc.textPrimary)
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    firstRoutine?.name ?: "Upper Body Strength",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = fc.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    "${firstRoutine?.exerciseIdsCsv?.split(',')?.count { it.isNotBlank() } ?: 6} exercises · Est. 45 min",
                                    fontFamily = FitnessTypography.NumericFont,
                                    fontSize = 11.sp,
                                    color = fc.textSecondary,
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(fc.textPrimary)
                                    .clickable(role = Role.Button, onClick = onOpenWorkouts)
                                    .padding(horizontal = 18.dp, vertical = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("Start", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold), color = fc.onPrimaryButton)
                            }
                        }
                    }
                }
            }

            // 6. Recent Activity
            renderSection[FitnessCardId.RECENT_WORKOUTS] = {
                item(key = FitnessCardId.RECENT_WORKOUTS.name) {
                    val scale = workoutRowScale()
                    Column(Modifier.testTag("recentActivity"), verticalArrangement = Arrangement.spacedBy(8.dp * scale)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "RECENT ACTIVITY",
                                fontFamily = FitnessTypography.NumericFont,
                                fontSize = 12.sp * scale,
                                lineHeight = 14.sp * scale,
                                letterSpacing = 0.8.sp * scale,
                                fontWeight = FontWeight.Medium,
                                color = fc.textSecondary,
                            )
                            Text(
                                "ALL WORKOUTS",
                                fontFamily = FitnessTypography.NumericFont,
                                fontSize = 12.sp * scale,
                                lineHeight = 14.sp * scale,
                                letterSpacing = 0.2.sp * scale,
                                color = fc.textSecondary,
                                modifier = Modifier.clickable(role = Role.Button, onClick = onOpenWorkouts),
                            )
                        }
                        if (state.workouts.isEmpty()) {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(fc.cardBg)
                                    .border(1.dp, fc.border, RoundedCornerShape(20.dp))
                                    .clickable(role = Role.Button, onClick = onOpenWorkouts)
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        "No Sessions Logged Yet",
                                        fontSize = 15.sp,
                                        lineHeight = 20.sp,
                                        letterSpacing = (-0.1).sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = fc.textPrimary,
                                    )
                                    Text(
                                        "Tap to start GPS running, walking, cycling or gym.",
                                        fontFamily = FitnessTypography.NumericFont,
                                        fontSize = 12.sp,
                                        lineHeight = 14.sp,
                                        color = fc.textSecondary,
                                    )
                                }
                                Box(
                                    Modifier.size(40.dp).clip(CircleShape).background(fc.nothingRed),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null, tint = fc.onNothingRed, modifier = Modifier.size(18.dp))
                                }
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp * scale)) {
                                state.workouts.take(2).forEach { w ->
                                    WorkoutHistoryRow(w, state, onOpenWorkoutDetail)
                                }
                            }
                        }
                    }
                }
            }

            // 7. Streak & Badges 2-Column Row
            renderSection[FitnessCardId.AWARDS] = {
                item(key = FitnessCardId.AWARDS.name) {
                    Row(
                        Modifier.fillMaxWidth().height(IntrinsicSize.Max),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(24.dp))
                                .background(fc.cardBg)
                                .border(1.dp, fc.border, RoundedCornerShape(24.dp))
                                .clickable(role = Role.Button, onClick = onOpenAwards)
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("STREAK", fontFamily = FitnessTypography.NumericFont, fontSize = 11.sp, letterSpacing = 1.sp, color = fc.textSecondary)
                                Box(Modifier.size(8.dp).clip(CircleShape).background(fc.nothingRed))
                            }
                            Text(
                                "$streakDays DAYS",
                                fontFamily = FitnessTypography.DisplayFont,
                                fontSize = 22.sp,
                                color = fc.textPrimary,
                            )
                            Text(
                                "Personal best: ${bestStreakDays}d",
                                fontFamily = FitnessTypography.NumericFont,
                                fontSize = 11.sp,
                                color = fc.textSecondary,
                            )
                        }
                        Column(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(24.dp))
                                .background(fc.cardBg)
                                .border(1.dp, fc.border, RoundedCornerShape(24.dp))
                                .clickable(role = Role.Button, onClick = onOpenAwards)
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("BADGES", fontFamily = FitnessTypography.NumericFont, fontSize = 11.sp, letterSpacing = 1.sp, color = fc.textSecondary)
                                Icon(Icons.Default.MilitaryTech, contentDescription = null, tint = fc.textSecondary, modifier = Modifier.size(17.dp))
                            }
                            Text(
                                String.format(Locale.US, "%02d / %02d", unlockedAwards, state.awards.size.coerceAtLeast(1)),
                                fontFamily = FitnessTypography.DisplayFont,
                                fontSize = 22.sp,
                                color = fc.textPrimary,
                            )
                            Text(
                                latestAward?.let { "Latest: ${it.title}" } ?: "Tap to view all",
                                fontFamily = FitnessTypography.NumericFont,
                                fontSize = 11.sp,
                                color = fc.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            renderSection[FitnessCardId.MINDFULNESS] = {
                item(key = FitnessCardId.MINDFULNESS.name) {
                    FitnessMetricCard(
                        title = "MEDITATION & BREATHING",
                        value = "${state.activeMindfulRemainingSec}s",
                        unit = "live",
                        accentColor = fc.nothingRed,
                        subtitle = "Guided breath cadence synced with Nothing Island",
                        icon = Icons.Default.Air,
                        showDot = false,
                        tintIconRed = true,
                        onClick = onOpenRecovery,
                    )
                }
            }

            // Keep quick actions and the metrics grid after the two leading sections.
            val visible = order.filter { it in sections && (it != FitnessCardId.MINDFULNESS || state.activeMindfulRemainingSec > 0) }
            val leading = visible.count { it == FitnessCardId.RINGS || it == FitnessCardId.WEEKLY_RINGS }
            visible.take(leading).forEach { renderSection.getValue(it).invoke(this) }

            // 3. Quick Actions
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "QUICK ACTIONS",
                        fontFamily = FitnessTypography.NumericFont,
                        fontSize = 11.sp,
                        letterSpacing = 1.sp,
                        color = fc.textSecondary,
                    )
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        QuickActionPill(
                            label = "START WORKOUT",
                            icon = Icons.Default.PlayArrow,
                            primaryRed = true,
                            onClick = onOpenWorkouts,
                        )
                        QuickActionPill(
                            label = "ACTIVE WORKOUT",
                            icon = Icons.Default.DirectionsRun,
                            primaryRed = false,
                            onClick = onOpenActiveWorkout,
                        )
                        QuickActionPill(
                            label = "REST TIMER",
                            icon = Icons.Default.HourglassTop,
                            primaryRed = false,
                            onClick = onOpenRestTimer,
                        )
                        QuickActionPill(
                            label = "SET RINGS",
                            icon = Icons.Default.TrackChanges,
                            primaryRed = false,
                            onClick = onOpenGoalSetup,
                        )
                        QuickActionPill(
                            label = "FOCUS SETUP",
                            icon = Icons.Default.CenterFocusStrong,
                            primaryRed = false,
                            onClick = onOpenFocusSetup,
                        )
                        QuickActionPill(
                            label = "LOG WATER",
                            icon = Icons.Default.WaterDrop,
                            primaryRed = false,
                            onClick = onOpenHydration,
                        )
                        QuickActionPill(
                            label = "LOG MEAL",
                            icon = Icons.Default.Restaurant,
                            primaryRed = false,
                            onClick = onOpenNutrition,
                        )
                        QuickActionPill(
                            label = "LOG WEIGHT",
                            icon = Icons.Default.MonitorWeight,
                            primaryRed = false,
                            onClick = onOpenBody,
                        )
                        QuickActionPill(
                            label = "LOG SLEEP",
                            icon = Icons.Default.Bedtime,
                            primaryRed = false,
                            onClick = onOpenSleep,
                        )
                        if (FitnessCardId.TRENDS in order) {
                            QuickActionPill("TRENDS", Icons.Default.Timeline, false, onOpenTrends)
                        }
                        QuickActionPill(
                            label = "BREATHING",
                            icon = Icons.Default.Air,
                            primaryRed = false,
                            onClick = onOpenRecovery,
                        )
                    }
                }
            }

            // 4. Modular 2-Column Activity Metrics Grid
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "ACTIVITY METRICS",
                            fontFamily = FitnessTypography.NumericFont,
                            fontSize = 11.sp,
                            letterSpacing = 1.sp,
                            color = fc.textSecondary,
                        )
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                "GOALS",
                                fontFamily = FitnessTypography.NumericFont,
                                fontSize = 11.sp,
                                letterSpacing = 0.8.sp,
                                color = fc.textSecondary,
                                modifier = Modifier.clickable(role = Role.Button, onClick = onOpenGoalSetup).padding(4.dp),
                            )
                            Row(
                                Modifier
                                    .clip(RoundedCornerShape(99.dp))
                                    .clickable(role = Role.Button) { showEditSheet = true }
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Box(Modifier.size(6.dp).clip(CircleShape).background(fc.nothingRed))
                                Text(
                                    "EDIT",
                                    fontFamily = FitnessTypography.NumericFont,
                                    fontSize = 11.sp,
                                    letterSpacing = 0.8.sp,
                                    color = fc.textPrimary,
                                )
                            }
                        }
                    }

                    val tileIds = buildList {
                        for (card in order) {
                            when (card) {
                                FitnessCardId.STEPS_DISTANCE -> addAll(listOf("STEPS", "DISTANCE", "KCAL", "EXERCISE"))
                                FitnessCardId.HYDRATION -> add("HYDRATION")
                                FitnessCardId.SLEEP -> add("SLEEP")
                                FitnessCardId.BODY_WEIGHT -> add("WEIGHT")
                                FitnessCardId.RECOVERY -> add("RECOVERY")
                                FitnessCardId.NUTRITION -> add("NUTRITION")
                                else -> Unit
                            }
                        }
                        if (FitnessCardId.RECENT_WORKOUTS in order) add(if (firstOrNull() == "STEPS") 4 else 0, "WORKOUTS")
                    }
                    tileIds.chunked(2).forEach { pair ->
                        Row(
                            Modifier.fillMaxWidth().height(IntrinsicSize.Max),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            pair.forEach { key ->
                                Box(Modifier.weight(1f).fillMaxHeight()) {
                                    when (key) {
                                        "STEPS" -> FitnessMetricCard(
                                            title = "STEPS",
                                            value = numFmt.format(steps),
                                            unit = "",
                                            accentColor = fc.stepsRing,
                                            icon = Icons.Default.DirectionsWalk,
                                            showDot = false,
                                            modifier = Modifier.fillMaxSize(),
                                            onClick = { onOpenMetricDetail("STEPS") },
                                        ) {
                                            val bars = remember(state.hourlyToday) {
                                                val map = state.hourlyToday.associateBy { it.hourOfDay }
                                                val slices = listOf(0..5, 6..9, 10..13, 14..17, 18..20, 21..23).map { r ->
                                                    r.sumOf { map[it]?.steps ?: 0 }.toFloat()
                                                }
                                                val mx = (slices.maxOrNull() ?: 0f).coerceAtLeast(1f)
                                                slices.map { if (mx <= 1f) 0.25f else (it / mx).coerceIn(0.25f, 1f) }
                                            }
                                            Row(
                                                Modifier.height(16.dp),
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                verticalAlignment = Alignment.Bottom,
                                            ) {
                                                bars.forEachIndexed { i, frac ->
                                                    Box(
                                                        Modifier
                                                            .width(6.dp)
                                                            .height((16 * frac).dp)
                                                            .clip(RoundedCornerShape(99.dp))
                                                            .background(
                                                                when {
                                                                    i == bars.lastIndex -> fc.nothingRed
                                                                    i >= 3 -> fc.textPrimary
                                                                    else -> fc.muted
                                                                },
                                                            ),
                                                    )
                                                }
                                            }
                                        }
                                        "DISTANCE" -> FitnessMetricCard(
                                            title = "DISTANCE",
                                            value = String.format(Locale.US, "%.2f", distanceKm),
                                            unit = "km",
                                            accentColor = fc.distanceMetric,
                                            subtitle = "GPS + Step stride",
                                            icon = Icons.Default.Route,
                                            showDot = false,
                                            modifier = Modifier.fillMaxSize(),
                                            onClick = { onOpenMetricDetail("DISTANCE") },
                                        )
                                        "KCAL" -> FitnessMetricCard(
                                            title = "ACTIVE KCAL",
                                            value = numFmt.format(moveKcal.roundToInt()),
                                            unit = "",
                                            accentColor = fc.nothingRed,
                                            icon = Icons.Default.LocalFireDepartment,
                                            showDot = false,
                                            tintIconRed = true,
                                            modifier = Modifier.fillMaxSize(),
                                            onClick = { onOpenMetricDetail("MOVE") },
                                        ) {
                                            FitnessSegmentedProgressBar(
                                                segments = 8,
                                                progress = moveProgress,
                                                activeColor = fc.nothingRed,
                                                height = 6.dp,
                                            )
                                        }
                                        "EXERCISE" -> FitnessMetricCard(
                                            title = "EXERCISE",
                                            value = "$exerciseMin",
                                            unit = "min",
                                            accentColor = fc.exerciseRing,
                                            subtitle = "${(exProgress * 100f).roundToInt()}% of ${goals.exerciseMin}m goal",
                                            icon = Icons.Default.Timer,
                                            showDot = false,
                                            modifier = Modifier.fillMaxSize(),
                                            onClick = { onOpenMetricDetail("EXERCISE") },
                                        )
                                        "WORKOUTS" -> FitnessMetricCard(
                                            title = "WORKOUTS",
                                            value = "$todayWorkoutMinutes",
                                            unit = "min",
                                            accentColor = fc.textPrimary,
                                            subtitle = "${todayWorkouts.size} ${if (todayWorkouts.size == 1) "session" else "sessions"} today",
                                            icon = Icons.Default.FitnessCenter,
                                            showDot = false,
                                            modifier = Modifier.fillMaxSize(),
                                            onClick = onOpenWorkouts,
                                        )
                                        "HYDRATION" -> {
                                            val liters = String.format(Locale.US, "%.2f", state.todayWaterMl / 1000f)
                                            val remMl = (state.profile.waterGoalMl - state.todayWaterMl).coerceAtLeast(0)
                                            val goalL = String.format(Locale.US, "%.1fL", state.profile.waterGoalMl / 1000f)
                                            FitnessMetricCard(
                                                title = "HYDRATION",
                                                value = liters,
                                                unit = "L",
                                                accentColor = fc.textPrimary,
                                                subtitle = "$remMl ml to $goalL",
                                                icon = Icons.Default.WaterDrop,
                                                showDot = false,
                                                modifier = Modifier.fillMaxSize(),
                                                onClick = onOpenHydration,
                                            )
                                        }
                                        "SLEEP" -> {
                                            val sleepText = latestSleep?.let { "${it.durationMin / 60}h ${it.durationMin % 60}m" } ?: "—"
                                            val bedText = latestSleep?.let {
                                                SimpleDateFormat("HH:mm", Locale.US).format(Date(it.bedtimeWallMs))
                                            }
                                            FitnessMetricCard(
                                                title = "SLEEP",
                                                value = sleepText,
                                                unit = "",
                                                accentColor = fc.textPrimary,
                                                subtitle = if (bedText != null) "Manual log · $bedText" else "Goal ${state.profile.sleepGoalMin / 60}h · Log",
                                                icon = Icons.Default.Bedtime,
                                                showDot = false,
                                                modifier = Modifier.fillMaxSize(),
                                                onClick = onOpenSleep,
                                            )
                                        }
                                        "WEIGHT" -> {
                                            val wText = latestWeight?.weightKg?.let { String.format(Locale.US, "%.1f", it) }
                                                ?: String.format(Locale.US, "%.1f", state.profile.weightKg)
                                            FitnessMetricCard(
                                                title = "WEIGHT",
                                                value = wText,
                                                unit = "kg",
                                                accentColor = fc.textPrimary,
                                                subtitle = "Target ${String.format(Locale.US, "%.1f", state.profile.targetWeightKg)} kg",
                                                icon = Icons.Default.MonitorWeight,
                                                showDot = false,
                                                modifier = Modifier.fillMaxSize(),
                                                onClick = onOpenBody,
                                            )
                                        }
                                        "RECOVERY" -> FitnessMetricCard(
                                            title = "RECOVERY",
                                            value = "${state.recovery.score}%",
                                            unit = "",
                                            accentColor = fc.textPrimary,
                                            subtitle = state.recovery.label.uppercase(Locale.US),
                                            icon = Icons.Default.BatteryChargingFull,
                                            showDot = false,
                                            modifier = Modifier.fillMaxSize(),
                                            onClick = onOpenRecovery,
                                        )
                                        "NUTRITION" -> FitnessMetricCard(
                                            title = "NUTRITION",
                                            value = numFmt.format(state.todayCaloriesEaten),
                                            unit = "kcal",
                                            accentColor = fc.textPrimary,
                                            subtitle = "P ${state.todayProteinG.roundToInt()}g · C ${state.todayCarbsG.roundToInt()}g",
                                            icon = Icons.Default.Restaurant,
                                            showDot = false,
                                            modifier = Modifier.fillMaxSize(),
                                            onClick = onOpenNutrition,
                                        )
                                    }
                                }
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }

            visible.drop(leading).forEach { renderSection.getValue(it).invoke(this) }

            // 8. Explore All Fitness Categories Footer Card
            item {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(fc.cardBg)
                        .border(1.dp, fc.border, RoundedCornerShape(24.dp))
                        .clickable(role = Role.Button, onClick = onOpenAllCategories)
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "ALL FITNESS CATEGORIES",
                            fontFamily = FitnessTypography.DisplayFont,
                            fontSize = 18.sp,
                            letterSpacing = 0.5.sp,
                            color = fc.textPrimary,
                        )
                        Text(
                            "Workouts · Nutrition · Sleep · Body · Trends",
                            fontFamily = FitnessTypography.NumericFont,
                            fontSize = 11.sp,
                            color = fc.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = "All Fitness Categories",
                        tint = fc.textPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }

    if (showEditSheet) {
        EditSummarySheet(
            visibleOrder = order,
            onSave = { next ->
                onSaveDashboardOrder(next)
                showEditSheet = false
            },
            onReset = {
                onResetDashboard()
                showEditSheet = false
            },
            onDismiss = { showEditSheet = false },
        )
    }

    if (showMoreSheet) {
        FitnessBottomSheet(onDismiss = { showMoreSheet = false }, title = "FITNESS OPTIONS") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MoreMenuRow("Customize Summary Cards", "Reorder or hide cards on this screen") {
                    showMoreSheet = false; showEditSheet = true
                }
                MoreMenuRow("Fitness Profile & Units", "Body stats, permissions & backup") {
                    showMoreSheet = false; onOpenProfile()
                }
                MoreMenuRow("Focus Setup (Step 04/07)", "Choose primary fitness focus") {
                    showMoreSheet = false; onOpenFocusSetup()
                }
                MoreMenuRow("Daily Ring Targets (Step 05/07)", "Adjust Steps, Kcal & Exercise goals") {
                    showMoreSheet = false; onOpenGoalSetup()
                }
                MoreMenuRow("Nothing Island Live States", "Preview all 12 Island fitness activities") {
                    showMoreSheet = false; onOpenIslandStates()
                }
                MoreMenuRow("OS Widgets Showcase", "Launcher fitness widgets preview") {
                    showMoreSheet = false; onOpenOsWidgets()
                }
                MoreMenuRow("Strength Rest Timer", "36-dot recovery interval countdown") {
                    showMoreSheet = false; onOpenRestTimer()
                }
            }
        }
    }
}

@Composable
private fun CircleHeaderButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
) {
    val fc = LocalFitnessColors.current
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(fc.cardBg)
            .border(1.dp, fc.border, CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, tint = fc.textPrimary, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun RingBreakdownRow(
    label: String,
    dotColor: Color,
    remaining: String,
    current: String,
    target: String,
) {
    val fc = LocalFitnessColors.current
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(dotColor))
                Text(
                    label,
                    fontFamily = FitnessTypography.NumericFont,
                    fontSize = 11.sp,
                    letterSpacing = 0.8.sp,
                    color = fc.textPrimary,
                    maxLines = 1,
                )
            }
            Text(
                remaining,
                fontFamily = FitnessTypography.NumericFont,
                fontSize = 11.sp,
                color = fc.textSecondary,
                maxLines = 1,
            )
        }
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(fontFamily = FitnessTypography.DisplayFont, fontSize = 21.sp, color = fc.textPrimary)) {
                    append(current)
                }
                withStyle(SpanStyle(fontFamily = FitnessTypography.NumericFont, fontSize = 11.sp, color = fc.textSecondary)) {
                    append(" $target")
                }
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun QuickActionPill(
    label: String,
    icon: ImageVector,
    primaryRed: Boolean,
    onClick: () -> Unit,
) {
    val fc = LocalFitnessColors.current
    Row(
        Modifier
            .height(44.dp)
            .clip(RoundedCornerShape(99.dp))
            .background(if (primaryRed) fc.nothingRed else fc.cardBg)
            .border(1.dp, if (primaryRed) fc.nothingRed else fc.border, RoundedCornerShape(99.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(icon, contentDescription = null, tint = if (primaryRed) fc.onNothingRed else fc.textPrimary, modifier = Modifier.size(16.dp))
        Text(
            label,
            fontFamily = FitnessTypography.NumericFont,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.6.sp,
            color = if (primaryRed) fc.onNothingRed else fc.textPrimary,
            maxLines = 1,
        )
    }
}

@Composable
private fun MoreMenuRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val fc = LocalFitnessColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(fc.elevatedSurface)
            .border(1.dp, fc.border, RoundedCornerShape(16.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = fc.textPrimary)
            Text(subtitle, fontFamily = FitnessTypography.NumericFont, fontSize = 11.sp, color = fc.textSecondary)
        }
        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = fc.textSecondary, modifier = Modifier.size(16.dp))
    }
}

@Composable
private fun EditSummarySheet(
    visibleOrder: List<FitnessCardId>,
    onSave: (List<FitnessCardId>) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    val fc = LocalFitnessColors.current
    var current by remember(visibleOrder) { mutableStateOf(visibleOrder) }
    val hidden = remember(current) { FitnessCardId.entries.filter { it !in current } }

    FitnessBottomSheet(onDismiss = onDismiss, title = "Customize Summary") {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "Reorder sections and metrics within each group, or hide a card.",
                style = MaterialTheme.typography.bodySmall,
                color = fc.textSecondary,
            )
            LazyColumn(
                Modifier.height(340.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(current.size, key = { current[it].name }) { idx ->
                    val card = current[idx]
                    val group = cardGroup(card)
                    if (idx == 0 || cardGroup(current[idx - 1]) != group) {
                        Text(listOf("SECTIONS", "METRICS", "QUICK ACTIONS")[group],
                            fontFamily = FitnessTypography.NumericFont, fontSize = 11.sp, color = fc.textSecondary,
                            modifier = Modifier.padding(vertical = 6.dp))
                    }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(fc.elevatedSurface)
                            .border(1.dp, fc.border, RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(card.title, style = MaterialTheme.typography.bodyMedium, color = fc.textPrimary, modifier = Modifier.weight(1f))
                        Row {
                            IconButton(
                                onClick = {
                                    if (idx > 0) {
                                        val mutable = current.toMutableList()
                                        mutable[idx] = mutable[idx - 1].also { mutable[idx - 1] = mutable[idx] }
                                        current = mutable
                                    }
                                },
                                enabled = idx > 0 && cardGroup(current[idx - 1]) == group,
                            ) { Icon(Icons.Default.ArrowUpward, contentDescription = "Move ${card.title} up", tint = fc.textPrimary) }
                            IconButton(
                                onClick = {
                                    if (idx < current.lastIndex) {
                                        val mutable = current.toMutableList()
                                        mutable[idx] = mutable[idx + 1].also { mutable[idx + 1] = mutable[idx] }
                                        current = mutable
                                    }
                                },
                                enabled = idx < current.lastIndex && cardGroup(current[idx + 1]) == group,
                            ) { Icon(Icons.Default.ArrowDownward, contentDescription = "Move ${card.title} down", tint = fc.textPrimary) }
                            IconButton(onClick = { current = current - card }) {
                                Icon(Icons.Default.VisibilityOff, contentDescription = "Hide", tint = fc.nothingRed)
                            }
                        }
                    }
                }
                items(hidden.size, key = { "hidden_${hidden[it].name}" }) { idx ->
                    val card = hidden[idx]
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(fc.secondaryBg)
                            .border(1.dp, fc.border, RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("${card.title} (Hidden)", style = MaterialTheme.typography.bodySmall, color = fc.textSecondary)
                        IconButton(onClick = { current = summaryOrder(current + card) }) {
                            Icon(Icons.Default.Visibility, contentDescription = "Show", tint = fc.textPrimary)
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(99.dp))
                        .background(fc.secondaryBg)
                        .border(1.dp, fc.border, RoundedCornerShape(99.dp))
                        .clickable(role = Role.Button, onClick = onReset)
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) { Text("Restore Default", fontFamily = FitnessTypography.NumericFont, fontSize = 12.sp, color = fc.textPrimary) }
                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(99.dp))
                        .background(fc.nothingRed)
                        .clickable(role = Role.Button) { onSave(current) }
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) { Text("Done", fontFamily = FitnessTypography.NumericFont, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = fc.onNothingRed) }
            }
        }
    }
}

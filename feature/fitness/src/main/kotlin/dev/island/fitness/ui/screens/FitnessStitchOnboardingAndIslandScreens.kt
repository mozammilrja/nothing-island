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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.DirectionsBike
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material.icons.filled.DirectionsWalk
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.MilitaryTech
import androidx.compose.material.icons.filled.MonitorWeight
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.Timer3
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.island.fitness.design.FitnessActivityRings
import dev.island.fitness.design.FitnessTypography
import dev.island.fitness.design.FitnessWeeklyRings
import dev.island.fitness.design.LocalFitnessColors
import dev.island.fitness.ui.FitnessUiState
import dev.island.model.WorkoutType
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private data class FocusOption(
    val id: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val moveKcal: Int,
    val exerciseMin: Int,
    val steps: Int,
)

private val FOCUS_OPTIONS = listOf(
    FocusOption(
        id = "daily",
        title = "DAILY ACTIVITY",
        subtitle = "Step counting, distance, and active energy rings via phone motion sensors.",
        icon = Icons.Default.DirectionsWalk,
        moveKcal = 500,
        exerciseMin = 30,
        steps = 10_000,
    ),
    FocusOption(
        id = "running",
        title = "RUNNING & CARDIO",
        subtitle = "GPS outdoor routes, pace splits, elevation, and live Nothing Island timer.",
        icon = Icons.Default.DirectionsRun,
        moveKcal = 550,
        exerciseMin = 35,
        steps = 10_000,
    ),
    FocusOption(
        id = "strength",
        title = "STRENGTH & MUSCLE",
        subtitle = "Sets, reps, rest countdowns, and personal record tracking.",
        icon = Icons.Default.FitnessCenter,
        moveKcal = 480,
        exerciseMin = 45,
        steps = 7_500,
    ),
    FocusOption(
        id = "nutrition",
        title = "WEIGHT & NUTRITION",
        subtitle = "Manual weight trends, barcode meal logging, and daily hydration.",
        icon = Icons.Default.MonitorWeight,
        moveKcal = 450,
        exerciseMin = 30,
        steps = 8_500,
    ),
    FocusOption(
        id = "recovery",
        title = "RECOVERY & SLEEP",
        subtitle = "Sleep schedules, guided breathing timers, and readiness check-ins.",
        icon = Icons.Default.Air,
        moveKcal = 350,
        exerciseMin = 25,
        steps = 6_500,
    ),
)

@Composable
private fun StepDashIndicator(currentStep: Int, totalSteps: Int = 7) {
    val fc = LocalFitnessColors.current
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
        for (step in 1..totalSteps) {
            val isCurrent = step == currentStep
            val isPast = step < currentStep
            Box(
                Modifier
                    .width(if (isCurrent) 22.dp else 14.dp)
                    .height(5.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(
                        when {
                            isCurrent -> fc.nothingRed
                            isPast -> fc.textPrimary
                            else -> fc.secondarySurface
                        },
                    ),
            )
        }
    }
}

/**
 * Stitch `fitness_goal_selection_nothing_island`: Onboarding / Setup Focus Selection (Step 04 / 07).
 */
@Composable
fun FitnessFocusSelectionScreen(
    onSelectFocus: (moveKcal: Int, exerciseMin: Int, steps: Int) -> Unit,
    onSkip: () -> Unit,
    onBack: () -> Unit,
) {
    val fc = LocalFitnessColors.current
    var selectedIds by remember { mutableStateOf(setOf("daily", "running")) }
    var weeklyDays by remember { mutableIntStateOf(5) }
    val primaryOption = FOCUS_OPTIONS.firstOrNull { it.id in selectedIds } ?: FOCUS_OPTIONS.first()

    FitnessScaffold(
        title = "CHOOSE YOUR FOCUS",
        onBack = onBack,
        centerContent = { StepDashIndicator(currentStep = 4) },
    ) {
        Column(Modifier.fillMaxSize()) {
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "STEP 04 / 07 · GOAL SELECTION",
                            fontFamily = FitnessTypography.NumericFont,
                            fontSize = 11.sp,
                            letterSpacing = 1.sp,
                            color = fc.textSecondary,
                        )
                        Text(
                            "CHOOSE YOUR FOCUS",
                            fontFamily = FitnessTypography.DisplayFont,
                            fontSize = 30.sp,
                            color = fc.textPrimary,
                        )
                        Text(
                            "Select one or more phone-tracked goals. No wearable required — adjust targets anytime.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = fc.textSecondary,
                        )
                    }
                }
                item {
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("PRIMARY OBJECTIVES", fontFamily = FitnessTypography.NumericFont, fontSize = 11.sp, letterSpacing = 1.sp, color = fc.textSecondary)
                        Text("${selectedIds.size} SELECTED", fontFamily = FitnessTypography.NumericFont, fontSize = 11.sp, color = fc.textPrimary)
                    }
                }
                items(FOCUS_OPTIONS, key = { it.id }) { opt ->
                    val selected = opt.id in selectedIds
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .background(fc.cardBg)
                            .border(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) fc.textPrimary else fc.border,
                                shape = RoundedCornerShape(24.dp),
                            )
                            .clickable(role = Role.Checkbox) {
                                selectedIds = if (selected && selectedIds.size > 1) selectedIds - opt.id else selectedIds + opt.id
                            }
                            .padding(16.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(if (selected) fc.nothingRed else fc.elevatedSurface),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                opt.icon,
                                contentDescription = null,
                                tint = if (selected) fc.onNothingRed else fc.textPrimary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                opt.title,
                                fontFamily = FitnessTypography.DisplayFont,
                                fontSize = 18.sp,
                                color = fc.textPrimary,
                            )
                            Text(
                                opt.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = fc.textSecondary,
                            )
                        }
                        Box(
                            Modifier
                                .padding(top = 4.dp)
                                .size(12.dp)
                                .clip(CircleShape)
                                .then(
                                    if (selected) Modifier.background(fc.nothingRed)
                                    else Modifier.border(1.dp, fc.border, CircleShape),
                                ),
                        )
                    }
                }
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
                            Text("WEEKLY COMMITMENT", fontFamily = FitnessTypography.NumericFont, fontSize = 11.sp, letterSpacing = 1.sp, color = fc.textSecondary)
                            Text("RECOMMENDED", fontFamily = FitnessTypography.NumericFont, fontSize = 11.sp, color = fc.textSecondary)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(3, 5, 7).forEach { days ->
                                val active = days == weeklyDays
                                Row(
                                    Modifier
                                        .weight(1f)
                                        .height(44.dp)
                                        .clip(RoundedCornerShape(99.dp))
                                        .background(if (active) fc.textPrimary else fc.elevatedSurface)
                                        .border(1.dp, if (active) fc.textPrimary else fc.border, RoundedCornerShape(99.dp))
                                        .clickable(role = Role.RadioButton) { weeklyDays = days },
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (active) {
                                        Box(Modifier.size(6.dp).clip(CircleShape).background(fc.nothingRed))
                                        Spacer(Modifier.width(5.dp))
                                    }
                                    Text(
                                        "$days DAYS",
                                        fontFamily = FitnessTypography.NumericFont,
                                        fontSize = 11.sp,
                                        color = if (active) fc.onPrimaryButton else fc.textPrimary,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(thickness = 1.dp, color = fc.border)
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(fc.screenBg)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    Modifier
                        .height(50.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(fc.cardBg)
                        .border(1.dp, fc.border, RoundedCornerShape(99.dp))
                        .clickable(role = Role.Button, onClick = onSkip)
                        .padding(horizontal = 22.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Skip", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold), color = fc.textPrimary)
                }
                Row(
                    Modifier
                        .weight(1f)
                        .height(50.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(fc.textPrimary)
                        .clickable(role = Role.Button) {
                            onSelectFocus(primaryOption.moveKcal, primaryOption.exerciseMin, primaryOption.steps)
                        },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Continue to daily targets",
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

/**
 * Stitch `daily_activity_goal_setup_nothing_island`: Daily Activity Target Configuration (Step 05 / 07).
 */
@Composable
fun FitnessGoalSetupScreen(
    state: FitnessUiState,
    onSaveGoals: (moveKcal: Int, exerciseMin: Int, steps: Int) -> Unit,
    onBack: () -> Unit,
) {
    val fc = LocalFitnessColors.current
    val numFmt = remember { NumberFormat.getIntegerInstance(Locale.US) }
    var move by remember(state.profile.moveGoalKcal) { mutableIntStateOf(state.profile.moveGoalKcal) }
    var exercise by remember(state.profile.exerciseGoalMin) { mutableIntStateOf(state.profile.exerciseGoalMin) }
    var steps by remember(state.profile.stepsGoal) { mutableIntStateOf(state.profile.stepsGoal) }

    FitnessScaffold(
        title = "SET DAILY RINGS",
        onBack = onBack,
        centerContent = { StepDashIndicator(currentStep = 5) },
    ) {
        Column(Modifier.fillMaxSize()) {
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "STEP 05 / 07 · DAILY TARGETS",
                            fontFamily = FitnessTypography.NumericFont,
                            fontSize = 11.sp,
                            letterSpacing = 1.sp,
                            color = fc.textSecondary,
                        )
                        Text("SET DAILY RINGS", fontFamily = FitnessTypography.DisplayFont, fontSize = 30.sp, color = fc.textPrimary)
                        Text(
                            "Calibrate your daily movement targets. Your phone sensors track steps and distance automatically.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = fc.textSecondary,
                        )
                    }
                }
                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            Triple("LIGHT", 350, 30 to 7_000),
                            Triple("BALANCED", 500, 45 to 10_000),
                            Triple("ATHLETIC", 750, 60 to 12_000),
                        ).forEach { (lbl, mv, pair) ->
                            val (ex, st) = pair
                            val active = move == mv && exercise == ex && steps == st
                            Row(
                                Modifier
                                    .weight(1f)
                                    .height(46.dp)
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(if (active) fc.textPrimary else fc.cardBg)
                                    .border(1.dp, if (active) fc.textPrimary else fc.border, RoundedCornerShape(99.dp))
                                    .clickable(role = Role.Button) {
                                        move = mv; exercise = ex; steps = st
                                    },
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (active) {
                                    Box(Modifier.size(6.dp).clip(CircleShape).background(fc.nothingRed))
                                    Spacer(Modifier.width(5.dp))
                                }
                                Text(
                                    lbl,
                                    fontFamily = FitnessTypography.NumericFont,
                                    fontSize = 11.sp,
                                    color = if (active) fc.onPrimaryButton else fc.textPrimary,
                                )
                            }
                        }
                    }
                }
                item {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .background(fc.cardBg)
                            .border(1.dp, fc.border, RoundedCornerShape(24.dp))
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        FitnessActivityRings(
                            moveProgress = 0.82f,
                            exerciseProgress = 0.75f,
                            stepsProgress = 0.78f,
                            size = 96.dp,
                            strokeWidth = 10.dp,
                            animate = false,
                        )
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text("RING MAPPING", fontFamily = FitnessTypography.NumericFont, fontSize = 11.sp, letterSpacing = 1.sp, color = fc.textSecondary)
                            RingLegendLine(fc.stepsRing, "OUTER · STEPS")
                            RingLegendLine(fc.nothingRed, "MIDDLE · ACTIVE KCAL")
                            RingLegendLine(fc.exerciseRing, "INNER · EXERCISE MIN")
                        }
                    }
                }
                item {
                    StitchGoalStepperCard(
                        title = "DAILY STEPS",
                        stepLabel = "±500 STEP",
                        dotColor = fc.stepsRing,
                        valueText = numFmt.format(steps),
                        unitText = "steps / day",
                        plusAccentRed = false,
                        onMinus = { steps = (steps - 500).coerceIn(2_000, 25_000) },
                        onPlus = { steps = (steps + 500).coerceIn(2_000, 25_000) },
                    )
                }
                item {
                    StitchGoalStepperCard(
                        title = "ACTIVE ENERGY",
                        stepLabel = "±50 KCAL",
                        dotColor = fc.nothingRed,
                        valueText = numFmt.format(move),
                        unitText = "kcal / day",
                        plusAccentRed = true,
                        onMinus = { move = (move - 50).coerceIn(150, 2_000) },
                        onPlus = { move = (move + 50).coerceIn(150, 2_000) },
                    )
                }
                item {
                    StitchGoalStepperCard(
                        title = "EXERCISE MINUTES",
                        stepLabel = "±5 MIN",
                        dotColor = fc.exerciseRing,
                        valueText = "$exercise",
                        unitText = "min / day",
                        plusAccentRed = false,
                        onMinus = { exercise = (exercise - 5).coerceIn(10, 120) },
                        onPlus = { exercise = (exercise + 5).coerceIn(10, 120) },
                    )
                }
            }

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
                        .clickable(role = Role.Button) { onSaveGoals(move, exercise, steps) },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Save & continue", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold), color = fc.onPrimaryButton)
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = fc.onPrimaryButton, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
private fun RingLegendLine(dotColor: Color, text: String) {
    val fc = LocalFitnessColors.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(dotColor))
        Text(text, fontFamily = FitnessTypography.NumericFont, fontSize = 11.sp, color = fc.textPrimary)
    }
}

@Composable
private fun StitchGoalStepperCard(
    title: String,
    stepLabel: String,
    dotColor: Color,
    valueText: String,
    unitText: String,
    plusAccentRed: Boolean,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
) {
    val fc = LocalFitnessColors.current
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
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(dotColor))
                Text(title, fontFamily = FitnessTypography.NumericFont, fontSize = 11.sp, letterSpacing = 1.sp, color = fc.textSecondary)
            }
            Text(stepLabel, fontFamily = FitnessTypography.NumericFont, fontSize = 11.sp, color = fc.textSecondary)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(fc.elevatedSurface)
                    .border(1.dp, fc.border, CircleShape)
                    .clickable(role = Role.Button, onClick = onMinus),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Default.Remove, contentDescription = "Decrease $title", tint = fc.textPrimary, modifier = Modifier.size(18.dp))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(valueText, fontFamily = FitnessTypography.DisplayFont, fontSize = 28.sp, color = fc.textPrimary)
                Text(unitText, fontFamily = FitnessTypography.NumericFont, fontSize = 11.sp, color = fc.textSecondary)
            }
            Box(
                Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(if (plusAccentRed) fc.nothingRed else fc.elevatedSurface)
                    .then(if (!plusAccentRed) Modifier.border(1.dp, fc.border, CircleShape) else Modifier)
                    .clickable(role = Role.Button, onClick = onPlus),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Default.Add,
                    contentDescription = "Increase $title",
                    tint = if (plusAccentRed) fc.onNothingRed else fc.textPrimary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

private data class IslandActivitySpec(
    val id: String,
    val title: String,
    val metric: String,
    val sub: String,
    val icon: ImageVector,
)

private val ISLAND_SPECS = listOf(
    IslandActivitySpec("walk", "Outdoor Walking", "24:10", "1.85 km · 128 kcal", Icons.Default.DirectionsWalk),
    IslandActivitySpec("run", "Outdoor Running", "18:42", "3.42 km · 5'28\"/km", Icons.Default.DirectionsRun),
    IslandActivitySpec("cycle", "Outdoor Cycling", "42:15", "14.6 km · 21.4 km/h", Icons.Default.DirectionsBike),
    IslandActivitySpec("indoor", "Indoor Workout", "31:00", "245 kcal · Studio", Icons.Default.FitnessCenter),
    IslandActivitySpec("strength", "Strength Training", "SET 3/4", "Bench Press · 60 kg", Icons.Default.FitnessCenter),
    IslandActivitySpec("countdown", "Workout Countdown", "00:03", "Starting GPS run...", Icons.Default.Timer3),
    IslandActivitySpec("rest", "Exercise Rest Timer", "01:15", "90s recovery target", Icons.Default.HourglassTop),
    IslandActivitySpec("hiit", "HIIT Interval", "00:20", "Round 6/10 · WORK", Icons.Default.Bolt),
    IslandActivitySpec("hydration", "Hydration Reminder", "+250ML", "1,750 / 2,500 ml", Icons.Default.WaterDrop),
    IslandActivitySpec("meditation", "Meditation Timer", "08:30", "10m calm focus", Icons.Default.SelfImprovement),
    IslandActivitySpec("breathing", "Breathing Exercise", "INHALE", "4-4-4-4 box breath", Icons.Default.Air),
    IslandActivitySpec("goal", "Goal Completion", "100%", "10,000 steps reached", Icons.Default.MilitaryTech),
)

/**
 * Stitch `nothing_island_live_fitness_states`: Live Island Preview + real FitnessIslandProvider triggers.
 */
@Composable
fun FitnessIslandStatesScreen(
    state: FitnessUiState,
    onStartWorkout: (WorkoutType) -> Unit,
    onStartRest: (seconds: Int, label: String) -> Unit,
    onStartMindfulness: (minutes: Int, label: String) -> Unit,
    onPostGoal: () -> Unit,
    onPostHydration: () -> Unit,
    onPauseWorkout: () -> Unit,
    onResumeWorkout: () -> Unit,
    onFinishWorkout: () -> Unit,
    onSkipRest: () -> Unit,
    onStopMindful: () -> Unit,
    onOpenActiveWorkout: () -> Unit,
    onBack: () -> Unit,
) {
    val fc = LocalFitnessColors.current
    var selectedSpec by remember { mutableStateOf(ISLAND_SPECS[1]) }
    var stageMode by remember { mutableStateOf("ACTIVE") }
    val live = state.liveWorkout
    val activeSession = live.session

    val islandHeadline = when {
        activeSession != null -> activeSession.title
        live.restRemainingSec > 0 -> live.restLabel
        state.activeMindfulRemainingSec > 0 -> state.activeMindfulLabel
        else -> selectedSpec.title
    }
    val islandMetric = when {
        activeSession != null -> String.format(Locale.US, "%02d:%02d", (live.elapsedMs / 60000L).toInt(), ((live.elapsedMs / 1000L) % 60L).toInt())
        live.restRemainingSec > 0 -> String.format(Locale.US, "%02d:%02d", live.restRemainingSec / 60, live.restRemainingSec % 60)
        state.activeMindfulRemainingSec > 0 -> String.format(Locale.US, "%02d:%02d", state.activeMindfulRemainingSec / 60, state.activeMindfulRemainingSec % 60)
        else -> selectedSpec.metric
    }
    val islandSub = when {
        activeSession != null -> String.format(Locale.US, "%.2f km · %d kcal", activeSession.distanceMeters / 1000f, activeSession.activeCalories.roundToInt())
        else -> selectedSpec.sub
    }

    FitnessScaffold(title = "ISLAND STATES", onBack = onBack) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            item {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(fc.secondaryBg)
                        .border(1.dp, fc.border, RoundedCornerShape(24.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "NOTHING PHONE (2A)\nCUTOUT",
                            fontFamily = FitnessTypography.NumericFont,
                            fontSize = 11.sp,
                            letterSpacing = 0.8.sp,
                            color = fc.textSecondary,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf("ACTIVE", "PAUSED", "DONE").forEach { mode ->
                                val active = stageMode == mode
                                Box(
                                    Modifier
                                        .clip(RoundedCornerShape(99.dp))
                                        .background(if (active) fc.nothingRed else fc.elevatedSurface)
                                        .clickable(role = Role.Button) { stageMode = mode }
                                        .padding(horizontal = 10.dp, vertical = 5.dp),
                                ) {
                                    Text(
                                        mode,
                                        fontFamily = FitnessTypography.NumericFont,
                                        fontSize = 11.sp,
                                        color = if (active) fc.onNothingRed else fc.textPrimary,
                                    )
                                }
                            }
                        }
                    }

                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("COMPACT STATE", fontFamily = FitnessTypography.NumericFont, fontSize = 11.sp, color = fc.textSecondary)
                        Row(
                            Modifier
                                .clip(RoundedCornerShape(99.dp))
                                .background(fc.screenBg)
                                .border(1.dp, fc.border, RoundedCornerShape(99.dp))
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(selectedSpec.icon, contentDescription = null, tint = fc.nothingRed, modifier = Modifier.size(16.dp))
                            Box(
                                Modifier
                                    .size(14.dp)
                                    .clip(CircleShape)
                                    .background(fc.secondarySurface)
                                    .border(1.dp, fc.border, CircleShape),
                            )
                            Text(islandMetric, fontFamily = FitnessTypography.DisplayFont, fontSize = 20.sp, color = fc.textPrimary, maxLines = 1)
                        }
                    }

                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "EXPANDED STATE",
                            fontFamily = FitnessTypography.NumericFont,
                            fontSize = 11.sp,
                            color = fc.textSecondary,
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                        )
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(22.dp))
                                .background(fc.screenBg)
                                .border(1.dp, fc.border, RoundedCornerShape(22.dp))
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Icon(selectedSpec.icon, contentDescription = null, tint = fc.nothingRed, modifier = Modifier.size(20.dp))
                                    Column {
                                        Text(islandHeadline, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = fc.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(islandSub, fontFamily = FitnessTypography.NumericFont, fontSize = 11.sp, color = fc.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                Text(islandMetric, fontFamily = FitnessTypography.DisplayFont, fontSize = 26.sp, color = fc.textPrimary, maxLines = 1)
                            }
                            HorizontalDivider(thickness = 1.dp, color = fc.border)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Box(Modifier.size(7.dp).clip(CircleShape).background(fc.nothingRed))
                                    Text(
                                        when {
                                            activeSession?.status == "PAUSED" -> "PAUSED"
                                            activeSession != null -> "RECORDING LIVE"
                                            live.restRemainingSec > 0 || state.activeMindfulRemainingSec > 0 -> "ACTIVE"
                                            stageMode == "PAUSED" -> "PAUSED"
                                            stageMode == "DONE" -> "SESSION COMPLETE"
                                            else -> "PREVIEW"
                                        },
                                        fontFamily = FitnessTypography.NumericFont,
                                        fontSize = 11.sp,
                                        color = fc.textPrimary,
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (activeSession != null) {
                                        IslandActionChip(if (activeSession.status == "PAUSED") "RESUME" else "PAUSE", false) {
                                            if (activeSession.status == "PAUSED") onResumeWorkout() else onPauseWorkout()
                                        }
                                        IslandActionChip("STOP", true, onClick = onFinishWorkout)
                                        IslandActionChip("OPEN", false, onClick = onOpenActiveWorkout)
                                    } else if (live.restRemainingSec > 0) {
                                        IslandActionChip("SKIP", true, onClick = onSkipRest)
                                    } else if (state.activeMindfulRemainingSec > 0) {
                                        IslandActionChip("STOP", true, onClick = onStopMindful)
                                    } else {
                                        val send = selectedSpec.id == "goal" || selectedSpec.id == "hydration"
                                        IslandActionChip(if (send) "SEND" else "START", true) {
                                            triggerSpec(selectedSpec, onStartWorkout, onStartRest, onStartMindfulness, onPostGoal, onPostHydration)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    "12 SUPPORTED ACTIVITIES (TAP TO PREVIEW)",
                    fontFamily = FitnessTypography.NumericFont,
                    fontSize = 11.sp,
                    letterSpacing = 1.sp,
                    color = fc.textSecondary,
                )
            }

            items(ISLAND_SPECS.chunked(2)) { pair ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { spec ->
                        val active = selectedSpec.id == spec.id
                        Row(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(18.dp))
                                .background(if (active) fc.elevatedSurface else fc.cardBg)
                                .border(1.dp, if (active) fc.textPrimary else fc.border, RoundedCornerShape(18.dp))
                                .clickable(role = Role.Button) {
                                    selectedSpec = spec
                                    stageMode = "ACTIVE"
                                }
                                .padding(horizontal = 12.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                spec.icon,
                                contentDescription = null,
                                tint = if (active) fc.nothingRed else fc.textPrimary,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                spec.title,
                                fontFamily = FitnessTypography.NumericFont,
                                fontSize = 11.sp,
                                color = fc.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun IslandActionChip(
    label: String,
    accent: Boolean,
    onClick: () -> Unit,
) {
    val fc = LocalFitnessColors.current
    Box(
        Modifier
            .clip(RoundedCornerShape(99.dp))
            .background(if (accent) fc.nothingRed else fc.elevatedSurface)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            fontFamily = FitnessTypography.NumericFont,
            fontSize = 11.sp,
            color = if (accent) fc.onNothingRed else fc.textPrimary,
            maxLines = 1,
        )
    }
}

private fun triggerSpec(
    spec: IslandActivitySpec,
    onStartWorkout: (WorkoutType) -> Unit,
    onStartRest: (Int, String) -> Unit,
    onStartMindfulness: (Int, String) -> Unit,
    onPostGoal: () -> Unit,
    onPostHydration: () -> Unit,
) {
    when (spec.id) {
        "walk" -> onStartWorkout(WorkoutType.OUTDOOR_WALK)
        "run" -> onStartWorkout(WorkoutType.OUTDOOR_RUN)
        "cycle" -> onStartWorkout(WorkoutType.OUTDOOR_CYCLE)
        "indoor" -> onStartWorkout(WorkoutType.INDOOR_RUN)
        "strength" -> onStartWorkout(WorkoutType.STRENGTH)
        "countdown" -> onStartWorkout(WorkoutType.OUTDOOR_RUN)
        "rest" -> onStartRest(90, "Bench Press Rest")
        "hiit" -> onStartWorkout(WorkoutType.HIIT)
        "hydration" -> onPostHydration()
        "meditation" -> onStartMindfulness(5, "Deep Meditation")
        "breathing" -> onStartMindfulness(2, "Box Breathing")
        "goal" -> onPostGoal()
    }
}

/**
 * Stitch `nothing_launcher_fitness_widgets`: OS Widgets showcase powered by live Fitness state.
 */
@Composable
fun FitnessOsWidgetsScreen(
    state: FitnessUiState,
    onOpenSteps: () -> Unit,
    onOpenHydration: () -> Unit,
    onOpenSleep: () -> Unit,
    onOpenWorkouts: () -> Unit,
    onOpenWidgetStudio: () -> Unit,
    onBack: () -> Unit,
) {
    val fc = LocalFitnessColors.current
    val numFmt = remember { NumberFormat.getIntegerInstance(Locale.US) }
    val steps = state.todaySteps
    val goalSteps = state.todayGoals.steps.coerceAtLeast(1)
    val stepsPct = ((steps * 100f) / goalSteps).toInt().coerceIn(0, 999)
    val waterLiters = String.format(Locale.US, "%.1fL", state.todayWaterMl / 1000f)
    val latestSleepHours = state.sleepLogs.firstOrNull { !it.isNap }?.let {
        String.format(Locale.US, "%.1fh", it.durationMin / 60f)
    } ?: "--"
    val streakDays = remember(state.dailyHistory, state.stepsHistory, state.todayEpochDay) {
        state.activityStreaks().current
    }
    val active = state.liveWorkout.session
    val todayDateShort = remember(state.todayEpochDay) {
        LocalDate.ofEpochDay(state.todayEpochDay).format(DateTimeFormatter.ofPattern("MMM dd", Locale.US)).uppercase(Locale.US)
    }

    FitnessScaffold(title = "OS WIDGETS", onBack = onBack) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("2×2 WIDGETS · STEPS & STREAK", fontFamily = FitnessTypography.NumericFont, fontSize = 11.sp, letterSpacing = 1.sp, color = fc.textSecondary)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(
                            Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(24.dp))
                                .background(fc.cardBg)
                                .border(1.dp, fc.border, RoundedCornerShape(24.dp))
                                .clickable(role = Role.Button, onClick = onOpenSteps)
                                .padding(16.dp),
                            verticalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("STEPS", fontFamily = FitnessTypography.NumericFont, fontSize = 11.sp, color = fc.textSecondary)
                                Icon(Icons.Default.DirectionsWalk, contentDescription = null, tint = fc.textPrimary, modifier = Modifier.size(17.dp))
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(numFmt.format(steps), fontFamily = FitnessTypography.DisplayFont, fontSize = 28.sp, color = fc.textPrimary)
                                Text("$stepsPct% OF ${goalSteps / 1000}K", fontFamily = FitnessTypography.NumericFont, fontSize = 11.sp, color = fc.textSecondary)
                            }
                        }
                        Column(
                            Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(24.dp))
                                .background(fc.cardBg)
                                .border(1.dp, fc.border, RoundedCornerShape(24.dp))
                                .clickable(role = Role.Button, onClick = onOpenSteps)
                                .padding(16.dp),
                            verticalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("STREAK", fontFamily = FitnessTypography.NumericFont, fontSize = 11.sp, color = fc.textSecondary)
                                Box(Modifier.size(9.dp).clip(CircleShape).background(fc.nothingRed))
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("${streakDays}D", fontFamily = FitnessTypography.DisplayFont, fontSize = 28.sp, color = fc.textPrimary)
                                Text("ACTIVE GOAL", fontFamily = FitnessTypography.NumericFont, fontSize = 11.sp, color = fc.textSecondary)
                            }
                        }
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("4×2 WIDGETS · WEEKLY & LAUNCHER", fontFamily = FitnessTypography.NumericFont, fontSize = 11.sp, letterSpacing = 1.sp, color = fc.textSecondary)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .background(fc.cardBg)
                            .border(1.dp, fc.border, RoundedCornerShape(24.dp))
                            .clickable(role = Role.Button, onClick = onOpenWorkouts)
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("ACTIVE WORKOUT", fontFamily = FitnessTypography.NumericFont, fontSize = 11.sp, color = fc.textSecondary)
                            Text(
                                if (active != null) String.format(Locale.US, "%02d:%02d", (state.liveWorkout.elapsedMs / 60000L).toInt(), ((state.liveWorkout.elapsedMs / 1000L) % 60L).toInt()) else "18:42",
                                fontFamily = FitnessTypography.DisplayFont,
                                fontSize = 28.sp,
                                color = fc.textPrimary,
                            )
                            Text(
                                if (active != null) "${String.format(Locale.US, "%.2f", active.distanceMeters / 1000f)} km · ${active.title}" else "Outdoor Run · 5K Ready",
                                fontFamily = FitnessTypography.NumericFont,
                                fontSize = 11.sp,
                                color = fc.textSecondary,
                            )
                        }
                        Box(
                            Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(fc.nothingRed),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = "Start Workout", tint = fc.onNothingRed, modifier = Modifier.size(22.dp))
                        }
                    }
                    FitnessWeeklyRings(days = state.weeklyRings, selectedEpochDay = state.selectedDay, onSelectDay = {})
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("1×1 COMPACT WIDGETS", fontFamily = FitnessTypography.NumericFont, fontSize = 11.sp, letterSpacing = 1.sp, color = fc.textSecondary)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CompactSquareTile(Icons.Default.WaterDrop, waterLiters, false, Modifier.weight(1f), onOpenHydration)
                        CompactSquareTile(Icons.Default.Bedtime, latestSleepHours, false, Modifier.weight(1f), onOpenSleep)
                        CompactSquareTile(Icons.Default.BatteryChargingFull, "${state.recovery.score}%", true, Modifier.weight(1f), onOpenWorkouts)
                        CompactSquareTile(Icons.Default.Air, "${state.activeMindfulRemainingSec / 60}m", false, Modifier.weight(1f), onOpenWidgetStudio)
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("4×4 WIDGET · DAILY SUMMARY", fontFamily = FitnessTypography.NumericFont, fontSize = 11.sp, letterSpacing = 1.sp, color = fc.textSecondary)
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .background(fc.cardBg)
                            .border(1.dp, fc.border, RoundedCornerShape(24.dp))
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("DAILY SUMMARY", fontFamily = FitnessTypography.DisplayFont, fontSize = 18.sp, color = fc.textPrimary)
                            Text(todayDateShort, fontFamily = FitnessTypography.NumericFont, fontSize = 11.sp, color = fc.textSecondary)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("STEPS", fontFamily = FitnessTypography.NumericFont, fontSize = 11.sp, color = fc.textSecondary)
                                Text(numFmt.format(steps), fontFamily = FitnessTypography.DisplayFont, fontSize = 22.sp, color = fc.textPrimary)
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("KCAL", fontFamily = FitnessTypography.NumericFont, fontSize = 11.sp, color = fc.textSecondary)
                                Text("${state.todayMoveKcal.roundToInt()}", fontFamily = FitnessTypography.DisplayFont, fontSize = 22.sp, color = fc.textPrimary)
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("EX MIN", fontFamily = FitnessTypography.NumericFont, fontSize = 11.sp, color = fc.textSecondary)
                                Text("${state.todayExerciseMin}", fontFamily = FitnessTypography.DisplayFont, fontSize = 22.sp, color = fc.textPrimary)
                            }
                        }
                    }
                }
            }

            item {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(fc.textPrimary)
                        .clickable(role = Role.Button, onClick = onOpenWidgetStudio),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "Open Widget Studio & Pin to Home",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = fc.onPrimaryButton,
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactSquareTile(
    icon: ImageVector,
    value: String,
    accentRed: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val fc = LocalFitnessColors.current
    Column(
        modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(16.dp))
            .background(fc.cardBg)
            .border(1.dp, fc.border, RoundedCornerShape(16.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, contentDescription = null, tint = if (accentRed) fc.nothingRed else fc.textPrimary, modifier = Modifier.size(18.dp))
        Spacer(Modifier.height(4.dp))
        Text(value, fontFamily = FitnessTypography.NumericFont, fontSize = 11.sp, color = fc.textPrimary, maxLines = 1)
    }
}

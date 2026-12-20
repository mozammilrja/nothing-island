package dev.island.fitness.design

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.DirectionsBike
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material.icons.filled.DirectionsWalk
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.Timer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.island.model.MuscleGroup
import dev.island.model.WorkoutType
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Stitch Nothing OS concentric dot-matrix activity rings:
 * - Outer (36 dots): Steps (`fc.stepsRing` primary foreground)
 * - Middle (30 dots): Move / Active Kcal (`fc.nothingRed`)
 * - Inner (24 dots): Exercise Minutes (`fc.exerciseRing` muted)
 */
@Composable
fun FitnessActivityRings(
    moveProgress: Float,
    exerciseProgress: Float,
    stepsProgress: Float,
    modifier: Modifier = Modifier,
    size: Dp = 152.dp,
    strokeWidth: Dp = 15.dp,
    animate: Boolean = true,
) {
    val fc = LocalFitnessColors.current
    val moveAnim = remember { Animatable(if (animate) 0f else moveProgress) }
    val exAnim = remember { Animatable(if (animate) 0f else exerciseProgress) }
    val stepsAnim = remember { Animatable(if (animate) 0f else stepsProgress) }

    LaunchedEffect(moveProgress, exerciseProgress, stepsProgress, animate) {
        if (animate) {
            moveAnim.animateTo(moveProgress.coerceAtLeast(0f), tween(820, easing = FastOutSlowInEasing))
            exAnim.animateTo(exerciseProgress.coerceAtLeast(0f), tween(760, easing = FastOutSlowInEasing))
            stepsAnim.animateTo(stepsProgress.coerceAtLeast(0f), tween(880, easing = FastOutSlowInEasing))
        } else {
            moveAnim.snapTo(moveProgress.coerceAtLeast(0f))
            exAnim.snapTo(exerciseProgress.coerceAtLeast(0f))
            stepsAnim.snapTo(stepsProgress.coerceAtLeast(0f))
        }
    }

    val avgPct = (((moveProgress.coerceIn(0f, 1.5f) + exerciseProgress.coerceIn(0f, 1.5f) + stepsProgress.coerceIn(0f, 1.5f)) / 3f) * 100f).roundToInt()
    val cd = "Activity rings: Move ${(moveProgress * 100).roundToInt()}%, Exercise ${(exerciseProgress * 100).roundToInt()}%, Steps ${(stepsProgress * 100).roundToInt()}%"

    Box(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = cd },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val minDim = min(this.size.width, this.size.height)
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val scaleFactor = (strokeWidth.toPx() / 15.dp.toPx()).coerceIn(0.45f, 1.35f)
            val dotRadius = (minDim * 0.019f * scaleFactor.coerceAtMost(1.05f)).coerceIn(1.2.dp.toPx(), 3.6.dp.toPx())
            val offColor = fc.secondarySurface

            fun drawDotRing(radius: Float, totalDots: Int, progress: Float, activeColor: Color) {
                if (radius <= dotRadius * 2f) return
                val lit = (progress.coerceIn(0f, 1f) * totalDots).roundToInt()
                val overflowLit = if (progress > 1f) ((progress - 1f).coerceIn(0f, 1f) * totalDots).roundToInt() else 0
                for (i in 0 until totalDots) {
                    val angleRad = (-90.0 + (i.toDouble() / totalDots.toDouble()) * 360.0) * PI / 180.0
                    val x = center.x + (radius * cos(angleRad)).toFloat()
                    val y = center.y + (radius * sin(angleRad)).toFloat()
                    val isLit = i < lit
                    val isOverflowTip = overflowLit > 0 && i == ((overflowLit - 1).coerceIn(0, totalDots - 1))
                    val color = when {
                        isOverflowTip -> fc.nothingRed
                        isLit -> activeColor
                        else -> offColor
                    }
                    val r = if (isLit && i == (lit - 1).coerceAtLeast(0)) dotRadius * 1.18f else dotRadius
                    drawCircle(color = color, radius = r, center = Offset(x, y))
                }
            }

            drawDotRing(minDim * 0.455f, 36, stepsAnim.value, fc.stepsRing)
            drawDotRing(minDim * 0.355f, 30, moveAnim.value, fc.nothingRed)
            drawDotRing(minDim * 0.255f, 24, exAnim.value, fc.exerciseRing)
        }

        if (size >= 110.dp) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "$avgPct%",
                    fontFamily = FitnessTypography.DisplayFont,
                    fontSize = if (size >= 145.dp) 24.sp else 20.sp,
                    color = fc.textPrimary,
                    maxLines = 1,
                )
                Text(
                    "DONE",
                    fontFamily = FitnessTypography.NumericFont,
                    fontSize = 9.sp,
                    letterSpacing = 1.6.sp,
                    color = fc.textSecondary,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
fun FitnessSegmentedProgressBar(
    segments: Int,
    progress: Float,
    activeColor: Color,
    modifier: Modifier = Modifier,
    height: Dp = 8.dp,
    trailRedCount: Int = 0,
) {
    val fc = LocalFitnessColors.current
    val anim by animateFloatAsState(progress.coerceIn(0f, 1f), animationSpec = tween(420), label = "segProg")
    val safeSegs = segments.coerceAtLeast(2)
    val litCount = (anim * safeSegs).roundToInt().coerceIn(0, safeSegs)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(height),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (i in 0 until safeSegs) {
            val isLit = i < litCount
            val isTrailRed = isLit && trailRedCount > 0 && i >= (litCount - trailRedCount)
            val color = when {
                isTrailRed -> fc.nothingRed
                isLit -> activeColor
                else -> fc.secondarySurface
            }
            Box(
                Modifier
                    .weight(1f)
                    .height(height)
                    .clip(RoundedCornerShape(99.dp))
                    .background(color),
            )
        }
    }
}

@Composable
fun FitnessHydrationGrid(
    progress: Float,
    modifier: Modifier = Modifier,
) {
    val fc = LocalFitnessColors.current
    val anim by animateFloatAsState(progress.coerceIn(0f, 1f), animationSpec = tween(550), label = "hydroGrid")
    val rows = 5
    val cols = 10
    val total = rows * cols
    val filled = (anim * total).roundToInt().coerceIn(0, total)

    Column(
        modifier = modifier.padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Stitch 10x5 vessel grid: fills bottom-to-top, with lowest active row shaded white & upper frontier subtle red or primary
        for (r in 0 until rows) {
            val bottomRowIndex = (rows - 1) - r
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                for (c in 0 until cols) {
                    val cellIndex = bottomRowIndex * cols + c
                    val isFilled = cellIndex < filled
                    val color = when {
                        isFilled -> fc.textPrimary
                        else -> fc.secondarySurface
                    }
                    Box(
                        Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(color),
                    )
                }
            }
        }
    }
}

@Composable
fun FitnessRestCountdownRing(
    remainingSec: Int,
    totalSec: Int,
    modifier: Modifier = Modifier,
) {
    val fc = LocalFitnessColors.current
    val safeTotal = totalSec.coerceAtLeast(1)
    val fraction = (remainingSec.toFloat() / safeTotal.toFloat()).coerceIn(0f, 1f)
    val animFraction by animateFloatAsState(fraction, animationSpec = tween(250), label = "restRing")
    val mins = (remainingSec.coerceAtLeast(0)) / 60
    val secs = (remainingSec.coerceAtLeast(0)) % 60
    val formatted = String.format(Locale.US, "%02d:%02d", mins, secs)

    Box(
        modifier = modifier.size(232.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val totalDots = 36
            val litDots = (animFraction * totalDots).roundToInt().coerceIn(0, totalDots)
            val radius = min(size.width, size.height) * 0.44f
            val center = Offset(size.width / 2f, size.height / 2f)
            val baseDot = 3.1.dp.toPx()
            val tipDot = 4.3.dp.toPx()

            for (i in 0 until totalDots) {
                val angle = (-90.0 + (i.toDouble() / totalDots.toDouble()) * 360.0) * PI / 180.0
                val x = center.x + (radius * cos(angle)).toFloat()
                val y = center.y + (radius * sin(angle)).toFloat()
                val isLit = i < litDots
                val isRedTrail = isLit && i >= (litDots - 4).coerceAtLeast(0)
                val color = when {
                    isRedTrail -> fc.nothingRed
                    isLit -> fc.textPrimary
                    else -> fc.secondarySurface
                }
                val dotR = if (isLit && i == litDots - 1) tipDot else baseDot
                drawCircle(color = color, radius = dotR, center = Offset(x, y))
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                formatted,
                fontFamily = FitnessTypography.DisplayFont,
                fontSize = 44.sp,
                letterSpacing = (-1).sp,
                color = fc.textPrimary,
                maxLines = 1,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "${safeTotal}S TARGET",
                fontFamily = FitnessTypography.NumericFont,
                fontSize = 10.sp,
                letterSpacing = 1.8.sp,
                color = fc.textSecondary,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun FitnessMetricCard(
    title: String,
    value: String,
    unit: String,
    accentColor: Color,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    showDot: Boolean = true,
    tintIconRed: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val fc = LocalFitnessColors.current
    Column(
        modifier
            .clip(RoundedCornerShape(22.dp))
            .background(fc.cardBg)
            .border(1.dp, fc.border, RoundedCornerShape(22.dp))
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (showDot) {
                        Box(
                            Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(accentColor),
                        )
                    }
                    Text(
                        title.uppercase(Locale.US),
                        fontFamily = FitnessTypography.NumericFont,
                        fontSize = 11.sp,
                        letterSpacing = 1.1.sp,
                        color = fc.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                when {
                    icon != null -> Icon(
                        icon,
                        contentDescription = null,
                        tint = if (tintIconRed) fc.nothingRed else fc.textSecondary,
                        modifier = Modifier.size(17.dp),
                    )
                    onClick != null -> Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = fc.textSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(
                        value,
                        fontFamily = FitnessTypography.DisplayFont,
                        fontSize = 24.sp,
                        color = fc.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (unit.isNotBlank()) {
                        Text(
                            unit,
                            fontFamily = FitnessTypography.NumericFont,
                            fontSize = 11.sp,
                            color = fc.textSecondary,
                            modifier = Modifier.padding(bottom = 3.dp),
                            maxLines = 1,
                        )
                    }
                }
                if (subtitle != null) {
                    Text(
                        subtitle,
                        fontFamily = FitnessTypography.NumericFont,
                        fontSize = 11.sp,
                        color = fc.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        if (content != null) {
            Column(Modifier.padding(top = 8.dp)) {
                content()
            }
        }
    }
}

@Composable
fun FitnessSectionHeader(
    title: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val fc = LocalFitnessColors.current
    Row(
        modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title.uppercase(Locale.US),
            fontFamily = FitnessTypography.NumericFont,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 1.6.sp,
            color = fc.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (actionLabel != null && onAction != null) {
            Row(
                Modifier
                    .clip(RoundedCornerShape(99.dp))
                    .background(fc.elevatedSurface)
                    .border(1.dp, fc.border, RoundedCornerShape(99.dp))
                    .clickable(role = Role.Button, onClick = onAction)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Box(
                    Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(fc.nothingRed),
                )
                Text(
                    actionLabel,
                    fontFamily = FitnessTypography.NumericFont,
                    fontSize = 10.sp,
                    letterSpacing = 1.1.sp,
                    color = fc.textPrimary,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
fun FitnessBarChart(
    labels: List<String>,
    values: List<Float>,
    barColor: Color,
    modifier: Modifier = Modifier,
    height: Dp = 132.dp,
    unitSuffix: String = "",
    goalLine: Float? = null,
    axisTicks: List<String> = emptyList(),
) {
    val fc = LocalFitnessColors.current
    val haptic = LocalHapticFeedback.current
    var selectedIdx by remember(values) { mutableIntStateOf(-1) }
    val maxVal = maxOf(values.maxOrNull() ?: 0f, goalLine ?: 0f, 1f)
    val peakIdx = values.indices.maxByOrNull { values[it] } ?: -1

    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (selectedIdx in values.indices) {
            Row(
                Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(fc.elevatedSurface)
                    .border(1.dp, fc.border, RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(5.dp).clip(CircleShape).background(fc.nothingRed))
                Text(
                    "${labels.getOrElse(selectedIdx) { "" }} · ${values[selectedIdx].roundToInt()}$unitSuffix",
                    fontFamily = FitnessTypography.NumericFont,
                    fontSize = 11.sp,
                    color = fc.textPrimary,
                )
            }
        }
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(height)
                .pointerInput(values) {
                    detectTapGestures { offset ->
                        if (values.isEmpty()) return@detectTapGestures
                        val idx = ((offset.x / size.width) * values.size).toInt().coerceIn(0, values.lastIndex)
                        selectedIdx = if (selectedIdx == idx) -1 else idx
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                },
        ) {
            if (values.isEmpty()) return@Canvas
            val n = values.size
            val slotW = size.width / n
            val barW = (slotW * 0.56f).coerceIn(3.dp.toPx(), 20.dp.toPx())

            goalLine?.let { g ->
                val y = size.height - (g / maxVal).coerceIn(0f, 1f) * (size.height - 8f)
                drawLine(
                    color = fc.textSecondary.copy(alpha = 0.45f),
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f),
                )
            }

            values.forEachIndexed { idx, v ->
                val frac = (v / maxVal).coerceIn(0f, 1f)
                val barH = maxOf(frac * (size.height - 8f), 3.dp.toPx())
                val x = idx * slotW + (slotW - barW) / 2f
                val isSelected = idx == selectedIdx
                val isPeak = idx == peakIdx && v > 0f
                val color = when {
                    isSelected || isPeak -> fc.nothingRed
                    v > 0f -> barColor
                    else -> fc.secondarySurface
                }
                drawRoundRect(
                    color = color,
                    topLeft = Offset(x, size.height - barH),
                    size = Size(barW, barH),
                    cornerRadius = CornerRadius(barW / 2f, barW / 2f),
                )
            }
        }
        val tickRow = if (axisTicks.isNotEmpty()) axisTicks else labels
        if (tickRow.isNotEmpty()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                tickRow.forEach { t ->
                    Text(
                        t,
                        fontFamily = FitnessTypography.NumericFont,
                        fontSize = 10.sp,
                        color = fc.textSecondary,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
fun FitnessLineChart(
    labels: List<String>,
    values: List<Float>,
    lineColor: Color,
    modifier: Modifier = Modifier,
    height: Dp = 140.dp,
    unitSuffix: String = "",
) {
    val fc = LocalFitnessColors.current
    val haptic = LocalHapticFeedback.current
    var selectedIdx by remember(values) { mutableIntStateOf(-1) }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (selectedIdx in values.indices) {
            Row(
                Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(fc.elevatedSurface)
                    .border(1.dp, fc.border, RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(5.dp).clip(CircleShape).background(fc.nothingRed))
                Text(
                    "${labels.getOrElse(selectedIdx) { "" }} · ${String.format(Locale.US, "%.1f", values[selectedIdx])}$unitSuffix",
                    fontFamily = FitnessTypography.NumericFont,
                    fontSize = 11.sp,
                    color = fc.textPrimary,
                )
            }
        }
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(height)
                .pointerInput(values) {
                    detectTapGestures { offset ->
                        if (values.isEmpty()) return@detectTapGestures
                        val idx = ((offset.x / size.width) * values.size).toInt().coerceIn(0, values.lastIndex)
                        selectedIdx = if (selectedIdx == idx) -1 else idx
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                },
        ) {
            if (values.isEmpty()) return@Canvas
            val minV = values.minOrNull() ?: 0f
            val maxV = values.maxOrNull() ?: 1f
            val span = (maxV - minV).coerceAtLeast(1f)
            val padY = 12.dp.toPx()
            val usableH = (size.height - padY * 2).coerceAtLeast(8f)

            // Horizontal hairline grid
            for (g in 0..2) {
                val gy = padY + (g / 2f) * usableH
                drawLine(
                    color = fc.border.copy(alpha = 0.6f),
                    start = Offset(0f, gy),
                    end = Offset(size.width, gy),
                    strokeWidth = 0.75.dp.toPx(),
                )
            }

            val pts = values.mapIndexed { idx, v ->
                val x = if (values.size == 1) size.width / 2f else idx.toFloat() / (values.size - 1) * size.width
                val y = padY + usableH - ((v - minV) / span) * usableH
                Offset(x, y)
            }
            if (pts.size >= 2) {
                val path = Path().apply {
                    moveTo(pts.first().x, pts.first().y)
                    pts.drop(1).forEach { lineTo(it.x, it.y) }
                }
                drawPath(path, color = lineColor, style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round))
            }
            pts.forEachIndexed { idx, pt ->
                val isSelected = idx == selectedIdx
                val isLast = idx == pts.lastIndex
                drawCircle(
                    color = if (isSelected || isLast) fc.nothingRed else lineColor,
                    radius = if (isSelected || isLast) 4.2.dp.toPx() else 2.8.dp.toPx(),
                    center = pt,
                )
            }
        }
        if (labels.isNotEmpty()) {
            val step = (labels.size / 4).coerceAtLeast(1)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                labels.forEachIndexed { idx, l ->
                    if (idx % step == 0 || idx == labels.lastIndex) {
                        Text(l, fontFamily = FitnessTypography.NumericFont, fontSize = 10.sp, color = fc.textSecondary)
                    }
                }
            }
        }
    }
}

data class WeeklyRingDay(
    val epochDay: Long,
    val shortDay: String,
    val moveProgress: Float,
    val exerciseProgress: Float,
    val stepsProgress: Float,
)

@Composable
fun FitnessWeeklyRings(
    days: List<WeeklyRingDay>,
    selectedEpochDay: Long?,
    onSelectDay: (Long) -> Unit,
    modifier: Modifier = Modifier,
    headerTitle: String? = null,
    headerTrailing: String? = null,
    onHeaderClick: (() -> Unit)? = null,
) {
    val fc = LocalFitnessColors.current
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(fc.cardBg)
            .border(1.dp, fc.border, RoundedCornerShape(24.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (headerTitle != null) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .then(if (onHeaderClick != null) Modifier.clickable(role = Role.Button, onClick = onHeaderClick) else Modifier),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    headerTitle.uppercase(Locale.US),
                    fontFamily = FitnessTypography.NumericFont,
                    fontSize = 11.sp,
                    letterSpacing = 1.2.sp,
                    color = fc.textSecondary,
                )
                if (headerTrailing != null) {
                    Text(
                        headerTrailing.uppercase(Locale.US),
                        fontFamily = FitnessTypography.NumericFont,
                        fontSize = 11.sp,
                        color = fc.textPrimary,
                    )
                }
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            days.forEach { d ->
                val selected = d.epochDay == selectedEpochDay
                val avgProgress = ((d.moveProgress + d.exerciseProgress + d.stepsProgress) / 3f).coerceIn(0f, 1f)
                Column(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) fc.elevatedSurface else Color.Transparent)
                        .clickable(role = Role.Button) { onSelectDay(d.epochDay) }
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Canvas(Modifier.size(30.dp)) {
                        val dotCount = 12
                        val lit = (avgProgress * dotCount).roundToInt().coerceIn(0, dotCount)
                        val radius = min(size.width, size.height) * 0.40f
                        val c = Offset(size.width / 2f, size.height / 2f)
                        val dotR = 1.7.dp.toPx()
                        for (i in 0 until dotCount) {
                            val a = (-90.0 + (i.toDouble() / dotCount.toDouble()) * 360.0) * PI / 180.0
                            val x = c.x + (radius * cos(a)).toFloat()
                            val y = c.y + (radius * sin(a)).toFloat()
                            val color = when {
                                i < lit && selected -> fc.nothingRed
                                i < lit -> fc.textPrimary
                                else -> fc.secondarySurface
                            }
                            drawCircle(color = color, radius = dotR, center = Offset(x, y))
                        }
                    }
                    Text(
                        d.shortDay.uppercase(Locale.US),
                        fontFamily = FitnessTypography.NumericFont,
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                        color = if (selected) fc.textPrimary else fc.textSecondary,
                    )
                }
            }
        }
    }
}

fun workoutTypeIcon(type: WorkoutType): ImageVector = when {
    type == WorkoutType.OUTDOOR_WALK || type == WorkoutType.INDOOR_WALK || type == WorkoutType.HIKING -> Icons.Default.DirectionsWalk
    type == WorkoutType.OUTDOOR_RUN || type == WorkoutType.INDOOR_RUN -> Icons.Default.DirectionsRun
    type == WorkoutType.OUTDOOR_CYCLE || type == WorkoutType.INDOOR_CYCLE -> Icons.Default.DirectionsBike
    type == WorkoutType.YOGA || type == WorkoutType.PILATES || type == WorkoutType.STRETCHING || type == WorkoutType.MEDITATION -> Icons.Default.SelfImprovement
    type == WorkoutType.HIIT || type == WorkoutType.JUMP_ROPE || type == WorkoutType.BOXING -> Icons.Default.Bolt
    type.isStrength -> Icons.Default.FitnessCenter
    else -> Icons.Default.Timer
}

// Both lists have 16dp page margins. Scale the 365dp reference row within phone widths,
// leaving system font scaling intact and allowing long metrics to wrap.
@Composable
internal fun workoutRowScale(): Float {
    val width = LocalWindowInfo.current.containerDpSize.width - 32.dp
    return (width / 365.dp).coerceIn(0.88f, 1.18f)
}

@Composable
fun FitnessWorkoutCard(
    title: String,
    type: WorkoutType,
    summaryLine: String,
    dateText: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val fc = LocalFitnessColors.current
    val scale = workoutRowScale()
    val shape = RoundedCornerShape(20.dp * scale)
    Row(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(fc.cardBg)
            .border(1.dp, fc.border, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(17.dp * scale),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp * scale),
    ) {
        Box(
            Modifier
                .size(40.dp * scale)
                .clip(CircleShape)
                .background(fc.elevatedSurface),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                workoutTypeIcon(type),
                contentDescription = null,
                tint = fc.textPrimary,
                modifier = Modifier.size(15.dp * scale),
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp * scale)) {
            Text(
                title,
                fontFamily = FitnessTypography.WorkoutTitleFont,
                fontSize = 15.sp * scale,
                lineHeight = 20.sp * scale,
                letterSpacing = (-0.1).sp * scale,
                fontWeight = FontWeight.SemiBold,
                color = fc.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                summaryLine,
                fontFamily = FitnessTypography.NumericFont,
                fontSize = 12.sp * scale,
                lineHeight = 14.sp * scale,
                letterSpacing = 0.2.sp * scale,
                color = fc.textSecondary,
            )
        }
        Text(
            dateText,
            fontFamily = FitnessTypography.NumericFont,
            fontSize = 12.sp * scale,
            lineHeight = 14.sp * scale,
            letterSpacing = 0.2.sp * scale,
            color = fc.textSecondary,
            maxLines = 1,
        )
    }
}

@Composable
fun FitnessCompactAwardTile(
    title: String,
    unlocked: Boolean,
    progress: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val fc = LocalFitnessColors.current
    Column(
        modifier
            .width(132.dp)
            .height(124.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(fc.cardBg)
            .border(1.dp, if (unlocked) fc.nothingRed else fc.border, RoundedCornerShape(18.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Box(
            Modifier
                .size(50.dp)
                .clip(CircleShape)
                .background(if (unlocked) fc.elevatedSurface else fc.secondaryBg)
                .border(1.dp, if (unlocked) fc.nothingRed else fc.border, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize().padding(5.dp)) {
                val dots = 12
                val r = min(size.width, size.height) * 0.42f
                val c = Offset(size.width / 2f, size.height / 2f)
                val lit = if (unlocked) dots else (progress.coerceIn(0f, 1f) * dots).roundToInt()
                for (i in 0 until dots) {
                    val a = (-90.0 + (i.toDouble() / dots) * 360.0) * PI / 180.0
                    drawCircle(
                        color = when {
                            i < lit && unlocked -> fc.nothingRed
                            i < lit -> fc.textPrimary
                            else -> fc.secondarySurface
                        },
                        radius = 1.6.dp.toPx(),
                        center = Offset(c.x + (r * cos(a)).toFloat(), c.y + (r * sin(a)).toFloat()),
                    )
                }
            }
            Text(
                if (unlocked) "★" else "${(progress * 100).roundToInt()}%",
                fontFamily = FitnessTypography.NumericFont,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = if (unlocked) fc.nothingRed else fc.textSecondary,
            )
        }
        Text(
            title,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold, lineHeight = 14.sp),
            color = fc.textPrimary,
            minLines = 2,
            maxLines = 2,
            textAlign = TextAlign.Center,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun FitnessAwardCard(
    title: String,
    description: String,
    unlocked: Boolean,
    progress: Float,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val fc = LocalFitnessColors.current
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(if (unlocked) fc.elevatedSurface else fc.cardBg)
            .border(1.dp, if (unlocked) fc.nothingRed else fc.border, RoundedCornerShape(20.dp))
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(fc.secondaryBg)
                        .border(1.dp, if (unlocked) fc.nothingRed else fc.border, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(Modifier.fillMaxSize().padding(4.dp)) {
                        val dots = 12
                        val r = min(size.width, size.height) * 0.42f
                        val c = Offset(size.width / 2f, size.height / 2f)
                        val lit = if (unlocked) dots else (progress.coerceIn(0f, 1f) * dots).roundToInt()
                        for (i in 0 until dots) {
                            val a = (-90.0 + (i.toDouble() / dots) * 360.0) * PI / 180.0
                            drawCircle(
                                color = when {
                                    i < lit && unlocked -> fc.nothingRed
                                    i < lit -> fc.textPrimary
                                    else -> fc.secondarySurface
                                },
                                radius = 1.4.dp.toPx(),
                                center = Offset(c.x + (r * cos(a)).toFloat(), c.y + (r * sin(a)).toFloat()),
                            )
                        }
                    }
                    Text(
                        if (unlocked) "★" else "${(progress * 100).roundToInt()}%",
                        fontFamily = FitnessTypography.NumericFont,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (unlocked) fc.nothingRed else fc.textSecondary,
                    )
                }
                Box(
                    Modifier
                        .clip(RoundedCornerShape(99.dp))
                        .background(if (unlocked) fc.nothingRed.copy(alpha = 0.14f) else fc.secondaryBg)
                        .border(1.dp, if (unlocked) fc.nothingRed else fc.border, RoundedCornerShape(99.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text(
                        if (unlocked) "DONE" else "LOCKED",
                        fontFamily = FitnessTypography.NumericFont,
                        fontSize = 9.sp,
                        letterSpacing = 1.0.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (unlocked) fc.nothingRed else fc.textSecondary,
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = fc.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    description,
                    style = MaterialTheme.typography.bodySmall,
                    color = fc.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Column(Modifier.padding(top = 10.dp)) {
            FitnessSegmentedProgressBar(
                segments = 8,
                progress = if (unlocked) 1f else progress,
                activeColor = if (unlocked) fc.nothingRed else fc.textPrimary,
                height = 5.dp,
            )
        }
    }
}

@Composable
fun FitnessCompactTrendTile(
    title: String,
    valueText: String,
    unitText: String,
    trendingUp: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val fc = LocalFitnessColors.current
    Column(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(fc.cardBg)
            .border(1.dp, fc.border, RoundedCornerShape(18.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(
                title.uppercase(Locale.US),
                fontFamily = FitnessTypography.NumericFont,
                fontSize = 10.sp,
                letterSpacing = 1.2.sp,
                color = fc.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Box(
                Modifier
                    .clip(RoundedCornerShape(99.dp))
                    .background(fc.elevatedSurface)
                    .border(1.dp, fc.border, RoundedCornerShape(99.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
                Text(
                    if (trendingUp) "▲ UP" else "▼ DN",
                    fontFamily = FitnessTypography.NumericFont,
                    fontSize = 9.sp,
                    color = if (trendingUp) fc.textPrimary else fc.nothingRed,
                )
            }
        }
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                valueText,
                fontFamily = FitnessTypography.DisplayFont,
                fontSize = 21.sp,
                color = accentColor,
                maxLines = 1,
            )
            if (unitText.isNotBlank()) {
                Text(
                    unitText.uppercase(Locale.US),
                    fontFamily = FitnessTypography.NumericFont,
                    fontSize = 10.sp,
                    color = fc.textSecondary,
                    modifier = Modifier.padding(bottom = 2.dp),
                )
            }
        }
    }
}

@Composable
fun FitnessTrendCard(
    title: String,
    valueText: String,
    deltaText: String,
    trendingUp: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val fc = LocalFitnessColors.current
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(fc.cardBg)
            .border(1.dp, fc.border, RoundedCornerShape(18.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(fc.elevatedSurface)
                .border(1.dp, if (trendingUp) fc.border else fc.nothingRed, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                if (trendingUp) "▲" else "▼",
                fontFamily = FitnessTypography.NumericFont,
                fontSize = 13.sp,
                color = if (trendingUp) fc.textPrimary else fc.nothingRed,
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                title.uppercase(Locale.US),
                fontFamily = FitnessTypography.NumericFont,
                fontSize = 10.sp,
                letterSpacing = 1.2.sp,
                color = fc.textSecondary,
            )
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(valueText, fontFamily = FitnessTypography.DisplayFont, fontSize = 20.sp, color = accentColor)
                Text(deltaText, fontFamily = FitnessTypography.NumericFont, fontSize = 11.sp, color = fc.textSecondary, modifier = Modifier.padding(bottom = 2.dp))
            }
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = fc.textSecondary, modifier = Modifier.size(18.dp))
    }
}

@Composable
fun FitnessCalendar(
    monthTitle: String,
    firstDayOffset: Int,
    days: List<WeeklyRingDay>,
    selectedEpochDay: Long,
    onSelectDay: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val fc = LocalFitnessColors.current
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(fc.cardBg)
            .border(1.dp, fc.border, RoundedCornerShape(20.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            monthTitle.uppercase(Locale.US),
            fontFamily = FitnessTypography.DisplayFont,
            fontSize = 20.sp,
            color = fc.textPrimary,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf("M", "T", "W", "T", "F", "S", "S").forEach { d ->
                Text(
                    d,
                    Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    fontFamily = FitnessTypography.NumericFont,
                    fontSize = 10.sp,
                    color = fc.textSecondary,
                )
            }
        }
        val padded = List(firstDayOffset.coerceIn(0, 6)) { null } + days
        padded.chunked(7).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                row.forEach { d ->
                    if (d == null) {
                        Spacer(Modifier.weight(1f))
                    } else {
                        val selected = d.epochDay == selectedEpochDay
                        val avg = ((d.moveProgress + d.exerciseProgress + d.stepsProgress) / 3f).coerceIn(0f, 1f)
                        Column(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) fc.elevatedSurface else Color.Transparent)
                                .clickable(role = Role.Button) { onSelectDay(d.epochDay) }
                                .padding(vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Box(
                                Modifier
                                    .clip(CircleShape)
                                    .background(if (selected) fc.nothingRed else Color.Transparent)
                                    .padding(horizontal = 5.dp, vertical = 1.dp),
                            ) {
                                Text(
                                    d.shortDay,
                                    fontFamily = FitnessTypography.NumericFont,
                                    fontSize = 10.sp,
                                    color = if (selected) fc.onNothingRed else fc.textSecondary,
                                )
                            }
                            Canvas(Modifier.size(22.dp)) {
                                val dots = 10
                                val lit = (avg * dots).roundToInt().coerceIn(0, dots)
                                val r = min(size.width, size.height) * 0.40f
                                val c = Offset(size.width / 2f, size.height / 2f)
                                val dotR = 1.35.dp.toPx()
                                for (i in 0 until dots) {
                                    val a = (-90.0 + (i.toDouble() / dots) * 360.0) * PI / 180.0
                                    drawCircle(
                                        color = if (i < lit) (if (selected) fc.nothingRed else fc.textPrimary) else fc.secondarySurface,
                                        radius = dotR,
                                        center = Offset(c.x + (r * cos(a)).toFloat(), c.y + (r * sin(a)).toFloat()),
                                    )
                                }
                            }
                        }
                    }
                }
                repeat(7 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
fun FitnessProgressIndicator(
    progress: Float,
    color: Color,
    modifier: Modifier = Modifier,
    height: Dp = 8.dp,
) {
    FitnessSegmentedProgressBar(
        segments = 12,
        progress = progress,
        activeColor = color,
        modifier = modifier,
        height = height,
    )
}

@Composable
fun FitnessGoalEditor(
    label: String,
    value: Int,
    unit: String,
    range: ClosedFloatingPointRange<Float>,
    stepSize: Int,
    accentColor: Color,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val fc = LocalFitnessColors.current
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(fc.cardBg)
            .border(1.dp, fc.border, RoundedCornerShape(18.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(
                label.uppercase(Locale.US),
                fontFamily = FitnessTypography.NumericFont,
                fontSize = 11.sp,
                letterSpacing = 1.2.sp,
                color = fc.textSecondary,
            )
            Text(
                "$value ${unit.uppercase(Locale.US)}",
                fontFamily = FitnessTypography.DisplayFont,
                fontSize = 20.sp,
                color = accentColor,
            )
        }
        Slider(
            value = value.toFloat().coerceIn(range.start, range.endInclusive),
            onValueChange = { raw ->
                val snapped = ((raw / stepSize).roundToInt() * stepSize).coerceIn(range.start.roundToInt(), range.endInclusive.roundToInt())
                onValueChange(snapped)
            },
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = fc.nothingRed,
                activeTrackColor = accentColor,
                inactiveTrackColor = fc.secondarySurface,
            ),
        )
    }
}

@Composable
fun FitnessEmptyState(
    title: String,
    message: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val fc = LocalFitnessColors.current
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(fc.cardBg)
            .border(1.dp, fc.border, RoundedCornerShape(20.dp))
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(fc.nothingRed),
        )
        Text(
            title.uppercase(Locale.US),
            fontFamily = FitnessTypography.DisplayFont,
            fontSize = 20.sp,
            color = fc.textPrimary,
            textAlign = TextAlign.Center,
        )
        Text(message, style = MaterialTheme.typography.bodySmall, color = fc.textSecondary, textAlign = TextAlign.Center)
        if (actionLabel != null && onAction != null) {
            Box(
                Modifier
                    .clip(RoundedCornerShape(99.dp))
                    .background(fc.textPrimary)
                    .clickable(role = Role.Button, onClick = onAction)
                    .padding(horizontal = 20.dp, vertical = 10.dp),
            ) {
                Text(
                    actionLabel,
                    fontFamily = FitnessTypography.NumericFont,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = fc.onPrimaryButton,
                )
            }
        }
    }
}

@Composable
fun FitnessPermissionState(
    title: String,
    rationale: String,
    buttonLabel: String,
    onGrant: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val fc = LocalFitnessColors.current
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(fc.cardBg)
            .border(1.dp, fc.nothingRed.copy(alpha = 0.7f), RoundedCornerShape(18.dp))
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(fc.elevatedSurface)
                .border(1.dp, fc.border, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Default.Lock, contentDescription = null, tint = fc.nothingRed, modifier = Modifier.size(16.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = fc.textPrimary)
            Text(rationale, style = MaterialTheme.typography.bodySmall, color = fc.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Box(
            Modifier
                .clip(RoundedCornerShape(99.dp))
                .background(fc.nothingRed)
                .clickable(role = Role.Button, onClick = onGrant)
                .padding(horizontal = 14.dp, vertical = 8.dp),
        ) {
            Text(
                buttonLabel,
                fontFamily = FitnessTypography.NumericFont,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = fc.onNothingRed,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FitnessBottomSheet(
    onDismiss: () -> Unit,
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    val fc = LocalFitnessColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = fc.cardBg,
        contentColor = fc.textPrimary,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                title.uppercase(Locale.US),
                fontFamily = FitnessTypography.DisplayFont,
                fontSize = 22.sp,
                color = fc.textPrimary,
            )
            content()
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
fun FitnessLiveTimer(
    elapsedMs: Long,
    accentColor: Color,
    label: String? = null,
    modifier: Modifier = Modifier,
    centered: Boolean = false,
) {
    val fc = LocalFitnessColors.current
    val secTotal = (elapsedMs / 1000L).coerceAtLeast(0L)
    val hrs = secTotal / 3600L
    val mins = (secTotal % 3600L) / 60L
    val secs = secTotal % 60L
    val centis = (elapsedMs.coerceAtLeast(0L) % 1000L) / 10L
    val formatted = if (hrs > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hrs, mins, secs)
    } else {
        String.format(Locale.US, "%02d:%02d.%02d", mins, secs, centis)
    }
    Column(
        modifier,
        horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (label != null) {
            Text(
                label.uppercase(Locale.US),
                fontFamily = FitnessTypography.NumericFont,
                fontSize = 11.sp,
                letterSpacing = 1.4.sp,
                color = fc.textSecondary,
            )
        }
        Text(
            formatted,
            fontFamily = FitnessTypography.DisplayFont,
            fontSize = 46.sp,
            letterSpacing = (-1).sp,
            color = accentColor,
            maxLines = 1,
        )
    }
}

@Composable
fun FitnessMuscleMap(
    highlighted: Set<MuscleGroup>,
    onToggleMuscle: ((MuscleGroup) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val fc = LocalFitnessColors.current
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(fc.cardBg)
            .border(1.dp, fc.border, RoundedCornerShape(22.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "MUSCLE ANATOMY · FRONT / BACK",
                fontFamily = FitnessTypography.NumericFont,
                fontSize = 10.sp,
                letterSpacing = 1.4.sp,
                color = fc.textSecondary,
            )
            Text(
                if (highlighted.isEmpty()) "ALL GROUPS" else "${highlighted.size} ACTIVE",
                fontFamily = FitnessTypography.NumericFont,
                fontSize = 10.sp,
                color = if (highlighted.isEmpty()) fc.textSecondary else fc.nothingRed,
            )
        }
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(fc.secondaryBg)
                .border(1.dp, fc.border, RoundedCornerShape(16.dp))
                .padding(vertical = 10.dp),
        ) {
            Canvas(
                Modifier
                    .fillMaxWidth()
                    .height(196.dp),
            ) {
                val w = size.width
                val h = size.height
                val outline = fc.border
                val offFill = fc.elevatedSurface
                val activeFill = fc.nothingRed

                // Subtle dot-matrix background grid
                val gridStep = 16.dp.toPx()
                var gx = gridStep * 0.5f
                while (gx < w) {
                    var gy = gridStep * 0.5f
                    while (gy < h) {
                        drawCircle(
                            color = fc.border.copy(alpha = 0.35f),
                            radius = 0.9.dp.toPx(),
                            center = Offset(gx, gy),
                        )
                        gy += gridStep
                    }
                    gx += gridStep
                }

                // Vertical center divider between Front & Back views
                drawLine(
                    color = fc.border.copy(alpha = 0.7f),
                    start = Offset(w * 0.5f, h * 0.06f),
                    end = Offset(w * 0.5f, h * 0.88f),
                    strokeWidth = 0.8.dp.toPx(),
                )

                fun isLit(group: MuscleGroup): Boolean =
                    group in highlighted || MuscleGroup.FULL_BODY in highlighted

                fun drawMusclePart(
                    group: MuscleGroup?,
                    cx: Float,
                    topY: Float,
                    bw: Float,
                    bh: Float,
                    corner: Float = 8f,
                ) {
                    val lit = group != null && isLit(group)
                    val tl = Offset(cx - bw / 2f, topY)
                    val sz = Size(bw, bh)
                    val cr = CornerRadius(corner, corner)
                    drawRoundRect(
                        color = if (lit) activeFill else offFill,
                        topLeft = tl,
                        size = sz,
                        cornerRadius = cr,
                    )
                    drawRoundRect(
                        color = if (lit) fc.onNothingRed.copy(alpha = 0.35f) else outline,
                        topLeft = tl,
                        size = sz,
                        cornerRadius = cr,
                        style = Stroke(width = 1.dp.toPx()),
                    )
                }

                fun drawSilhouette(cx: Float, scale: Float, backView: Boolean) {
                    val u = scale
                    // Head & neck
                    drawCircle(
                        color = offFill,
                        radius = 11f * u,
                        center = Offset(cx, h * 0.10f),
                    )
                    drawCircle(
                        color = outline,
                        radius = 11f * u,
                        center = Offset(cx, h * 0.10f),
                        style = Stroke(width = 1.dp.toPx()),
                    )
                    drawMusclePart(null, cx, h * 0.155f, 11f * u, h * 0.045f, corner = 5f)

                    // Shoulders L & R
                    drawMusclePart(MuscleGroup.SHOULDERS, cx - 26f * u, h * 0.195f, 15f * u, h * 0.095f, corner = 12f)
                    drawMusclePart(MuscleGroup.SHOULDERS, cx + 26f * u, h * 0.195f, 15f * u, h * 0.095f, corner = 12f)

                    if (!backView) {
                        // Pectorals L & R
                        drawMusclePart(MuscleGroup.CHEST, cx - 10f * u, h * 0.21f, 17f * u, h * 0.095f, corner = 9f)
                        drawMusclePart(MuscleGroup.CHEST, cx + 10f * u, h * 0.21f, 17f * u, h * 0.095f, corner = 9f)
                        // Biceps L & R
                        drawMusclePart(MuscleGroup.BICEPS, cx - 28f * u, h * 0.295f, 11f * u, h * 0.125f, corner = 8f)
                        drawMusclePart(MuscleGroup.BICEPS, cx + 28f * u, h * 0.295f, 11f * u, h * 0.125f, corner = 8f)
                        // Core / Abs (split 2 cols)
                        drawMusclePart(MuscleGroup.CORE, cx - 7.5f * u, h * 0.315f, 13f * u, h * 0.145f, corner = 7f)
                        drawMusclePart(MuscleGroup.CORE, cx + 7.5f * u, h * 0.315f, 13f * u, h * 0.145f, corner = 7f)
                    } else {
                        // Upper / Mid Back & Lats L & R
                        drawMusclePart(MuscleGroup.BACK, cx - 10.5f * u, h * 0.205f, 18f * u, h * 0.14f, corner = 10f)
                        drawMusclePart(MuscleGroup.BACK, cx + 10.5f * u, h * 0.205f, 18f * u, h * 0.14f, corner = 10f)
                        drawMusclePart(MuscleGroup.BACK, cx, h * 0.355f, 22f * u, h * 0.095f, corner = 8f)
                        // Triceps L & R
                        drawMusclePart(MuscleGroup.TRICEPS, cx - 28f * u, h * 0.295f, 11f * u, h * 0.125f, corner = 8f)
                        drawMusclePart(MuscleGroup.TRICEPS, cx + 28f * u, h * 0.295f, 11f * u, h * 0.125f, corner = 8f)
                    }

                    // Forearms L & R (both views)
                    drawMusclePart(MuscleGroup.FOREARMS, cx - 32f * u, h * 0.425f, 9.5f * u, h * 0.125f, corner = 7f)
                    drawMusclePart(MuscleGroup.FOREARMS, cx + 32f * u, h * 0.425f, 9.5f * u, h * 0.125f, corner = 7f)

                    if (!backView) {
                        // Pelvis frame
                        drawMusclePart(MuscleGroup.CORE, cx, h * 0.47f, 27f * u, h * 0.055f, corner = 8f)
                        // Quadriceps L & R
                        drawMusclePart(MuscleGroup.QUADS, cx - 11.5f * u, h * 0.535f, 16f * u, h * 0.175f, corner = 10f)
                        drawMusclePart(MuscleGroup.QUADS, cx + 11.5f * u, h * 0.535f, 16f * u, h * 0.175f, corner = 10f)
                    } else {
                        // Glutes L & R
                        drawMusclePart(MuscleGroup.GLUTES, cx - 10.5f * u, h * 0.46f, 16f * u, h * 0.085f, corner = 11f)
                        drawMusclePart(MuscleGroup.GLUTES, cx + 10.5f * u, h * 0.46f, 16f * u, h * 0.085f, corner = 11f)
                        // Hamstrings L & R
                        drawMusclePart(MuscleGroup.HAMSTRINGS, cx - 11.5f * u, h * 0.555f, 15.5f * u, h * 0.155f, corner = 10f)
                        drawMusclePart(MuscleGroup.HAMSTRINGS, cx + 11.5f * u, h * 0.555f, 15.5f * u, h * 0.155f, corner = 10f)
                    }

                    // Calves L & R
                    drawMusclePart(MuscleGroup.CALVES, cx - 11.5f * u, h * 0.725f, 12.5f * u, h * 0.145f, corner = 9f)
                    drawMusclePart(MuscleGroup.CALVES, cx + 11.5f * u, h * 0.725f, 12.5f * u, h * 0.145f, corner = 9f)
                }

                val scale = (min(w * 0.42f, h) / 115f).coerceIn(1.0f, 1.9f)
                drawSilhouette(w * 0.25f, scale, backView = false)
                drawSilhouette(w * 0.75f, scale, backView = true)
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.SpaceAround,
            ) {
                Text("FRONT", fontFamily = FitnessTypography.NumericFont, fontSize = 9.sp, letterSpacing = 1.6.sp, color = fc.textSecondary)
                Text("BACK", fontFamily = FitnessTypography.NumericFont, fontSize = 9.sp, letterSpacing = 1.6.sp, color = fc.textSecondary)
            }
        }
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            MuscleGroup.entries.chunked(3).forEach { rowGroups ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    rowGroups.forEach { m ->
                        val active = m in highlighted
                        Box(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) fc.nothingRed else fc.secondaryBg)
                                .border(1.dp, if (active) fc.nothingRed else fc.border, RoundedCornerShape(10.dp))
                                .then(if (onToggleMuscle != null) Modifier.clickable(role = Role.Button) { onToggleMuscle(m) } else Modifier)
                                .padding(horizontal = 4.dp, vertical = 7.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                m.label,
                                fontFamily = FitnessTypography.NumericFont,
                                fontSize = 11.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = if (active) fc.onNothingRed else fc.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    repeat(3 - rowGroups.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

package dev.island.fitness.design

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import dev.island.fitness.R
import dev.island.designsystem.FitnessDotGothic
import dev.island.designsystem.JetBrainsMono

/**
 * Stitch Nothing OS-inspired Fitness design tokens (`nothing_island_fitness_design_system.md`):
 * AMOLED `#080808` canvas, flat tonal `#171717`/`#222222`/`#2A2A2A` cards, crisp `1.dp` `#303030`
 * structural borders, monochrome typography, and Signature Nothing Red (`#D71921`) strictly
 * reserved for active recording, selected days, milestones, and primary energy rings.
 */
@Immutable
data class FitnessColors(
    val dark: Boolean,
    val screenBg: Color,
    val secondaryBg: Color,
    val cardBg: Color,
    val elevatedSurface: Color,
    val secondarySurface: Color,
    val border: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val muted: Color,
    val nothingRed: Color,
    val onNothingRed: Color,
    val onPrimaryButton: Color,
    val moveRing: Color,
    val exerciseRing: Color,
    val stepsRing: Color,
    val stepMetric: Color,
    val distanceMetric: Color,
    val nutritionMetric: Color,
    val hydrationMetric: Color,
    val sleepMetric: Color,
    val recoveryGood: Color,
    val recoveryCaution: Color,
) {
    companion object {
        val Dark = FitnessColors(
            dark = true,
            screenBg = Color(0xFF080808),
            secondaryBg = Color(0xFF101010),
            cardBg = Color(0xFF171717),
            elevatedSurface = Color(0xFF222222),
            secondarySurface = Color(0xFF2A2A2A),
            border = Color(0xFF303030),
            textPrimary = Color(0xFFF5F5F5),
            textSecondary = Color(0xFFA0A0A0),
            muted = Color(0xFF666666),
            nothingRed = Color(0xFFD71921),
            onNothingRed = Color(0xFFF5F5F5),
            onPrimaryButton = Color(0xFF080808),
            moveRing = Color(0xFFD71921),
            exerciseRing = Color(0xFFA0A0A0),
            stepsRing = Color(0xFFF5F5F5),
            stepMetric = Color(0xFFF5F5F5),
            distanceMetric = Color(0xFFF5F5F5),
            nutritionMetric = Color(0xFFF5F5F5),
            hydrationMetric = Color(0xFFF5F5F5),
            sleepMetric = Color(0xFFF5F5F5),
            recoveryGood = Color(0xFFF5F5F5),
            recoveryCaution = Color(0xFFD71921),
        )

        val Light = FitnessColors(
            dark = false,
            screenBg = Color(0xFFF5F5F5),
            secondaryBg = Color(0xFFEAEAEA),
            cardBg = Color(0xFFFFFFFF),
            elevatedSurface = Color(0xFFEAEAEA),
            secondarySurface = Color(0xFFDFDFDF),
            border = Color(0xFFD9D9D9),
            textPrimary = Color(0xFF111111),
            textSecondary = Color(0xFF666666),
            muted = Color(0xFF666666),
            nothingRed = Color(0xFFD71921),
            onNothingRed = Color(0xFFFFFFFF),
            onPrimaryButton = Color(0xFFFFFFFF),
            moveRing = Color(0xFFD71921),
            exerciseRing = Color(0xFF666666),
            stepsRing = Color(0xFF111111),
            stepMetric = Color(0xFF111111),
            distanceMetric = Color(0xFF111111),
            nutritionMetric = Color(0xFF111111),
            hydrationMetric = Color(0xFF111111),
            sleepMetric = Color(0xFF111111),
            recoveryGood = Color(0xFF111111),
            recoveryCaution = Color(0xFFD71921),
        )
    }
}

val LocalFitnessColors = staticCompositionLocalOf { FitnessColors.Dark }
val LocalFitnessThemeToggle = staticCompositionLocalOf<(() -> Unit)?> { null }

@Composable
fun ProvideFitnessTheme(
    dark: Boolean = isSystemInDarkTheme(),
    onToggleTheme: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(
        LocalFitnessColors provides if (dark) FitnessColors.Dark else FitnessColors.Light,
        LocalFitnessThemeToggle provides onToggleTheme,
        content = content,
    )
}

object FitnessTypography {
    val DisplayFont: FontFamily = FitnessDotGothic
    @OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
    val WorkoutTitleFont = FontFamily(
        Font(
            R.font.inter,
            weight = FontWeight.SemiBold,
            variationSettings = FontVariation.Settings(FontVariation.weight(600)),
        ),
    )
    val NumericFont: FontFamily = JetBrainsMono
}

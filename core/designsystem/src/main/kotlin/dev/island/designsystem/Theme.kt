package dev.island.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object IslandColors {
    val Black = Color(0xFF000000)
    val Surface = Color(0xFF111111)
    val SurfaceHigh = Color(0xFF1C1C1C)
    val Outline = Color(0xFF2E2E2E)
    val White = Color(0xFFFFFFFF)
    val Gray = Color(0xFF8E8E93)
    val Red = Color(0xFFD71921)
    val Paper = Color(0xFFF2F2F0)
    val PaperHigh = Color(0xFFFFFFFF)
    val Ink = Color(0xFF111111)
    val Green = Color(0xFF34C759)
    val Orange = Color(0xFFFF9F0A)
}

/** Dot-matrix display face (Doto, SIL Open Font License). */
@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
val DotMatrix = FontFamily(
    Font(
        R.font.doto,
        weight = FontWeight.Bold,
        variationSettings = FontVariation.Settings(FontVariation.weight(700), FontVariation.Setting("ROND", 100f)),
    ),
)

private val DarkScheme = darkColorScheme(
    primary = IslandColors.White,
    onPrimary = IslandColors.Black,
    secondary = IslandColors.Red,
    onSecondary = IslandColors.White,
    tertiary = IslandColors.Red,
    background = IslandColors.Black,
    onBackground = IslandColors.White,
    surface = IslandColors.Black,
    onSurface = IslandColors.White,
    surfaceVariant = IslandColors.Surface,
    onSurfaceVariant = IslandColors.Gray,
    surfaceContainer = IslandColors.Surface,
    surfaceContainerHigh = IslandColors.SurfaceHigh,
    surfaceContainerHighest = IslandColors.SurfaceHigh,
    outline = IslandColors.Outline,
    outlineVariant = IslandColors.Outline,
    error = IslandColors.Red,
)

private val LightScheme = lightColorScheme(
    primary = IslandColors.Ink,
    onPrimary = IslandColors.White,
    secondary = IslandColors.Red,
    onSecondary = IslandColors.White,
    tertiary = IslandColors.Red,
    background = IslandColors.Paper,
    onBackground = IslandColors.Ink,
    surface = IslandColors.Paper,
    onSurface = IslandColors.Ink,
    surfaceVariant = IslandColors.PaperHigh,
    onSurfaceVariant = Color(0xFF6B6B6B),
    surfaceContainer = IslandColors.PaperHigh,
    surfaceContainerHigh = Color(0xFFE6E6E3),
    surfaceContainerHighest = Color(0xFFE6E6E3),
    outline = Color(0xFFD0D0CC),
    outlineVariant = Color(0xFFD0D0CC),
    error = IslandColors.Red,
)

private fun typography(scale: Float): Typography {
    val base = Typography()
    fun TextStyle.s() = copy(fontSize = fontSize * scale, lineHeight = lineHeight * scale)
    return base.copy(
        displayLarge = TextStyle(fontFamily = DotMatrix, fontWeight = FontWeight.Bold, fontSize = 52.sp, lineHeight = 56.sp, letterSpacing = 1.sp).s(),
        displayMedium = TextStyle(fontFamily = DotMatrix, fontWeight = FontWeight.Bold, fontSize = 40.sp, lineHeight = 44.sp, letterSpacing = 1.sp).s(),
        displaySmall = TextStyle(fontFamily = DotMatrix, fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = 34.sp, letterSpacing = 1.sp).s(),
        headlineMedium = TextStyle(fontFamily = DotMatrix, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 32.sp, letterSpacing = 0.5.sp).s(),
        titleLarge = base.titleLarge.copy(fontWeight = FontWeight.Medium).s(),
        titleMedium = base.titleMedium.s(),
        bodyLarge = base.bodyLarge.s(),
        bodyMedium = base.bodyMedium.s(),
        bodySmall = base.bodySmall.s(),
        labelLarge = base.labelLarge.copy(letterSpacing = 1.sp).s(),
        labelMedium = base.labelMedium.copy(letterSpacing = 1.2.sp).s(),
        labelSmall = base.labelSmall.copy(letterSpacing = 1.2.sp).s(),
    )
}

/** App theme. [dark] null follows the system. */
@Composable
fun IslandTheme(dark: Boolean? = null, largeText: Boolean = false, content: @Composable () -> Unit) {
    val useDark = dark ?: isSystemInDarkTheme()
    MaterialTheme(
        colorScheme = if (useDark) DarkScheme else LightScheme,
        typography = typography(if (largeText) 1.15f else 1f),
        content = content,
    )
}

package dev.island.designsystem

import dev.island.model.ThemeResolver
import dev.island.model.ThemeMode
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.luminance
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.ColorScheme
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

/** Central colour tokens (spec section 32). Screens use MaterialTheme roles; these feed the schemes below. */
object IslandColors {
    val Black = Color(0xFF000000)
    val White = Color(0xFFFFFFFF)
    val Gray = Color(0xFF858585)
    /** Nothing red: the default accent. */
    val Red = Color(0xFFD71921)
    // Semantic
    val Green = Color(0xFF34C759)
    val Orange = Color(0xFFFF9F0A)
    val Success get() = Green
    val Warning get() = Orange
    val Error get() = Red

    // Dark (Stitch Nothing OS Industrial Monochrome)
    val DarkBackground = Color(0xFF080808)
    val DarkSurface = Color(0xFF171717)
    val DarkElevated = Color(0xFF222222)
    val DarkSurfaceHighest = Color(0xFF2A2A2A)
    val DarkSecondaryText = Color(0xFFA0A0A0)
    val DarkMuted = Color(0xFF666666)
    val DarkBorder = Color(0xFF303030)
    // AMOLED
    val AmoledSurface = Color(0xFF101010)
    val AmoledElevated = Color(0xFF171717)
    // Light
    val LightBackground = Color(0xFFF5F5F5)
    val LightSurface = Color(0xFFFFFFFF)
    val LightElevated = Color(0xFFEAEAEA)
    val Ink = Color(0xFF111111)
    val LightSecondaryText = Color(0xFF666666)
    val LightBorder = Color(0xFFD9D9D9)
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

/** Stitch Fitness dot-matrix display face (DotGothic16, SIL Open Font License). */
val FitnessDotGothic = FontFamily(
    Font(R.font.dotgothic16, weight = FontWeight.Normal),
    Font(R.font.dotgothic16, weight = FontWeight.Medium),
    Font(R.font.dotgothic16, weight = FontWeight.SemiBold),
    Font(R.font.dotgothic16, weight = FontWeight.Bold),
)

/** Stitch Fitness monospace label & tabular numeral face (JetBrains Mono, SIL Open Font License). */
val JetBrainsMono = FontFamily(
    Font(R.font.jetbrainsmono_regular, weight = FontWeight.Normal),
    Font(R.font.jetbrainsmono_medium, weight = FontWeight.Medium),
    Font(R.font.jetbrainsmono_medium, weight = FontWeight.SemiBold),
    Font(R.font.jetbrainsmono_medium, weight = FontWeight.Bold),
)

private fun darkScheme(accent: Color, background: Color, surface: Color, elevated: Color) = darkColorScheme(
    primary = IslandColors.White,
    onPrimary = IslandColors.Black,
    secondary = accent,
    onSecondary = if (accent.luminance() > 0.5f) IslandColors.Black else IslandColors.White,
    tertiary = accent,
    background = background,
    onBackground = IslandColors.White,
    surface = background,
    onSurface = IslandColors.White,
    surfaceVariant = surface,
    onSurfaceVariant = IslandColors.DarkSecondaryText,
    surfaceContainer = surface,
    surfaceContainerHigh = elevated,
    surfaceContainerHighest = elevated,
    outline = IslandColors.DarkBorder,
    outlineVariant = IslandColors.DarkBorder,
    error = IslandColors.Error,
)

private fun lightScheme(accent: Color) = lightColorScheme(
    primary = IslandColors.Ink,
    onPrimary = IslandColors.White,
    secondary = accent,
    onSecondary = if (accent.luminance() > 0.5f) IslandColors.Black else IslandColors.White,
    tertiary = accent,
    background = IslandColors.LightBackground,
    onBackground = IslandColors.Ink,
    surface = IslandColors.LightBackground,
    onSurface = IslandColors.Ink,
    surfaceVariant = IslandColors.LightSurface,
    onSurfaceVariant = IslandColors.LightSecondaryText,
    surfaceContainer = IslandColors.LightSurface,
    surfaceContainerHigh = IslandColors.LightElevated,
    surfaceContainerHighest = IslandColors.LightElevated,
    outline = IslandColors.LightBorder,
    outlineVariant = IslandColors.LightBorder,
    error = IslandColors.Error,
)

/** Resolves the app colour scheme for a theme mode (see ThemeResolver for the light/dark decision). */
@Composable
fun islandColorScheme(mode: ThemeMode, dark: Boolean, customAccent: Color): ColorScheme {
    val ctx = LocalContext.current
    return when (mode) {
        // Wallpaper colours from the system (Android 12+), with Nothing's black and white surfaces kept for contrast.
        ThemeMode.DYNAMIC -> if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        ThemeMode.AMOLED -> darkScheme(IslandColors.Red, IslandColors.Black, IslandColors.AmoledSurface, IslandColors.AmoledElevated)
        ThemeMode.MONOCHROME -> if (dark) darkScheme(IslandColors.White, IslandColors.Black, IslandColors.AmoledSurface, IslandColors.AmoledElevated)
            else lightScheme(IslandColors.Ink)
        ThemeMode.CUSTOM -> if (dark) darkScheme(customAccent, IslandColors.DarkBackground, IslandColors.DarkSurface, IslandColors.DarkElevated)
            else lightScheme(customAccent)
        ThemeMode.SYSTEM, ThemeMode.LIGHT, ThemeMode.DARK -> if (dark) darkScheme(IslandColors.Red, IslandColors.DarkBackground, IslandColors.DarkSurface, IslandColors.DarkElevated)
            else lightScheme(IslandColors.Red)
    }
}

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

/**
 * App theme. [mode] picks the palette; light/dark comes from [ThemeResolver] so the app and the island agree.
 * Text scales with the system font size, plus [largeText].
 */
@Composable
fun IslandTheme(
    mode: ThemeMode = ThemeMode.SYSTEM,
    customAccent: Long = ThemeResolver.NOTHING_RED,
    largeText: Boolean = false,
    content: @Composable () -> Unit,
) {
    val dark = ThemeResolver.isDark(mode, isSystemInDarkTheme())
    MaterialTheme(
        colorScheme = islandColorScheme(mode, dark, Color(customAccent)),
        typography = typography(if (largeText) 1.15f else 1f),
        content = content,
    )
}

/** Compatibility overload for previews and tests that only need light or dark. */
@Composable
fun IslandTheme(dark: Boolean, largeText: Boolean = false, content: @Composable () -> Unit) =
    IslandTheme(if (dark) ThemeMode.DARK else ThemeMode.LIGHT, largeText = largeText, content = content)

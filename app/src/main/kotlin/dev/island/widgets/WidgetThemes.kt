package dev.island.widgets

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import dev.island.model.DailyDotDensity
import dev.island.model.NothingDailyConfig
import dev.island.model.NothingDailyTheme
import dev.island.model.WidgetCollection
import dev.island.model.WidgetStyleConfig
import kotlin.math.roundToInt

/** Resolved color palette for a widget given its collection, theme dark/light mode, accent override, and transparency. */
data class WidgetPalette(
    val bg: Int,
    val fg: Int,
    val dim: Int,
    val off: Int,
    val chip: Int,
    val accent: Int,
    val border: Int,
    val onAccent: Int,
    val showDotGrid: Boolean,
    val dark: Boolean,
) {
    companion object {
        const val NOTHING_RED = 0xFFD71921.toInt()
        const val INDUSTRIAL_ORANGE = 0xFFFF5A1F.toInt()
        const val RETRO_PHOSPHOR = 0xFF4ADE80.toInt()
        const val FUTURISTIC_CYAN = 0xFF38BDF8.toInt()

        fun resolve(context: Context, style: WidgetStyleConfig, forceDark: Boolean? = null): WidgetPalette {
            val dark = forceDark ?: ((context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES)
            var base = when (style.collection) {
                WidgetCollection.NOTHING_CLASSIC -> if (dark) {
                    WidgetPalette(0xFF151515.toInt(), Color.WHITE, 0xFF8C8C8C.toInt(), 0xFF2C2C2C.toInt(), 0xFF262626.toInt(), NOTHING_RED, 0xFF303030.toInt(), Color.WHITE, false, true)
                } else {
                    WidgetPalette(0xFFF3F3F3.toInt(), 0xFF111111.toInt(), 0xFF6B6B6B.toInt(), 0xFFD6D6D6.toInt(), 0xFFE3E3E3.toInt(), NOTHING_RED, 0xFFD5D5D5.toInt(), Color.WHITE, false, false)
                }

                WidgetCollection.DOT_MATRIX -> if (dark) {
                    WidgetPalette(0xFF121212.toInt(), Color.WHITE, 0xFF8E8E8E.toInt(), 0xFF2A2A2A.toInt(), 0xFF222222.toInt(), NOTHING_RED, 0xFF2D2D2D.toInt(), Color.WHITE, true, true)
                } else {
                    WidgetPalette(0xFFF0F0EE.toInt(), 0xFF101010.toInt(), 0xFF666666.toInt(), 0xFFD0D0CE.toInt(), 0xFFE1E1DF.toInt(), NOTHING_RED, 0xFFCECECC.toInt(), Color.WHITE, true, false)
                }

                WidgetCollection.PURE_MINIMAL -> if (dark) {
                    WidgetPalette(0xFF171717.toInt(), Color.WHITE, 0xFF888888.toInt(), 0xFF292929.toInt(), 0xFF232323.toInt(), NOTHING_RED, 0xFF2B2B2B.toInt(), Color.WHITE, false, true)
                } else {
                    WidgetPalette(0xFFFAFAFA.toInt(), 0xFF111111.toInt(), 0xFF707070.toInt(), 0xFFDCDCDC.toInt(), 0xFFEEEEEE.toInt(), NOTHING_RED, 0xFFE2E2E2.toInt(), Color.WHITE, false, false)
                }

                WidgetCollection.INDUSTRIAL -> if (dark) {
                    WidgetPalette(0xFF17181B.toInt(), 0xFFF4F4F2.toInt(), 0xFF8D9096.toInt(), 0xFF2B2D33.toInt(), 0xFF25272C.toInt(), INDUSTRIAL_ORANGE, 0xFF363940.toInt(), Color.WHITE, true, true)
                } else {
                    WidgetPalette(0xFFEBECE7.toInt(), 0xFF151618.toInt(), 0xFF5D6066.toInt(), 0xFFCDCEC9.toInt(), 0xFFDEDFD9.toInt(), INDUSTRIAL_ORANGE, 0xFFC5C6C0.toInt(), Color.WHITE, true, false)
                }

                WidgetCollection.RETRO_DIGITAL -> if (dark) {
                    WidgetPalette(0xFF0E120F.toInt(), 0xFFE8F5E9.toInt(), 0xFF78967D.toInt(), 0xFF1E2A21.toInt(), 0xFF18221A.toInt(), RETRO_PHOSPHOR, 0xFF28382C.toInt(), 0xFF0A140C.toInt(), false, true)
                } else {
                    WidgetPalette(0xFFDDE3D4.toInt(), 0xFF141E15.toInt(), 0xFF4F5D50.toInt(), 0xFFBFC8B5.toInt(), 0xFFCed6C4.toInt(), 0xFF1A291C.toInt(), 0xFFB4BFA8.toInt(), 0xFFEBF2E4.toInt(), false, false)
                }

                WidgetCollection.AMOLED_BLACK -> if (dark) {
                    WidgetPalette(0xFF000000.toInt(), Color.WHITE, 0xFF888888.toInt(), 0xFF1E1E1E.toInt(), 0xFF161616.toInt(), NOTHING_RED, 0xFF272727.toInt(), Color.WHITE, false, true)
                } else {
                    WidgetPalette(Color.WHITE, Color.BLACK, 0xFF626262.toInt(), 0xFFDDDDDD.toInt(), 0xFFF0F0F0.toInt(), NOTHING_RED, 0xFFD3D3D3.toInt(), Color.WHITE, false, false)
                }

                WidgetCollection.MONOCHROME -> if (dark) {
                    WidgetPalette(0xFF111111.toInt(), Color.WHITE, 0xFF949494.toInt(), 0xFF2C2C2C.toInt(), 0xFF242424.toInt(), Color.WHITE, 0xFF343434.toInt(), Color.BLACK, false, true)
                } else {
                    WidgetPalette(0xFFF5F5F5.toInt(), 0xFF111111.toInt(), 0xFF666666.toInt(), 0xFFD4D4D4.toInt(), 0xFFE5E5E5.toInt(), 0xFF111111.toInt(), 0xFFD0D0D0.toInt(), Color.WHITE, false, false)
                }

                WidgetCollection.RED_ACCENT -> if (dark) {
                    WidgetPalette(0xFF151111.toInt(), Color.WHITE, 0xFF9A8B8C.toInt(), 0xFF322324.toInt(), 0xFF281B1C.toInt(), NOTHING_RED, 0xFF452427.toInt(), Color.WHITE, false, true)
                } else {
                    WidgetPalette(0xFFFAF5F5.toInt(), 0xFF161111.toInt(), 0xFF725B5C.toInt(), 0xFFE5D2D3.toInt(), 0xFFF0E1E2.toInt(), NOTHING_RED, 0xFFDEC8C9.toInt(), Color.WHITE, false, false)
                }

                WidgetCollection.TRANSPARENT -> if (dark) {
                    WidgetPalette(0xA6141416.toInt(), Color.WHITE, 0xFFD2D2D6.toInt(), 0x44FFFFFF, 0x33FFFFFF, NOTHING_RED, 0x4DFFFFFF, Color.WHITE, false, true)
                } else {
                    WidgetPalette(0xB8F6F6F8.toInt(), 0xFF111111.toInt(), 0xFF444448.toInt(), 0x33000000, 0x22000000, NOTHING_RED, 0x3D000000, Color.WHITE, false, false)
                }

                WidgetCollection.FUTURISTIC -> if (dark) {
                    WidgetPalette(0xFF0C1016.toInt(), 0xFFF1F5F9.toInt(), 0xFF8899AC.toInt(), 0xFF1E2938.toInt(), 0xFF16202C.toInt(), FUTURISTIC_CYAN, 0xFF263547.toInt(), 0xFF07131D.toInt(), true, true)
                } else {
                    WidgetPalette(0xFFEEF3F8.toInt(), 0xFF0E1726.toInt(), 0xFF53657A.toInt(), 0xFFCBD6E2.toInt(), 0xFFDDE6F0.toInt(), 0xFF0284C7.toInt(), 0xFFC2CFDD.toInt(), Color.WHITE, true, false)
                }

                WidgetCollection.MATERIAL_YOU -> resolveMaterialYou(context, dark)
            }

            style.accentArgb?.let { custom ->
                val c = custom.toInt()
                val lum = (0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c)) / 255.0
                base = base.copy(accent = c, onAccent = if (lum > 0.58) Color.BLACK else Color.WHITE)
            }

            if (style.transparency > 0.01f) {
                val baseAlpha = if (style.collection == WidgetCollection.TRANSPARENT) Color.alpha(base.bg) else 255
                val alpha = (baseAlpha * (1f - style.transparency)).roundToInt().coerceIn(28, 255)
                base = base.copy(bg = withAlpha(base.bg, alpha))
            }
            return base
        }

        private fun resolveMaterialYou(context: Context, dark: Boolean): WidgetPalette = runCatching {
            if (dark) {
                val bg = context.getColor(android.R.color.system_neutral1_900)
                val fg = context.getColor(android.R.color.system_neutral1_50)
                val dim = context.getColor(android.R.color.system_neutral2_300)
                val off = context.getColor(android.R.color.system_neutral2_700)
                val chip = context.getColor(android.R.color.system_neutral1_800)
                val accent = context.getColor(android.R.color.system_accent1_300)
                val border = context.getColor(android.R.color.system_neutral2_700)
                WidgetPalette(bg, fg, dim, off, chip, accent, border, Color.BLACK, false, true)
            } else {
                val bg = context.getColor(android.R.color.system_neutral1_50)
                val fg = context.getColor(android.R.color.system_neutral1_900)
                val dim = context.getColor(android.R.color.system_neutral2_600)
                val off = context.getColor(android.R.color.system_neutral2_200)
                val chip = context.getColor(android.R.color.system_neutral1_100)
                val accent = context.getColor(android.R.color.system_accent1_600)
                val border = context.getColor(android.R.color.system_neutral2_200)
                WidgetPalette(bg, fg, dim, off, chip, accent, border, Color.WHITE, false, false)
            }
        }.getOrElse {
            if (dark) WidgetPalette(0xFF151515.toInt(), Color.WHITE, 0xFF8C8C8C.toInt(), 0xFF2C2C2C.toInt(), 0xFF262626.toInt(), NOTHING_RED, 0xFF303030.toInt(), Color.WHITE, false, true)
            else WidgetPalette(0xFFF3F3F3.toInt(), 0xFF111111.toInt(), 0xFF6B6B6B.toInt(), 0xFFD6D6D6.toInt(), 0xFFE3E3E3.toInt(), NOTHING_RED, 0xFFD5D5D5.toInt(), Color.WHITE, false, false)
        }

        fun withAlpha(color: Int, alpha: Int): Int =
            (color and 0x00FFFFFF) or ((alpha.coerceIn(0, 255)) shl 24)

        /** Resolves the dedicated 5-theme palette specification for the flagship Nothing Daily widget. */
        fun resolveDaily(
            context: Context,
            daily: NothingDailyConfig,
            style: WidgetStyleConfig,
            forceDark: Boolean? = null,
        ): WidgetPalette {
            val sysDark = forceDark
                ?: ((context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES)
            val showGrid = daily.dotDensity == DailyDotDensity.DENSE
            var pal = when (daily.theme) {
                NothingDailyTheme.AMOLED_BLACK -> WidgetPalette(
                    bg = 0xFF000000.toInt(),
                    fg = Color.WHITE,
                    dim = 0xFF8E8E93.toInt(),
                    off = 0xFF242426.toInt(),
                    chip = 0xFF171719.toInt(),
                    accent = NOTHING_RED,
                    border = 0xFF262629.toInt(),
                    onAccent = Color.WHITE,
                    showDotGrid = showGrid,
                    dark = true,
                )
                NothingDailyTheme.DARK_GRAY -> WidgetPalette(
                    bg = 0xFF161618.toInt(),
                    fg = Color.WHITE,
                    dim = 0xFF98989F.toInt(),
                    off = 0xFF2E2E32.toInt(),
                    chip = 0xFF222225.toInt(),
                    accent = NOTHING_RED,
                    border = 0xFF333338.toInt(),
                    onAccent = Color.WHITE,
                    showDotGrid = showGrid,
                    dark = true,
                )
                NothingDailyTheme.PURE_WHITE -> WidgetPalette(
                    bg = 0xFFFFFFFF.toInt(),
                    fg = 0xFF0A0A0C.toInt(),
                    dim = 0xFF636366.toInt(),
                    off = 0xFFDCDCE0.toInt(),
                    chip = 0xFFF0F0F3.toInt(),
                    accent = NOTHING_RED,
                    border = 0xFFD4D4D8.toInt(),
                    onAccent = Color.WHITE,
                    showDotGrid = showGrid,
                    dark = false,
                )
                NothingDailyTheme.TRANSPARENT -> if (sysDark) {
                    WidgetPalette(
                        bg = 0xA80E0E10.toInt(),
                        fg = Color.WHITE,
                        dim = 0xFFD6D6DC.toInt(),
                        off = 0x48FFFFFF,
                        chip = 0x30FFFFFF,
                        accent = NOTHING_RED,
                        border = 0x52FFFFFF,
                        onAccent = Color.WHITE,
                        showDotGrid = showGrid,
                        dark = true,
                    )
                } else {
                    WidgetPalette(
                        bg = 0xCCF5F5F7.toInt(),
                        fg = 0xFF0D0D10.toInt(),
                        dim = 0xFF3A3A3E.toInt(),
                        off = 0x38000000,
                        chip = 0x22000000,
                        accent = NOTHING_RED,
                        border = 0x48000000,
                        onAccent = Color.WHITE,
                        showDotGrid = showGrid,
                        dark = false,
                    )
                }
                NothingDailyTheme.SYSTEM_ADAPTIVE -> resolveMaterialYou(context, sysDark).copy(
                    accent = NOTHING_RED,
                    onAccent = Color.WHITE,
                    showDotGrid = showGrid,
                )
            }

            style.accentArgb?.let { custom ->
                val c = custom.toInt()
                val lum = (0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c)) / 255.0
                pal = pal.copy(accent = c, onAccent = if (lum > 0.58) Color.BLACK else Color.WHITE)
            }

            val combinedAlpha = daily.backgroundOpacity.coerceIn(0.15f, 1.0f) * (1f - style.transparency).coerceIn(0.15f, 1f)
            if (combinedAlpha < 0.99f || daily.theme == NothingDailyTheme.TRANSPARENT) {
                val baseA = if (daily.theme == NothingDailyTheme.TRANSPARENT) Color.alpha(pal.bg) else 255
                val finalA = (baseA * combinedAlpha).roundToInt().coerceIn(32, 255)
                pal = pal.copy(bg = withAlpha(pal.bg, finalA))
            }
            return pal
        }
    }
}

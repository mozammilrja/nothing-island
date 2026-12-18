package dev.island.overlay

import android.content.res.Resources
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.fonts.Font
import android.graphics.fonts.FontFamily
import dev.island.model.AccessoryStyle
import dev.island.model.EarbudBattery
import kotlin.math.min

internal fun dotTypeface(resources: Resources): Typeface = runCatching {
    val font = Font.Builder(resources, dev.island.designsystem.R.font.doto)
        .setFontVariationSettings("'wght' 800, 'ROND' 100").build()
    Typeface.CustomFallbackBuilder(FontFamily.Builder(font).build()).build()
}.getOrDefault(Typeface.MONOSPACE)

/** One independent reading below each component. The charging case sits between the two buds. */
class EarbudBatteryRow(private val art: AccessoryArtwork, private val digits: Typeface) {
    constructor(art: AccessoryArtwork, resources: Resources) : this(art, dotTypeface(resources))

    private val label = Typeface.create(Typeface.DEFAULT, 600, false)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }

    fun draw(
        c: Canvas, style: AccessoryStyle, levels: EarbudBattery, center: Float, top: Float,
        width: Float, unit: Float, palette: IslandPalette, alpha: Int = 255, useDots: Boolean = true,
    ) {
        val column = width / 3f
        val scale = min(unit, column / 84f)
        fun part(which: AccessoryPart, name: String, x: Float, level: Int?) {
            val size = if (which == AccessoryPart.CASE) 68f else 58f
            art.drawPart(c, style, which, x, top + 32 * unit, size * scale, alpha)
            text.typeface = label
            text.textSize = 11.5f * scale
            text.letterSpacing = 0.11f
            text.color = palette.secondary
            text.alpha = alpha
            c.drawText(name, x, top + 78 * unit, text)

            val low = level != null && level <= 20
            val pct = if (level != null) "$level%" else "—"
            text.typeface = if (useDots && level != null) digits else label
            text.textSize = 18 * scale
            text.letterSpacing = 0f
            val tint = if (low) IslandRenderer.RED else palette.text
            text.color = if (level == null) palette.secondary else tint
            text.alpha = alpha
            val iconWidth = 23 * scale
            val gap = 5 * scale
            val baseline = top + 100 * unit
            val textWidth = text.measureText(pct)
            art.drawBattery(c, x - (gap + textWidth) / 2, baseline - 6 * scale, iconWidth,
                level?.div(100f), palette.secondary, tint, alpha)
            c.drawText(pct, x + (iconWidth + gap) / 2, baseline, text)
        }
        part(AccessoryPart.LEFT, "LEFT", center - column, levels.left)
        part(AccessoryPart.CASE, "CASE", center, levels.case)
        part(AccessoryPart.RIGHT, "RIGHT", center + column, levels.right)
    }

    companion object {
        const val HEIGHT_DP = 104f
    }
}

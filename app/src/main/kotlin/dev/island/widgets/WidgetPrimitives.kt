package dev.island.widgets

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.fonts.Font
import android.graphics.fonts.FontFamily
import android.text.TextPaint
import android.text.TextUtils
import dev.island.model.AccessoryShape
import dev.island.model.AccessoryStyle
import dev.island.model.Glyph
import dev.island.model.WidgetBorderStyle
import dev.island.model.WidgetStyleConfig
import dev.island.model.WidgetTypographyStyle
import dev.island.overlay.AccessoryArtwork
import dev.island.overlay.AccessoryPart
import dev.island.overlay.Glyphs
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Reusable widget drawing primitives implementing Nothing OS + Teenage Engineering industrial minimalism:
 * dot-matrix displays, LED strips, circular rings, segmented bars, pixel graphs, 7-segment counters,
 * analog dials, waveforms, radial gauges, monochrome illustrations, dot-grid textures, status badges, and controls.
 */
class WidgetPrimitives(val context: Context) {
    private val density = context.resources.displayMetrics.density
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val text = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val glyphs = Glyphs()
    private val path = Path()
    private val accessoryArt = AccessoryArtwork()

    val regular: Typeface = Typeface.create(Typeface.DEFAULT, 400, false)
    val medium: Typeface = Typeface.create(Typeface.DEFAULT, 600, false)
    val mono: Typeface = Typeface.MONOSPACE
    val dotFace: Typeface = runCatching {
        val font = Font.Builder(context.resources, dev.island.designsystem.R.font.doto)
            .setFontVariationSettings("'wght' 800, 'ROND' 100").build()
        Typeface.CustomFallbackBuilder(FontFamily.Builder(font).build()).build()
    }.getOrDefault(Typeface.MONOSPACE)

    private val cornerDp: Float = runCatching {
        context.resources.getDimension(android.R.dimen.system_app_widget_background_radius) / density
    }.getOrDefault(24f).coerceIn(14f, 30f)

    fun renderFrame(
        wDp: Float,
        hDp: Float,
        style: WidgetStyleConfig,
        forceDark: Boolean? = null,
        paletteOverride: WidgetPalette? = null,
        cornerOverrideDp: Float? = null,
        stackIndex: Int = 0,
        stackCount: Int = 0,
        pixelBudget: Int = Int.MAX_VALUE,
        draw: CanvasScope.() -> Unit,
    ): WidgetArt.Frame {
        val w = wDp.coerceAtLeast(100f)
        val h = hDp.coerceAtLeast(60f)
        val scale = minOf(1f, 900f / (w * density), kotlin.math.sqrt(pixelBudget / (w * h)) / density)
        val bw = (w * density * scale).toInt().coerceAtLeast(1)
        val bh = (h * density * scale).toInt().coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.scale(scale, scale)
        val pal = paletteOverride ?: WidgetPalette.resolve(context, style, forceDark)
        val rawCorner = cornerOverrideDp ?: cornerDp
        val rad = min(rawCorner, min(w, h) * 0.34f)
        val cardRect = RectF(0f, 0f, w * density, h * density)

        fill.color = pal.bg
        canvas.drawRoundRect(cardRect, rad * density, rad * density, fill)

        // Keep the page indicator clear of card text, controls and their tap targets.
        val gutter = if (stackCount == 0) 0f else if (w < 230f) 13f else 18f
        val scope = CanvasScope(canvas, w - gutter, h, pal, style, rad)
        if (pal.showDotGrid) scope.dotGridBackground(12f, 20)
        scope.draw()
        if (stackCount > 1) {
            val x = (w - gutter * 0.60f) * density
            val step = min(10f, (h - 32f) / stackCount) * density
            val radius = min(2.2f * density, step * 0.25f)
            val centerY = h * density / 2f
            val firstY = centerY - ((stackCount - 1) / 2f) * step
            val lastY = centerY + ((stackCount - 1) / 2f) * step
            for (index in 0 until stackCount) {
                val y = firstY + index * step
                val active = index == stackIndex
                val halfHeight = if (active) radius * 1.85f else radius
                fill.color = if (active) WidgetPalette.NOTHING_RED else WidgetPalette.withAlpha(pal.fg, 76)
                canvas.drawRoundRect(x - radius, y - halfHeight, x + radius, y + halfHeight, radius, radius, fill)
            }
        }
        scope.drawCardBorder(cardRect, rad)
        return WidgetArt.Frame(bmp, scope.hits)
    }

    inner class CanvasScope(
        val c: Canvas,
        val w: Float,
        val h: Float,
        val p: WidgetPalette,
        val style: WidgetStyleConfig,
        val corner: Float,
    ) {
        val hits = mutableListOf<WidgetArt.Hit>()
        val fill: Paint get() = this@WidgetPrimitives.fill
        val stroke: Paint get() = this@WidgetPrimitives.stroke
        val path: Path get() = this@WidgetPrimitives.path
        val regular: Typeface get() = this@WidgetPrimitives.regular
        val medium: Typeface get() = this@WidgetPrimitives.medium
        val mono: Typeface get() = this@WidgetPrimitives.mono
        fun d(v: Float): Float = v * density
        fun measureTextDp(s: String, face: Typeface, sp: Float): Float {
            text.typeface = face
            text.textSize = d(sp)
            return text.measureText(s) / density
        }
        fun hit(id: String, l: Float, t: Float, r: Float, b: Float) {
            hits += WidgetArt.Hit(id, RectF(l.coerceIn(0f, w), t.coerceIn(0f, h), r.coerceIn(0f, w), b.coerceIn(0f, h)))
        }

        val displayFace: Typeface
            get() = when (style.typography) {
                WidgetTypographyStyle.DOT_MATRIX -> dotFace
                WidgetTypographyStyle.SANS_CLEAN -> medium
                WidgetTypographyStyle.MONO_TECH -> mono
            }

        val bodyFace: Typeface
            get() = when (style.typography) {
                WidgetTypographyStyle.MONO_TECH -> mono
                else -> regular
            }

        fun drawCardBorder(rect: RectF, rad: Float) {
            when (style.border) {
                WidgetBorderStyle.NONE -> Unit
                WidgetBorderStyle.HAIRLINE -> {
                    stroke.pathEffect = null
                    stroke.strokeWidth = d(1f)
                    stroke.color = p.border
                    val ins = d(0.5f)
                    c.drawRoundRect(rect.left + ins, rect.top + ins, rect.right - ins, rect.bottom - ins, d(rad), d(rad), stroke)
                }
                WidgetBorderStyle.DASHED_TECH -> {
                    stroke.strokeWidth = d(1f)
                    stroke.color = p.border
                    stroke.pathEffect = DashPathEffect(floatArrayOf(d(4f), d(4f)), 0f)
                    val ins = d(0.75f)
                    c.drawRoundRect(rect.left + ins, rect.top + ins, rect.right - ins, rect.bottom - ins, d(rad), d(rad), stroke)
                    stroke.pathEffect = null
                }
                WidgetBorderStyle.DOUBLE_FRAME -> {
                    stroke.pathEffect = null
                    stroke.strokeWidth = d(1f)
                    stroke.color = p.border
                    val ins = d(0.5f)
                    c.drawRoundRect(rect.left + ins, rect.top + ins, rect.right - ins, rect.bottom - ins, d(rad), d(rad), stroke)
                    stroke.color = WidgetPalette.withAlpha(p.border, 90)
                    val ins2 = d(4f)
                    c.drawRoundRect(rect.left + ins2, rect.top + ins2, rect.right - ins2, rect.bottom - ins2, d((rad - 3f).coerceAtLeast(4f)), d((rad - 3f).coerceAtLeast(4f)), stroke)
                }
            }
        }

        /** Subtle industrial perforated dot-grid background texture. */
        fun dotGridBackground(stepDp: Float = 12f, alpha: Int = 22) {
            fill.color = WidgetPalette.withAlpha(p.dim, alpha)
            val margin = 10f
            var y = margin
            while (y <= h - margin) {
                var x = margin
                while (x <= w - margin) {
                    c.drawCircle(d(x), d(y), d(0.9f), fill)
                    x += stepDp
                }
                y += stepDp
            }
        }

        fun label(
            s: String,
            x: Float,
            y: Float,
            sp: Float,
            color: Int,
            face: Typeface = bodyFace,
            maxW: Float = Float.NaN,
            align: Paint.Align = Paint.Align.LEFT,
        ) {
            val effMaxW = if (maxW.isNaN()) when (align) {
                Paint.Align.RIGHT -> x - 12f
                Paint.Align.CENTER -> w - 24f
                else -> w - x - 12f
            } else maxW
            if (effMaxW <= 4f || s.isEmpty()) return
            text.typeface = face
            text.textSize = d(sp)
            text.color = color
            text.textAlign = align
            val str = TextUtils.ellipsize(s, text, d(effMaxW), TextUtils.TruncateAt.END).toString()
            c.drawText(str, d(x), d(y), text)
        }

        /** Big dot-matrix or styled display numeral, shrunk automatically until it fits [maxW]. */
        fun dots(
            s: String,
            cx: Float,
            baseline: Float,
            sp: Float,
            color: Int,
            maxW: Float,
            align: Paint.Align = Paint.Align.CENTER,
            face: Typeface = displayFace,
        ) {
            if (maxW <= 4f || s.isEmpty()) return
            text.typeface = face
            text.color = color
            text.textAlign = align
            var size = sp
            text.textSize = d(size)
            while (text.measureText(s) > d(maxW) && size > 9f) {
                size -= 1.5f
                text.textSize = d(size)
            }
            c.drawText(s, d(cx), d(baseline), text)
        }

        /** Status tag with a signature indicator dot. */
        fun tag(s: String, x: Float, y: Float, maxW: Float = w - x - 16f, dotColor: Int = p.accent) {
            fill.color = dotColor
            c.drawCircle(d(x + 3f), d(y - 3.3f), d(2.8f), fill)
            label(s.uppercase(), x + 10f, y, 10f, p.dim, medium, maxW = (maxW - 10f).coerceAtLeast(0f))
        }

        fun statusBadge(s: String, l: Float, t: Float, bgColor: Int = p.chip, textColor: Int = p.fg): Float {
            text.typeface = medium
            text.textSize = d(9.5f)
            val tw = text.measureText(s.uppercase()) / density
            val bw = (tw + 14f).coerceAtLeast(28f)
            val bh = 18f
            fill.color = bgColor
            c.drawRoundRect(d(l), d(t), d(l + bw), d(t + bh), d(bh / 2f), d(bh / 2f), fill)
            label(s.uppercase(), l + bw / 2f, t + 12.2f, 9.5f, textColor, medium, maxW = bw - 6f, align = Paint.Align.CENTER)
            return bw
        }

        /** Dotted circular progress ring. */
        fun ring(cx: Float, cy: Float, radius: Float, count: Int, fraction: Float, on: Int, dotR: Float) {
            val lit = (fraction.coerceIn(0f, 1f) * count).toInt()
            for (i in 0 until count) {
                val a = -PI / 2 + 2 * PI * i / count
                fill.color = if (i < lit) on else p.off
                c.drawCircle(d(cx + radius * cos(a).toFloat()), d(cy + radius * sin(a).toFloat()), d(dotR), fill)
            }
        }

        /** Crisp continuous circular arc progress ring. */
        fun arcRing(cx: Float, cy: Float, radius: Float, strokeW: Float, fraction: Float, on: Int) {
            stroke.pathEffect = null
            stroke.strokeCap = Paint.Cap.ROUND
            stroke.strokeWidth = d(strokeW)
            stroke.color = p.off
            val rect = RectF(d(cx - radius), d(cy - radius), d(cx + radius), d(cy + radius))
            c.drawArc(rect, 0f, 360f, false, stroke)
            val sweep = 360f * fraction.coerceIn(0f, 1f)
            if (sweep > 0.5f) {
                stroke.color = on
                c.drawArc(rect, -90f, sweep, false, stroke)
            }
        }

        /** 240-degree industrial radial gauge with tick marks and progress arc. */
        fun radialGauge(cx: Float, cy: Float, radius: Float, fraction: Float, on: Int, ticks: Int = 18) {
            val startDeg = 150f
            val sweepDeg = 240f
            for (i in 0..ticks) {
                val f = i.toFloat() / ticks
                val rad = Math.toRadians((startDeg + sweepDeg * f).toDouble())
                val active = f <= fraction.coerceIn(0f, 1f) + 0.001f
                stroke.strokeWidth = d(if (i % 3 == 0) 2f else 1.2f)
                stroke.strokeCap = Paint.Cap.ROUND
                stroke.color = if (active && fraction > 0f) on else p.off
                val rIn = radius - if (i % 3 == 0) 6f else 4f
                c.drawLine(
                    d(cx + rIn * cos(rad).toFloat()),
                    d(cy + rIn * sin(rad).toFloat()),
                    d(cx + radius * cos(rad).toFloat()),
                    d(cy + radius * sin(rad).toFloat()),
                    stroke,
                )
            }
        }

        /** Segmented LED bar indicator. */
        fun ledStrip(l: Float, t: Float, width: Float, height: Float, segments: Int, fraction: Float, on: Int, gapDp: Float = 3f) {
            if (width <= 0f) return
            val maxCount = ((width + gapDp) / (2f + gapDp)).toInt().coerceAtLeast(1)
            val count = segments.coerceIn(1, maxCount)
            val segW = (width - gapDp * (count - 1)) / count
            val lit = (fraction.coerceIn(0f, 1f) * count).toInt()
            val rad = min(height * 0.35f, 3f)
            for (i in 0 until count) {
                val x = l + i * (segW + gapDp)
                fill.color = if (i < lit) on else p.off
                c.drawRoundRect(d(x), d(t), d(x + segW), d(t + height), d(rad), d(rad), fill)
            }
        }

        /** Dotted horizontal progress row. */
        fun dotRow(x0: Float, x1: Float, y: Float, fraction: Float, on: Int, dotR: Float = 2f) {
            val gap = 6.5f
            val n = ((x1 - x0) / gap).toInt().coerceAtLeast(2)
            val step = (x1 - x0) / (n - 1)
            val lit = (fraction.coerceIn(0f, 1f) * n).toInt()
            for (i in 0 until n) {
                fill.color = if (i < lit) on else p.off
                c.drawCircle(d(x0 + i * step), d(y), d(dotR), fill)
            }
        }

        /** Pixel/dot sparkline or stepped histogram graph. */
        fun sparkline(l: Float, t: Float, r: Float, b: Float, values: List<Float>, color: Int, barMode: Boolean = false) {
            if (values.isEmpty() || r <= l || b <= t) return
            val minV = values.minOrNull() ?: 0f
            val maxV = values.maxOrNull() ?: 1f
            val span = (maxV - minV).takeIf { it > 0.001f } ?: 1f
            val n = values.size
            val gw = r - l
            val gh = b - t
            if (barMode) {
                val gap = 3f
                val bw = ((gw - gap * (n - 1)) / n).coerceAtLeast(2f)
                for (i in 0 until n) {
                    val norm = ((values[i] - minV) / span).coerceIn(0.08f, 1f)
                    val x = l + i * (bw + gap)
                    val top = b - gh * norm
                    fill.color = if (i == n - 1) color else WidgetPalette.withAlpha(color, 180)
                    c.drawRoundRect(d(x), d(top), d(x + bw), d(b), d(min(bw / 2f, 3f)), d(min(bw / 2f, 3f)), fill)
                }
            } else {
                val step = if (n > 1) gw / (n - 1) else gw
                path.reset()
                for (i in 0 until n) {
                    val norm = ((values[i] - minV) / span).coerceIn(0.05f, 1f)
                    val px = d(l + i * step)
                    val py = d(b - gh * norm)
                    if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                stroke.strokeWidth = d(1.8f)
                stroke.strokeCap = Paint.Cap.ROUND
                stroke.strokeJoin = Paint.Join.ROUND
                stroke.color = WidgetPalette.withAlpha(color, 160)
                c.drawPath(path, stroke)
                for (i in 0 until n) {
                    val norm = ((values[i] - minV) / span).coerceIn(0.05f, 1f)
                    val px = l + i * step
                    val py = b - gh * norm
                    fill.color = if (i == n - 1) p.accent else color
                    c.drawCircle(d(px), d(py), d(if (i == n - 1) 3f else 2f), fill)
                }
            }
        }

        /** Vector 7-segment display for Retro Digital style. */
        fun sevenSegment(value: String, cx: Float, cy: Float, digitH: Float, on: Int) {
            val digitW = digitH * 0.56f
            val thick = (digitH * 0.12f).coerceIn(1.8f, 5f)
            val gap = digitH * 0.2f
            val colonW = digitH * 0.22f
            val totalW = value.sumOf { ch ->
                if (ch == ':') colonW.toDouble() else (digitW + gap).toDouble()
            }.toFloat() - gap
            var x = cx - totalW / 2f
            val top = cy - digitH / 2f
            for (ch in value) {
                if (ch == ':') {
                    fill.color = on
                    c.drawCircle(d(x + colonW / 2f), d(cy - digitH * 0.18f), d(thick * 0.7f), fill)
                    c.drawCircle(d(x + colonW / 2f), d(cy + digitH * 0.18f), d(thick * 0.7f), fill)
                    x += colonW
                    continue
                }
                val mask = SEG_MAP[ch] ?: 0
                drawSegDigit(x, top, digitW, digitH, thick, mask, on)
                x += digitW + gap
            }
        }

        private fun drawSegDigit(x: Float, y: Float, w: Float, h: Float, t: Float, mask: Int, on: Int) {
            val mid = y + h / 2f
            val ins = t * 0.65f
            fun seg(bit: Int, l: Float, st: Float, r: Float, sb: Float) {
                fill.color = if ((mask and bit) != 0) on else WidgetPalette.withAlpha(p.off, 45)
                c.drawRoundRect(d(l), d(st), d(r), d(sb), d(t / 2f), d(t / 2f), fill)
            }
            seg(0b0000001, x + ins, y, x + w - ins, y + t) // A top
            seg(0b0000010, x + w - t, y + ins, x + w, mid - ins / 2) // B top-right
            seg(0b0000100, x + w - t, mid + ins / 2, x + w, y + h - ins) // C bottom-right
            seg(0b0001000, x + ins, y + h - t, x + w - ins, y + h) // D bottom
            seg(0b0010000, x, mid + ins / 2, x + t, y + h - ins) // E bottom-left
            seg(0b0100000, x, y + ins, x + t, mid - ins / 2) // F top-left
            seg(0b1000000, x + ins, mid - t / 2, x + w - ins, mid + t / 2) // G middle
        }

        /** Precision analog clock face with dot dial, crosshair, or tick marks. */
        fun analogDial(cx: Float, cy: Float, radius: Float, hour: Int, minute: Int, second: Int?, styleIndex: Int) {
            val dots = styleIndex == 0 || styleIndex == 3
            if (dots) {
                val count = if (styleIndex == 0) 60 else 12
                for (i in 0 until count) {
                    val a = -PI / 2 + 2 * PI * i / count
                    val major = count == 12 || i % 5 == 0
                    fill.color = if (major) p.fg else p.off
                    c.drawCircle(d(cx + radius * cos(a).toFloat()), d(cy + radius * sin(a).toFloat()), d(if (major) 2.2f else 1.2f), fill)
                }
            } else {
                if (styleIndex == 1) {
                    stroke.strokeWidth = d(0.8f)
                    stroke.color = p.off
                    c.drawLine(d(cx - radius * 0.85f), d(cy), d(cx + radius * 0.85f), d(cy), stroke)
                    c.drawLine(d(cx), d(cy - radius * 0.85f), d(cx), d(cy + radius * 0.85f), stroke)
                }
                for (i in 0 until 12) {
                    val a = -PI / 2 + 2 * PI * i / 12
                    val rIn = radius - if (i % 3 == 0) 7f else 4f
                    stroke.strokeWidth = d(if (i % 3 == 0) 2f else 1.2f)
                    stroke.color = if (i % 3 == 0) p.fg else p.dim
                    c.drawLine(d(cx + rIn * cos(a).toFloat()), d(cy + rIn * sin(a).toFloat()), d(cx + radius * cos(a).toFloat()), d(cy + radius * sin(a).toFloat()), stroke)
                }
            }
            val minA = -PI / 2 + 2 * PI * minute / 60.0
            val hourA = -PI / 2 + 2 * PI * ((hour % 12) + minute / 60.0) / 12.0
            stroke.strokeCap = Paint.Cap.ROUND
            stroke.strokeWidth = d(4.2f); stroke.color = p.fg
            c.drawLine(d(cx), d(cy), d(cx + radius * 0.50f * cos(hourA).toFloat()), d(cy + radius * 0.50f * sin(hourA).toFloat()), stroke)
            stroke.strokeWidth = d(2.6f); stroke.color = p.fg
            c.drawLine(d(cx), d(cy), d(cx + radius * 0.78f * cos(minA).toFloat()), d(cy + radius * 0.78f * sin(minA).toFloat()), stroke)
            if (second != null && styleIndex != 3) {
                val secA = -PI / 2 + 2 * PI * second / 60.0
                stroke.strokeWidth = d(1.3f); stroke.color = p.accent
                c.drawLine(d(cx), d(cy), d(cx + radius * 0.84f * cos(secA).toFloat()), d(cy + radius * 0.84f * sin(secA).toFloat()), stroke)
            }
            fill.color = p.accent
            c.drawCircle(d(cx), d(cy), d(3.8f), fill)
        }

        /** Bar or dot-matrix audio waveform visualization. */
        fun waveform(l: Float, t: Float, r: Float, b: Float, playing: Boolean, dotMode: Boolean, color: Int, seed: Int = 7) {
            val midY = (t + b) / 2f
            val maxH = (b - t).coerceAtLeast(8f)
            val count = ((r - l) / 7f).toInt().coerceIn(5, 22)
            val step = (r - l) / count
            val barW = min(3.4f, step * 0.55f)
            for (i in 0 until count) {
                val wave = if (playing) {
                    val phase = (i * 0.65f + seed * 0.9f)
                    (0.32f + 0.68f * kotlin.math.abs(sin(phase)))
                } else 0.18f
                val bh = max(barW, maxH * wave)
                val x = l + step * (i + 0.5f)
                if (dotMode) {
                    val dots = (bh / 5f).toInt().coerceAtLeast(1)
                    val startY = midY - (dots - 1) * 2.5f
                    for (j in 0 until dots) {
                        fill.color = if (playing) color else p.dim
                        c.drawCircle(d(x), d(startY + j * 5f), d(1.7f), fill)
                    }
                } else {
                    fill.color = if (playing) color else p.dim
                    c.drawRoundRect(d(x - barW / 2f), d(midY - bh / 2f), d(x + barW / 2f), d(midY + bh / 2f), d(barW / 2f), d(barW / 2f), fill)
                }
            }
        }

        /** Dot-matrix weather illustration (sun, moon, cloud, rain, snow, storm). */
        fun weatherIllustration(code: Int, isDay: Boolean, cx: Float, cy: Float, size: Float) {
            val s = size / 2f
            when (code) {
                0 -> {
                    if (isDay) {
                        fill.color = p.accent
                        c.drawCircle(d(cx), d(cy), d(s * 0.45f), fill)
                        for (i in 0 until 8) {
                            val a = 2 * PI * i / 8
                            fill.color = p.fg
                            c.drawCircle(d(cx + s * 0.78f * cos(a).toFloat()), d(cy + s * 0.78f * sin(a).toFloat()), d(s * 0.11f), fill)
                        }
                    } else {
                        fill.color = p.fg
                        c.drawCircle(d(cx), d(cy), d(s * 0.58f), fill)
                        fill.color = Color.argb(255, Color.red(p.bg), Color.green(p.bg), Color.blue(p.bg))
                        c.drawCircle(d(cx + s * 0.28f), d(cy - s * 0.2f), d(s * 0.48f), fill)
                    }
                }
                1, 2 -> {
                    fill.color = if (isDay) p.accent else p.dim
                    c.drawCircle(d(cx + s * 0.3f), d(cy - s * 0.28f), d(s * 0.34f), fill)
                    drawDotCloud(cx - s * 0.08f, cy + s * 0.14f, s * 0.78f, p.fg)
                }
                51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82 -> {
                    drawDotCloud(cx, cy - s * 0.14f, s * 0.85f, p.fg)
                    fill.color = p.accent
                    for (i in -1..1) {
                        c.drawCircle(d(cx + i * s * 0.32f), d(cy + s * 0.48f), d(s * 0.10f), fill)
                        c.drawCircle(d(cx + i * s * 0.32f - s * 0.08f), d(cy + s * 0.74f), d(s * 0.09f), fill)
                    }
                }
                71, 73, 75, 77, 85, 86 -> {
                    drawDotCloud(cx, cy - s * 0.14f, s * 0.85f, p.fg)
                    fill.color = p.fg
                    for (i in -1..1) {
                        c.drawCircle(d(cx + i * s * 0.32f), d(cy + s * 0.52f), d(s * 0.11f), fill)
                    }
                }
                95, 96, 99 -> {
                    drawDotCloud(cx, cy - s * 0.18f, s * 0.85f, p.fg)
                    fill.color = p.accent
                    path.reset()
                    path.moveTo(d(cx + s * 0.05f), d(cy + s * 0.20f))
                    path.lineTo(d(cx - s * 0.18f), d(cy + s * 0.52f))
                    path.lineTo(d(cx + s * 0.04f), d(cy + s * 0.52f))
                    path.lineTo(d(cx - s * 0.10f), d(cy + s * 0.88f))
                    path.lineTo(d(cx + s * 0.22f), d(cy + s * 0.42f))
                    path.lineTo(d(cx + s * 0.02f), d(cy + s * 0.42f))
                    path.close()
                    c.drawPath(path, fill)
                }
                else -> drawDotCloud(cx, cy, s * 0.9f, p.fg)
            }
        }

        private fun drawDotCloud(cx: Float, cy: Float, width: Float, color: Int) {
            fill.color = color
            c.drawCircle(d(cx - width * 0.22f), d(cy + width * 0.08f), d(width * 0.24f), fill)
            c.drawCircle(d(cx + width * 0.04f), d(cy - width * 0.12f), d(width * 0.30f), fill)
            c.drawCircle(d(cx + width * 0.28f), d(cy + width * 0.10f), d(width * 0.22f), fill)
            c.drawRoundRect(d(cx - width * 0.36f), d(cy + width * 0.04f), d(cx + width * 0.40f), d(cy + width * 0.32f), d(width * 0.14f), d(width * 0.14f), fill)
        }

        /** Network signal bars (0..4). */
        fun signalBars(l: Float, b: Float, maxH: Float, level: Int, color: Int = p.fg) {
            val bw = 3.2f
            val gap = 2.5f
            for (i in 0 until 4) {
                val bh = maxH * (0.30f + 0.23f * i)
                val x = l + i * (bw + gap)
                fill.color = if (i < level) color else p.off
                c.drawRoundRect(d(x), d(b - bh), d(x + bw), d(b), d(1.4f), d(1.4f), fill)
            }
        }

        fun glyph(g: Glyph, cx: Float, cy: Float, size: Float, color: Int) {
            glyphs.draw(c, g, d(cx), d(cy), d(size), color, 255)
        }

        fun art(b: Bitmap?, l: Float, t: Float, size: Float, fallback: Glyph, radDp: Float = 12f) {
            val rect = RectF(d(l), d(t), d(l + size), d(t + size))
            val rad = d(radDp)
            if (b == null) {
                fill.color = p.chip
                c.drawRoundRect(rect, rad, rad, fill)
                glyph(fallback, l + size / 2f, t + size / 2f, size * 0.36f, p.dim)
                return
            }
            val sh = BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            val sc = maxOf(rect.width() / b.width, rect.height() / b.height)
            sh.setLocalMatrix(Matrix().apply {
                setScale(sc, sc)
                postTranslate(rect.left + (rect.width() - b.width * sc) / 2f, rect.top + (rect.height() - b.height * sc) / 2f)
            })
            val ap = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = sh }
            c.drawRoundRect(rect, rad, rad, ap)
        }

        /** Vinyl disc illustration with album art center label. */
        fun vinylDisc(cx: Float, cy: Float, radius: Float, art: Bitmap?, playing: Boolean) {
            fill.color = if (p.dark) 0xFF0A0A0A.toInt() else 0xFF1D1D1D.toInt()
            c.drawCircle(d(cx), d(cy), d(radius), fill)
            stroke.strokeWidth = d(0.8f)
            stroke.color = 0x44FFFFFF
            c.drawCircle(d(cx), d(cy), d(radius * 0.78f), stroke)
            c.drawCircle(d(cx), d(cy), d(radius * 0.58f), stroke)
            val labelR = radius * 0.40f
            if (art != null) {
                val rect = RectF(d(cx - labelR), d(cy - labelR), d(cx + labelR), d(cy + labelR))
                val sh = BitmapShader(art, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
                val sc = maxOf(rect.width() / art.width, rect.height() / art.height)
                sh.setLocalMatrix(Matrix().apply {
                    setScale(sc, sc)
                    postTranslate(rect.left + (rect.width() - art.width * sc) / 2f, rect.top + (rect.height() - art.height * sc) / 2f)
                })
                val ap = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = sh }
                c.drawCircle(d(cx), d(cy), d(labelR), ap)
            } else {
                fill.color = if (playing) p.accent else p.chip
                c.drawCircle(d(cx), d(cy), d(labelR), fill)
            }
            fill.color = p.bg
            c.drawCircle(d(cx), d(cy), d(radius * 0.10f), fill)
        }

        fun earbudsIllustration(style: AccessoryStyle, l: Float, t: Float, size: Float) {
            accessoryArt.draw(c, style, d(l + size / 2f), d(t + size / 2f), d(size), 255)
        }

        fun earbudPart(style: AccessoryStyle, part: AccessoryPart, x: Float, y: Float, size: Float) {
            accessoryArt.drawPart(c, style, part, d(x), d(y), d(size))
        }

        fun circleButton(id: String, g: Glyph, cx: Float, cy: Float, r: Float, filled: Boolean, accentFill: Boolean = false) {
            fill.color = when {
                accentFill -> p.accent
                filled -> p.fg
                else -> p.chip
            }
            c.drawCircle(d(cx), d(cy), d(r), fill)
            val iconColor = when {
                accentFill -> p.onAccent
                filled -> if (p.dark) Color.BLACK else Color.WHITE
                else -> p.fg
            }
            glyph(g, cx, cy, r * 0.72f, iconColor)
            hit(id, cx - r - 3f, cy - r - 3f, cx + r + 3f, cy + r + 3f)
        }

        fun keyButton(
            id: String,
            g: Glyph,
            l: Float,
            t: Float,
            r: Float,
            b: Float,
            rad: Float,
            iconSize: Float,
            filled: Boolean,
            enabled: Boolean = true,
            hitTop: Float = t - 4f,
            hitBottom: Float = b + 4f,
        ) {
            val rect = RectF(d(l), d(t), d(r), d(b))
            fill.color = if (filled) p.fg else p.chip
            c.drawRoundRect(rect, d(rad), d(rad), fill)
            if (!filled) {
                stroke.strokeWidth = d(1f)
                stroke.color = p.border
                c.drawRoundRect(rect, d(rad), d(rad), stroke)
            }
            val fgColor = if (filled) (if (p.dark) Color.BLACK else Color.WHITE) else if (enabled) p.fg else p.dim
            glyph(g, (l + r) / 2f, (t + b) / 2f, iconSize, fgColor)
            hit(id, l - 2f, hitTop, r + 2f, hitBottom)
        }

        fun pillButton(id: String, s: String, l: Float, t: Float, r: Float, b: Float, filled: Boolean = false) {
            fill.color = if (filled) p.accent else p.chip
            val rad = (b - t) / 2f
            c.drawRoundRect(d(l), d(t), d(r), d(b), d(rad), d(rad), fill)
            val tc = if (filled) p.onAccent else p.fg
            label(s, (l + r) / 2f, (t + b) / 2f + 4.2f, 12f, tc, medium, maxW = r - l - 8f, align = Paint.Align.CENTER)
            hit(id, l, t, r, b)
        }
    }

    companion object {
        // 7-segment bitmask: G F E D C B A
        private val SEG_MAP = mapOf(
            '0' to 0b0111111,
            '1' to 0b0000110,
            '2' to 0b1011011,
            '3' to 0b1001111,
            '4' to 0b1100110,
            '5' to 0b1101101,
            '6' to 0b1111101,
            '7' to 0b0000111,
            '8' to 0b1111111,
            '9' to 0b1101111,
            '-' to 0b1000000,
        )
    }
}

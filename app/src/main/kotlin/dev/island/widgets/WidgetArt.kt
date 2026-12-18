package dev.island.widgets

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.fonts.Font
import android.graphics.fonts.FontFamily
import android.text.TextPaint
import android.text.TextUtils
import dev.island.model.Glyph
import dev.island.overlay.Glyphs
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Draws the widgets in the Nothing look: flat card, dot-matrix numbers, dotted rings and progress, one red accent.
 * Everything is drawn into one bitmap per widget; [Hit] areas are laid over it as tap targets.
 */
class WidgetArt(private val context: Context) {
    /** A tap target in dp, relative to the widget's top-left corner. */
    data class Hit(val id: String, val rect: RectF)

    class Frame(val bitmap: Bitmap, val hits: List<Hit>)

    private data class Pal(val bg: Int, val fg: Int, val dim: Int, val off: Int, val chip: Int)

    private val dark = Pal(0xFF151515.toInt(), Color.WHITE, 0xFF8C8C8C.toInt(), 0xFF2C2C2C.toInt(), 0xFF262626.toInt())
    private val light = Pal(0xFFF3F3F3.toInt(), 0xFF111111.toInt(), 0xFF6E6E6E.toInt(), 0xFFD9D9D9.toInt(), 0xFFE4E4E4.toInt())
    val red = 0xFFD71921.toInt()

    private val density = context.resources.displayMetrics.density
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val glyphs = Glyphs()
    private val regular = Typeface.create(Typeface.DEFAULT, 400, false)
    private val medium = Typeface.create(Typeface.DEFAULT, 600, false)
    private val dotFace: Typeface = runCatching {
        val font = Font.Builder(context.resources, dev.island.designsystem.R.font.doto)
            .setFontVariationSettings("'wght' 800, 'ROND' 100").build()
        Typeface.CustomFallbackBuilder(FontFamily.Builder(font).build()).build()
    }.getOrDefault(Typeface.MONOSPACE)

    private fun pal() = if (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES) dark else light
    fun fgColor() = pal().fg

    /** Widget corner radius the launcher uses, so the card lines up with other widgets. */
    private val cornerDp: Float = runCatching {
        context.resources.getDimension(android.R.dimen.system_app_widget_background_radius) / density
    }.getOrDefault(24f).coerceIn(12f, 32f)

    private inner class Scope(val c: Canvas, val w: Float, val h: Float, val p: Pal) {
        val hits = mutableListOf<Hit>()
        fun d(v: Float) = v * density
        fun hit(id: String, l: Float, t: Float, r: Float, b: Float) { hits += Hit(id, RectF(l, t, r, b)) }

        fun label(s: String, x: Float, y: Float, sp: Float, color: Int, face: Typeface = regular, maxW: Float = w, align: Paint.Align = Paint.Align.LEFT) {
            text.typeface = face; text.textSize = d(sp); text.color = color; text.textAlign = align
            val str = TextUtils.ellipsize(s, text, d(maxW), TextUtils.TruncateAt.END).toString()
            c.drawText(str, d(x), d(y), text)
        }

        /** Big dot-matrix number, shrunk until it fits [maxW]. */
        fun dots(s: String, cx: Float, baseline: Float, sp: Float, color: Int, maxW: Float) {
            text.typeface = dotFace; text.color = color; text.textAlign = Paint.Align.CENTER
            var size = sp
            text.textSize = d(size)
            while (text.measureText(s) > d(maxW) && size > 10f) { size -= 2f; text.textSize = d(size) }
            c.drawText(s, d(cx), d(baseline), text)
        }

        fun tag(s: String, x: Float, y: Float) {
            fill.color = red; c.drawCircle(d(x + 3f), d(y - 3.5f), d(3f), fill)
            label(s.uppercase(), x + 11f, y, 10.5f, p.dim, medium, maxW = w - x - 24f)
        }

        /** A ring of dots; the first [fraction] of them lit in [on]. */
        fun ring(cx: Float, cy: Float, radius: Float, count: Int, fraction: Float, on: Int, dotR: Float) {
            val lit = (fraction.coerceIn(0f, 1f) * count).toInt()
            for (i in 0 until count) {
                val a = -PI / 2 + 2 * PI * i / count
                fill.color = if (i < lit) on else p.off
                c.drawCircle(d(cx + radius * cos(a).toFloat()), d(cy + radius * sin(a).toFloat()), d(dotR), fill)
            }
        }

        /** A row of dots from [x0] to [x1]; the first [fraction] lit. */
        fun dotRow(x0: Float, x1: Float, y: Float, fraction: Float, on: Int) {
            val gap = 7f
            val n = ((x1 - x0) / gap).toInt().coerceAtLeast(2)
            val step = (x1 - x0) / (n - 1)
            val lit = (fraction.coerceIn(0f, 1f) * n).toInt()
            for (i in 0 until n) { fill.color = if (i < lit) on else p.off; c.drawCircle(d(x0 + i * step), d(y), d(2f), fill) }
        }

        fun glyph(g: Glyph, cx: Float, cy: Float, size: Float, color: Int) = glyphs.draw(c, g, d(cx), d(cy), d(size), color, 255)

        fun circleButton(id: String, g: Glyph, cx: Float, cy: Float, r: Float, filled: Boolean) {
            fill.color = if (filled) p.fg else p.chip
            c.drawCircle(d(cx), d(cy), d(r), fill)
            glyph(g, cx, cy, r * 0.9f, if (filled) p.bg else p.fg)
            hit(id, cx - r - 4, cy - r - 4, cx + r + 4, cy + r + 4)
        }

        fun pill(id: String, s: String, l: Float, t: Float, r: Float, b: Float) {
            fill.color = p.chip
            c.drawRoundRect(d(l), d(t), d(r), d(b), d((b - t) / 2), d((b - t) / 2), fill)
            label(s, (l + r) / 2, (t + b) / 2 + 4.5f, 13f, p.fg, medium, maxW = r - l, align = Paint.Align.CENTER)
            hit(id, l, t, r, b)
        }

        fun art(b: Bitmap?, l: Float, t: Float, size: Float, fallback: Glyph) {
            val rect = RectF(d(l), d(t), d(l + size), d(t + size))
            val rad = d(14f)
            if (b == null) {
                fill.color = p.chip; c.drawRoundRect(rect, rad, rad, fill)
                glyph(fallback, l + size / 2, t + size / 2, size * 0.36f, p.dim)
                return
            }
            val sh = BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            val sc = maxOf(rect.width() / b.width, rect.height() / b.height)
            sh.setLocalMatrix(Matrix().apply { setScale(sc, sc); postTranslate(rect.left + (rect.width() - b.width * sc) / 2, rect.top + (rect.height() - b.height * sc) / 2) })
            val ap = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = sh }
            c.drawRoundRect(rect, rad, rad, ap)
        }
    }

    private fun frame(wDp: Float, hDp: Float, draw: Scope.() -> Unit): Frame {
        // Bitmaps sent to the launcher have a memory cap; keep them modest.
        val scale = min(1f, 900f / (wDp * density))
        val bw = (wDp * density * scale).toInt().coerceAtLeast(1)
        val bh = (hDp * density * scale).toInt().coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.scale(scale, scale)
        val p = pal()
        fill.color = p.bg
        c.drawRoundRect(0f, 0f, wDp * density, hDp * density, cornerDp * density, cornerDp * density, fill)
        val s = Scope(c, wDp, hDp, p)
        s.draw()
        return Frame(bmp, s.hits)
    }

    // ---------------------------------------------------------------- Music

    data class Music(val app: String, val title: String, val artist: String, val art: Bitmap?, val playing: Boolean,
                     val progress: Float?, val canPrev: Boolean, val canNext: Boolean)

    fun music(w: Float, h: Float, m: Music?): Frame = frame(w, h) {
        val pad = 16f
        if (m == null) {
            tag("Music", pad, pad + 10f)
            glyph(Glyph.HEADPHONES, w / 2, h / 2 + 2f, 30f, p.dim)
            label("Nothing playing", w / 2, h - pad - 2f, 13f, p.dim, align = Paint.Align.CENTER)
            hit("open", 0f, 0f, w - 70f, h)
            // Play still works: the system hands it to the music app that played last.
            if (h >= 100f) circleButton("media:play", Glyph.PLAY, w - pad - 22f, h / 2 + 2f, 20f, true)
            return@frame
        }
        val big = h >= 130f
        val artSize = if (big) min(h - 2 * pad, w * 0.42f) else h - 2 * pad
        art(m.art, pad, pad, artSize, Glyph.HEADPHONES)
        hit("open", 0f, 0f, pad + artSize + 4f, h)
        val x = pad + artSize + 14f
        // Short widget: one play button on the right, text beside it.
        val tw = w - x - pad - if (big) 0f else 48f
        if (!big) {
            val ty = h / 2 - 22f
            tag(m.app, x, ty + 10f)
            label(m.title.ifBlank { "Unknown" }, x, ty + 32f, 15f, p.fg, medium, maxW = tw)
            label(m.artist, x, ty + 49f, 12.5f, p.dim, maxW = tw)
            hit("open", x, 0f, x + tw, h)
            circleButton("media:play", if (m.playing) Glyph.PAUSE else Glyph.PLAY, w - pad - 20f, h / 2, 20f, true)
            return@frame
        }
        tag(m.app, x, pad + 10f)
        label(m.title.ifBlank { "Unknown" }, x, pad + 34f, 16f, p.fg, medium, maxW = tw)
        label(m.artist, x, pad + 52f, 13f, p.dim, maxW = tw)
        hit("open", x, 0f, w, pad + 58f)
        val by = h - pad - 20f
        m.progress?.let { dotRow(x + 2f, w - pad - 2f, by - 32f, it, p.fg) }
        val mid = x + tw / 2
        val gap = min(52f, tw / 3)
        circleButton("media:prev", Glyph.PREV, mid - gap, by, 17f, false)
        circleButton("media:play", if (m.playing) Glyph.PAUSE else Glyph.PLAY, mid, by, 20f, true)
        circleButton("media:next", Glyph.NEXT, mid + gap, by, 17f, false)
    }

    // ---------------------------------------------------------------- Battery

    data class Battery(val level: Int, val charging: Boolean, val detail: String)

    fun battery(w: Float, h: Float, b: Battery): Frame = frame(w, h) {
        val size = min(w, h)
        val cx = w / 2; val cy = h / 2 - 6f
        val r = size / 2 - 22f
        val on = when { b.charging -> p.fg; b.level <= 20 -> red; else -> p.fg }
        ring(cx, cy, r, 36, b.level / 100f, on, 2.6f)
        dots("${b.level}", cx, cy + r * 0.28f, r * 0.9f, if (b.level <= 20 && !b.charging) red else p.fg, maxW = r * 1.5f)
        if (b.charging) glyph(Glyph.BOLT, cx, cy - r * 0.48f, 14f, red)
        else label("%", cx, cy - r * 0.38f, 12f, p.dim, medium, align = Paint.Align.CENTER)
        label(b.detail, cx, h - 12f, 11.5f, p.dim, align = Paint.Align.CENTER, maxW = w - 16f)
        hit("open", 0f, 0f, w, h)
    }

    // ---------------------------------------------------------------- Timer

    /** [remainingMs] null = no timer: quick-start buttons are shown instead. */
    data class Timer(val label: String, val remainingMs: Long?, val totalMs: Long, val running: Boolean, val ours: Boolean)

    /** Returns the frame and where the live (ticking) time goes, in dp, so a Chronometer can sit there. */
    fun timer(w: Float, h: Float, t: Timer?): Pair<Frame, RectF?> {
        var slot: RectF? = null
        val f = frame(w, h) {
            val pad = 16f
            if (t?.remainingMs == null) {
                tag("Timer", pad, pad + 10f)
                glyph(Glyph.TIMER, w / 2, h * 0.40f, 30f, p.dim)
                val bw = (w - 2 * pad - 12f) / 3
                val top = h - pad - 34f
                listOf(1, 5, 10).forEachIndexed { i, m ->
                    val l = pad + i * (bw + 6f)
                    pill("start:$m", "${m}m", l, top, l + bw, top + 34f)
                }
                hit("open", 0f, 0f, w, top - 4f)
                return@frame
            }
            val size = min(w, h)
            val cx = w / 2; val cy = h / 2 - 4f
            val r = size / 2 - 18f
            val frac = if (t.totalMs > 0) 1f - t.remainingMs.toFloat() / t.totalMs else 0f
            ring(cx, cy, r, 40, 1f - frac, if (t.running) red else p.dim, 2.4f)
            label(t.label.ifBlank { "Timer" }.uppercase(), cx, cy - r * 0.42f, 10f, p.dim, medium, maxW = r * 1.4f, align = Paint.Align.CENTER)
            slot = RectF(cx - r * 0.85f, cy - r * 0.3f, cx + r * 0.85f, cy + r * 0.3f)
            if (t.ours) circleButton(if (t.running) "timer:pause" else "timer:resume", if (t.running) Glyph.PAUSE else Glyph.PLAY, cx, cy + r * 0.55f, 13f, false)
            hit("open", 0f, 0f, w, cy + r * 0.3f)
        }
        return f to slot
    }

    // ---------------------------------------------------------------- Countdown

    data class Countdown(val title: String, val big: String, val unit: String, val date: String)

    fun countdown(w: Float, h: Float, c: Countdown?): Frame = frame(w, h) {
        val pad = 16f
        tag(c?.title ?: "Countdown", pad, pad + 10f)
        if (c == null) {
            glyph(Glyph.CALENDAR, w / 2, h / 2, 28f, p.dim)
            label("Tap to add one", w / 2, h - pad - 2f, 12.5f, p.dim, align = Paint.Align.CENTER)
        } else {
            dots(c.big, w / 2, h * 0.66f, min(h * 0.42f, 64f), p.fg, maxW = w - 2 * pad)
            label(c.unit, w / 2, h * 0.66f + 16f, 12f, red, medium, align = Paint.Align.CENTER)
            label(c.date, w / 2, h - pad + 2f, 11.5f, p.dim, align = Paint.Align.CENTER, maxW = w - 2 * pad)
        }
        hit("open", 0f, 0f, w, h)
    }
}

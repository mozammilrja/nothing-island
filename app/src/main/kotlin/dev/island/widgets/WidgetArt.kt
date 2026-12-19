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

        fun tag(s: String, x: Float, y: Float, maxW: Float = w - x - 24f) {
            fill.color = red; c.drawCircle(d(x + 3f), d(y - 3.5f), d(3f), fill)
            label(s.uppercase(), x + 11f, y, 10.5f, p.dim, medium, maxW = (maxW - 11f).coerceAtLeast(0f))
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
            glyph(g, cx, cy, r * 0.72f, if (filled) p.bg else p.fg)
            hit(id, cx - r - 4, cy - r - 4, cx + r + 4, cy + r + 4)
        }

        fun keyButton(id: String, g: Glyph, l: Float, t: Float, r: Float, b: Float, rad: Float, iconSize: Float, filled: Boolean, enabled: Boolean = true) {
            val rect = RectF(d(l), d(t), d(r), d(b))
            fill.color = if (filled) p.fg else p.chip
            c.drawRoundRect(rect, d(rad), d(rad), fill)
            if (!filled) {
                val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = d(1f)
                    color = p.off
                }
                c.drawRoundRect(rect, d(rad), d(rad), border)
            }
            glyph(g, (l + r) / 2f, (t + b) / 2f, iconSize, if (filled) p.bg else if (enabled) p.fg else p.dim)
            hit(id, l - 3f, 0f, r + 3f, h)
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
                     val progress: Float?, val canPrev: Boolean, val canNext: Boolean, val playbackKnown: Boolean = true)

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
        val control = if (!m.playbackKnown) Glyph.PLAY_PAUSE else if (m.playing) Glyph.PAUSE else Glyph.PLAY
        val big = h >= 130f
        val wp = if (big) pad else 14f
        val artSize = if (big) min(h - 2 * wp, w * 0.42f) else h - 2 * wp
        art(m.art, wp, wp, artSize, Glyph.HEADPHONES)
        hit("open", 0f, 0f, wp + artSize + 4f, h)
        val x = wp + artSize + 14f
        if (!big) {
            val showSkip = w >= 260f
            val btnH = min(40f, h - 22f).coerceAtLeast(32f)
            val sideW = 34f
            val playW = 38f
            val gap = 6f
            val rad = 12f
            val controlsW = if (showSkip) sideW * 2 + playW + gap * 2 + 10f else playW + 8f
            val tw = (w - x - wp - controlsW).coerceAtLeast(0f)
            val ty = h / 2 - 22f
            tag(m.app, x, ty + 10f, maxW = tw)
            label(m.title.ifBlank { "Unknown" }, x, ty + 32f, 15f, p.fg, medium, maxW = tw)
            label(m.artist, x, ty + 49f, 12.5f, p.dim, maxW = tw)
            hit("open", x, 0f, x + tw, h)
            val bt = (h - btnH) / 2f
            val bb = bt + btnH
            val iconSize = 16.5f
            if (showSkip) {
                val nextR = w - wp
                val nextL = nextR - sideW
                val playR = nextL - gap
                val playL = playR - playW
                val prevR = playL - gap
                val prevL = prevR - sideW
                keyButton("media:prev", Glyph.PREV, prevL, bt, prevR, bb, rad, iconSize, false, m.canPrev)
                keyButton("media:play", control, playL, bt, playR, bb, rad, iconSize, true)
                keyButton("media:next", Glyph.NEXT, nextL, bt, nextR, bb, rad, iconSize, false, m.canNext)
            } else {
                keyButton("media:play", control, w - wp - playW, bt, w - wp, bb, rad, iconSize, true)
            }
            return@frame
        }
        val tw = w - x - pad
        tag(m.app, x, pad + 10f)
        label(m.title.ifBlank { "Unknown" }, x, pad + 34f, 16f, p.fg, medium, maxW = tw)
        label(m.artist, x, pad + 52f, 13f, p.dim, maxW = tw)
        hit("open", x, 0f, w, pad + 58f)
        val by = h - pad - 20f
        m.progress?.let { dotRow(x + 2f, w - pad - 2f, by - 32f, it, p.fg) }
        val mid = x + tw / 2
        val gap = min(52f, tw / 3)
        circleButton("media:prev", Glyph.PREV, mid - gap, by, 17f, false)
        circleButton("media:play", control, mid, by, 20f, true)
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

    // ---------------------------------------------------------------- Clock (digital)

    data class Clock(val time: String, val date: String, val ampm: String?)

    fun clock(w: Float, h: Float, k: Clock): Frame = frame(w, h) {
        val pad = 16f
        tag(k.date, pad, pad + 10f)
        val size = min(h * 0.5f, w * 0.34f)
        dots(k.time, w / 2, h / 2 + size * 0.36f + 6f, size, p.fg, maxW = w - 2 * pad)
        k.ampm?.let { label(it, w / 2, h - pad + 2f, 11f, red, medium, align = Paint.Align.CENTER) }
        hit("open", 0f, 0f, w, h)
    }

    // ---------------------------------------------------------------- Clock (dot dial)

    data class Dial(val hour: Int, val minute: Int, val date: String)

    fun dial(w: Float, h: Float, k: Dial): Frame = frame(w, h) {
        val size = min(w, h)
        val cx = w / 2; val cy = h / 2
        val r = size / 2 - 16f
        for (i in 0 until 60) {
            val a = -PI / 2 + 2 * PI * i / 60
            val major = i % 5 == 0
            fill.color = if (major) p.fg else p.off
            c.drawCircle(d(cx + r * cos(a).toFloat()), d(cy + r * sin(a).toFloat()), d(if (major) 2.6f else 1.6f), fill)
        }
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
        fun hand(angle: Double, len: Float, width: Float, color: Int) {
            stroke.color = color; stroke.strokeWidth = d(width)
            c.drawLine(d(cx), d(cy), d(cx + len * cos(angle).toFloat()), d(cy + len * sin(angle).toFloat()), stroke)
        }
        val minA = -PI / 2 + 2 * PI * k.minute / 60
        val hourA = -PI / 2 + 2 * PI * ((k.hour % 12) + k.minute / 60.0) / 12
        hand(hourA, r * 0.5f, 5f, p.fg)
        hand(minA, r * 0.78f, 3f, p.fg)
        fill.color = red; c.drawCircle(d(cx), d(cy), d(4.5f), fill)
        if (size >= 140f) label(k.date, cx, cy + r * 0.52f, 10f, p.dim, medium, align = Paint.Align.CENTER)
        hit("open", 0f, 0f, w, h)
    }

    // ---------------------------------------------------------------- Calendar (month)

    /** [firstWeekday] 0 = the first column; [today] 1-based; [event] the next event line, if allowed. */
    data class Month(val title: String, val weekdays: List<String>, val firstColumn: Int, val days: Int, val today: Int, val event: String?)

    fun month(w: Float, h: Float, m: Month): Frame = frame(w, h) {
        val pad = 14f
        tag(m.title, pad + 2f, pad + 10f)
        val showEvent = m.event != null && w >= 250f
        val gridW = if (showEvent) min(w * 0.55f, 200f) else w - 2 * pad
        val top = pad + 26f
        val rows = (m.firstColumn + m.days + 6) / 7
        val cellW = gridW / 7
        val cellH = min((h - top - pad) / (rows + 1), cellW)
        m.weekdays.forEachIndexed { i, s -> label(s, pad + cellW * (i + 0.5f), top + cellH * 0.7f, 9f, p.dim, medium, align = Paint.Align.CENTER) }
        val fs = (cellH * 0.48f).coerceIn(8f, 13f)
        for (day in 1..m.days) {
            val idx = m.firstColumn + day - 1
            val cx = pad + cellW * (idx % 7 + 0.5f)
            val cy = top + cellH * (idx / 7 + 1.5f)
            if (day == m.today) { fill.color = red; c.drawCircle(d(cx), d(cy - fs * 0.35f), d(min(cellW, cellH) * 0.46f), fill) }
            label("$day", cx, cy, fs, if (day == m.today) Color.WHITE else p.fg, if (day == m.today) medium else regular, align = Paint.Align.CENTER)
        }
        if (showEvent) {
            val x = pad + gridW + 14f
            label("NEXT", x, top + 12f, 10f, red, medium)
            val lines = m.event!!.split("\n")
            lines.forEachIndexed { i, l -> label(l, x, top + 32f + i * 18f, if (i == 0) 14f else 12f, if (i == 0) p.fg else p.dim, if (i == 0) medium else regular, maxW = w - x - pad) }
        }
        hit("open", 0f, 0f, w, h)
    }

    // ---------------------------------------------------------------- Stopwatch

    data class Stopwatch(val elapsedMs: Long, val running: Boolean)

    /** Returns the frame and where the ticking time goes. */
    fun stopwatch(w: Float, h: Float, s: Stopwatch, drawTime: Boolean = false): Pair<Frame, RectF> {
        lateinit var slot: RectF
        val f = frame(w, h) {
            val size = min(w, h)
            val cx = w / 2; val cy = h / 2 - 6f
            val r = size / 2 - 18f
            val secs = (s.elapsedMs / 1000 % 60).toInt()
            ring(cx, cy, r, 60, if (s.elapsedMs == 0L) 0f else secs / 60f, if (s.running) red else p.dim, 2.0f)
            label("STOPWATCH", cx, cy - r * 0.42f, 10f, p.dim, medium, maxW = r * 1.4f, align = Paint.Align.CENTER)
            slot = RectF(cx - r * 0.85f, cy - r * 0.3f, cx + r * 0.85f, cy + r * 0.3f)
            // Previews only: on the home screen a ticking Chronometer sits in [slot].
            if (drawTime) label("%02d:%02d".format(s.elapsedMs / 60000, s.elapsedMs / 1000 % 60), cx, cy + r * 0.14f, r * 0.36f, p.fg, medium, align = Paint.Align.CENTER)
            val by = cy + r * 0.56f
            if (s.running) {
                circleButton("sw:toggle", Glyph.PAUSE, cx - 18f, by, 13f, true)
                circleButton("sw:lap", Glyph.PLUS, cx + 18f, by, 13f, false)
            } else if (s.elapsedMs > 0) {
                circleButton("sw:toggle", Glyph.PLAY, cx - 18f, by, 13f, true)
                circleButton("sw:reset", Glyph.CLOSE, cx + 18f, by, 13f, false)
            } else circleButton("sw:toggle", Glyph.PLAY, cx, by, 14f, true)
            hit("open", 0f, 0f, w, cy + r * 0.3f)
        }
        return f to slot
    }

    // ---------------------------------------------------------------- Storage

    data class Storage(val usedFraction: Float, val free: String, val total: String)

    fun storage(w: Float, h: Float, st: Storage): Frame = frame(w, h) {
        val pad = 16f
        tag("Storage", pad, pad + 10f)
        // A grid of dots, one per 1%: lit dots are used space.
        val cols = 10; val rows = 10
        val gridH = h - pad * 2 - 44f
        val step = min((w - 2 * pad) / cols, gridH / rows)
        val gx = (w - step * cols) / 2 + step / 2
        val gy = pad + 22f + step / 2
        val used = (st.usedFraction * 100).toInt()
        for (i in 0 until 100) {
            fill.color = when { i >= used -> p.off; st.usedFraction > 0.9f -> red; else -> p.fg }
            c.drawCircle(d(gx + (i % cols) * step), d(gy + (i / cols) * step), d(step * 0.3f), fill)
        }
        label("${st.free} free of ${st.total}", w / 2, h - pad + 2f, 11.5f, p.dim, align = Paint.Align.CENTER, maxW = w - 2 * pad)
        hit("open", 0f, 0f, w, h)
    }
}

package dev.island.overlay

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import dev.island.model.Glyph
import kotlin.math.cos
import kotlin.math.sin

/** Draws simple monochrome glyphs with plain paths, so no icon assets are needed. */
class Glyphs {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    private val path = Path()
    private val r = RectF()

    /**
     * Padlock between closed ([open] = 0) and open (1): the shackle first lifts, then swings aside.
     * Used for the unlock animation; the static LOCK / UNLOCK glyphs are its two end frames.
     */
    fun padlock(c: Canvas, x: Float, y: Float, size: Float, color: Int, alpha: Int, open: Float) {
        val s = size / 2
        fill.color = color; fill.alpha = alpha * android.graphics.Color.alpha(color) / 255
        stroke.color = color; stroke.alpha = fill.alpha; stroke.strokeWidth = size * 0.11f
        val lift = s * 0.18f * (open * 2f).coerceIn(0f, 1f)
        val swing = ((open - 0.5f) * 2f).coerceIn(0f, 1f)
        c.drawRoundRect(x - s * 0.62f, y - s * 0.1f, x + s * 0.62f, y + s * 0.85f, s * 0.15f, s * 0.15f, fill)
        val sx = x + s * 0.55f * swing
        val top = y - s * 0.9f - lift
        r.set(sx - s * 0.38f, top, sx + s * 0.38f, top + s * 0.76f)
        c.drawArc(r, 180f, 180f, false, stroke)
        c.drawLine(sx + s * 0.38f, top + s * 0.38f, sx + s * 0.38f, y - s * 0.1f, stroke)
        // The left leg leaves the body as soon as the shackle lifts.
        if (swing == 0f) c.drawLine(sx - s * 0.38f, top + s * 0.38f, sx - s * 0.38f, y - s * 0.1f - lift, stroke)
    }

    fun draw(c: Canvas, g: Glyph, x: Float, y: Float, size: Float, color: Int, alpha: Int) {
        val s = size / 2
        fill.color = color; fill.alpha = alpha * android.graphics.Color.alpha(color) / 255
        stroke.color = color; stroke.alpha = fill.alpha; stroke.strokeWidth = size * 0.11f
        when (g) {
            Glyph.PHONE -> phone(c, x, y, s, 0f)
            Glyph.PHONE_END -> phone(c, x, y, s, 135f)
            Glyph.PHONE_MISSED -> {
                phone(c, x - s * 0.15f, y + s * 0.2f, s * 0.8f, 0f)
                c.drawLine(x + s * 0.2f, y - s * 0.8f, x + s * 0.8f, y - s * 0.2f, stroke)
                c.drawLine(x + s * 0.8f, y - s * 0.8f, x + s * 0.2f, y - s * 0.2f, stroke)
            }
            Glyph.TIMER -> {
                c.drawCircle(x, y + s * 0.12f, s * 0.78f, stroke)
                c.drawLine(x, y + s * 0.12f, x, y - s * 0.4f, stroke)
                c.drawLine(x - s * 0.3f, y - s * 0.92f, x + s * 0.3f, y - s * 0.92f, stroke)
            }
            Glyph.STOPWATCH -> {
                c.drawCircle(x, y + s * 0.12f, s * 0.78f, stroke)
                c.drawLine(x, y + s * 0.12f, x + s * 0.4f, y - s * 0.2f, stroke)
                c.drawLine(x, y - s * 0.66f, x, y - s * 0.95f, stroke)
                c.drawLine(x + s * 0.62f, y - s * 0.62f, x + s * 0.8f, y - s * 0.8f, stroke)
            }
            Glyph.PLAY -> poly(c, x - s * 0.55f, y - s * 0.85f, x + s * 0.85f, y, x - s * 0.55f, y + s * 0.85f)
            Glyph.PLAY_PAUSE -> {
                poly(c, x - s, y - s * 0.7f, x + s * 0.05f, y, x - s, y + s * 0.7f)
                for (i in 0..1) {
                    val l = x + s * (0.23f + i * 0.47f)
                    c.drawRoundRect(l, y - s * 0.7f, l + s * 0.3f, y + s * 0.7f, s * 0.08f, s * 0.08f, fill)
                }
            }
            Glyph.PAUSE -> {
                c.drawRoundRect(x - s * 0.7f, y - s * 0.8f, x - s * 0.2f, y + s * 0.8f, s * 0.12f, s * 0.12f, fill)
                c.drawRoundRect(x + s * 0.2f, y - s * 0.8f, x + s * 0.7f, y + s * 0.8f, s * 0.12f, s * 0.12f, fill)
            }
            Glyph.NEXT -> {
                poly(c, x - s * 0.9f, y - s * 0.65f, x + s * 0.05f, y, x - s * 0.9f, y + s * 0.65f)
                poly(c, x - s * 0.05f, y - s * 0.65f, x + s * 0.9f, y, x - s * 0.05f, y + s * 0.65f)
            }
            Glyph.PREV -> {
                poly(c, x + s * 0.9f, y - s * 0.65f, x - s * 0.05f, y, x + s * 0.9f, y + s * 0.65f)
                poly(c, x + s * 0.05f, y - s * 0.65f, x - s * 0.9f, y, x + s * 0.05f, y + s * 0.65f)
            }
            Glyph.CLOSE -> {
                c.drawLine(x - s * 0.55f, y - s * 0.55f, x + s * 0.55f, y + s * 0.55f, stroke)
                c.drawLine(x + s * 0.55f, y - s * 0.55f, x - s * 0.55f, y + s * 0.55f, stroke)
            }
            Glyph.PLUS -> {
                c.drawLine(x - s * 0.6f, y, x + s * 0.6f, y, stroke)
                c.drawLine(x, y - s * 0.6f, x, y + s * 0.6f, stroke)
            }
            Glyph.BELL, Glyph.BELL_OFF -> {
                path.reset()
                path.moveTo(x - s * 0.75f, y + s * 0.45f)
                path.quadTo(x - s * 0.62f, y - s * 0.85f, x, y - s * 0.85f)
                path.quadTo(x + s * 0.62f, y - s * 0.85f, x + s * 0.75f, y + s * 0.45f)
                path.close()
                c.drawPath(path, fill)
                c.drawCircle(x, y + s * 0.68f, s * 0.17f, fill)
                if (g == Glyph.BELL_OFF) c.drawLine(x - s * 0.9f, y - s * 0.9f, x + s * 0.9f, y + s * 0.9f, stroke)
            }
            Glyph.VIBRATE -> {
                c.drawRoundRect(x - s * 0.35f, y - s * 0.75f, x + s * 0.35f, y + s * 0.75f, s * 0.15f, s * 0.15f, stroke)
                c.drawLine(x - s * 0.7f, y - s * 0.4f, x - s * 0.7f, y + s * 0.4f, stroke)
                c.drawLine(x + s * 0.7f, y - s * 0.4f, x + s * 0.7f, y + s * 0.4f, stroke)
            }
            Glyph.MOON -> {
                path.reset()
                path.addCircle(x, y, s * 0.8f, Path.Direction.CW)
                val cut = Path().apply { addCircle(x + s * 0.45f, y - s * 0.35f, s * 0.65f, Path.Direction.CW) }
                path.op(cut, Path.Op.DIFFERENCE)
                c.drawPath(path, fill)
            }
            Glyph.LOCK, Glyph.UNLOCK -> {
                val open = g == Glyph.UNLOCK
                c.drawRoundRect(x - s * 0.62f, y - s * 0.1f, x + s * 0.62f, y + s * 0.85f, s * 0.15f, s * 0.15f, fill)
                val sx = if (open) x + s * 0.55f else x
                val top = y - s * 0.9f - if (open) s * 0.15f else 0f
                r.set(sx - s * 0.38f, top, sx + s * 0.38f, top + s * 0.76f)
                c.drawArc(r, 180f, 180f, false, stroke)
                c.drawLine(sx + s * 0.38f, top + s * 0.38f, sx + s * 0.38f, y - s * 0.1f, stroke)
                if (!open) c.drawLine(sx - s * 0.38f, top + s * 0.38f, sx - s * 0.38f, y - s * 0.1f, stroke)
            }
            Glyph.BOLT -> bolt(c, x, y, s)
            Glyph.BATTERY -> {
                stroke.strokeWidth = size * 0.07f
                c.drawRoundRect(x - s * 0.85f, y - s * 0.45f, x + s * 0.7f, y + s * 0.45f, s * 0.18f, s * 0.18f, stroke)
                c.drawRoundRect(x + s * 0.75f, y - s * 0.18f, x + s * 0.9f, y + s * 0.18f, s * 0.05f, s * 0.05f, fill)
            }
            Glyph.LEAF -> {
                path.reset()
                path.moveTo(x - s * 0.7f, y + s * 0.7f)
                path.quadTo(x - s * 0.8f, y - s * 0.8f, x + s * 0.8f, y - s * 0.8f)
                path.quadTo(x + s * 0.8f, y + s * 0.7f, x - s * 0.7f, y + s * 0.7f)
                c.drawPath(path, fill)
            }
            Glyph.THERMOMETER -> {
                c.drawRoundRect(x - s * 0.2f, y - s * 0.9f, x + s * 0.2f, y + s * 0.3f, s * 0.2f, s * 0.2f, stroke)
                c.drawCircle(x, y + s * 0.55f, s * 0.35f, fill)
            }
            Glyph.HEADPHONES -> {
                r.set(x - s * 0.75f, y - s * 0.75f, x + s * 0.75f, y + s * 0.75f)
                c.drawArc(r, 180f, 180f, false, stroke)
                c.drawRoundRect(x - s * 0.9f, y, x - s * 0.45f, y + s * 0.8f, s * 0.15f, s * 0.15f, fill)
                c.drawRoundRect(x + s * 0.45f, y, x + s * 0.9f, y + s * 0.8f, s * 0.15f, s * 0.15f, fill)
            }
            Glyph.BLUETOOTH -> {
                path.reset()
                path.moveTo(x - s * 0.5f, y - s * 0.4f); path.lineTo(x + s * 0.45f, y + s * 0.4f); path.lineTo(x, y + s * 0.85f)
                path.lineTo(x, y - s * 0.85f); path.lineTo(x + s * 0.45f, y - s * 0.4f); path.lineTo(x - s * 0.5f, y + s * 0.4f)
                c.drawPath(path, stroke)
            }
            Glyph.SPEAKER -> {
                poly(c, x - s * 0.8f, y - s * 0.3f, x - s * 0.8f, y + s * 0.3f, x - s * 0.1f, y + s * 0.8f)
                path.reset()
                path.moveTo(x - s * 0.8f, y - s * 0.3f); path.lineTo(x - s * 0.1f, y - s * 0.8f); path.lineTo(x - s * 0.1f, y + s * 0.8f)
                path.lineTo(x - s * 0.8f, y + s * 0.3f); path.close(); c.drawPath(path, fill)
                r.set(x - s * 0.4f, y - s * 0.6f, x + s * 0.6f, y + s * 0.6f)
                c.drawArc(r, -45f, 90f, false, stroke)
            }
            Glyph.WIFI, Glyph.WIFI_OFF -> {
                for (i in 1..3) {
                    val rr = s * 0.32f * i
                    r.set(x - rr, y + s * 0.6f - rr, x + rr, y + s * 0.6f + rr)
                    c.drawArc(r, 225f, 90f, false, stroke)
                }
                c.drawCircle(x, y + s * 0.6f, s * 0.12f, fill)
                if (g == Glyph.WIFI_OFF) c.drawLine(x - s * 0.9f, y - s * 0.8f, x + s * 0.9f, y + s * 0.8f, stroke)
            }
            Glyph.FLASHLIGHT -> {
                path.reset()
                path.moveTo(x - s * 0.6f, y - s * 0.9f); path.lineTo(x + s * 0.6f, y - s * 0.9f)
                path.lineTo(x + s * 0.3f, y - s * 0.2f); path.lineTo(x - s * 0.3f, y - s * 0.2f); path.close()
                c.drawPath(path, fill)
                c.drawRoundRect(x - s * 0.3f, y - s * 0.15f, x + s * 0.3f, y + s * 0.9f, s * 0.1f, s * 0.1f, fill)
            }
            Glyph.MIC -> {
                c.drawRoundRect(x - s * 0.3f, y - s * 0.9f, x + s * 0.3f, y + s * 0.2f, s * 0.3f, s * 0.3f, fill)
                r.set(x - s * 0.6f, y - s * 0.5f, x + s * 0.6f, y + s * 0.5f)
                c.drawArc(r, 0f, 180f, false, stroke)
                c.drawLine(x, y + s * 0.5f, x, y + s * 0.9f, stroke)
            }
            Glyph.SCREEN_RECORD -> {
                c.drawCircle(x, y, s * 0.85f, stroke)
                c.drawCircle(x, y, s * 0.42f, fill)
            }
            Glyph.NAV_ARROW -> poly(c, x, y - s * 0.9f, x + s * 0.7f, y + s * 0.8f, x - s * 0.7f, y + s * 0.8f)
            Glyph.CALENDAR -> {
                stroke.strokeWidth = size * 0.08f
                c.drawRoundRect(x - s * 0.8f, y - s * 0.65f, x + s * 0.8f, y + s * 0.85f, s * 0.18f, s * 0.18f, stroke)
                c.drawRect(x - s * 0.8f, y - s * 0.65f, x + s * 0.8f, y - s * 0.25f, fill)
                c.drawCircle(x - s * 0.3f, y + s * 0.25f, s * 0.12f, fill)
                c.drawCircle(x + s * 0.3f, y + s * 0.25f, s * 0.12f, fill)
            }
            Glyph.DOWNLOAD -> {
                c.drawLine(x, y - s * 0.85f, x, y + s * 0.3f, stroke)
                c.drawLine(x - s * 0.45f, y - s * 0.15f, x, y + s * 0.3f, stroke)
                c.drawLine(x + s * 0.45f, y - s * 0.15f, x, y + s * 0.3f, stroke)
                c.drawLine(x - s * 0.75f, y + s * 0.8f, x + s * 0.75f, y + s * 0.8f, stroke)
            }
            Glyph.CHECK -> {
                path.reset()
                path.moveTo(x - s * 0.7f, y); path.lineTo(x - s * 0.2f, y + s * 0.55f); path.lineTo(x + s * 0.75f, y - s * 0.55f)
                c.drawPath(path, stroke)
            }
            Glyph.ERROR -> {
                c.drawCircle(x, y, s * 0.85f, fill)
                stroke.color = android.graphics.Color.BLACK; stroke.alpha = alpha
                c.drawLine(x, y - s * 0.45f, x, y + s * 0.1f, stroke)
                c.drawPoint(x, y + s * 0.45f, stroke)
            }
            Glyph.FINGERPRINT -> {
                stroke.strokeWidth = size * 0.07f
                for (i in 1..4) {
                    val rr = s * 0.22f * i
                    r.set(x - rr, y - rr, x + rr, y + rr)
                    c.drawArc(r, 200f - i * 6, 140f + i * 12, false, stroke)
                }
            }
            Glyph.REPLY -> {
                path.reset()
                path.moveTo(x - s * 0.2f, y - s * 0.6f); path.lineTo(x - s * 0.8f, y); path.lineTo(x - s * 0.2f, y + s * 0.6f)
                c.drawPath(path, stroke)
                r.set(x - s * 0.8f, y - s * 0.1f, x + s * 0.9f, y + s * 1.4f)
                path.reset(); path.moveTo(x - s * 0.8f, y); path.quadTo(x + s * 0.8f, y - s * 0.1f, x + s * 0.8f, y + s * 0.8f)
                c.drawPath(path, stroke)
            }
            Glyph.MESSAGE -> {
                c.drawRoundRect(x - s * 0.85f, y - s * 0.7f, x + s * 0.85f, y + s * 0.45f, s * 0.3f, s * 0.3f, fill)
                poly(c, x - s * 0.5f, y + s * 0.3f, x - s * 0.5f, y + s * 0.9f, x, y + s * 0.4f)
            }
            Glyph.APP -> c.drawRoundRect(x - s * 0.8f, y - s * 0.8f, x + s * 0.8f, y + s * 0.8f, s * 0.3f, s * 0.3f, fill)
            Glyph.WALK, Glyph.RUN -> {
                c.drawCircle(x + s * 0.1f, y - s * 0.65f, s * 0.22f, fill)
                c.drawLine(x + s * 0.05f, y - s * 0.35f, x - s * 0.1f, y + s * 0.15f, stroke)
                c.drawLine(x - s * 0.55f, y - s * 0.05f, x + s * 0.5f, y - s * 0.2f, stroke)
                c.drawLine(x - s * 0.1f, y + s * 0.15f, x - s * 0.5f, y + s * 0.85f, stroke)
                c.drawLine(x - s * 0.1f, y + s * 0.15f, x + s * (if (g == Glyph.RUN) 0.65f else 0.4f), y + s * 0.8f, stroke)
            }
            Glyph.BIKE -> {
                c.drawCircle(x - s * 0.52f, y + s * 0.35f, s * 0.35f, stroke)
                c.drawCircle(x + s * 0.52f, y + s * 0.35f, s * 0.35f, stroke)
                path.reset()
                path.moveTo(x - s * 0.52f, y + s * 0.35f); path.lineTo(x - s * 0.05f, y - s * 0.3f)
                path.lineTo(x + s * 0.42f, y - s * 0.25f); path.lineTo(x + s * 0.52f, y + s * 0.35f)
                c.drawPath(path, stroke)
            }
            Glyph.DUMBBELL -> {
                c.drawLine(x - s * 0.55f, y, x + s * 0.55f, y, stroke)
                c.drawRoundRect(x - s * 0.82f, y - s * 0.5f, x - s * 0.48f, y + s * 0.5f, s * 0.1f, s * 0.1f, fill)
                c.drawRoundRect(x + s * 0.48f, y - s * 0.5f, x + s * 0.82f, y + s * 0.5f, s * 0.1f, s * 0.1f, fill)
            }
            Glyph.FLAME -> {
                path.reset()
                path.moveTo(x, y - s * 0.9f)
                path.quadTo(x + s * 0.85f, y - s * 0.1f, x + s * 0.45f, y + s * 0.7f)
                path.quadTo(x, y + s * 0.95f, x - s * 0.45f, y + s * 0.7f)
                path.quadTo(x - s * 0.85f, y - s * 0.1f, x, y - s * 0.9f)
                path.close()
                c.drawPath(path, fill)
            }
            Glyph.DROP -> {
                path.reset()
                path.moveTo(x, y - s * 0.9f)
                path.quadTo(x + s * 0.75f, y + s * 0.1f, x + s * 0.5f, y + s * 0.6f)
                path.quadTo(x, y + s * 0.95f, x - s * 0.5f, y + s * 0.6f)
                path.quadTo(x - s * 0.75f, y + s * 0.1f, x, y - s * 0.9f)
                path.close()
                c.drawPath(path, fill)
            }
            Glyph.LOTUS -> {
                r.set(x - s * 0.35f, y - s * 0.75f, x + s * 0.35f, y + s * 0.6f)
                c.drawOval(r, stroke)
                c.drawLine(x - s * 0.75f, y + s * 0.4f, x + s * 0.75f, y + s * 0.4f, stroke)
            }
            Glyph.TROPHY -> {
                c.drawRoundRect(x - s * 0.55f, y - s * 0.8f, x + s * 0.55f, y + s * 0.1f, s * 0.25f, s * 0.25f, stroke)
                c.drawLine(x, y + s * 0.1f, x, y + s * 0.65f, stroke)
                c.drawLine(x - s * 0.45f, y + s * 0.75f, x + s * 0.45f, y + s * 0.75f, stroke)
            }
            Glyph.HEART_PULSE -> {
                path.reset()
                path.moveTo(x - s * 0.85f, y)
                path.lineTo(x - s * 0.35f, y)
                path.lineTo(x - s * 0.1f, y - s * 0.65f)
                path.lineTo(x + s * 0.18f, y + s * 0.65f)
                path.lineTo(x + s * 0.42f, y)
                path.lineTo(x + s * 0.85f, y)
                c.drawPath(path, stroke)
            }
        }
    }

    private fun poly(c: Canvas, vararg p: Float) {
        path.reset()
        path.moveTo(p[0], p[1])
        var i = 2
        while (i < p.size) { path.lineTo(p[i], p[i + 1]); i += 2 }
        path.close()
        c.drawPath(path, fill)
    }

    private fun phone(c: Canvas, x: Float, y: Float, s: Float, rot: Float) {
        c.save()
        c.rotate(rot, x, y)
        val w = stroke.strokeWidth
        stroke.strokeWidth = s * 0.42f
        r.set(x - s * 0.72f, y - s * 0.72f, x + s * 0.72f, y + s * 0.72f)
        c.drawArc(r, 110f, 140f, false, stroke)
        stroke.strokeWidth = w
        for (a in listOf(110.0, 250.0)) {
            val rad = Math.toRadians(a)
            c.drawCircle(x + s * 0.72f * cos(rad).toFloat(), y + s * 0.72f * sin(rad).toFloat(), s * 0.3f, fill)
        }
        c.restore()
    }

    private fun bolt(c: Canvas, x: Float, y: Float, s: Float) {
        path.reset()
        path.moveTo(x + s * 0.2f, y - s); path.lineTo(x - s * 0.6f, y + s * 0.15f); path.lineTo(x - s * 0.05f, y + s * 0.15f)
        path.lineTo(x - s * 0.2f, y + s); path.lineTo(x + s * 0.6f, y - s * 0.15f); path.lineTo(x + s * 0.05f, y - s * 0.15f)
        path.close()
        c.drawPath(path, fill)
    }
}

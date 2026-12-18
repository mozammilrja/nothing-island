package dev.island

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import android.view.MotionEvent
import android.view.View
import android.view.animation.OvershootInterpolator
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Camera hole geometry in screen pixels (portrait). */
data class Geo(val cx: Float, val cy: Float, val r: Float, val screenW: Int)

enum class Mode { HIDDEN, IDLE, COMPACT, CHARGING, NOTIF, MEDIA }

@SuppressLint("ViewConstructor")
class IslandView(ctx: Context, val geo: Geo) : View(ctx) {

    interface Listener {
        /** Window must cover [screenRect]; [touchable] says whether it should take touches. */
        fun onWindowRect(screenRect: Rect, touchable: Boolean)
        fun onTap(mode: Mode, x: Float, y: Float)
        fun onSwipeUp(mode: Mode)
        fun onOutside(mode: Mode)
    }

    var listener: Listener? = null

    // Content shown in the island.
    var notif: NotifInfo? = null
    var media: MediaInfo? = null
    var batteryPct: Int = 0

    var mode = Mode.HIDDEN
        private set

    private val d = resources.displayMetrics.density
    private fun dp(v: Float) = v * d
    private val h0 = 2 * geo.r + dp(10f)
    private val top = geo.cy - h0 / 2

    private val cur = RectF(geo.cx, geo.cy, geo.cx, geo.cy)
    private var curRadius = 0f
    private var contentAlpha = 1f
    private val from = RectF()
    private var fromRadius = 0f
    private var anim: ValueAnimator? = null

    private val pill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }
    private val white = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val bold = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val gray = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF9A9A9A.toInt() }
    private val accent = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() }
    private val green = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF34C759.toInt(); typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val artPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val loc = IntArray(2)

    // ---------- geometry ----------

    private fun targetRect(m: Mode): RectF {
        val margin = dp(10f)
        val side = dp(64f)
        return when (m) {
            Mode.HIDDEN -> RectF(geo.cx, geo.cy, geo.cx, geo.cy)
            Mode.IDLE -> RectF(geo.cx - h0 / 2, top, geo.cx + h0 / 2, top + h0)
            Mode.COMPACT, Mode.CHARGING ->
                RectF(geo.cx - h0 / 2 - side, top, geo.cx + h0 / 2 + side, top + h0)
            Mode.NOTIF -> RectF(margin, top, geo.screenW - margin, top + h0 + dp(56f))
            Mode.MEDIA -> RectF(margin, top, geo.screenW - margin, top + h0 + dp(120f))
        }
    }

    private fun targetRadius(m: Mode, r: RectF) = when (m) {
        Mode.NOTIF, Mode.MEDIA -> dp(30f)
        else -> r.height() / 2
    }

    private fun touchable(m: Mode) = m != Mode.HIDDEN && m != Mode.IDLE

    private fun windowRectFor(r: RectF): Rect {
        val pad = dp(3f)
        return Rect(
            (r.left - pad).toInt(), 0,
            (r.right + pad).toInt() + 1, (r.bottom + pad).toInt() + 1,
        ).also { if (it.width() < 2) it.right = it.left + 2; if (it.height() < 2) it.bottom = 2 }
    }

    fun setMode(m: Mode, force: Boolean = false) {
        if (m == mode && !force) {
            invalidate(); return
        }
        val target = targetRect(m)
        val tRadius = targetRadius(m, target)
        mode = m
        anim?.cancel()
        from.set(cur); fromRadius = curRadius
        // Grow the window to cover start and end while animating.
        val union = RectF(from).apply { union(target) }
        listener?.onWindowRect(windowRectFor(union), touchable(m))
        anim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = if (m == Mode.HIDDEN) 220 else 420
            interpolator = OvershootInterpolator(if (m == Mode.HIDDEN) 0f else 1.1f)
            addUpdateListener {
                val t = it.animatedValue as Float
                cur.set(
                    lerp(from.left, target.left, t), lerp(from.top, target.top, t),
                    lerp(from.right, target.right, t), lerp(from.bottom, target.bottom, t),
                )
                curRadius = lerp(fromRadius, tRadius, t)
                contentAlpha = ((it.animatedFraction - 0.45f) / 0.55f).coerceIn(0f, 1f)
                invalidate()
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                var cancelled = false
                override fun onAnimationCancel(animation: android.animation.Animator) { cancelled = true }
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    if (cancelled) return
                    cur.set(target); curRadius = tRadius; contentAlpha = 1f
                    listener?.onWindowRect(windowRectFor(target), touchable(m))
                    invalidate()
                }
            })
            start()
        }
    }

    private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

    // ---------- drawing ----------

    override fun onDraw(canvas: Canvas) {
        if (cur.width() < 1f) return
        getLocationOnScreen(loc)
        canvas.save()
        canvas.translate(-loc[0].toFloat(), -loc[1].toFloat())
        val rad = min(curRadius, cur.height() / 2)
        canvas.drawRoundRect(cur, rad, rad, pill)
        if (contentAlpha > 0f) {
            val a = (contentAlpha * 255).toInt()
            when (mode) {
                Mode.COMPACT -> drawCompact(canvas, a)
                Mode.CHARGING -> drawCharging(canvas, a)
                Mode.NOTIF -> drawNotif(canvas, a)
                Mode.MEDIA -> drawMedia(canvas, a)
                else -> {}
            }
        }
        canvas.restore()
        val m = media
        if ((mode == Mode.COMPACT || mode == Mode.MEDIA) && m != null && m.playing) postInvalidateOnAnimation()
    }

    private fun setAlpha(a: Int, vararg ps: Paint) = ps.forEach { it.alpha = a }

    private fun drawCompact(c: Canvas, a: Int) {
        val m = media ?: return
        val size = h0 - dp(12f)
        val left = cur.left + dp(8f)
        drawArt(c, m.art, m.appIcon, RectF(left, geo.cy - size / 2, left + size, geo.cy + size / 2), size / 2, a)
        drawBars(c, cur.right - dp(14f) - dp(22f), geo.cy, dp(22f), dp(16f), m.playing, a)
    }

    private fun drawCharging(c: Canvas, a: Int) {
        val s = dp(9f)
        val x = cur.left + h0 / 2 + dp(4f)
        val y = geo.cy
        path.reset()
        path.moveTo(x + s * 0.2f, y - s)
        path.lineTo(x - s * 0.6f, y + s * 0.15f)
        path.lineTo(x - s * 0.05f, y + s * 0.15f)
        path.lineTo(x - s * 0.2f, y + s)
        path.lineTo(x + s * 0.6f, y - s * 0.15f)
        path.lineTo(x + s * 0.05f, y - s * 0.15f)
        path.close()
        green.alpha = a
        c.drawPath(path, green)
        green.textSize = dp(14f)
        val txt = "$batteryPct%"
        c.drawText(txt, cur.right - dp(16f) - green.measureText(txt), y + green.textSize * 0.35f, green)
    }

    private fun drawNotif(c: Canvas, a: Int) {
        val n = notif ?: return
        setAlpha(a, white, bold, gray)
        val iconSize = h0 - dp(14f)
        val ix = cur.left + dp(16f)
        n.icon?.let {
            it.setBounds(ix.toInt(), (geo.cy - iconSize / 2).toInt(), (ix + iconSize).toInt(), (geo.cy + iconSize / 2).toInt())
            it.alpha = a
            it.draw(c)
        }
        gray.textSize = dp(12f)
        val appX = ix + iconSize + dp(8f)
        val appMax = geo.cx - h0 / 2 - dp(10f) - appX
        if (appMax > 0) c.drawText(ell(n.appName, gray, appMax), appX, geo.cy + dp(4f), gray)
        val now = "now"
        c.drawText(now, cur.right - dp(20f) - gray.measureText(now), geo.cy + dp(4f), gray)
        val tx = cur.left + dp(20f)
        val w = cur.width() - dp(40f)
        bold.textSize = dp(15f)
        c.drawText(ell(n.title, bold, w), tx, top + h0 + dp(16f), bold)
        gray.textSize = dp(13.5f)
        c.drawText(ell(n.text, gray, w), tx, top + h0 + dp(38f), gray)
    }

    private fun drawMedia(c: Canvas, a: Int) {
        val m = media ?: return
        setAlpha(a, white, bold, gray, accent)
        gray.textSize = dp(12f)
        c.drawText(ell(m.appName, gray, geo.cx - h0 / 2 - cur.left - dp(30f)), cur.left + dp(22f), geo.cy + dp(4f), gray)
        drawBars(c, cur.right - dp(22f) - dp(22f), geo.cy, dp(22f), dp(16f), m.playing, a)

        val artSize = dp(58f)
        val art = RectF(cur.left + dp(18f), top + h0 + dp(4f), cur.left + dp(18f) + artSize, top + h0 + dp(4f) + artSize)
        drawArt(c, m.art, m.appIcon, art, dp(12f), a)
        val tx = art.right + dp(14f)
        val tw = cur.right - dp(20f) - tx
        bold.textSize = dp(16f)
        c.drawText(ell(m.title, bold, tw), tx, art.top + dp(24f), bold)
        gray.textSize = dp(13.5f)
        c.drawText(ell(m.artist, gray, tw), tx, art.top + dp(46f), gray)

        val cy = art.bottom + dp(32f)
        val s = dp(11f)
        drawPrev(c, controlX(0), cy, s)
        if (m.playing) drawPause(c, controlX(1), cy, s * 1.3f) else drawPlay(c, controlX(1), cy, s * 1.3f)
        drawNext(c, controlX(2), cy, s)
    }

    private fun controlX(i: Int) = cur.centerX() + (i - 1) * dp(80f)
    private fun controlsTop() = top + h0 + dp(62f)

    private fun drawPlay(c: Canvas, x: Float, y: Float, s: Float) {
        path.reset(); path.moveTo(x - s * 0.6f, y - s); path.lineTo(x + s, y); path.lineTo(x - s * 0.6f, y + s); path.close()
        c.drawPath(path, accent)
    }

    private fun drawPause(c: Canvas, x: Float, y: Float, s: Float) {
        val w = s * 0.42f
        c.drawRoundRect(x - s * 0.75f, y - s, x - s * 0.75f + w, y + s, dp(2f), dp(2f), accent)
        c.drawRoundRect(x + s * 0.75f - w, y - s, x + s * 0.75f, y + s, dp(2f), dp(2f), accent)
    }

    private fun drawNext(c: Canvas, x: Float, y: Float, s: Float) {
        path.reset(); path.moveTo(x - s, y - s); path.lineTo(x + s * 0.5f, y); path.lineTo(x - s, y + s); path.close()
        c.drawPath(path, accent)
        c.drawRect(x + s * 0.55f, y - s, x + s * 0.85f, y + s, accent)
    }

    private fun drawPrev(c: Canvas, x: Float, y: Float, s: Float) {
        path.reset(); path.moveTo(x + s, y - s); path.lineTo(x - s * 0.5f, y); path.lineTo(x + s, y + s); path.close()
        c.drawPath(path, accent)
        c.drawRect(x - s * 0.85f, y - s, x - s * 0.55f, y + s, accent)
    }

    private fun drawBars(c: Canvas, left: Float, cy: Float, w: Float, h: Float, playing: Boolean, a: Int) {
        accent.alpha = a
        val n = 4
        val bw = w / (n * 2 - 1)
        val t = System.nanoTime() / 1e9
        for (i in 0 until n) {
            val amp = if (playing) (0.3f + 0.7f * abs(sin(t * (5.0 + i * 1.7) + i * 1.3)).toFloat()) else 0.25f
            val bh = max(bw, h * amp)
            val x = left + i * bw * 2
            c.drawRoundRect(x, cy - bh / 2, x + bw, cy + bh / 2, bw / 2, bw / 2, accent)
        }
    }

    private fun drawArt(c: Canvas, bmp: Bitmap?, icon: android.graphics.drawable.Drawable?, r: RectF, radius: Float, a: Int) {
        if (bmp == null) {
            artPaint.shader = null; artPaint.color = 0xFF2C2C2E.toInt(); artPaint.alpha = a
            c.drawRoundRect(r, radius, radius, artPaint)
            icon?.let {
                val inset = (r.width() * 0.18f).toInt()
                it.setBounds(r.left.toInt() + inset, r.top.toInt() + inset, r.right.toInt() - inset, r.bottom.toInt() - inset)
                it.alpha = a
                it.draw(c)
            }
            return
        }
        val sh = BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        val scale = max(r.width() / bmp.width, r.height() / bmp.height)
        sh.setLocalMatrix(Matrix().apply {
            setScale(scale, scale)
            postTranslate(r.centerX() - bmp.width * scale / 2, r.centerY() - bmp.height * scale / 2)
        })
        artPaint.shader = sh; artPaint.alpha = a
        c.drawRoundRect(r, radius, radius, artPaint)
        artPaint.shader = null
    }

    private fun ell(s: String, p: TextPaint, w: Float): String =
        if (w <= 0) "" else TextUtils.ellipsize(s.replace('\n', ' '), p, w, TextUtils.TruncateAt.END).toString()

    // ---------- touch ----------

    private var downY = 0f

    /** Index of the media control under a screen point, or -1. */
    fun mediaControlAt(x: Float, y: Float): Int {
        if (mode != Mode.MEDIA || y < controlsTop()) return -1
        return (0..2).minByOrNull { abs(controlX(it) - x) }!!.takeIf { abs(controlX(it) - x) < dp(40f) } ?: -1
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_OUTSIDE -> listener?.onOutside(mode)
            MotionEvent.ACTION_DOWN -> downY = e.rawY
            MotionEvent.ACTION_UP -> {
                if (e.rawY - downY < -dp(18f)) listener?.onSwipeUp(mode)
                else if (cur.contains(e.rawX, e.rawY)) listener?.onTap(mode, e.rawX, e.rawY)
            }
        }
        return true
    }
}

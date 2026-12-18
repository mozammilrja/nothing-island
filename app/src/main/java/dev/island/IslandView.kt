package dev.island

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.TimeInterpolator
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
import android.graphics.drawable.Drawable
import android.media.AudioManager
import android.text.TextPaint
import android.text.TextUtils
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Camera hole geometry in screen pixels (portrait). */
data class Geo(val cx: Float, val cy: Float, val r: Float, val screenW: Int)

sealed interface Content {
    data object Hidden : Content
    data object Idle : Content
    data class Lock(val unlocked: Boolean) : Content
    data class MediaCompact(val m: MediaInfo) : Content
    data class MediaExpanded(val m: MediaInfo) : Content
    data class LiveCompact(val l: LiveInfo) : Content
    data class LiveExpanded(val l: LiveInfo) : Content
    data class Incoming(val l: LiveInfo) : Content
    data class Notif(val n: NotifInfo) : Content
    data class Battery(val pct: Int, val charging: Boolean) : Content
    data class Ringer(val mode: Int) : Content
    data class Bluetooth(val name: String, val battery: Int?) : Content
}

/** What the island shows: the main pill, plus an optional small bubble for a second activity. */
data class Scene(val main: Content, val bubble: Content? = null)

/** Damped spring, like the island's bouncy morph. */
private class Spring(private val zeta: Double, private val response: Double, val seconds: Double) : TimeInterpolator {
    override fun getInterpolation(f: Float): Float {
        val t = f * seconds
        val w0 = 2 * PI / response
        val wd = w0 * sqrt(1 - zeta * zeta)
        return (1 - exp(-zeta * w0 * t) * (cos(wd * t) + zeta * w0 / wd * sin(wd * t))).toFloat()
    }
}

@SuppressLint("ViewConstructor")
class IslandView(ctx: Context, val geo: Geo) : View(ctx) {

    interface Listener {
        fun onWindowRect(screenRect: Rect, touchable: Boolean)
        fun onTap(c: Content, zone: String)
        fun onLongPress(c: Content)
        fun onSwipeUp(c: Content)
        fun onOutside(c: Content)
    }

    var listener: Listener? = null

    var scene = Scene(Content.Hidden)
        private set

    private val d = resources.displayMetrics.density
    private fun dp(v: Float) = v * d
    private val h0 = 2 * geo.r + dp(12f)
    private val top = geo.cy - h0 / 2
    private val gap = dp(6f)

    // Animated geometry.
    private val cur = RectF(geo.cx, geo.cy, geo.cx, geo.cy)
    private var curRadius = 0f
    private val curBubble = RectF(geo.cx, geo.cy, geo.cx, geo.cy)
    private val from = RectF()
    private val fromBubble = RectF()
    private var fromRadius = 0f
    private var fade = 1f // 0..1 linear progress of the current transition
    private var prevContent: Content? = null
    private var anim: ValueAnimator? = null
    private var press = 1f
    private var pressAnim: ValueAnimator? = null

    // Paints.
    private val black = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    private val text = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val semibold = Typeface.create(Typeface.DEFAULT, 600, false)
    private val regular = Typeface.create(Typeface.DEFAULT, 400, false)
    private val mono = Typeface.create(Typeface.create("sans-serif", Typeface.NORMAL), 600, false)
    private val artPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val loc = IntArray(2)
    private val tmp = RectF()

    private val zones = mutableListOf<Pair<RectF, String>>()

    // ---------------- geometry ----------------

    private fun compact(side: Float) = RectF(geo.cx - h0 / 2 - side, top, geo.cx + h0 / 2 + side, top + h0)
    private fun expanded(extra: Float) = RectF(dp(10f), top, geo.screenW - dp(10f), top + h0 + dp(extra))

    private fun shapeOf(c: Content): RectF = when (c) {
        Content.Hidden -> RectF(geo.cx, geo.cy, geo.cx, geo.cy)
        Content.Idle -> compact(0f)
        is Content.Lock -> compact(dp(26f))
        is Content.MediaCompact, is Content.LiveCompact -> compact(dp(66f))
        is Content.Battery, is Content.Ringer -> compact(dp(88f))
        is Content.Bluetooth -> compact(dp(100f))
        is Content.Notif -> expanded(58f)
        is Content.MediaExpanded -> expanded(150f)
        is Content.LiveExpanded -> expanded(if (liveButtons(c.l).isNotEmpty()) 116f else 66f)
        is Content.Incoming -> expanded(76f)
    }

    private fun isExpanded(c: Content) =
        c is Content.Notif || c is Content.MediaExpanded || c is Content.LiveExpanded || c is Content.Incoming

    private fun radiusOf(c: Content, r: RectF) = if (isExpanded(c)) dp(36f) else r.height() / 2

    private fun targets(s: Scene): Pair<RectF, RectF> {
        val main = shapeOf(s.main)
        if (s.bubble == null || isExpanded(s.main) || s.main == Content.Hidden) {
            return main to RectF(main.right, geo.cy, main.right, geo.cy)
        }
        val shift = (h0 + gap) / 2
        main.offset(-shift, 0f)
        val b = RectF(main.right + gap, top, main.right + gap + h0, top + h0)
        return main to b
    }

    private fun touchable(s: Scene) = s.main != Content.Hidden && s.main != Content.Idle && s.main !is Content.Lock

    private fun windowRectFor(vararg rs: RectF): Rect {
        val u = RectF(rs[0]); rs.drop(1).forEach { if (it.width() > 0) u.union(it) }
        val pad = dp(4f)
        val r = Rect((u.left - pad).toInt(), 0, (u.right + pad).toInt() + 1, (u.bottom + pad).toInt() + 1)
        if (r.width() < 2) r.right = r.left + 2
        return r
    }

    fun setScene(s: Scene) {
        val old = scene
        scene = s
        val sameShape = old.main::class == s.main::class && (old.bubble == null) == (s.bubble == null) &&
            shapeOf(old.main) == shapeOf(s.main)
        if (sameShape && anim?.isRunning != true) {
            listener?.onWindowRect(windowRectFor(cur, curBubble), touchable(s))
            invalidate(); return
        }
        val (target, tBubble) = targets(s)
        val tRadius = radiusOf(s.main, target)
        anim?.cancel()
        prevContent = old.main
        from.set(cur); fromBubble.set(curBubble); fromRadius = curRadius
        listener?.onWindowRect(windowRectFor(from, target, fromBubble, tBubble), touchable(s))
        val growing = target.height() > from.height() + 1 || target.width() > from.width() + 1
        val spring = if (growing) Spring(0.72, 0.52, 0.9) else Spring(0.9, 0.42, 0.6)
        anim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = (spring.seconds * 1000).toLong()
            interpolator = spring
            addUpdateListener {
                val t = it.animatedValue as Float
                lerpRect(cur, from, target, t)
                lerpRect(curBubble, fromBubble, tBubble, t)
                curRadius = fromRadius + (tRadius - fromRadius) * t
                fade = it.animatedFraction
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                var cancelled = false
                override fun onAnimationCancel(animation: Animator) { cancelled = true }
                override fun onAnimationEnd(animation: Animator) {
                    if (cancelled) return
                    cur.set(target); curBubble.set(tBubble); curRadius = tRadius; fade = 1f; prevContent = null
                    listener?.onWindowRect(windowRectFor(target, tBubble), touchable(scene))
                    invalidate()
                }
            })
            start()
        }
    }

    private fun lerpRect(out: RectF, a: RectF, b: RectF, t: Float) = out.set(
        a.left + (b.left - a.left) * t, a.top + (b.top - a.top) * t,
        a.right + (b.right - a.right) * t, a.bottom + (b.bottom - a.bottom) * t,
    )

    // ---------------- drawing ----------------

    override fun onDraw(canvas: Canvas) {
        getLocationOnScreen(loc)
        canvas.save()
        canvas.translate(-loc[0].toFloat(), -loc[1].toFloat())
        zones.clear()
        if (press != 1f) canvas.scale(press, press, cur.centerX(), cur.centerY())

        if (cur.width() >= 1f) {
            val rad = min(curRadius, cur.height() / 2)
            canvas.drawRoundRect(cur, rad, rad, black)
            canvas.save()
            path.reset(); path.addRoundRect(cur, rad, rad, Path.Direction.CW)
            canvas.clipPath(path)
            val outA = (1f - fade / 0.25f).coerceIn(0f, 1f)
            val inA = ((fade - 0.3f) / 0.45f).coerceIn(0f, 1f)
            prevContent?.let { if (outA > 0f && it != scene.main) drawContent(canvas, it, (outA * 255).toInt(), false) }
            if (inA > 0f || prevContent == null) drawContent(canvas, scene.main, if (prevContent == null) 255 else (inA * 255).toInt(), true)
            canvas.restore()
        }
        if (curBubble.width() >= 2f) {
            val br = curBubble.height() / 2
            canvas.drawRoundRect(curBubble, br, br, black)
            scene.bubble?.let { drawBubble(canvas, it, (((fade - 0.3f) / 0.45f).coerceIn(0f, 1f) * 255).toInt()) }
            zones.add(RectF(curBubble) to "bubble")
        }
        canvas.restore()
        scheduleTick()
    }

    private fun scheduleTick() {
        val m = scene.main
        val b = scene.bubble
        val waving = (m is Content.MediaCompact && m.m.playing) || (m is Content.MediaExpanded && m.m.playing)
        when {
            waving -> postInvalidateOnAnimation()
            m is Content.LiveCompact || m is Content.LiveExpanded || m is Content.MediaExpanded ||
                b is Content.LiveCompact -> postInvalidateDelayed(250)
        }
    }

    private fun drawContent(c: Canvas, content: Content, a: Int, active: Boolean) {
        when (content) {
            is Content.Lock -> drawLockCompact(c, content.unlocked, a)
            is Content.MediaCompact -> drawMediaCompact(c, content.m, a)
            is Content.MediaExpanded -> drawMediaExpanded(c, content.m, a, active)
            is Content.LiveCompact -> drawLiveCompact(c, content.l, a)
            is Content.LiveExpanded -> drawLiveExpanded(c, content.l, a, active)
            is Content.Incoming -> drawIncoming(c, content.l, a, active)
            is Content.Notif -> drawNotif(c, content.n, a)
            is Content.Battery -> drawBattery(c, content, a)
            is Content.Ringer -> drawRinger(c, content.mode, a)
            is Content.Bluetooth -> drawBluetooth(c, content, a)
            else -> {}
        }
    }

    // ----- compact slots: left of camera / right of camera -----

    private fun leftSlotX() = cur.left + h0 / 2
    private fun rightSlotX() = cur.right - h0 / 2
    private val cy get() = geo.cy

    private fun txt(c: Canvas, s: String, x: Float, y: Float, size: Float, color: Int, a: Int, bold: Boolean = false, alignRight: Boolean = false, maxW: Float = 9999f) {
        text.textSize = dp(size)
        text.typeface = if (bold) semibold else regular
        text.color = color
        text.alpha = (Color.alpha(color) * a / 255)
        val str = if (maxW <= 0) return else TextUtils.ellipsize(s.replace('\n', ' '), text, maxW, TextUtils.TruncateAt.END).toString()
        val w = text.measureText(str)
        c.drawText(str, if (alignRight) x - w else x, y, text)
    }

    private fun drawMediaCompact(c: Canvas, m: MediaInfo, a: Int) {
        val s = h0 - dp(16f)
        val l = cur.left + dp(9f)
        drawArt(c, m.art, m.appIcon, RectF(l, cy - s / 2, l + s, cy + s / 2), dp(7f), a)
        drawWave(c, cur.right - dp(12f) - dp(24f), cy, dp(24f), dp(16f), m.playing, m.accent, a)
    }

    private fun liveColor(l: LiveInfo) = when (l.kind) {
        LiveKind.CALL_ONGOING, LiveKind.CALL_INCOMING -> GREEN
        LiveKind.TIMER -> ORANGE
        LiveKind.LIVE -> Color.WHITE
    }

    private fun liveRightText(l: LiveInfo): String? =
        l.timeMs()?.let { formatTime(it, roundUp = l.countDown) } ?: l.shortText

    private fun drawLiveGlyph(c: Canvas, l: LiveInfo, x: Float, y: Float, size: Float, a: Int) {
        when (l.kind) {
            LiveKind.CALL_ONGOING, LiveKind.CALL_INCOMING -> glyphPhone(c, x, y, size, GREEN, a)
            LiveKind.TIMER -> glyphTimer(c, x, y, size, ORANGE, a)
            LiveKind.LIVE -> drawIcon(c, l.icon, x, y, size, a)
        }
    }

    private fun drawLiveCompact(c: Canvas, l: LiveInfo, a: Int) {
        drawLiveGlyph(c, l, leftSlotX() - dp(6f), cy, h0 - dp(18f), a)
        val right = liveRightText(l)
        if (right != null) {
            txt(c, right, cur.right - dp(16f), cy + dp(5.5f), 15f, liveColor(l), a, bold = true, alignRight = true, maxW = dp(64f))
        } else if (l.progress != null) {
            ring(c, rightSlotX() + dp(4f), cy, h0 / 2 - dp(9f), l.progress, Color.WHITE, a)
        }
    }

    private fun drawLockCompact(c: Canvas, unlocked: Boolean, a: Int) {
        glyphLock(c, cur.left + dp(20f), cy, dp(14f), unlocked, a)
    }

    private fun drawBattery(c: Canvas, b: Content.Battery, a: Int) {
        val low = !b.charging
        val color = if (low) RED else if (b.pct <= 20) RED else GREEN
        txt(c, if (b.charging) "Charging" else "Low Battery", cur.left + dp(18f), cy + dp(5f), 14f, if (low) RED else Color.WHITE, a, bold = true, maxW = geo.cx - h0 / 2 - cur.left - dp(22f))
        val bw = dp(26f); val bh = dp(13f)
        val bx = cur.right - dp(16f) - bw
        glyphBattery(c, bx, cy, bw, bh, b.pct / 100f, color, b.charging, a)
        txt(c, "${b.pct}%", bx - dp(6f), cy + dp(5f), 14f, color, a, bold = true, alignRight = true)
    }

    private fun drawRinger(c: Canvas, mode: Int, a: Int) {
        val silent = mode != AudioManager.RINGER_MODE_NORMAL
        val x = cur.left + dp(10f) + (h0 - dp(18f)) / 2
        if (silent) {
            fill.color = ORANGE; fill.alpha = a
            c.drawCircle(x, cy, (h0 - dp(18f)) / 2, fill)
        }
        glyphBell(c, x, cy, dp(15f), if (silent) Color.WHITE else Color.WHITE, silent, a)
        val label = when (mode) {
            AudioManager.RINGER_MODE_SILENT -> "Silent"
            AudioManager.RINGER_MODE_VIBRATE -> "Vibrate"
            else -> "Ring"
        }
        txt(c, label, cur.right - dp(18f), cy + dp(5.5f), 15f, if (silent) ORANGE else Color.WHITE, a, bold = true, alignRight = true)
    }

    private fun drawBluetooth(c: Canvas, b: Content.Bluetooth, a: Int) {
        glyphHeadphones(c, cur.left + dp(22f), cy, dp(16f), a)
        txt(c, b.name, cur.left + dp(38f), cy + dp(5f), 13f, Color.WHITE, a, bold = true, maxW = geo.cx - h0 / 2 - cur.left - dp(42f))
        if (b.battery != null) {
            ring(c, cur.right - dp(26f), cy, dp(9f), b.battery / 100f, GREEN, a)
            txt(c, "${b.battery}%", cur.right - dp(42f), cy + dp(5f), 13f, GREEN, a, bold = true, alignRight = true)
        } else {
            txt(c, "Connected", cur.right - dp(16f), cy + dp(5f), 13f, GREEN, a, bold = true, alignRight = true)
        }
    }

    // ----- expanded -----

    private fun headerLeftMax(x: Float) = geo.cx - h0 / 2 - dp(10f) - x

    private fun drawNotif(c: Canvas, n: NotifInfo, a: Int) {
        val s = h0 - dp(16f)
        val ix = cur.left + dp(18f)
        drawIcon(c, n.icon, ix + s / 2, cy, s, a)
        txt(c, n.appName, ix + s + dp(8f), cy + dp(4.5f), 12.5f, GRAY, a, maxW = headerLeftMax(ix + s + dp(8f)))
        txt(c, "now", cur.right - dp(22f), cy + dp(4.5f), 12.5f, GRAY, a, alignRight = true)
        val tx = cur.left + dp(22f)
        val w = cur.width() - dp(44f)
        txt(c, n.title, tx, top + h0 + dp(16f), 15.5f, Color.WHITE, a, bold = true, maxW = w)
        txt(c, n.text, tx, top + h0 + dp(39f), 14f, GRAY, a, maxW = w)
        zones.add(RectF(cur) to "body")
    }

    private fun drawMediaExpanded(c: Canvas, m: MediaInfo, a: Int, active: Boolean) {
        txt(c, m.appName, cur.left + dp(24f), cy + dp(4.5f), 12.5f, GRAY, a, maxW = headerLeftMax(cur.left + dp(24f)))
        drawWave(c, cur.right - dp(24f) - dp(24f), cy, dp(24f), dp(16f), m.playing, m.accent, a)

        val artS = dp(60f)
        val art = RectF(cur.left + dp(20f), top + h0 + dp(2f), cur.left + dp(20f) + artS, top + h0 + dp(2f) + artS)
        drawArt(c, m.art, m.appIcon, art, dp(14f), a)
        val tx = art.right + dp(14f)
        val tw = cur.right - dp(22f) - tx
        txt(c, m.title, tx, art.top + dp(26f), 16.5f, Color.WHITE, a, bold = true, maxW = tw)
        txt(c, m.artist, tx, art.top + dp(48f), 14f, GRAY, a, maxW = tw)

        // Progress.
        val dur = m.durationMs
        val by = art.bottom + dp(20f)
        val bl = cur.left + dp(22f) + dp(44f)
        val br = cur.right - dp(22f) - dp(44f)
        if (dur > 0) {
            val pos = m.positionMs()
            val f = (pos.toFloat() / dur).coerceIn(0f, 1f)
            fill.color = 0x40FFFFFF; fill.alpha = 0x40 * a / 255
            c.drawRoundRect(bl, by - dp(3f), br, by + dp(3f), dp(3f), dp(3f), fill)
            fill.color = Color.WHITE; fill.alpha = a
            c.drawRoundRect(bl, by - dp(3f), bl + (br - bl) * f, by + dp(3f), dp(3f), dp(3f), fill)
            txt(c, formatTime(pos), cur.left + dp(22f), by + dp(4.5f), 11.5f, GRAY, a)
            txt(c, "-" + formatTime(dur - pos), cur.right - dp(22f), by + dp(4.5f), 11.5f, GRAY, a, alignRight = true)
        }

        val ccy = by + dp(36f)
        val s = dp(12f)
        val x0 = cur.centerX() - dp(84f); val x1 = cur.centerX(); val x2 = cur.centerX() + dp(84f)
        fill.color = Color.WHITE; fill.alpha = a
        glyphPrev(c, x0, ccy, s)
        if (m.playing) glyphPause(c, x1, ccy, s * 1.35f) else glyphPlay(c, x1, ccy, s * 1.35f)
        glyphNext(c, x2, ccy, s)
        if (active) {
            val hz = dp(32f)
            zones.add(RectF(x0 - hz, ccy - hz, x0 + hz, ccy + hz) to "prev")
            zones.add(RectF(x1 - hz, ccy - hz, x1 + hz, ccy + hz) to "play")
            zones.add(RectF(x2 - hz, ccy - hz, x2 + hz, ccy + hz) to "next")
            zones.add(RectF(cur) to "body")
        }
    }

    private fun liveButtons(l: LiveInfo): List<Pair<String, Int>> = when (l.kind) {
        LiveKind.CALL_ONGOING -> if (l.hangUp != null) listOf("End" to RED) else emptyList()
        else -> l.actions.filter { it.label.isNotBlank() && it.intent != null }.mapIndexed { i, b ->
            b.label to if (i == 0 && l.kind == LiveKind.TIMER) ORANGE_DIM else BUTTON
        }
    }

    private fun drawLiveExpanded(c: Canvas, l: LiveInfo, a: Int, active: Boolean) {
        val s = h0 - dp(16f)
        val ix = cur.left + dp(18f)
        drawIcon(c, l.icon, ix + s / 2, cy, s, a)
        txt(c, l.appName, ix + s + dp(8f), cy + dp(4.5f), 12.5f, GRAY, a, maxW = headerLeftMax(ix + s + dp(8f)))
        if (l.kind == LiveKind.CALL_ONGOING) glyphPhone(c, cur.right - dp(32f), cy, h0 - dp(20f), GREEN, a)
        else if (l.kind == LiveKind.TIMER) glyphTimer(c, cur.right - dp(32f), cy, h0 - dp(20f), ORANGE, a)

        val bodyY = top + h0
        val time = liveRightText(l)
        var tw = cur.width() - dp(44f)
        if (time != null) {
            txt(c, time, cur.right - dp(22f), bodyY + dp(30f), 30f, liveColor(l), a, bold = true, alignRight = true)
            text.textSize = dp(30f); text.typeface = semibold
            tw -= text.measureText(time) + dp(12f)
        } else if (l.progress != null) {
            ring(c, cur.right - dp(38f), bodyY + dp(20f), dp(14f), l.progress, Color.WHITE, a)
            tw -= dp(44f)
        }
        txt(c, l.title, cur.left + dp(22f), bodyY + dp(16f), 16f, Color.WHITE, a, bold = true, maxW = tw)
        txt(c, l.text, cur.left + dp(22f), bodyY + dp(38f), 13.5f, GRAY, a, maxW = tw)

        val buttons = liveButtons(l)
        if (buttons.isNotEmpty()) {
            val bt = bodyY + dp(58f)
            val bh = dp(42f)
            val left = cur.left + dp(18f)
            val w = (cur.width() - dp(36f) - dp(10f) * (buttons.size - 1)) / buttons.size
            buttons.forEachIndexed { i, (label, color) ->
                val r = RectF(left + i * (w + dp(10f)), bt, left + i * (w + dp(10f)) + w, bt + bh)
                fill.color = color; fill.alpha = Color.alpha(color) * a / 255
                c.drawRoundRect(r, bh / 2, bh / 2, fill)
                val tc = if (color == ORANGE_DIM) ORANGE else Color.WHITE
                text.textSize = dp(14.5f); text.typeface = semibold
                val lw = min(text.measureText(label), r.width() - dp(16f))
                txt(c, label, r.centerX() - lw / 2, r.centerY() + dp(5f), 14.5f, tc, a, bold = true, maxW = r.width() - dp(16f))
                if (active) zones.add(r to "action$i")
            }
        }
        if (active) zones.add(RectF(cur) to "body")
    }

    private fun drawIncoming(c: Canvas, l: LiveInfo, a: Int, active: Boolean) {
        txt(c, l.appName, cur.left + dp(24f), cy + dp(4.5f), 12.5f, GRAY, a, maxW = headerLeftMax(cur.left + dp(24f)))
        val bodyY = top + h0
        val av = dp(52f)
        val ax = cur.left + dp(18f)
        val acy = bodyY + dp(30f)
        fill.color = BUTTON; fill.alpha = a
        c.drawCircle(ax + av / 2, acy, av / 2, fill)
        drawIcon(c, l.icon, ax + av / 2, acy, av, a, circle = true)
        val btn = dp(50f)
        val accept = RectF(cur.right - dp(18f) - btn, acy - btn / 2, cur.right - dp(18f), acy + btn / 2)
        val decline = RectF(accept.left - dp(14f) - btn, accept.top, accept.left - dp(14f), accept.bottom)
        fill.color = RED; fill.alpha = a; c.drawOval(decline, fill)
        fill.color = GREEN; fill.alpha = a; c.drawOval(accept, fill)
        glyphPhone(c, decline.centerX(), decline.centerY(), dp(24f), Color.WHITE, a, hangUp = true)
        glyphPhone(c, accept.centerX(), accept.centerY(), dp(24f), Color.WHITE, a)
        val tx = ax + av + dp(12f)
        val tw = decline.left - dp(10f) - tx
        txt(c, l.title, tx, acy - dp(2f), 17f, Color.WHITE, a, bold = true, maxW = tw)
        txt(c, l.text.ifBlank { "Incoming call" }, tx, acy + dp(19f), 13.5f, GRAY, a, maxW = tw)
        if (active) {
            zones.add(RectF(decline).apply { inset(-dp(6f), -dp(6f)) } to "decline")
            zones.add(RectF(accept).apply { inset(-dp(6f), -dp(6f)) } to "accept")
            zones.add(RectF(cur) to "body")
        }
    }

    private fun drawBubble(c: Canvas, b: Content, a: Int) {
        val x = curBubble.centerX(); val y = curBubble.centerY()
        val s = curBubble.height() - dp(14f)
        when (b) {
            is Content.MediaCompact -> drawArt(c, b.m.art, b.m.appIcon, RectF(x - s / 2, y - s / 2, x + s / 2, y + s / 2), s / 2, a)
            is Content.LiveCompact -> when (b.l.kind) {
                LiveKind.TIMER -> {
                    val t = b.l.timeMs()
                    if (t != null && t < 60_000 * 60) {
                        ring(c, x, y, s / 2 - dp(1f), if (b.l.countDown) 1f - (t % 60_000) / 60_000f else (t % 60_000) / 60_000f, ORANGE, a)
                        glyphTimer(c, x, y, s * 0.6f, ORANGE, a)
                    } else glyphTimer(c, x, y, s * 0.8f, ORANGE, a)
                }
                else -> drawLiveGlyph(c, b.l, x, y, s * 0.85f, a)
            }
            else -> {}
        }
    }

    // ---------------- primitives ----------------

    private fun drawIcon(c: Canvas, dr: Drawable?, x: Float, y: Float, size: Float, a: Int, circle: Boolean = false) {
        dr ?: return
        c.save()
        if (circle) { path.reset(); path.addCircle(x, y, size / 2, Path.Direction.CW); c.clipPath(path) }
        dr.setBounds((x - size / 2).toInt(), (y - size / 2).toInt(), (x + size / 2).toInt(), (y + size / 2).toInt())
        dr.alpha = a
        dr.draw(c)
        c.restore()
    }

    private fun drawWave(c: Canvas, left: Float, y: Float, w: Float, h: Float, playing: Boolean, color: Int, a: Int) {
        fill.color = color; fill.alpha = a
        val n = 5
        val bw = w / (n * 2 - 1)
        val t = System.nanoTime() / 1e9
        for (i in 0 until n) {
            val amp = if (playing) (0.25f + 0.75f * abs(sin(t * (4.2 + i * 1.3) + i * 0.9) * cos(t * 1.7 + i)).toFloat()) else 0.18f
            val bh = max(bw, h * amp)
            val x = left + i * bw * 2
            c.drawRoundRect(x, y - bh / 2, x + bw, y + bh / 2, bw / 2, bw / 2, fill)
        }
    }

    private fun drawArt(c: Canvas, bmp: Bitmap?, icon: Drawable?, r: RectF, radius: Float, a: Int) {
        if (bmp == null) {
            fill.color = BUTTON; fill.alpha = a
            c.drawRoundRect(r, radius, radius, fill)
            icon?.let { drawIcon(c, it, r.centerX(), r.centerY(), r.width() * 0.62f, a) }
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

    private fun ring(c: Canvas, x: Float, y: Float, r: Float, f: Float, color: Int, a: Int) {
        stroke.strokeWidth = dp(3f)
        stroke.color = color; stroke.alpha = 0x40 * a / 255
        c.drawCircle(x, y, r, stroke)
        stroke.alpha = a
        tmp.set(x - r, y - r, x + r, y + r)
        c.drawArc(tmp, -90f, 360f * f.coerceIn(0f, 1f), false, stroke)
    }

    private fun glyphPlay(c: Canvas, x: Float, y: Float, s: Float) {
        path.reset(); path.moveTo(x - s * 0.6f, y - s); path.lineTo(x + s, y); path.lineTo(x - s * 0.6f, y + s); path.close()
        c.drawPath(path, fill)
    }

    private fun glyphPause(c: Canvas, x: Float, y: Float, s: Float) {
        val w = s * 0.42f
        c.drawRoundRect(x - s * 0.72f, y - s, x - s * 0.72f + w, y + s, dp(2f), dp(2f), fill)
        c.drawRoundRect(x + s * 0.72f - w, y - s, x + s * 0.72f, y + s, dp(2f), dp(2f), fill)
    }

    private fun glyphNext(c: Canvas, x: Float, y: Float, s: Float) {
        for (o in listOf(-s * 0.9f, 0f)) {
            path.reset(); path.moveTo(x + o - s * 0.4f, y - s * 0.8f); path.lineTo(x + o + s * 0.9f, y); path.lineTo(x + o - s * 0.4f, y + s * 0.8f); path.close()
            c.drawPath(path, fill)
        }
    }

    private fun glyphPrev(c: Canvas, x: Float, y: Float, s: Float) {
        for (o in listOf(s * 0.9f, 0f)) {
            path.reset(); path.moveTo(x + o + s * 0.4f, y - s * 0.8f); path.lineTo(x + o - s * 0.9f, y); path.lineTo(x + o + s * 0.4f, y + s * 0.8f); path.close()
            c.drawPath(path, fill)
        }
    }

    /** Telephone handset; rotated 135 degrees for hang-up. */
    private fun glyphPhone(c: Canvas, x: Float, y: Float, size: Float, color: Int, a: Int, hangUp: Boolean = false) {
        c.save()
        c.rotate(if (hangUp) 135f else 0f, x, y)
        val s = size / 2
        stroke.color = color; stroke.alpha = a; stroke.strokeWidth = s * 0.42f
        tmp.set(x - s * 0.75f, y - s * 0.75f, x + s * 0.75f, y + s * 0.75f)
        c.drawArc(tmp, 110f, 140f, false, stroke)
        fill.color = color; fill.alpha = a
        val ang1 = Math.toRadians(110.0); val ang2 = Math.toRadians(250.0)
        c.drawCircle(x + s * 0.75f * cos(ang1).toFloat(), y + s * 0.75f * sin(ang1).toFloat(), s * 0.32f, fill)
        c.drawCircle(x + s * 0.75f * cos(ang2).toFloat(), y + s * 0.75f * sin(ang2).toFloat(), s * 0.32f, fill)
        c.restore()
    }

    private fun glyphTimer(c: Canvas, x: Float, y: Float, size: Float, color: Int, a: Int) {
        val r = size * 0.4f
        stroke.color = color; stroke.alpha = a; stroke.strokeWidth = size * 0.11f
        c.drawCircle(x, y + size * 0.06f, r, stroke)
        c.drawLine(x, y + size * 0.06f, x, y + size * 0.06f - r * 0.6f, stroke)
        c.drawLine(x - r * 0.35f, y - r - size * 0.05f, x + r * 0.35f, y - r - size * 0.05f, stroke)
    }

    private fun glyphLock(c: Canvas, x: Float, y: Float, s: Float, open: Boolean, a: Int) {
        fill.color = Color.WHITE; fill.alpha = a
        val bw = s; val bh = s * 0.78f
        val body = RectF(x - bw / 2, y - bh * 0.1f, x + bw / 2, y + bh * 0.9f)
        c.drawRoundRect(body, s * 0.18f, s * 0.18f, fill)
        stroke.color = Color.WHITE; stroke.alpha = a; stroke.strokeWidth = s * 0.16f
        val sw = bw * 0.62f
        val sx = if (open) x + bw * 0.42f else x
        val sTop = body.top - s * 0.62f - (if (open) s * 0.12f else 0f)
        tmp.set(sx - sw / 2, sTop, sx + sw / 2, sTop + sw)
        c.drawArc(tmp, 180f, 180f, false, stroke)
        c.drawLine(sx + sw / 2, sTop + sw / 2, sx + sw / 2, body.top, stroke)
        if (!open) c.drawLine(sx - sw / 2, sTop + sw / 2, sx - sw / 2, body.top, stroke)
    }

    private fun glyphBell(c: Canvas, x: Float, y: Float, s: Float, color: Int, slash: Boolean, a: Int) {
        fill.color = color; fill.alpha = a
        path.reset()
        path.moveTo(x - s * 0.5f, y + s * 0.3f)
        path.quadTo(x - s * 0.42f, y - s * 0.55f, x, y - s * 0.55f)
        path.quadTo(x + s * 0.42f, y - s * 0.55f, x + s * 0.5f, y + s * 0.3f)
        path.close()
        c.drawPath(path, fill)
        c.drawCircle(x, y + s * 0.42f, s * 0.12f, fill)
        if (slash) {
            stroke.color = color; stroke.alpha = a; stroke.strokeWidth = s * 0.12f
            c.drawLine(x - s * 0.55f, y - s * 0.6f, x + s * 0.55f, y + s * 0.55f, stroke)
        }
    }

    private fun glyphHeadphones(c: Canvas, x: Float, y: Float, s: Float, a: Int) {
        stroke.color = Color.WHITE; stroke.alpha = a; stroke.strokeWidth = s * 0.13f
        tmp.set(x - s / 2, y - s / 2, x + s / 2, y + s / 2)
        c.drawArc(tmp, 180f, 180f, false, stroke)
        fill.color = Color.WHITE; fill.alpha = a
        c.drawRoundRect(x - s / 2 - s * 0.08f, y, x - s / 2 + s * 0.22f, y + s * 0.5f, s * 0.1f, s * 0.1f, fill)
        c.drawRoundRect(x + s / 2 - s * 0.22f, y, x + s / 2 + s * 0.08f, y + s * 0.5f, s * 0.1f, s * 0.1f, fill)
    }

    private fun glyphBattery(c: Canvas, left: Float, y: Float, w: Float, h: Float, f: Float, color: Int, bolt: Boolean, a: Int) {
        stroke.color = 0x99FFFFFF.toInt(); stroke.alpha = 0x99 * a / 255; stroke.strokeWidth = dp(1.3f)
        val body = RectF(left, y - h / 2, left + w - dp(3f), y + h / 2)
        c.drawRoundRect(body, dp(3.5f), dp(3.5f), stroke)
        fill.color = 0x99FFFFFF.toInt(); fill.alpha = 0x99 * a / 255
        c.drawRoundRect(body.right + dp(1f), y - h * 0.18f, body.right + dp(2.6f), y + h * 0.18f, dp(1f), dp(1f), fill)
        fill.color = color; fill.alpha = a
        val inner = RectF(body.left + dp(2f), body.top + dp(2f), body.left + dp(2f) + (body.width() - dp(4f)) * f.coerceIn(0.06f, 1f), body.bottom - dp(2f))
        c.drawRoundRect(inner, dp(2f), dp(2f), fill)
        if (bolt) {
            val s = h * 0.42f; val bx = body.centerX()
            path.reset()
            path.moveTo(bx + s * 0.2f, y - s); path.lineTo(bx - s * 0.6f, y + s * 0.15f); path.lineTo(bx - s * 0.05f, y + s * 0.15f)
            path.lineTo(bx - s * 0.2f, y + s); path.lineTo(bx + s * 0.6f, y - s * 0.15f); path.lineTo(bx + s * 0.05f, y - s * 0.15f); path.close()
            fill.color = Color.WHITE; fill.alpha = a
            c.drawPath(path, fill)
        }
    }

    // ---------------- touch ----------------

    private var downX = 0f
    private var downY = 0f
    private var longFired = false
    private val slop = ViewConfiguration.get(ctx).scaledTouchSlop
    private val longPress = Runnable {
        longFired = true
        animatePress(1f)
        listener?.onLongPress(scene.main)
    }

    private fun animatePress(to: Float) {
        pressAnim?.cancel()
        pressAnim = ValueAnimator.ofFloat(press, to).apply {
            duration = if (to < 1f) 120 else 380
            interpolator = if (to < 1f) null else Spring(0.6, 0.35, 0.38)
            addUpdateListener { press = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    private fun zoneAt(x: Float, y: Float): String? = zones.firstOrNull { it.first.contains(x, y) }?.second

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_OUTSIDE -> listener?.onOutside(scene.main)
            MotionEvent.ACTION_DOWN -> {
                downX = e.rawX; downY = e.rawY; longFired = false
                animatePress(if (isExpanded(scene.main)) 0.985f else 0.94f)
                postDelayed(longPress, ViewConfiguration.getLongPressTimeout().toLong())
            }
            MotionEvent.ACTION_MOVE -> if (hypot(e.rawX - downX, e.rawY - downY) > slop) removeCallbacks(longPress)
            MotionEvent.ACTION_CANCEL -> { removeCallbacks(longPress); animatePress(1f) }
            MotionEvent.ACTION_UP -> {
                removeCallbacks(longPress)
                animatePress(1f)
                if (longFired) return true
                val dy = e.rawY - downY
                if (dy < -dp(18f)) listener?.onSwipeUp(scene.main)
                else if (hypot(e.rawX - downX, dy) < slop * 2) {
                    val z = zoneAt(e.rawX, e.rawY)
                    when {
                        z == "bubble" -> scene.bubble?.let { listener?.onTap(it, "bubble") }
                        z != null -> listener?.onTap(scene.main, z)
                        cur.contains(e.rawX, e.rawY) -> listener?.onTap(scene.main, "body")
                    }
                }
            }
        }
        return true
    }

    companion object {
        const val GREEN = 0xFF30D158.toInt()
        const val ORANGE = 0xFFFF9F0A.toInt()
        const val ORANGE_DIM = 0x55FF9F0A
        const val RED = 0xFFFF453A.toInt()
        const val GRAY = 0xFF98989F.toInt()
        const val BUTTON = 0xFF2C2C2E.toInt()
    }
}

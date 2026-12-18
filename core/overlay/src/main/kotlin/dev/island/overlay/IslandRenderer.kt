package dev.island.overlay

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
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
import android.graphics.fonts.Font
import android.graphics.fonts.FontFamily
import android.os.SystemClock
import android.text.TextPaint
import android.text.TextUtils
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import dev.island.model.ActionStyle
import dev.island.model.ActivityType
import dev.island.model.Gesture
import dev.island.model.Glyph
import dev.island.model.IslandActivity
import dev.island.model.IslandMode
import dev.island.model.IslandUiState
import dev.island.model.WaveformStyle
import dev.island.model.formatDuration
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Draws the island for an [IslandUiState] and turns touches into [Gesture]s.
 * The view lives in a window that the host resizes to [Listener.onWindow]; all drawing is in screen coordinates.
 */
@SuppressLint("ViewConstructor")
class IslandRenderer(context: Context, private val images: ImageSource) : View(context) {

    interface Listener {
        /** The window must cover [screenRect]; it should only take touches when [touchable]. */
        fun onWindow(screenRect: Rect, touchable: Boolean)
        /** [target] is the activity under the finger; [zone] names a button ("action:<id>", "media:play", "stack:<id>", "bubble", "seek:0.42"...). */
        fun onGesture(gesture: Gesture, target: IslandActivity?, zone: String?)
    }

    var listener: Listener? = null
    var doubleTapEnabled = false

    /** Let the resting pill take taps (e.g. to reopen recent music). Set by the host. */
    var idleTouchable = false
        set(value) { if (field != value) { field = value; snapToTarget() } }

    /** True when hosted in a screen-sized overlay (coordinates are screen pixels); false when embedded in a layout. */
    var screenSpace = true
    private fun ex(e: MotionEvent) = if (screenSpace) e.rawX else e.x
    private fun ey(e: MotionEvent) = if (screenSpace) e.rawY else e.y

    var geometry: CutoutGeometry = CutoutGeometry(0f, 0f, 0f, 0, 0, false)
        set(value) { if (field != value) { field = value; snapToTarget() } }

    /**
     * Largest half-width (from the camera centre) a compact island may use without touching the status bar's clock or
     * icons. Measured by the host from the status bar window; unlimited when unknown.
     */
    var maxHalfWidth: Float = Float.MAX_VALUE
        set(value) { if (field != value) { field = value; snapToTarget() } }

    var config = RenderConfig()
        set(value) { if (field != value) { field = value; snapToTarget() } }

    var state = IslandUiState()
        private set

    private val d = resources.displayMetrics.density
    private fun dp(v: Float) = v * d * config.scale
    /**
     * One Apple point scaled to this screen: Apple's island is 126 x 37.33 pt on a 393 pt wide iPhone,
     * so sizes are expressed in those units and scaled to the phone's width (times the user's size setting).
     */
    private val pt get() = min(geometry.screenW, geometry.screenH).coerceAtLeast(1) / 393f * config.scale
    /** Island height: Apple's 37.33 pt, but never smaller than the camera hole plus a small rim. */
    private val h0 get() = max(37.33f * pt, 2 * geometry.r + dp(8f))
    private val top get() = if (state.landscape) dp(8f) else geometry.cy - h0 / 2
    private val cy get() = top + h0 / 2
    private val cx get() = if (state.landscape) geometry.screenW / 2f else geometry.cx

    // Animated geometry.
    private val cur = RectF()
    private val curBubble = RectF()
    private var curRadius = 0f
    private val from = RectF()
    private val fromBubble = RectF()
    private var fromRadius = 0f
    private var fade = 1f
    private var prevState: IslandUiState? = null
    private var anim: ValueAnimator? = null
    private var press = 1f
    private var pressAnim: ValueAnimator? = null

    // Paint.
    private val glyphs = Glyphs()
    private val black = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }
    private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = 0xFF3A3A3A.toInt() }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val text = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val artPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val regular = Typeface.create(Typeface.DEFAULT, 400, false)
    private val medium = Typeface.create(Typeface.DEFAULT, 600, false)
    private val dotFace: Typeface = runCatching {
        val font = Font.Builder(resources, dev.island.designsystem.R.font.doto)
            .setFontVariationSettings("'wght' 800, 'ROND' 100").build()
        Typeface.CustomFallbackBuilder(FontFamily.Builder(font).build()).build()
    }.getOrDefault(Typeface.MONOSPACE)
    private val path = Path()
    private val loc = IntArray(2)
    private val tmp = RectF()
    private val zones = ArrayList<Zone>()

    private class Zone(val rect: RectF, val id: String, val target: IslandActivity?)

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
    }

    // ---------------- public ----------------

    fun render(next: IslandUiState) {
        val old = state
        state = next
        contentDescription = describe(next)
        val (target, tBubble) = targets(next)
        val tRadius = radiusFor(next, target)
        val sameShape = cur == target && curBubble == tBubble && anim?.isRunning != true
        if (sameShape) {
            listener?.onWindow(windowRect(target, tBubble), touchable(next))
            invalidate()
            return
        }
        anim?.cancel()
        prevState = old
        from.set(cur); fromBubble.set(curBubble); fromRadius = curRadius
        listener?.onWindow(windowRect(from, target, fromBubble, tBubble), touchable(next))
        if (config.reducedMotion) {
            cur.set(target); curBubble.set(tBubble); curRadius = tRadius
            anim = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 160
                addUpdateListener { fade = it.animatedFraction; invalidate() }
                addListener(endListener(target, tBubble, tRadius))
                start()
            }
            return
        }
        val growing = target.height() > from.height() + 1 || target.width() > from.width() + 1
        val spring = Spring.of(config.bounciness, config.speed, growing)
        anim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = (spring.settleSeconds * 1000).toLong()
            interpolator = spring
            addUpdateListener {
                val t = it.animatedValue as Float
                lerp(cur, from, target, t)
                lerp(curBubble, fromBubble, tBubble, t)
                curRadius = fromRadius + (tRadius - fromRadius) * t
                fade = it.animatedFraction
                invalidate()
            }
            addListener(endListener(target, tBubble, tRadius))
            start()
        }
    }

    private fun endListener(target: RectF, tBubble: RectF, tRadius: Float) = object : AnimatorListenerAdapter() {
        private var cancelled = false
        override fun onAnimationCancel(animation: Animator) { cancelled = true }
        override fun onAnimationEnd(animation: Animator) {
            if (cancelled) return
            cur.set(target); curBubble.set(tBubble); curRadius = tRadius
            fade = 1f; prevState = null
            listener?.onWindow(windowRect(target, tBubble), touchable(state))
            invalidate()
        }
    }

    private fun snapToTarget() {
        anim?.cancel()
        val (t, b) = targets(state)
        cur.set(t); curBubble.set(b); curRadius = radiusFor(state, t); fade = 1f; prevState = null
        listener?.onWindow(windowRect(t, b), touchable(state))
        invalidate()
    }

    // ---------------- geometry ----------------

    private fun point() = RectF(cx, cy, cx, cy)

    /** Resting island: an Apple-proportioned capsule (about 3.4 : 1) centred on the camera, never just a ring. */
    private val pillSide get() = ((126f * pt - h0) / 2).coerceAtLeast(0f)
    private fun compact(side: Float, reserve: Float = 0f): RectF {
        // Stay clear of the status bar icons; [reserve] is room kept for a bubble beside the pill.
        val limit = if (state.landscape) Float.MAX_VALUE else maxHalfWidth - reserve
        val s = side.coerceAtMost((limit - h0 / 2).coerceAtLeast(0f))
        return RectF(cx - h0 / 2 - s, top, cx + h0 / 2 + s, top + h0)
    }
    private fun expanded(extra: Float): RectF {
        val m = config.expandedMarginDp * d
        val maxW = dp(420f)
        val w = min(geometry.screenW - 2 * m, maxW)
        return RectF(cx - w / 2, top, cx + w / 2, top + h0 + dp(extra))
    }

    private fun compactSide(a: IslandActivity?): Float = maxOf(pillSide, when (a?.type) {
        null -> 0f
        ActivityType.CHARGING, ActivityType.BATTERY, ActivityType.BLUETOOTH, ActivityType.SYSTEM,
        ActivityType.MISSED_CALL, ActivityType.AUTH, ActivityType.NAVIGATION -> (220f * pt - h0) / 2
        else -> (200f * pt - h0) / 2
    })

    private fun expandedExtra(s: IslandUiState): Float {
        if (s.showingStack) return 10f + 54f * min(s.stack.size, 5)
        val a = s.primary ?: return 0f
        val actions = if (config.showActions && a.actions.isNotEmpty()) 56f else 0f
        return when (a.type) {
            ActivityType.NOTIFICATION -> 60f + actions
            ActivityType.MEDIA -> if (config.showProgress) 152f else 118f
            ActivityType.INCOMING_CALL -> 78f
            ActivityType.ONGOING_CALL -> 64f + actions
            ActivityType.TIMER, ActivityType.STOPWATCH, ActivityType.TIMER_DONE, ActivityType.COUNTDOWN -> 70f + actions
            ActivityType.NAVIGATION -> 82f + actions
            else -> 62f + (if (a.progress != null) 14f else 0f) + actions
        }
    }

    private fun targets(s: IslandUiState): Pair<RectF, RectF> {
        val main: RectF = when (s.mode) {
            IslandMode.HIDDEN, IslandMode.SUSPENDED -> point()
            IslandMode.IDLE, IslandMode.ERROR, IslandMode.MINIMAL -> compact(pillSide)
            IslandMode.COMPACT, IslandMode.DUAL, IslandMode.MULTIPLE, IslandMode.CHARGING -> compact(compactSide(s.primary))
            IslandMode.EXPANDED, IslandMode.INTERACTIVE, IslandMode.NOTIFICATION ->
                if (s.expanded || s.showingStack) expanded(expandedExtra(s)) else compact(compactSide(s.primary))
        }
        val hasBubble = (s.mode == IslandMode.DUAL || s.mode == IslandMode.MULTIPLE) && s.secondary != null
        if (!hasBubble) return main to RectF(main.right, cy, main.right, cy)
        val gap = dp(6f)
        if (!s.expanded && !s.showingStack) {
            // Narrow the main pill so pill + bubble together still fit between the clock and the icons.
            val side = (main.width() - h0) / 2
            main.set(compact(side, reserve = (h0 + gap) / 2))
        }
        main.offset(-(h0 + gap) / 2, 0f)
        return main to RectF(main.right + gap, top, main.right + gap + h0, top + h0)
    }

    /** Expanded corners follow Apple's ~44 pt radius; compact shapes are full capsules. */
    private fun radiusFor(s: IslandUiState, r: RectF) = if (r.height() > h0 + 1) min(44f * pt, r.height() / 2) else r.height() / 2

    private fun touchable(s: IslandUiState) = when (s.mode) {
        IslandMode.HIDDEN, IslandMode.SUSPENDED -> false
        IslandMode.IDLE -> idleTouchable
        else -> true
    }

    private fun windowRect(vararg rs: RectF): Rect {
        val u = RectF(rs[0])
        rs.drop(1).forEach { if (it.width() > 0f) u.union(it) }
        val pad = dp(4f)
        val r = Rect((u.left - pad).toInt(), max(0, (u.top - pad).toInt()), (u.right + pad).toInt() + 1, (u.bottom + pad).toInt() + 1)
        if (r.width() < 2) r.right = r.left + 2
        if (r.height() < 2) r.bottom = r.top + 2
        return r
    }

    private fun lerp(out: RectF, a: RectF, b: RectF, t: Float) =
        out.set(a.left + (b.left - a.left) * t, a.top + (b.top - a.top) * t, a.right + (b.right - a.right) * t, a.bottom + (b.bottom - a.bottom) * t)

    // ---------------- drawing ----------------

    override fun onDraw(canvas: Canvas) {
        if (screenSpace) getLocationOnScreen(loc) else { loc[0] = 0; loc[1] = 0 }
        canvas.save()
        canvas.translate(-loc[0].toFloat(), -loc[1].toFloat())
        zones.clear()
        if (press != 1f) canvas.scale(press, press, cur.centerX(), cur.centerY())

        if (cur.width() >= 1f) {
            val rad = min(curRadius, cur.height() / 2)
            canvas.drawRoundRect(cur, rad, rad, black)
            if (config.outline) { outline.strokeWidth = d; canvas.drawRoundRect(cur, rad, rad, outline) }
            canvas.save()
            path.reset(); path.addRoundRect(cur, rad, rad, Path.Direction.CW)
            canvas.clipPath(path)
            val prev = prevState
            val outA = (1f - fade / 0.22f).coerceIn(0f, 1f)
            val inA = if (prev == null) 1f else ((fade - 0.28f) / 0.42f).coerceIn(0f, 1f)
            if (prev != null && outA > 0f && !sameContent(prev, state)) drawState(canvas, prev, (outA * 255).toInt(), false)
            if (inA > 0f) drawState(canvas, state, (inA * 255).toInt(), inA > 0.5f)
            canvas.restore()
        }
        if (curBubble.width() >= 2f) {
            val br = curBubble.height() / 2
            canvas.drawRoundRect(curBubble, br, br, black)
            if (config.outline) canvas.drawRoundRect(curBubble, br, br, outline)
            state.secondary?.let { drawBubble(canvas, it, (((fade - 0.3f) / 0.4f).coerceIn(0f, 1f) * 255).toInt()) }
            zones.add(Zone(RectF(curBubble), "bubble", state.secondary))
        }
        canvas.restore()
        scheduleFrame()
    }

    private fun sameContent(a: IslandUiState, b: IslandUiState) =
        a.mode == b.mode && a.primary?.id == b.primary?.id && a.expanded == b.expanded && a.showingStack == b.showingStack

    private fun scheduleFrame() {
        if (state.mode == IslandMode.HIDDEN || state.mode == IslandMode.SUSPENDED || !isShown) return
        val p = state.primary
        val animating = (p?.media?.playing == true && state.mode != IslandMode.IDLE) ||
            state.mode == IslandMode.CHARGING || p?.type == ActivityType.RECORDING ||
            p?.type == ActivityType.INCOMING_CALL || state.secondary?.media?.playing == true
        val ticking = p?.chrono != null || p?.media != null || state.secondary?.chrono != null || p?.type == ActivityType.TIMER_DONE
        when {
            animating && config.maxFps > 0 -> postInvalidateDelayed((1000L / config.maxFps).coerceAtLeast(8))
            animating -> postInvalidateOnAnimation()
            ticking -> postInvalidateDelayed(1000 - SystemClock.elapsedRealtime() % 1000 + 5)
        }
    }

    private fun drawState(c: Canvas, s: IslandUiState, a: Int, active: Boolean) {
        val p = s.primary
        when (s.mode) {
            IslandMode.IDLE -> if (s.locked) glyphs.draw(c, Glyph.LOCK, cur.left + dp(22f), cy, dp(15f), Color.WHITE, a)
            IslandMode.ERROR -> {
                glyphs.draw(c, Glyph.ERROR, cur.left + dp(22f), cy, dp(16f), RED, a)
                if (active) zones.add(Zone(RectF(cur), "error", null))
            }
            IslandMode.MINIMAL -> if (p != null) drawLeading(c, p, cur.left + dp(20f), dp(18f), a, s)
            IslandMode.COMPACT, IslandMode.DUAL, IslandMode.MULTIPLE, IslandMode.CHARGING -> if (p != null) drawCompact(c, p, s, a)
            IslandMode.EXPANDED, IslandMode.INTERACTIVE, IslandMode.NOTIFICATION -> when {
                s.showingStack -> drawStack(c, s, a, active)
                p != null && s.expanded -> drawExpanded(c, p, s, a, active)
                p != null -> drawCompact(c, p, s, a)
            }
            else -> {}
        }
        if (active && p != null) zones.add(Zone(RectF(cur), "body", p))
    }

    // ----- compact -----

    private fun accentOf(a: IslandActivity) = a.accent.toInt()

    private fun drawLeading(c: Canvas, a: IslandActivity, x: Float, size: Float, alpha: Int, s: IslandUiState) {
        val img = a.imageKey?.let { images.image(it) }
        when {
            a.type == ActivityType.MEDIA && config.showArt && !s.redact -> drawArt(c, img, a.iconKey, RectF(x - size / 2, cy - size / 2, x + size / 2, cy + size / 2), dp(7f), alpha)
            a.type == ActivityType.NAVIGATION && img != null -> drawArt(c, img, null, RectF(x - size / 2, cy - size / 2, x + size / 2, cy + size / 2), 0f, alpha, fit = true)
            a.type == ActivityType.RECORDING -> {
                val pulse = 0.6f + 0.4f * abs(sin(SystemClock.elapsedRealtime() / 450.0)).toFloat()
                fill.color = RED; fill.alpha = (alpha * pulse).toInt()
                c.drawCircle(x, cy, size * 0.32f, fill)
            }
            a.glyph != null -> glyphs.draw(c, a.glyph!!, x, cy, size, accentOf(a), alpha)
            else -> drawIcon(c, a.iconKey, x, cy, size, alpha)
        }
    }

    private fun drawCompact(c: Canvas, a: IslandActivity, s: IslandUiState, alpha: Int) {
        val leadX = cur.left + h0 / 2 + dp(2f)
        val rightX = cur.right - dp(16f)
        val glyphSize = h0 - dp(20f)
        when (a.type) {
            ActivityType.MEDIA -> {
                drawLeading(c, a, cur.left + dp(8f) + (h0 - dp(16f)) / 2, h0 - dp(16f), alpha, s)
                drawWave(c, rightX - dp(24f), cy, dp(24f), dp(16f), a.media?.playing == true, waveColor(a), alpha)
            }
            ActivityType.CHARGING, ActivityType.BATTERY -> {
                glyphs.draw(c, a.glyph ?: Glyph.BOLT, leadX - dp(4f), cy, glyphSize, accentOf(a), alpha)
                if (a.title.isNotBlank()) txt(c, a.title, leadX + dp(10f), cy + dp(5f), 13.5f, Color.WHITE, alpha, medium, maxW = cx - h0 / 2 - leadX - dp(14f))
                val pct = a.progress ?: 0f
                val dotsW = dp(30f)
                chargeDots(c, rightX - dotsW, cy, dotsW, pct, accentOf(a), alpha, s.mode == IslandMode.CHARGING)
                a.trailing?.let { txt(c, it, rightX - dotsW - dp(8f), cy + dp(5.5f), 15f, accentOf(a), alpha, dotFaceOr(), right = true) }
            }
            else -> {
                drawLeading(c, a, leadX - dp(4f), glyphSize, alpha, s)
                if (a.type in WIDE_LABEL && a.title.isNotBlank()) {
                    txt(c, safeTitle(a, s), leadX + dp(12f), cy + dp(5f), 13.5f, Color.WHITE, alpha, medium, maxW = cx - h0 / 2 - leadX - dp(16f))
                }
                val right = trailingText(a)
                if (right != null) {
                    txt(c, right, rightX, cy + dp(6f), 16f, accentOf(a), alpha, if (a.chrono != null) dotFaceOr() else medium, right = true, maxW = dp(86f))
                } else if (a.progress != null) {
                    ring(c, cur.right - h0 / 2 + dp(4f), cy, h0 / 2 - dp(10f), a.progress!!, accentOf(a), alpha)
                }
            }
        }
        if (s.mode == IslandMode.MULTIPLE && s.stack.size > 2) {
            // Small count badge where the pill meets the bubble.
            val n = "+${s.stack.size - 2}"
            text.textSize = dp(10f); text.typeface = medium
            val w = text.measureText(n) + dp(8f)
            tmp.set(cur.right - w - dp(2f), cur.top + dp(1f), cur.right - dp(2f), cur.top + dp(15f))
            fill.color = if (config.redAccent) RED else Color.WHITE; fill.alpha = alpha
            c.drawRoundRect(tmp, dp(7f), dp(7f), fill)
            txt(c, n, tmp.centerX() - (w - dp(8f)) / 2, tmp.bottom - dp(3.5f), 10f, if (config.redAccent) Color.WHITE else Color.BLACK, alpha, medium)
        }
    }

    private fun trailingText(a: IslandActivity): String? {
        a.chrono?.valueMs(SystemClock.elapsedRealtime())?.let { return formatDuration(it, roundUp = a.chrono!!.countDown) }
        return a.trailing
    }

    private fun dotFaceOr() = if (config.dotDigits) dotFace else medium

    private fun waveColor(a: IslandActivity): Int {
        val acc = accentOf(a)
        return if (acc == Color.WHITE && config.redAccent) Color.WHITE else acc
    }

    private fun drawBubble(c: Canvas, a: IslandActivity, alpha: Int) {
        val x = curBubble.centerX()
        val y = curBubble.centerY()
        val s = curBubble.height() - dp(14f)
        when {
            a.type == ActivityType.MEDIA -> {
                drawArt(c, a.imageKey?.let { images.image(it) }, a.iconKey, RectF(x - s / 2, y - s / 2, x + s / 2, y + s / 2), s / 2, alpha)
            }
            a.chrono != null -> {
                val p = a.chrono!!.progress(SystemClock.elapsedRealtime())
                    ?: ((a.chrono!!.valueMs(SystemClock.elapsedRealtime()) ?: 0) % 60_000) / 60_000f
                ring(c, x, y, s / 2 - dp(1f), p, accentOf(a), alpha)
                glyphs.draw(c, a.glyph ?: Glyph.TIMER, x, y, s * 0.5f, accentOf(a), alpha)
            }
            a.glyph != null -> glyphs.draw(c, a.glyph!!, x, y, s * 0.75f, accentOf(a), alpha)
            else -> drawIcon(c, a.iconKey, x, y, s * 0.85f, alpha)
        }
    }

    // ----- expanded -----

    private fun safeTitle(a: IslandActivity, s: IslandUiState) = if (s.redact && a.sensitive) a.appName.ifBlank { "New notification" } else a.title
    private fun safeSubtitle(a: IslandActivity, s: IslandUiState) = if (s.redact && a.sensitive) "Unlock to view" else a.subtitle

    private fun header(c: Canvas, a: IslandActivity, alpha: Int, right: String? = null) {
        val size = h0 - dp(18f)
        val ix = cur.left + dp(20f)
        if (a.iconKey != null) drawIcon(c, a.iconKey, ix + size / 2, cy, size, alpha)
        else if (a.glyph != null) glyphs.draw(c, a.glyph!!, ix + size / 2, cy, size * 0.8f, accentOf(a), alpha)
        val tx = ix + size + dp(8f)
        txt(c, a.appName, tx, cy + dp(4.5f), 12.5f, GRAY, alpha, regular, maxW = cx - h0 / 2 - dp(10f) - tx)
        if (right != null) txt(c, right, cur.right - dp(24f), cy + dp(4.5f), 12.5f, GRAY, alpha, regular, right = true, maxW = cur.right - cx - h0 / 2 - dp(30f))
    }

    private fun drawExpanded(c: Canvas, a: IslandActivity, s: IslandUiState, alpha: Int, active: Boolean) {
        when (a.type) {
            ActivityType.MEDIA -> drawMediaExpanded(c, a, s, alpha, active)
            ActivityType.INCOMING_CALL -> drawIncoming(c, a, s, alpha, active)
            ActivityType.NOTIFICATION -> {
                header(c, a, alpha, if (s.queued > 0) "+${s.queued} more" else "now")
                val tx = cur.left + dp(24f)
                val w = cur.width() - dp(48f)
                val title = if (a.count > 1) "${safeTitle(a, s)}  (${a.count})" else safeTitle(a, s)
                txt(c, title, tx, top + h0 + dp(16f), 15.5f, Color.WHITE, alpha, medium, maxW = w)
                txt(c, safeSubtitle(a, s), tx, top + h0 + dp(39f), 14f, GRAY, alpha, regular, maxW = w)
                actionsRow(c, a, s, top + h0 + dp(58f), alpha, active)
            }
            ActivityType.NAVIGATION -> {
                header(c, a, alpha, a.trailing)
                val img = a.imageKey?.let { images.image(it) }
                val sz = dp(52f)
                val ax = cur.left + dp(22f)
                val ay = top + h0 + dp(4f)
                if (img != null) drawArt(c, img, null, RectF(ax, ay, ax + sz, ay + sz), 0f, alpha, fit = true)
                else glyphs.draw(c, Glyph.NAV_ARROW, ax + sz / 2, ay + sz / 2, sz * 0.7f, Color.WHITE, alpha)
                val tx = ax + sz + dp(14f)
                val w = cur.right - dp(22f) - tx
                txt(c, a.title, tx, ay + dp(24f), 22f, Color.WHITE, alpha, dotFaceOr(), maxW = w)
                txt(c, a.subtitle, tx, ay + dp(46f), 14f, GRAY, alpha, regular, maxW = w)
                actionsRow(c, a, s, top + h0 + dp(80f), alpha, active)
            }
            else -> {
                val time = trailingText(a)
                val timeLike = a.chrono != null || a.type in TIME_TYPES
                header(c, a, alpha)
                val bodyY = top + h0
                var tw = cur.width() - dp(48f)
                if (time != null && timeLike) {
                    txt(c, time, cur.right - dp(24f), bodyY + dp(34f), 34f, accentOf(a), alpha, dotFaceOr(), right = true)
                    text.textSize = dp(34f); text.typeface = dotFaceOr()
                    tw -= text.measureText(time) + dp(12f)
                } else if (time != null) {
                    txt(c, time, cur.right - dp(24f), bodyY + dp(18f), 15f, accentOf(a), alpha, medium, right = true)
                    tw -= dp(70f)
                }
                txt(c, safeTitle(a, s), cur.left + dp(24f), bodyY + dp(18f), 16f, Color.WHITE, alpha, medium, maxW = tw)
                txt(c, safeSubtitle(a, s), cur.left + dp(24f), bodyY + dp(40f), 13.5f, GRAY, alpha, regular, maxW = tw)
                var y = bodyY + dp(58f)
                val prog = a.progress ?: a.chrono?.progress(SystemClock.elapsedRealtime())
                if (prog != null && !(timeLike && a.chrono?.totalMs == null)) {
                    bar(c, cur.left + dp(24f), cur.right - dp(24f), bodyY + dp(56f), prog, accentOf(a), alpha)
                    y += dp(10f)
                }
                actionsRow(c, a, s, y, alpha, active)
            }
        }
    }

    private fun actionsRow(c: Canvas, a: IslandActivity, s: IslandUiState, y: Float, alpha: Int, active: Boolean) {
        if (!config.showActions || a.actions.isEmpty() || (s.redact && a.sensitive)) return
        val list = a.actions.take(3)
        val h = dp(42f)
        val left = cur.left + dp(18f)
        val gap = dp(10f)
        val w = (cur.width() - dp(36f) - gap * (list.size - 1)) / list.size
        list.forEachIndexed { i, act ->
            val r = RectF(left + i * (w + gap), y, left + i * (w + gap) + w, y + h)
            val (bg, fg) = when (act.style) {
                ActionStyle.DESTRUCTIVE -> RED to Color.WHITE
                ActionStyle.ACCEPT -> GREEN to Color.WHITE
                ActionStyle.PRIMARY -> (if (accentOf(a) == Color.WHITE) Color.WHITE else (accentOf(a) and 0x00FFFFFF) or 0x55000000) to
                    (if (accentOf(a) == Color.WHITE) Color.BLACK else accentOf(a))
                ActionStyle.DEFAULT -> BUTTON to Color.WHITE
            }
            fill.color = bg; fill.alpha = Color.alpha(bg) * alpha / 255
            c.drawRoundRect(r, h / 2, h / 2, fill)
            if (act.glyph != null && act.label.isBlank()) {
                glyphs.draw(c, act.glyph!!, r.centerX(), r.centerY(), dp(18f), fg, alpha)
            } else {
                text.textSize = dp(14.5f); text.typeface = medium
                val maxW = r.width() - dp(18f)
                val label = TextUtils.ellipsize(act.label, text, maxW, TextUtils.TruncateAt.END).toString()
                txt(c, label, r.centerX() - text.measureText(label) / 2, r.centerY() + dp(5f), 14.5f, fg, alpha, medium)
            }
            if (active) zones.add(Zone(r, "action:${act.id}", a))
        }
    }

    private fun drawMediaExpanded(c: Canvas, a: IslandActivity, s: IslandUiState, alpha: Int, active: Boolean) {
        val m = a.media ?: return
        header(c, a.copy(iconKey = null, glyph = null), alpha)
        drawWave(c, cur.right - dp(24f) - dp(24f), cy, dp(24f), dp(16f), m.playing, waveColor(a), alpha)
        val artS = dp(60f)
        val art = RectF(cur.left + dp(20f), top + h0 + dp(2f), cur.left + dp(20f) + artS, top + h0 + dp(2f) + artS)
        if (config.showArt) drawArt(c, a.imageKey?.let { images.image(it) }, a.iconKey, art, dp(14f), alpha)
        val tx = if (config.showArt) art.right + dp(14f) else cur.left + dp(24f)
        val tw = cur.right - dp(22f) - tx
        txt(c, a.title, tx, art.top + dp(26f), 16.5f, Color.WHITE, alpha, medium, maxW = tw)
        txt(c, a.subtitle, tx, art.top + dp(48f), 14f, GRAY, alpha, regular, maxW = tw)
        var y = art.bottom + dp(18f)
        if (config.showProgress && m.durationMs > 0) {
            val pos = m.positionNow(SystemClock.elapsedRealtime())
            val bl = cur.left + dp(24f) + dp(42f)
            val br = cur.right - dp(24f) - dp(48f)
            bar(c, bl, br, y, pos.toFloat() / m.durationMs, Color.WHITE, alpha)
            txt(c, formatDuration(pos), cur.left + dp(24f), y + dp(4.5f), 11.5f, GRAY, alpha, regular)
            txt(c, "-" + formatDuration(m.durationMs - pos), cur.right - dp(24f), y + dp(4.5f), 11.5f, GRAY, alpha, regular, right = true)
            if (active && m.canSeek) zones.add(Zone(RectF(bl, y - dp(14f), br, y + dp(14f)), "seek", a))
            y += dp(34f)
        } else y += dp(18f)
        val x0 = cur.centerX() - dp(86f); val x1 = cur.centerX(); val x2 = cur.centerX() + dp(86f)
        val g = dp(24f)
        glyphs.draw(c, Glyph.PREV, x0, y, g, if (m.canSkipPrev) Color.WHITE else GRAY, alpha)
        glyphs.draw(c, if (m.playing) Glyph.PAUSE else Glyph.PLAY, x1, y, g * 1.2f, Color.WHITE, alpha)
        glyphs.draw(c, Glyph.NEXT, x2, y, g, if (m.canSkipNext) Color.WHITE else GRAY, alpha)
        if (active) {
            val hz = dp(30f)
            zones.add(Zone(RectF(x0 - hz, y - hz, x0 + hz, y + hz), "media:prev", a))
            zones.add(Zone(RectF(x1 - hz, y - hz, x1 + hz, y + hz), "media:play", a))
            zones.add(Zone(RectF(x2 - hz, y - hz, x2 + hz, y + hz), "media:next", a))
        }
    }

    private fun drawIncoming(c: Canvas, a: IslandActivity, s: IslandUiState, alpha: Int, active: Boolean) {
        header(c, a.copy(iconKey = null, glyph = null), alpha, "Incoming call")
        val av = dp(52f)
        val ax = cur.left + dp(20f)
        val ay = top + h0 + dp(30f)
        fill.color = BUTTON; fill.alpha = alpha
        c.drawCircle(ax + av / 2, ay, av / 2, fill)
        val img = a.imageKey?.let { images.image(it) }
        if (img != null) drawArt(c, img, null, RectF(ax, ay - av / 2, ax + av, ay + av / 2), av / 2, alpha)
        else if (a.iconKey != null) drawIcon(c, a.iconKey, ax + av / 2, ay, av * 0.6f, alpha)
        else glyphs.draw(c, Glyph.PHONE, ax + av / 2, ay, av * 0.45f, Color.WHITE, alpha)
        // Ringing ripple.
        val t = (SystemClock.elapsedRealtime() % 1400) / 1400f
        stroke.color = GREEN; stroke.alpha = ((1 - t) * 120 * alpha / 255).toInt(); stroke.strokeWidth = dp(2f)
        c.drawCircle(ax + av / 2, ay, av / 2 + dp(10f) * t, stroke)

        val btn = dp(50f)
        val accept = RectF(cur.right - dp(20f) - btn, ay - btn / 2, cur.right - dp(20f), ay + btn / 2)
        val decline = RectF(accept.left - dp(14f) - btn, accept.top, accept.left - dp(14f), accept.bottom)
        val hasAccept = a.actions.any { it.style == ActionStyle.ACCEPT }
        val hasDecline = a.actions.any { it.style == ActionStyle.DESTRUCTIVE }
        if (hasDecline) { fill.color = RED; fill.alpha = alpha; c.drawOval(decline, fill); glyphs.draw(c, Glyph.PHONE_END, decline.centerX(), decline.centerY(), dp(24f), Color.WHITE, alpha) }
        if (hasAccept) { fill.color = GREEN; fill.alpha = alpha; c.drawOval(accept, fill); glyphs.draw(c, Glyph.PHONE, accept.centerX(), accept.centerY(), dp(24f), Color.WHITE, alpha) }
        val tx = ax + av + dp(12f)
        val tw = (if (hasDecline) decline.left else if (hasAccept) accept.left else cur.right - dp(20f)) - dp(10f) - tx
        txt(c, safeTitle(a, s), tx, ay - dp(2f), 17f, Color.WHITE, alpha, medium, maxW = tw)
        txt(c, a.subtitle.ifBlank { a.appName }, tx, ay + dp(19f), 13.5f, GRAY, alpha, regular, maxW = tw)
        if (active) {
            a.actions.firstOrNull { it.style == ActionStyle.DESTRUCTIVE }?.let { zones.add(Zone(RectF(decline).apply { inset(-dp(6f), -dp(6f)) }, "action:${it.id}", a)) }
            a.actions.firstOrNull { it.style == ActionStyle.ACCEPT }?.let { zones.add(Zone(RectF(accept).apply { inset(-dp(6f), -dp(6f)) }, "action:${it.id}", a)) }
        }
    }

    private fun drawStack(c: Canvas, s: IslandUiState, alpha: Int, active: Boolean) {
        txt(c, "${s.stack.size} activities", cur.left + dp(24f), cy + dp(4.5f), 12.5f, GRAY, alpha, regular)
        var y = top + h0 + dp(4f)
        for (a in s.stack.take(5)) {
            val row = RectF(cur.left + dp(14f), y, cur.right - dp(14f), y + dp(48f))
            fill.color = BUTTON; fill.alpha = alpha
            c.drawRoundRect(row, dp(18f), dp(18f), fill)
            val gx = row.left + dp(26f)
            val ry = row.centerY()
            val saveCy = ry
            if (a.glyph != null) glyphs.draw(c, a.glyph!!, gx, saveCy, dp(20f), accentOf(a), alpha) else drawIcon(c, a.iconKey, gx, saveCy, dp(24f), alpha)
            txt(c, safeTitle(a, s), gx + dp(22f), ry + dp(5f), 14.5f, Color.WHITE, alpha, medium, maxW = row.width() - dp(140f))
            trailingText(a)?.let { txt(c, it, row.right - dp(16f), ry + dp(5.5f), 15f, accentOf(a), alpha, if (a.chrono != null) dotFaceOr() else medium, right = true, maxW = dp(80f)) }
            if (active) zones.add(Zone(row, "stack:${a.id}", a))
            y += dp(54f)
        }
    }

    // ---------------- primitives ----------------

    private fun txt(
        c: Canvas, s: String, x: Float, y: Float, sizeDp: Float, color: Int, alpha: Int, face: Typeface,
        right: Boolean = false, maxW: Float = 99999f,
    ) {
        if (s.isEmpty() || maxW <= 0f) return
        text.textSize = dp(sizeDp)
        text.typeface = face
        text.color = color
        text.alpha = Color.alpha(color) * alpha / 255
        val str = TextUtils.ellipsize(s.replace('\n', ' '), text, maxW, TextUtils.TruncateAt.END).toString()
        c.drawText(str, if (right) x - text.measureText(str) else x, y, text)
    }

    private fun drawIcon(c: Canvas, key: String?, x: Float, y: Float, size: Float, alpha: Int) {
        val dr: Drawable = key?.let { images.icon(it) } ?: return
        dr.setBounds((x - size / 2).toInt(), (y - size / 2).toInt(), (x + size / 2).toInt(), (y + size / 2).toInt())
        dr.alpha = alpha
        dr.draw(c)
    }

    private fun drawArt(c: Canvas, bmp: Bitmap?, iconKey: String?, r: RectF, radius: Float, alpha: Int, fit: Boolean = false) {
        if (bmp == null || bmp.isRecycled) {
            fill.color = BUTTON; fill.alpha = alpha
            c.drawRoundRect(r, radius, radius, fill)
            drawIcon(c, iconKey, r.centerX(), r.centerY(), r.width() * 0.62f, alpha)
            return
        }
        val sh = BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        val scale = if (fit) min(r.width() / bmp.width, r.height() / bmp.height) else max(r.width() / bmp.width, r.height() / bmp.height)
        sh.setLocalMatrix(Matrix().apply {
            setScale(scale, scale)
            postTranslate(r.centerX() - bmp.width * scale / 2, r.centerY() - bmp.height * scale / 2)
        })
        artPaint.shader = sh; artPaint.alpha = alpha
        if (fit) {
            val w = bmp.width * scale; val h = bmp.height * scale
            c.drawRect(r.centerX() - w / 2, r.centerY() - h / 2, r.centerX() + w / 2, r.centerY() + h / 2, artPaint)
        } else c.drawRoundRect(r, radius, radius, artPaint)
        artPaint.shader = null
    }

    /** Dot-matrix waveform (or bars). Decorative: driven by time, not by audio, so no microphone is needed. */
    private fun drawWave(c: Canvas, left: Float, y: Float, w: Float, h: Float, playing: Boolean, color: Int, alpha: Int) {
        val t = SystemClock.elapsedRealtime() / 1000.0
        val cols = 5
        fill.color = color
        if (config.waveform == WaveformStyle.BARS) {
            val bw = w / (cols * 2 - 1)
            for (i in 0 until cols) {
                val amp = if (playing) (0.25f + 0.75f * abs(sin(t * (4.2 + i * 1.3) + i * 0.9) * cos(t * 1.7 + i)).toFloat()) else 0.18f
                val bh = max(bw, h * amp)
                val x = left + i * bw * 2
                fill.alpha = alpha
                c.drawRoundRect(x, y - bh / 2, x + bw, y + bh / 2, bw / 2, bw / 2, fill)
            }
            return
        }
        val rows = 5
        val step = w / (cols - 1)
        val dot = min(step, h / (rows - 1)) * 0.34f
        for (i in 0 until cols) {
            val level = if (playing) (1 + (abs(sin(t * (3.6 + i * 1.1) + i * 1.3) * cos(t * 1.4 + i * 0.7)) * (rows - 1)).toInt()) else 1
            for (j in 0 until rows) {
                val dist = abs(j - (rows - 1) / 2)
                val lit = dist * 2 < level
                fill.alpha = if (lit) alpha else alpha / 6
                c.drawCircle(left + i * step, y + (j - (rows - 1) / 2) * (h / (rows - 1)), dot, fill)
            }
        }
    }

    /** Five battery dots: filled up to [pct], with the next one pulsing while charging. */
    private fun chargeDots(c: Canvas, left: Float, y: Float, w: Float, pct: Float, color: Int, alpha: Int, animate: Boolean) {
        val n = 5
        val step = w / (n - 1)
        val r = dp(2.6f)
        val lit = (pct * n).toInt().coerceIn(0, n)
        val pulse = if (animate) (0.3f + 0.7f * abs(sin(SystemClock.elapsedRealtime() / 380.0)).toFloat()) else 0.2f
        for (i in 0 until n) {
            fill.color = color
            fill.alpha = when {
                i < lit -> alpha
                i == lit -> (alpha * pulse).toInt()
                else -> alpha / 6
            }
            c.drawCircle(left + i * step, y, r, fill)
        }
    }

    private fun ring(c: Canvas, x: Float, y: Float, r: Float, f: Float, color: Int, alpha: Int) {
        stroke.strokeWidth = dp(3f)
        stroke.color = color; stroke.alpha = 0x40 * alpha / 255
        c.drawCircle(x, y, r, stroke)
        stroke.alpha = alpha
        tmp.set(x - r, y - r, x + r, y + r)
        c.drawArc(tmp, -90f, 360f * f.coerceIn(0f, 1f), false, stroke)
    }

    private fun bar(c: Canvas, l: Float, r: Float, y: Float, f: Float, color: Int, alpha: Int) {
        val h = dp(3f)
        fill.color = color; fill.alpha = 0x40 * alpha / 255
        c.drawRoundRect(l, y - h, r, y + h, h, h, fill)
        fill.alpha = alpha
        c.drawRoundRect(l, y - h, l + (r - l) * f.coerceIn(0f, 1f), y + h, h, h, fill)
    }

    // ---------------- touch ----------------

    private var downX = 0f
    private var downY = 0f
    private var downZone: Zone? = null
    private var longFired = false
    private var lastTapAt = 0L
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private val pendingTap = Runnable { downZone.let { z -> emit(Gesture.TAP, z) } }
    private val longPress = Runnable {
        longFired = true
        animatePress(1f)
        emit(Gesture.LONG_PRESS, downZone)
    }

    private fun emit(g: Gesture, z: Zone?) {
        val target = z?.target ?: state.primary
        listener?.onGesture(g, target, z?.id)
    }

    private fun zoneAt(x: Float, y: Float): Zone? =
        zones.firstOrNull { it.id != "body" && it.rect.contains(x, y) } ?: zones.firstOrNull { it.id == "body" && it.rect.contains(x, y) }

    private fun animatePress(to: Float) {
        pressAnim?.cancel()
        if (config.reducedMotion) { press = 1f; invalidate(); return }
        pressAnim = ValueAnimator.ofFloat(press, to).apply {
            duration = if (to < 1f) 110 else 360
            interpolator = if (to < 1f) null else Spring(0.55, 0.32)
            addUpdateListener { press = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_OUTSIDE -> listener?.onGesture(Gesture.SWIPE_UP, null, "outside")
            MotionEvent.ACTION_DOWN -> {
                downX = ex(e); downY = ey(e); longFired = false
                downZone = zoneAt(ex(e), ey(e))
                animatePress(if (state.expanded) 0.985f else 0.94f)
                postDelayed(longPress, ViewConfiguration.getLongPressTimeout().toLong())
            }
            MotionEvent.ACTION_MOVE -> if (hypot(ex(e) - downX, ey(e) - downY) > slop) removeCallbacks(longPress)
            MotionEvent.ACTION_CANCEL -> { removeCallbacks(longPress); animatePress(1f) }
            MotionEvent.ACTION_UP -> {
                removeCallbacks(longPress)
                animatePress(1f)
                if (longFired) return true
                val dx = ex(e) - downX
                val dy = ey(e) - downY
                // Generous swipe distance so a slightly moving tap is never mistaken for a swipe.
                val swipe = dp(32f)
                when {
                    abs(dx) > swipe && abs(dx) > abs(dy) -> emit(if (dx < 0) Gesture.SWIPE_LEFT else Gesture.SWIPE_RIGHT, downZone)
                    abs(dy) > swipe -> emit(if (dy < 0) Gesture.SWIPE_UP else Gesture.SWIPE_DOWN, downZone)
                    // Everything that is not a swipe is a tap: no dead zone between "tap" and "swipe".
                    else -> {
                        val z = downZone
                        if (z?.id == "seek") {
                            val f = ((ex(e) - z.rect.left) / z.rect.width()).coerceIn(0f, 1f)
                            listener?.onGesture(Gesture.TAP, z.target, "seek:$f")
                            return true
                        }
                        // Buttons react at once; double-tap only applies to the pill itself.
                        val isButton = z != null && z.id != "body"
                        if (!doubleTapEnabled || isButton) {
                            emit(Gesture.TAP, z)
                        } else {
                            val now = SystemClock.uptimeMillis()
                            if (now - lastTapAt < ViewConfiguration.getDoubleTapTimeout()) {
                                removeCallbacks(pendingTap); lastTapAt = 0
                                emit(Gesture.DOUBLE_TAP, z)
                            } else {
                                lastTapAt = now
                                postDelayed(pendingTap, ViewConfiguration.getDoubleTapTimeout().toLong())
                            }
                        }
                    }
                }
            }
        }
        return true
    }

    private fun describe(s: IslandUiState): String {
        val p = s.primary ?: return when (s.mode) {
            IslandMode.IDLE -> if (s.locked) "Island, locked" else "Island"
            IslandMode.ERROR -> "Island needs attention"
            else -> ""
        }
        val title = if (s.redact && p.sensitive) p.appName else p.title
        return listOfNotNull(p.appName.takeIf { it.isNotBlank() }, title, trailingText(p)).joinToString(", ")
    }

    companion object {
        const val GREEN = 0xFF34C759.toInt()
        const val RED = 0xFFD71921.toInt()
        const val GRAY = 0xFF98989F.toInt()
        const val BUTTON = 0xFF2C2C2E.toInt()
        private val TIME_TYPES = setOf(ActivityType.TIMER, ActivityType.STOPWATCH, ActivityType.TIMER_DONE, ActivityType.COUNTDOWN, ActivityType.ONGOING_CALL, ActivityType.RECORDING)
        private val WIDE_LABEL = setOf(ActivityType.SYSTEM, ActivityType.BLUETOOTH, ActivityType.MISSED_CALL, ActivityType.AUTH)
    }
}

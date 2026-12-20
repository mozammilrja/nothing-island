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
import android.os.SystemClock
import android.text.TextPaint
import android.text.TextUtils
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityNodeProvider
import dev.island.model.AccessoryStyle
import dev.island.model.ActionStyle
import dev.island.model.ActivityAction
import dev.island.model.ActivityType
import dev.island.model.Gesture
import dev.island.model.Glyph
import dev.island.model.HideReason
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
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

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

    /**
     * Room left of the camera (usually more than on the right, where the status icons are). A split island grows
     * to the left only, so its main pill can be wider than [maxHalfWidth] allows. Defaults to [maxHalfWidth].
     */
    var maxLeftWidth: Float = Float.NaN
    /** Radius of the screen's top corners in px (Display.getRoundedCorner); 0 = square corners / unknown. */
    var screenCornerRadius: Float = 0f
        set(value) { if (field != value) { field = value; snapToTarget() } }
    private val leftLimit get() = if (state.landscape) Float.MAX_VALUE else if (maxLeftWidth.isNaN()) maxHalfWidth else maxLeftWidth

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
    /**
     * Island height and position. The pill is always centred on the camera (so the lens sits in the middle, not at an
     * edge) and floats below the top of the screen like Apple's. Apple's height is 37.33 pt; when the camera is too
     * close to the top for that, the pill gets a little thinner to keep a [MIN_TOP_GAP] gap, but always keeps a rim
     * around the lens.
     */
    private val h0 get(): Float {
        val apple = 37.33f * pt
        if (state.landscape) return min(apple, dp(36f))
        if (geometry.cy <= 0f) return max(apple, 2 * geometry.r + dp(8f))
        val withGap = 2 * (geometry.cy - dp(MIN_TOP_GAP))
        return max(min(apple, withGap), 2 * geometry.r + dp(8f))
    }
    private val top get() = if (state.landscape) dp(4f) else geometry.cy - h0 / 2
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
    private val accessoryArtwork = AccessoryArtwork()
    private val black = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }
    private val surfacePaint = Paint(Paint.ANTI_ALIAS_FLAG)

    /** Palette for the content being drawn: black for the compact island, the configured one for expanded cards. */
    private var pal: IslandPalette = IslandPalette.Black
    private val ink get() = pal.text
    private val gray get() = pal.secondary
    private val body get() = pal.body
    private val button get() = pal.button
    private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = 0xFF3A3A3A.toInt() }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val text = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val artPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val regular = Typeface.create(Typeface.DEFAULT, 400, false)
    private val medium = Typeface.create(Typeface.DEFAULT, 600, false)
    private val dotFace = dotTypeface(resources)
    private val earbuds = EarbudBatteryRow(accessoryArtwork, dotFace)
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
        // Coming back from a dark screen: appear at full size at once; growing from a dot would only look slow.
        if (old.landscape != next.landscape ||
            (old.mode == IslandMode.HIDDEN && old.hideReason == HideReason.SCREEN_OFF && next.mode != IslandMode.HIDDEN)) {
            show(next)
            return
        }
        state = next
        contentDescription = describe(next)
        if (!sameContent(old, next)) sendAccessibilityEvent(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED)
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

    /** Current island shapes (main pill and bubble, empty when absent), for screenshot tests. */
    fun shapeBounds(): List<RectF> = listOf(RectF(cur), RectF(curBubble)).filter { it.width() > 0f && it.height() > 0f }

    /** Shows [next] immediately, without animating (previews and screenshot tests). */
    fun show(next: IslandUiState) {
        state = next
        contentDescription = describe(next)
        snapToTarget()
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
    /**
     * Expanded cards keep the same gap above them as the resting pill and span the screen minus the margin, which is
     * wide enough to cover the status bar's clock and icons while open (other apps can't hide those).
     */
    private fun expanded(extra: Float): RectF {
        val w = expandedWidth()
        val cardTop = expandedTop()
        return RectF(cx - w / 2, cardTop, cx + w / 2, top + h0 + dp(extra) + contentShift())
    }

    /**
     * How far expanded content moves down. Its first row is centred on the camera; when the camera sits very close
     * to the top (many Samsung / 720p phones, notches, no cutout) that row would touch the card's top edge, so the
     * content (and the card's bottom) move down to keep [HEADER_INSET] above the row. 0 on most centre-hole phones.
     */
    private fun contentShift(): Float = if (state.landscape) 0f else max(0f, expandedTop() + dp(HEADER_INSET) - cy)

    /** Draws expanded content moved down by [contentShift], with its touch targets moved to match. */
    private inline fun shifted(c: Canvas, draw: () -> Unit) {
        val dy = contentShift()
        if (dy <= 0f) { draw(); return }
        val first = zones.size
        c.save(); c.translate(0f, dy)
        draw()
        c.restore()
        for (i in first until zones.size) zones[i].rect.offset(0f, dy)
    }

    private fun compactSide(a: IslandActivity?): Float = maxOf(pillSide, when (a?.type) {
        null -> 0f
        ActivityType.MEDIA -> if (state.landscape) pillSide else (196f * pt - h0) / 2
        ActivityType.CHARGING, ActivityType.BATTERY, ActivityType.BLUETOOTH, ActivityType.SYSTEM,
        ActivityType.AUTH -> if (isUnlockAnim(a)) 0f else (220f * pt - h0) / 2
        ActivityType.MISSED_CALL, ActivityType.NAVIGATION -> (220f * pt - h0) / 2
        else -> (200f * pt - h0) / 2
    })

    /** Height below the resting pill for each expanded layout; mirrors the drawing code's grid (values in dp). */
    private fun expandedExtra(s: IslandUiState): Float {
        if (s.showingStack) return BODY_GAP + (STACK_ROW + 8f) * min(s.stack.size, 5) - 8f + BOTTOM
        val a = s.primary ?: return 0f
        val actions = if (hasActions(a, s)) ROW_GAP + BUTTON_H else 0f
        return when (a.type) {
            ActivityType.NOTIFICATION -> {
                // Mirrors drawNotification: from the camera row down to the lower of text and avatar (dp).
                val lines = subtitleLines(a, s, notifTextWidth())
                val nameLine = if (notifTitleFits(a, s)) 0f else LINE
                val below = max(5.5f + nameLine + LINE * lines + DESCENT, NOTIF_AVATAR_DY + NOTIF_AVATAR / 2)
                below - h0 / 2 / dp(1f) + (if (hasActions(a, s)) NOTIF_ROW_GAP + BUTTON_H else 0f) + NOTIF_BOTTOM
            }
            ActivityType.BLUETOOTH -> when {
                !a.popup -> BODY_GAP + 18f + (if (safeSubtitle(a, s).isNotBlank()) LINE else 0f) + DESCENT + (if (a.progress != null) 13f else 0f) + BOTTOM
                a.earbudBattery != null && a.showAccessoryBattery -> BODY_GAP + EARBUD_TITLE + EarbudBatteryRow.HEIGHT_DP + BOTTOM
                else -> BODY_GAP + ACCESSORY_ART + BOTTOM
            }
            ActivityType.MEDIA -> BODY_GAP + 60f + (if (config.showProgress && (a.media?.durationMs ?: 0) > 0) 58f else 30f) + 38f
            ActivityType.INCOMING_CALL -> BODY_GAP + 56f + BOTTOM + 2f
            ActivityType.ONGOING_CALL -> BODY_GAP + 54f + BOTTOM + 2f
            in CLOCK_TYPES -> BODY_GAP + 53f + (if (a.chrono?.totalMs != null && a.type != ActivityType.TIMER_DONE) 17f else 0f) + BOTTOM + 2f
            ActivityType.NAVIGATION -> BODY_GAP + 2f + NAV_ARROW + (if (hasActions(a, s)) actions + 2f else 0f) + BOTTOM + 2f
            else -> BODY_GAP + 18f + (if (safeSubtitle(a, s).isNotBlank()) LINE else 0f) + DESCENT +
                (if (a.progress != null) 13f else 0f) + actions + BOTTOM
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
        val gap = dp(5f)
        if (!s.expanded && !s.showingStack && !s.landscape) {
            // Split island: the main pill ends just past the camera and grows to the left, where the status bar has
            // more room; its content all sits left of the camera. The bubble goes right of the camera.
            // Left part as wide as the left half of the normal compact pill for this activity.
            main.right = cx + h0 / 2
            main.left = (cx - min(leftLimit, h0 / 2 + compactSide(s.primary))).coerceAtMost(cx - h0 / 2)
        } else if (!s.expanded && !s.showingStack) {
            main.offset(-(h0 + gap) / 2, 0f)
        }
        return main to RectF(main.right + gap, top, main.right + gap + h0, top + h0)
    }

    /** Expanded cards share one corner radius ([EXPANDED_RADIUS]); compact shapes are full capsules. */
    private fun radiusFor(s: IslandUiState, r: RectF) = if (r.height() > h0 + 1) min(dp(EXPANDED_RADIUS), r.height() / 2) else r.height() / 2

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
            pal = if (state.expanded || state.showingStack) config.expandedPalette else IslandPalette.Black
            surfacePaint.color = pal.surface
            canvas.drawRoundRect(cur, rad, rad, surfacePaint)
            // A light card gets a small black ring just around the lens (not a whole pill), so the camera looks
            // intentional without covering the text beside or below it.
            if (pal.light && !state.landscape) {
                val r = if (geometry.r > 0f) geometry.r + dp(2.5f) else h0 / 2 - dp(4f)
                canvas.drawCircle(cx, cy, r, black)
            }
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
            pal = IslandPalette.Black
            canvas.drawRoundRect(curBubble, br, br, black)
            if (config.outline) canvas.drawRoundRect(curBubble, br, br, outline)
            state.secondary?.let { drawBubble(canvas, it, (((fade - 0.3f) / 0.4f).coerceIn(0f, 1f) * 255).toInt()) }
            if (state.mode == IslandMode.MULTIPLE && state.stack.size > 2) drawCountBadge(canvas, state.stack.size - 2)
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
        // Reduced motion: no continuous animation; clocks and progress still update once a second.
        val animating = !config.reducedMotion && ((p?.media?.playing == true && state.mode != IslandMode.IDLE) ||
            state.mode == IslandMode.CHARGING || p?.type == ActivityType.RECORDING ||
            p?.type == ActivityType.INCOMING_CALL || state.secondary?.media?.playing == true ||
            (p != null && isUnlockAnim(p) && unlockProgress(p) < 1f))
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
            IslandMode.IDLE -> if (s.locked && config.showLock) glyphs.draw(c, Glyph.LOCK, cur.left + dp(22f), cy, dp(15f), ink, a)
            IslandMode.ERROR -> {
                glyphs.draw(c, Glyph.ERROR, cur.left + dp(22f), cy, dp(16f), alertColor, a)
                if (active) zones.add(Zone(RectF(cur), "error", null))
            }
            IslandMode.MINIMAL -> if (p != null) drawLeading(c, p, cur.left + dp(20f), dp(18f), a, s)
            IslandMode.COMPACT, IslandMode.DUAL, IslandMode.MULTIPLE, IslandMode.CHARGING -> if (p != null) drawCompact(c, p, s, a)
            IslandMode.EXPANDED, IslandMode.INTERACTIVE, IslandMode.NOTIFICATION -> when {
                s.showingStack -> shifted(c) { drawStack(c, s, a, active) }
                p != null && s.expanded -> shifted(c) { drawExpanded(c, p, s, a, active) }
                p != null -> drawCompact(c, p, s, a)
            }
            else -> {}
        }
        if (active && p != null) zones.add(Zone(RectF(cur), "body", p))
    }

    // ----- compact -----

    /** Activity accent; Nothing red becomes white when the user turns the red accent off. */
    private fun accentOf(a: IslandActivity): Int = a.accent.toInt().let { if (it == Color.WHITE) ink else if (it == RED) alertColor else pal.accent(it) }

    /** Highlight colour for an activity with no colour of its own: the theme accent, else ink. */
    private fun highlightOf(a: IslandActivity): Int = if (a.accent.toInt() == Color.WHITE) config.themeAccent ?: ink else accentOf(a)

    /** Readable text on a filled [bg]. */
    private fun onColor(bg: Int): Int {
        val l = (0.299 * Color.red(bg) + 0.587 * Color.green(bg) + 0.114 * Color.blue(bg)) / 255
        return if (l > 0.6) Color.BLACK else Color.WHITE
    }

    /** Colour for alerts that are not buttons: recording dot, error mark, stack badge. */
    private val alertColor get() = config.alertAccent ?: ink

    /** Time for decorative motion; frozen when reduced motion is on, so each frame draws the same still image. */
    private fun motionTime(): Long = if (config.reducedMotion) 700L else SystemClock.elapsedRealtime()

    private fun drawLeading(c: Canvas, a: IslandActivity, x: Float, size: Float, alpha: Int, s: IslandUiState) {
        val img = a.imageKey?.let { images.image(it) }
        when {
            a.accessory != null -> accessoryArtwork.draw(c, a.accessory!!, x, cy, size * 1.2f, alpha)
            a.type == ActivityType.MEDIA && config.showArt && !s.redact -> drawArt(c, img, a.iconKey, RectF(x - size / 2, cy - size / 2, x + size / 2, cy + size / 2), dp(7f), alpha)
            a.type == ActivityType.NAVIGATION && img != null -> drawArt(c, img, null, RectF(x - size / 2, cy - size / 2, x + size / 2, cy + size / 2), 0f, alpha, fit = true)
            a.type == ActivityType.RECORDING -> {
                val pulse = if (config.reducedMotion) 1f else 0.6f + 0.4f * abs(sin(SystemClock.elapsedRealtime() / 450.0)).toFloat()
                fill.color = alertColor; fill.alpha = (alpha * pulse).toInt()
                c.drawCircle(x, cy, size * 0.32f, fill)
            }
            a.glyph != null -> glyphs.draw(c, a.glyph!!, x, cy, size, accentOf(a), alpha)
            else -> drawIcon(c, a.iconKey, x, cy, size, alpha)
        }
    }

    /** True when the main pill is the left part of a split island (all content left of the camera). */
    private fun isSplit(s: IslandUiState) = !s.landscape && !s.expanded && !s.showingStack &&
        (s.mode == IslandMode.DUAL || s.mode == IslandMode.MULTIPLE) && s.secondary != null

    /** Icon-only unlock activity: shown as an opening padlock inside the resting pill. */
    private fun isUnlockAnim(a: IslandActivity) = a.type == ActivityType.AUTH && a.glyph == Glyph.UNLOCK && a.title.isBlank()

    private var unlockId: Int = 0
    private var unlockStart = 0L

    /** 0 → 1 over the opening animation, timed from when this unlock activity was first drawn. */
    private fun unlockProgress(a: IslandActivity): Float {
        if (config.reducedMotion) return 1f
        val now = SystemClock.elapsedRealtime()
        // Each unlock posts a new activity object, so its identity restarts the animation.
        val key = System.identityHashCode(a)
        if (key != unlockId) { unlockId = key; unlockStart = now }
        // Short pause on the closed lock, then open.
        return ((now - unlockStart - 120f) / 480f).coerceIn(0f, 1f)
    }

    private fun drawCompact(c: Canvas, a: IslandActivity, s: IslandUiState, alpha: Int) {
        if (isUnlockAnim(a)) {
            val t = unlockProgress(a)
            val eased = 1f - (1f - t) * (1f - t) * (1f - t)
            glyphs.padlock(c, cur.left + h0 / 2 + dp(4f), cy, h0 - dp(22f), ink, alpha, eased)
            return
        }
        val split = isSplit(s)
        val leadX = cur.left + h0 / 2 + dp(2f)
        // Trailing content ends before the camera in a split island, otherwise at the pill's right padding.
        val rightX = if (split) cx - h0 / 2 - dp(2f) else cur.right - dp(16f)
        // Trailing content must not start under the camera (portrait); landscape has no camera in the island.
        val trailMin = if (split) leadX + dp(14f) else if (s.landscape) cx else cx + h0 / 2 + dp(4f)
        // Icons scale with the pill: on phones whose camera sits near the top the pill is thinner, and a fixed
        // inset would shrink the icon to a dot.
        val glyphSize = max(h0 - dp(20f), h0 * 0.42f)
        val artSize = h0 * 0.64f
        when (a.type) {
            ActivityType.MEDIA -> {
                drawLeading(c, a, cur.left + h0 / 2, artSize, alpha, s)
                val width = min(dp(24f), h0 * 0.61f)
                drawWave(c, rightX - width, cy, width, h0 * 0.43f, a.media?.playing == true, accentOf(a), alpha)
            }
            ActivityType.CHARGING, ActivityType.BATTERY -> {
                glyphs.draw(c, a.glyph ?: Glyph.BOLT, leadX - dp(4f), cy, glyphSize, accentOf(a), alpha)
                // Percentage beside the bolt (left of the camera, where there is room); dots on the right.
                val labelX = leadX + dp(if (a.glyph == Glyph.BATTERY) 16f else 10f)
                val labelMax = cx - h0 / 2 - dp(8f) - labelX
                val label = a.trailing ?: a.title.takeIf { it.isNotBlank() }
                val face = if (a.trailing != null) dotFaceOr() else medium
                if (label != null) fitSize(label, face, 15f, 12f, labelMax)?.let {
                    txt(c, label, labelX, cy + dp(5.5f), it, if (a.trailing != null) accentOf(a) else ink, alpha, face)
                }
                if (!split) {
                    val dotsW = dp(30f)
                    chargeDots(c, rightX - dotsW, cy, dotsW, a.progress ?: 0f, accentOf(a), alpha, s.mode == IslandMode.CHARGING)
                }
            }
            else -> {
                drawLeading(c, a, leadX - dp(4f), glyphSize, alpha, s)
                // A label only when it fits whole (never "Cha…"), and not when it repeats the trailing word.
                val title = safeTitle(a, s)
                if (a.type in WIDE_LABEL && title.isNotBlank() && !split && !title.equals(a.trailing, ignoreCase = true)) {
                    val tx = leadX + dp(12f)
                    fitSize(title, medium, 14f, 12.5f, cx - h0 / 2 - dp(8f) - tx)?.let { txt(c, title, tx, cy + dp(5f), it, ink, alpha, medium) }
                }
                val right = trailingText(a)
                if (right != null) {
                    // Numbers shrink a little to fit; a status word that still doesn't fit is left to the expanded view.
                    val face = if (a.chrono != null) dotFaceOr() else medium
                    val maxW = min(dp(110f), rightX - trailMin)
                    val size = fitSize(right, face, 16f, 12f, maxW)
                    if (size != null) txt(c, right, rightX, cy + dp(6f), size, accentOf(a), alpha, face, right = true)
                    else if (a.type !in WIDE_LABEL) txt(c, right, rightX, cy + dp(6f), 12f, accentOf(a), alpha, face, right = true, maxW = maxW)
                } else if (a.progress != null) {
                    ring(c, rightX - h0 / 2 + dp(20f), cy, h0 / 2 - dp(10f), a.progress!!, accentOf(a), alpha)
                }
            }
        }
    }

    /** Largest text size between [maxSp] and [minSp] at which [str] fits in [maxW], or null when even [minSp] overflows. */
    private fun fitSize(str: String, face: Typeface, maxSp: Float, minSp: Float, maxW: Float): Float? {
        text.typeface = face
        var sp = maxSp
        while (sp >= minSp) {
            text.textSize = dp(sp)
            if (text.measureText(str) <= maxW) return sp
            sp -= 0.5f
        }
        return null
    }

    /** "+N" more activities, inside the bubble's top-right edge (drawn after the bubble so nothing clips it). */
    private fun drawCountBadge(c: Canvas, more: Int) {
        val n = "+$more"
        text.textSize = dp(10f); text.typeface = medium
        val h = dp(15f)
        val w = max(h, text.measureText(n) + dp(8f))
        tmp.set(curBubble.right - w, curBubble.top, curBubble.right, curBubble.top + h)
        fill.color = alertColor; fill.alpha = 255
        c.drawRoundRect(tmp, h / 2, h / 2, fill)
        txt(c, n, tmp.centerX() - text.measureText(n) / 2, tmp.centerY() + dp(3.5f), 10f, if (config.alertAccent != null) Color.WHITE else pal.surface, 255, medium)
    }

    private fun trailingText(a: IslandActivity): String? {
        a.chrono?.valueMs(SystemClock.elapsedRealtime())?.let { return formatDuration(it, roundUp = a.chrono!!.countDown) }
        return a.trailing
    }

    private fun dotFaceOr() = if (config.dotDigits) dotFace else medium


    private fun drawBubble(c: Canvas, a: IslandActivity, alpha: Int) {
        val x = curBubble.centerX()
        val y = curBubble.centerY()
        val s = curBubble.height() - dp(14f)
        when {
            a.type == ActivityType.MEDIA -> {
                val size = curBubble.height() * 0.65f
                drawArt(c, a.imageKey?.let { images.image(it) }, a.iconKey,
                    RectF(x - size / 2, y - size / 2, x + size / 2, y + size / 2), size * 0.28f, alpha)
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
    //
    // Every expanded layout shares one grid: a header row beside the camera (app identity on the left, status on the
    // right), then a body that starts [BODY_GAP] below the resting pill, [PAD] side padding, [BOTTOM] padding below.
    // Buttons come in two shapes only: round (glyph) buttons and full-width capsule rows.

    private val padX get() = dp(PAD)
    private val bodyTop get() = top + h0 + dp(BODY_GAP)

    private fun safeTitle(a: IslandActivity, s: IslandUiState) = if (s.redact && a.sensitive) a.appName.ifBlank { "New notification" } else a.title
    private fun safeSubtitle(a: IslandActivity, s: IslandUiState) = if (s.redact && a.sensitive) "Unlock to view" else a.subtitle

    /** Left half of the header row ends before the camera; the right half starts after it. */
    private val headerLeftEnd get() = cx - h0 / 2 - dp(8f)
    private val headerRightStart get() = cx + h0 / 2 + dp(8f)

    private fun header(c: Canvas, a: IslandActivity, alpha: Int, right: String? = null, rightColor: Int = gray, rightFace: Typeface = regular) {
        val size = dp(20f)
        val ix = cur.left + padX
        var tx = ix
        when {
            a.iconKey != null -> { drawIcon(c, a.iconKey, ix + size / 2, cy, size, alpha); tx += size + dp(8f) }
            a.glyph != null -> { glyphs.draw(c, a.glyph!!, ix + size / 2, cy, size * 0.85f, accentOf(a), alpha); tx += size + dp(8f) }
        }
        txt(c, a.appName, tx, cy + dp(5f), 14f, gray, alpha, medium, maxW = headerLeftEnd - tx)
        if (right != null) txt(c, right, cur.right - padX, cy + dp(5.5f), 14f, rightColor, alpha, rightFace, right = true, maxW = cur.right - padX - headerRightStart)
    }

    private fun drawExpanded(c: Canvas, a: IslandActivity, s: IslandUiState, alpha: Int, active: Boolean) {
        when (a.type) {
            ActivityType.MEDIA -> drawMediaExpanded(c, a, s, alpha, active)
            ActivityType.INCOMING_CALL -> drawIncoming(c, a, s, alpha, active)
            ActivityType.ONGOING_CALL -> drawCall(c, a, s, alpha, active)
            ActivityType.NOTIFICATION -> drawNotification(c, a, s, alpha, active)
            ActivityType.NAVIGATION -> drawNavigation(c, a, s, alpha, active)
            in CLOCK_TYPES -> drawClock(c, a, s, alpha, active)
            ActivityType.BLUETOOTH -> if (a.popup) drawAccessory(c, a, alpha) else drawGeneric(c, a, s, alpha, active)
            else -> drawGeneric(c, a, s, alpha, active)
        }
    }

    /** Lines of body text a notification needs (1 or 2), used for both layout height and drawing. */
    private fun subtitleLines(a: IslandActivity, s: IslandUiState, width: Float): Int {
        val sub = safeSubtitle(a, s)
        if (sub.isBlank()) return 0
        text.textSize = dp(15f); text.typeface = regular
        return if (text.measureText(sub.replace('\n', ' ')) > width) 2 else 1
    }

    /** Screen width minus the user's margin (not scaled by the size setting, so it still covers the status icons). */
    private fun expandedWidth(): Float {
        val m = max(max(config.expandedMarginDp.toFloat(), MIN_SIDE_GAP) * d, cornerMargin())
        return min(geometry.screenW - 2 * m, 480f * d)
    }

    /**
     * Side margin that keeps the card's top corners as far from the screen's rounded corners as the card's top is
     * from the top edge, so the card never looks like it touches the curve. 0 when the screen has square corners.
     */
    private fun cornerMargin(): Float {
        val rs = screenCornerRadius
        if (rs <= 0f || state.landscape) return 0f
        val gapTop = expandedTop()
        val rc = dp(EXPANDED_RADIUS)
        val reach = rs - rc - gapTop           // allowed distance between the two corner centres
        val dy = rs - (gapTop + rc)            // vertical offset between them
        if (reach <= 0f) return rs            // card corner larger than the screen's: clear the whole curve
        val dx = if (abs(dy) >= reach) 0f else sqrt(reach * reach - dy * dy)
        return (rs - rc - dx).coerceAtLeast(0f)
    }

    private fun expandedTop(): Float = if (state.landscape) top else max(top, dp(EXPANDED_TOP_GAP))

    private fun drawNotification(c: Canvas, a: IslandActivity, s: IslandUiState, alpha: Int, active: Boolean) {
        // Chat-banner layout: avatar on the left, name beside the camera with the time on the right,
        // the message under the name, replies below.
        val hidePhoto = s.redact && a.sensitive
        val photo = if (hidePhoto) null else a.imageKey?.let { images.image(it) }
        val av = dp(NOTIF_AVATAR)
        val ax = cur.left + padX
        val acy = cy + dp(NOTIF_AVATAR_DY)
        if (photo != null) {
            drawArt(c, photo, a.iconKey, RectF(ax, acy - av / 2, ax + av, acy + av / 2), av / 2, alpha)
            // App badge on the photo, ringed in the card colour.
            val br = dp(9f); val bx = ax + av - dp(3f); val by = acy + av / 2 - dp(3f)
            fill.color = pal.surface; fill.alpha = alpha
            c.drawCircle(bx, by, br + dp(2f), fill)
            drawIcon(c, a.iconKey, bx, by, br * 2, alpha)
        } else {
            drawIcon(c, a.iconKey, ax + av / 2, acy, av, alpha)
        }
        val tx = ax + av + dp(NOTIF_AVATAR_GAP)
        val right = if (s.queued > 0) "+${s.queued} more" else "now"
        txt(c, right, cur.right - padX, cy + dp(5.5f), 14f, gray, alpha, regular, right = true, maxW = cur.right - padX - headerRightStart)
        val title = notifTitle(a, s)
        val w = cur.right - padX - tx
        var y = cy + dp(5.5f)
        if (notifTitleFits(a, s)) {
            txt(c, title, tx, y, 16f, ink, alpha, medium, maxW = headerLeftEnd - tx)
        } else {
            // Name too long for the space beside the camera: app name there, full name on its own line.
            txt(c, a.appName, tx, y, 14f, gray, alpha, medium, maxW = headerLeftEnd - tx)
            y += dp(LINE)
            txt(c, title, tx, y, 16f, ink, alpha, medium, maxW = w)
        }
        val lines = subtitleLines(a, s, w)
        if (lines > 0) {
            y += dp(LINE)
            multiline(c, safeSubtitle(a, s), tx, y, w, lines, 15f, body, alpha)
            y += dp(LINE) * (lines - 1)
        }
        val contentBottom = max(y + dp(DESCENT), acy + av / 2)
        if (hasActions(a, s)) capsuleRow(c, a, contentBottom + dp(NOTIF_ROW_GAP), alpha, active)
    }

    private fun notifTitle(a: IslandActivity, s: IslandUiState) = if (a.count > 1) "${safeTitle(a, s)}  (${a.count})" else safeTitle(a, s)

    /** True when the sender's name fits on the camera row beside the avatar. */
    private fun notifTitleFits(a: IslandActivity, s: IslandUiState): Boolean {
        text.textSize = dp(16f); text.typeface = medium
        // Measured against the final card (not the animating one) so the layout never flips mid-animation.
        val tx = cx - expandedWidth() / 2 + padX + dp(NOTIF_AVATAR + NOTIF_AVATAR_GAP)
        return text.measureText(notifTitle(a, s)) <= headerLeftEnd - tx
    }

    /** Width of the message column beside the avatar. */
    private fun notifTextWidth(): Float = expandedWidth() - 2 * padX - dp(NOTIF_AVATAR + NOTIF_AVATAR_GAP)

    private fun drawIncoming(c: Canvas, a: IslandActivity, s: IslandUiState, alpha: Int, active: Boolean) {
        header(c, a.copy(iconKey = null), alpha, "Incoming call")
        val av = dp(56f)
        val midY = bodyTop + av / 2
        val ax = cur.left + padX
        avatar(c, a, ax, midY, av, alpha)
        // Gentle ringing pulse around the caller (a still ring with reduced motion).
        val t = if (config.reducedMotion) 0.35f else (SystemClock.elapsedRealtime() % 1600) / 1600f
        stroke.color = GREEN; stroke.alpha = ((1 - t) * 140 * alpha / 255).toInt(); stroke.strokeWidth = dp(2f)
        c.drawCircle(ax + av / 2, midY, av / 2 + dp(8f) * t, stroke)

        val callActions = listOfNotNull(
            a.actions.firstOrNull { it.style == ActionStyle.DESTRUCTIVE },
            a.actions.firstOrNull { it.style == ActionStyle.ACCEPT },
        )
        val left = roundButtonsRight(c, a, callActions, midY, dp(56f), alpha, active, glyphSize = dp(26f))
        val tx = ax + av + dp(14f)
        val tw = left - dp(12f) - tx
        txt(c, safeTitle(a, s), tx, midY - dp(1f), 21f, ink, alpha, medium, maxW = tw)
        txt(c, a.subtitle.ifBlank { a.appName }, tx, midY + dp(20f), 15f, body, alpha, regular, maxW = tw)
    }

    private fun drawCall(c: Canvas, a: IslandActivity, s: IslandUiState, alpha: Int, active: Boolean) {
        val time = trailingText(a)
        header(c, a.copy(iconKey = null), alpha, time, GREEN, dotFaceOr())
        val av = dp(48f)
        val midY = bodyTop + dp(28f)
        val ax = cur.left + padX
        avatar(c, a, ax, midY, av, alpha)
        val left = roundButtonsRight(c, a, a.actions.take(2), midY, dp(52f), alpha, active, glyphSize = dp(24f))
        val tx = ax + av + dp(14f)
        val tw = left - dp(12f) - tx
        txt(c, safeTitle(a, s), tx, midY - dp(2f), 19f, ink, alpha, medium, maxW = tw)
        txt(c, a.subtitle.ifBlank { a.appName }, tx, midY + dp(19f), 15f, body, alpha, regular, maxW = tw)
    }

    private fun avatar(c: Canvas, a: IslandActivity, x: Float, midY: Float, size: Float, alpha: Int) {
        val img = a.imageKey?.let { images.image(it) }
        val r = RectF(x, midY - size / 2, x + size, midY + size / 2)
        if (img != null) { drawArt(c, img, null, r, size / 2, alpha); return }
        fill.color = pal.avatar; fill.alpha = alpha
        c.drawOval(r, fill)
        if (a.iconKey != null) drawIcon(c, a.iconKey, r.centerX(), midY, size * 0.56f, alpha)
        else {
            val initial = a.title.trim().firstOrNull()?.takeIf { it.isLetter() }?.uppercaseChar()
            if (initial != null) {
                text.textSize = size * 0.42f; text.typeface = medium
                val str = initial.toString()
                txt(c, str, r.centerX() - text.measureText(str) / 2, midY + size * 0.15f, size * 0.42f / dp(1f), ink, alpha, medium)
            } else glyphs.draw(c, Glyph.PHONE, r.centerX(), midY, size * 0.42f, ink, alpha)
        }
    }

    /** Timers, stopwatches and recordings: round controls on the left, a large clock on the right (Apple's layout). */
    private fun drawClock(c: Canvas, a: IslandActivity, s: IslandUiState, alpha: Int, active: Boolean) {
        val time = trailingText(a) ?: ""
        header(c, a, alpha, a.subtitle.takeIf { it.isNotBlank() && !(s.redact && a.sensitive) })
        val midY = bodyTop + dp(28f)
        val acts = if (hasActions(a, s)) a.actions.take(3) else emptyList()
        var x = cur.left + padX
        val b = dp(50f)
        for (act in acts) {
            val r = RectF(x, midY - b / 2, x + b, midY + b / 2)
            roundButton(c, a, act, r, alpha, active, dp(22f))
            x += b + dp(12f)
        }
        val face = dotFaceOr()
        val size = if (config.dotDigits) 44f else 38f
        txt(c, time, cur.right - padX, midY + dp(size * 0.36f), size, accentOf(a), alpha, face, right = true)
        text.textSize = dp(size); text.typeface = face
        val timeLeft = cur.right - padX - text.measureText(time)
        val labelX = if (acts.isEmpty()) cur.left + padX else x + dp(2f)
        val labelW = timeLeft - dp(12f) - labelX
        // Label sits on the clock's line, like Apple's "Timer" caption.
        txt(c, safeTitle(a, s), labelX, midY + dp(6f), 16f, accentOf(a), alpha, medium, maxW = labelW)
        val prog = a.chrono?.progress(SystemClock.elapsedRealtime())
        if (prog != null && a.type != ActivityType.TIMER_DONE) bar(c, cur.left + padX, cur.right - padX, midY + b / 2 + dp(14f), prog, highlightOf(a), alpha)
    }

    /**
     * Turn-by-turn: a large arrow (the app's own arrow image when it sends one), the instruction, the street, and the
     * arrival time on the right. Nothing is repeated between the header and the body.
     */
    private fun drawNavigation(c: Canvas, a: IslandActivity, s: IslandUiState, alpha: Int, active: Boolean) {
        header(c, a, alpha)
        val sz = dp(NAV_ARROW)
        val ax = cur.left + padX
        val ay = bodyTop + dp(2f)
        val img = a.imageKey?.let { images.image(it) }
        val box = RectF(ax, ay, ax + sz, ay + sz)
        if (img != null) drawArt(c, img, null, box, 0f, alpha, fit = true)
        else glyphs.draw(c, Glyph.NAV_ARROW, box.centerX(), box.centerY(), sz * 0.8f, ink, alpha)
        // Arrival time, right-aligned, with a small caption under it.
        var right = cur.right - padX
        val eta = a.trailing
        if (eta != null) {
            text.textSize = dp(22f); text.typeface = medium
            val w = min(text.measureText(eta), dp(120f))
            txt(c, eta, right, box.centerY() + dp(2f), 22f, ink, alpha, medium, right = true, maxW = dp(120f))
            txt(c, "arrival", right, box.centerY() + dp(21f), 13f, gray, alpha, regular, right = true)
            right -= w + dp(16f)
        }
        val tx = box.right + dp(16f)
        val w = right - tx
        // The subtitle is skipped when it only repeats the arrival time shown on the right.
        val sub = a.subtitle.takeIf { it.isNotBlank() && (eta == null || !it.contains(eta)) }
        if (sub != null) {
            txt(c, a.title, tx, box.centerY() - dp(2f), 22f, ink, alpha, medium, maxW = w)
            txt(c, sub, tx, box.centerY() + dp(19f), 15f, body, alpha, regular, maxW = w)
        } else {
            txt(c, a.title, tx, box.centerY() + dp(8f), 22f, ink, alpha, medium, maxW = w)
        }
        if (hasActions(a, s)) capsuleRow(c, a, box.bottom + dp(ROW_GAP + 2f), alpha, active)
    }

    private fun drawGeneric(c: Canvas, a: IslandActivity, s: IslandUiState, alpha: Int, active: Boolean) {
        header(c, a, alpha, a.trailing, accentOf(a).let { if (it == ink) gray else it }, medium)
        val tx = cur.left + padX
        val w = cur.width() - 2 * padX
        var y = bodyTop + dp(18f)
        txt(c, safeTitle(a, s), tx, y, 17f, ink, alpha, medium, maxW = w)
        val sub = safeSubtitle(a, s)
        if (sub.isNotBlank()) { y += dp(LINE); txt(c, sub, tx, y, 15f, body, alpha, regular, maxW = w) }
        y += dp(DESCENT)
        a.progress?.let { y += dp(10f); bar(c, tx, tx + w, y, it, highlightOf(a), alpha); y += dp(3f) }
        if (hasActions(a, s)) capsuleRow(c, a, y + dp(ROW_GAP), alpha, active)
    }

    /** Keep status beside the camera and give long Bluetooth names two lines below it. */
    private fun drawAccessory(c: Canvas, a: IslandActivity, alpha: Int) {
        val battery = a.progress?.coerceIn(0f, 1f)
        val width = expandedWidth() - 2 * padX
        val style = a.accessory ?: AccessoryStyle.resolve(a.title, null)
        val levels = a.earbudBattery?.takeIf { a.showAccessoryBattery }
        val status = if (levels != null && levels.left == null && levels.right == null && battery != null) {
            "${a.subtitle} · ${(battery * 100).roundToInt()}%"
        } else a.subtitle
        header(c, a, alpha, status, pal.accent(GREEN), medium)
        if (levels != null) {
            val size = fitSize(a.title, medium, 19f, 15f, width) ?: 15f
            val name = TextUtils.ellipsize(a.title, text, width, TextUtils.TruncateAt.END).toString()
            txt(c, name, cur.centerX() - text.measureText(name) / 2, bodyTop + dp(16f), size, ink, alpha, medium)
            earbuds.draw(c, style, levels, cur.centerX(), bodyTop + dp(EARBUD_TITLE), width, dp(1f), pal, alpha, config.dotDigits)
            return
        }
        val art = min(dp(ACCESSORY_ART), width * 0.26f)
        val mid = bodyTop + dp(ACCESSORY_ART / 2)
        val left = cur.left + padX
        accessoryArtwork.draw(c, style, left + art / 2, mid, art, alpha)
        val batteryWidth = min(dp(48f), width * 0.18f)
        val gap = min(dp(14f), width * 0.05f)
        val tx = left + art + gap
        val nameWidth = width - art - gap - (if (a.showAccessoryBattery) batteryWidth + gap else 0f)
        val fontSize = fitSize(a.title, medium, 19f, 16f, nameWidth)
        if (fontSize != null) {
            txt(c, a.title, tx, mid + dp(fontSize * 0.35f), fontSize, ink, alpha, medium, maxW = nameWidth)
        } else {
            multiline(c, a.title, tx, mid + dp(6f - LINE / 2), nameWidth, 2, 17f, ink, alpha, medium)
        }
        if (!a.showAccessoryBattery) return
        val batteryX = cur.right - padX - batteryWidth / 2
        val low = battery != null && battery <= 0.2f
        val tint = pal.accent(if (low) RED else GREEN)
        accessoryArtwork.drawBattery(c, batteryX, mid - dp(10f), batteryWidth * 0.75f, battery, gray, tint, alpha)
        val pct = if (battery == null) "—" else "${(battery * 100).roundToInt()}%"
        text.typeface = medium
        text.textSize = dp(15f)
        val size = 15f * min(1f, batteryWidth / text.measureText(pct))
        text.textSize = dp(size)
        val color = if (battery == null) gray else if (low) tint else ink
        txt(c, pct, batteryX - text.measureText(pct) / 2, mid + dp(18f), size, color, alpha, medium)
    }

    private fun hasActions(a: IslandActivity, s: IslandUiState) = config.showActions && a.actions.isNotEmpty() && !(s.redact && a.sensitive)

    private fun actionColors(a: IslandActivity, style: ActionStyle): Pair<Int, Int> = when (style) {
        ActionStyle.DESTRUCTIVE -> RED to Color.WHITE
        ActionStyle.ACCEPT -> GREEN to Color.WHITE
        ActionStyle.PRIMARY -> if (accentOf(a) == ink) (config.themeAccent?.let { it to onColor(it) } ?: (ink to pal.surface))
            else ((accentOf(a) and 0x00FFFFFF) or 0x4D000000) to accentOf(a)
        ActionStyle.DEFAULT -> button to ink
    }

    /** One row of equal-width capsule buttons spanning the island. */
    private fun capsuleRow(c: Canvas, a: IslandActivity, y: Float, alpha: Int, active: Boolean) {
        val h = dp(BUTTON_H)
        val left = cur.left + padX
        val avail = cur.width() - 2 * padX
        val gap = dp(8f)
        text.textSize = dp(15f); text.typeface = medium
        fun natural(act: ActivityAction) =
            if (act.glyph != null && act.label.isBlank()) h * 1.6f else max(dp(76f), text.measureText(act.label) + dp(36f))
        // Keep buttons in order while they fit at their natural width; never squeeze a label into "Archive con…".
        val list = ArrayList<ActivityAction>()
        var used = 0f
        for (act in a.actions.take(3)) {
            val need = natural(act) + if (list.isEmpty()) 0f else gap
            if (list.isNotEmpty() && used + need > avail) break
            list += act; used += need
        }
        // Spare width is shared equally, so the row still spans the card.
        val spare = ((avail - used) / list.size).coerceAtLeast(0f)
        var x = left
        list.forEach { act ->
            val w = min(natural(act) + spare, avail)
            val r = RectF(x, y, x + w, y + h)
            x += w + gap
            val (bg, fg) = when {
                // Wide destructive buttons ("Exit navigation") are tinted red rather than solid, so they don't shout.
                act.style == ActionStyle.DESTRUCTIVE -> ((RED and 0x00FFFFFF) or 0x40000000) to TINT_RED
                // Reply is the main thing you do with a message: the one filled button.
                act.needsInput && a.type == ActivityType.NOTIFICATION ->
                    config.themeAccent?.let { it to onColor(it) } ?: (ink to pal.surface)
                else -> actionColors(a, act.style)
            }
            fill.color = bg; fill.alpha = Color.alpha(bg) * alpha / 255
            c.drawRoundRect(r, h / 2, h / 2, fill)
            if (act.glyph != null && act.label.isBlank()) {
                glyphs.draw(c, act.glyph!!, r.centerX(), r.centerY(), dp(18f), fg, alpha)
            } else {
                text.textSize = dp(15f); text.typeface = medium
                val label = TextUtils.ellipsize(act.label, text, r.width() - dp(24f), TextUtils.TruncateAt.END).toString()
                txt(c, label, r.centerX() - text.measureText(label) / 2, r.centerY() + dp(5.5f), 15f, fg, alpha, medium)
            }
            if (active) zones.add(Zone(r, "action:${act.id}", a))
        }
    }

    /** Round buttons aligned to the right padding; returns the left edge of the group. */
    private fun roundButtonsRight(c: Canvas, a: IslandActivity, list: List<ActivityAction>, midY: Float, size: Float, alpha: Int, active: Boolean, glyphSize: Float): Float {
        var right = cur.right - padX
        for (act in list.asReversed()) {
            val r = RectF(right - size, midY - size / 2, right, midY + size / 2)
            roundButton(c, a, act, r, alpha, active, glyphSize)
            right = r.left - dp(14f)
        }
        return if (list.isEmpty()) cur.right - padX else right + dp(14f)
    }

    private fun roundButton(c: Canvas, a: IslandActivity, act: ActivityAction, r: RectF, alpha: Int, active: Boolean, glyphSize: Float) {
        val (bg, fg) = actionColors(a, act.style)
        fill.color = bg; fill.alpha = Color.alpha(bg) * alpha / 255
        c.drawOval(r, fill)
        val g = act.glyph ?: ACTION_GLYPHS[act.id]
        if (g != null) glyphs.draw(c, g, r.centerX(), r.centerY(), glyphSize, fg, alpha)
        else {
            text.textSize = dp(13f); text.typeface = medium
            val label = TextUtils.ellipsize(act.label, text, r.width() - dp(8f), TextUtils.TruncateAt.END).toString()
            txt(c, label, r.centerX() - text.measureText(label) / 2, r.centerY() + dp(4.5f), 13f, fg, alpha, medium)
        }
        if (active) zones.add(Zone(RectF(r).apply { inset(-dp(5f), -dp(5f)) }, "action:${act.id}", a))
    }

    private fun drawMediaExpanded(c: Canvas, a: IslandActivity, s: IslandUiState, alpha: Int, active: Boolean) {
        val m = a.media ?: return
        header(c, a, alpha)
        drawWave(c, cur.right - padX - dp(22f), cy, dp(22f), dp(15f), m.playing, accentOf(a), alpha)
        val artS = dp(60f)
        val art = RectF(cur.left + padX, bodyTop, cur.left + padX + artS, bodyTop + artS)
        if (config.showArt) drawArt(c, a.imageKey?.let { images.image(it) }, a.iconKey, art, dp(14f), alpha)
        val tx = if (config.showArt) art.right + dp(14f) else cur.left + padX
        val tw = cur.right - padX - tx
        val titleY = art.centerY() + if (a.subtitle.isBlank()) dp(6f) else -dp(3f)
        txt(c, a.title, tx, titleY, 17f, ink, alpha, medium, maxW = tw)
        txt(c, a.subtitle, tx, art.centerY() + dp(18f), 15f, gray, alpha, regular, maxW = tw)
        var y = art.bottom + dp(22f)
        if (config.showProgress && m.durationMs > 0) {
            val pos = m.positionNow(SystemClock.elapsedRealtime())
            val l = cur.left + padX
            val r = cur.right - padX
            text.textSize = dp(12f); text.typeface = medium
            val tl = formatDuration(pos)
            val tr = "-" + formatDuration(m.durationMs - pos)
            val bl = l + text.measureText("00:00") + dp(10f)
            val br = r - text.measureText("-00:00") - dp(10f)
            bar(c, bl, br, y, pos.toFloat() / m.durationMs, config.themeAccent ?: ink, alpha)
            txt(c, tl, l, y + dp(4.5f), 12f, gray, alpha, medium)
            txt(c, tr, r, y + dp(4.5f), 12f, gray, alpha, medium, right = true)
            if (active && m.canSeek) zones.add(Zone(RectF(bl, y - dp(14f), br, y + dp(14f)), "seek", a))
            y += dp(36f)
        } else y += dp(8f)
        val x1 = cur.centerX()
        val x0 = x1 - dp(84f); val x2 = x1 + dp(84f)
        val g = dp(26f)
        glyphs.draw(c, Glyph.PREV, x0, y, g, if (m.canSkipPrev) ink else gray, alpha)
        val control = if (!m.playbackKnown) Glyph.PLAY_PAUSE else if (m.playing) Glyph.PAUSE else Glyph.PLAY
        glyphs.draw(c, control, x1, y, g * 1.25f, ink, alpha)
        glyphs.draw(c, Glyph.NEXT, x2, y, g, if (m.canSkipNext) ink else gray, alpha)
        if (active) {
            val hz = dp(30f)
            zones.add(Zone(RectF(x0 - hz, y - hz, x0 + hz, y + hz), "media:prev", a))
            zones.add(Zone(RectF(x1 - hz, y - hz, x1 + hz, y + hz), "media:play", a))
            zones.add(Zone(RectF(x2 - hz, y - hz, x2 + hz, y + hz), "media:next", a))
        }
    }

    private fun drawStack(c: Canvas, s: IslandUiState, alpha: Int, active: Boolean) {
        txt(c, "Live", cur.left + padX, cy + dp(5f), 14f, gray, alpha, medium, maxW = headerLeftEnd - cur.left - padX)
        txt(c, "${s.stack.size}", cur.right - padX, cy + dp(5f), 14f, gray, alpha, medium, right = true)
        var y = bodyTop
        for (a in s.stack.take(5)) {
            val row = RectF(cur.left + dp(12f), y, cur.right - dp(12f), y + dp(STACK_ROW))
            fill.color = 0xFF1C1C1E.toInt(); fill.alpha = alpha
            c.drawRoundRect(row, dp(20f), dp(20f), fill)
            val gx = row.left + dp(26f)
            val ry = row.centerY()
            if (a.type == ActivityType.MEDIA) drawArt(c, a.imageKey?.let { images.image(it) }, a.iconKey, RectF(gx - dp(14f), ry - dp(14f), gx + dp(14f), ry + dp(14f)), dp(7f), alpha)
            else if (a.glyph != null) glyphs.draw(c, a.glyph!!, gx, ry, dp(22f), accentOf(a), alpha)
            else drawIcon(c, a.iconKey, gx, ry, dp(26f), alpha)
            val right = trailingText(a)
            text.textSize = dp(16f); text.typeface = if (a.chrono != null) dotFaceOr() else medium
            val rw = right?.let { min(text.measureText(it), dp(110f)) } ?: 0f
            txt(c, safeTitle(a, s), gx + dp(24f), ry + dp(5.5f), 15f, ink, alpha, medium, maxW = row.right - dp(16f) - rw - dp(12f) - gx - dp(24f))
            right?.let { txt(c, it, row.right - dp(16f), ry + dp(6f), 16f, accentOf(a), alpha, if (a.chrono != null) dotFaceOr() else medium, right = true, maxW = dp(110f)) }
            if (active) zones.add(Zone(row, "stack:${a.id}", a))
            y += dp(STACK_ROW + 8f)
        }
    }

    /** Up to [maxLines] lines of wrapped text, the last one ellipsized. */
    private fun multiline(c: Canvas, s: String, x: Float, firstBaseline: Float, w: Float, maxLines: Int, sizeDp: Float, color: Int, alpha: Int, face: Typeface = regular) {
        text.textSize = dp(sizeDp); text.typeface = face
        var rest = s.replace('\n', ' ').trim()
        var y = firstBaseline
        for (i in 0 until maxLines) {
            if (rest.isEmpty()) return
            if (i == maxLines - 1) { txt(c, rest, x, y, sizeDp, color, alpha, face, maxW = w); return }
            var n = text.breakText(rest, true, w, null)
            if (n < rest.length) rest.lastIndexOf(' ', n).takeIf { it > 0 }?.let { n = it }
            txt(c, rest.substring(0, n), x, y, sizeDp, color, alpha, face, maxW = w)
            rest = rest.substring(n).trimStart()
            y += dp(LINE)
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
            fill.color = button; fill.alpha = alpha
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
        val t = motionTime() / 1000.0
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
        val pulse = when {
            !animate -> 0.2f
            config.reducedMotion -> 0.6f
            else -> 0.3f + 0.7f * abs(sin(SystemClock.elapsedRealtime() / 380.0)).toFloat()
        }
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
    /** The current touch began beside the island (the window is wider than the island): treat it as outside. */
    private var touchOutside = false

    private fun onIsland(x: Float, y: Float): Boolean {
        val m = dp(6f)
        return shapeBounds().any { RectF(it).apply { inset(-m, -m) }.contains(x, y) }
    }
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

    // ---------------- accessibility ----------------
    //
    // Each tappable zone (buttons, media controls, stack rows, the bubble, the pill itself) is exposed as a virtual
    // node, so TalkBack and Switch Access can reach and activate them like the touch targets.

    private val nodeProvider = object : AccessibilityNodeProvider() {
        override fun createAccessibilityNodeInfo(virtualViewId: Int): AccessibilityNodeInfo? {
            if (virtualViewId == View.NO_ID) {
                @Suppress("DEPRECATION") val host = AccessibilityNodeInfo.obtain(this@IslandRenderer)
                onInitializeAccessibilityNodeInfo(host)
                for (i in zones.indices) if (zones[i].id != "seek") host.addChild(this@IslandRenderer, i)
                return host
            }
            val z = zones.getOrNull(virtualViewId) ?: return null
            @Suppress("DEPRECATION") val info = AccessibilityNodeInfo.obtain(this@IslandRenderer, virtualViewId)
            info.setParent(this@IslandRenderer)
            info.packageName = context.packageName
            info.className = if (z.id == "body") View::class.java.name else android.widget.Button::class.java.name
            info.contentDescription = zoneLabel(z)
            val screen = Rect(); z.rect.roundOut(screen)
            if (!screenSpace) { getLocationOnScreen(loc); screen.offset(loc[0], loc[1]) }
            info.setBoundsInScreen(screen)
            @Suppress("DEPRECATION") info.setBoundsInParent(Rect(screen).apply { getLocationOnScreen(loc); offset(-loc[0], -loc[1]) })
            info.isEnabled = true
            info.isVisibleToUser = true
            info.isClickable = true
            info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_CLICK)
            if (z.id == "body") info.addAction(AccessibilityNodeInfo.AccessibilityAction(AccessibilityNodeInfo.ACTION_LONG_CLICK, if (state.expanded) "Collapse" else "Expand"))
            return info
        }

        override fun performAction(virtualViewId: Int, action: Int, arguments: android.os.Bundle?): Boolean {
            if (virtualViewId == View.NO_ID) return performAccessibilityAction(action, arguments)
            val z = zones.getOrNull(virtualViewId) ?: return false
            return when (action) {
                AccessibilityNodeInfo.ACTION_CLICK -> { emit(Gesture.TAP, z); true }
                AccessibilityNodeInfo.ACTION_LONG_CLICK -> { emit(Gesture.LONG_PRESS, z); true }
                else -> false
            }
        }
    }

    override fun getAccessibilityNodeProvider(): AccessibilityNodeProvider = nodeProvider

    private fun zoneLabel(z: Zone): String {
        val a = z.target
        return when {
            z.id == "body" -> describe(state)
            z.id == "bubble" -> "Switch to " + (a?.let { it.title.ifBlank { it.appName } } ?: "other activity")
            z.id == "error" -> "Island needs attention. Open troubleshooting"
            z.id == "media:play" -> if (a?.media?.playbackKnown == false) "Play or pause" else if (a?.media?.playing == true) "Pause" else "Play"
            z.id == "media:prev" -> "Previous track"
            z.id == "media:next" -> "Next track"
            z.id.startsWith("stack:") -> listOfNotNull(a?.appName?.takeIf { it.isNotBlank() }, a?.title, a?.let { trailingText(it) }).joinToString(", ")
            z.id.startsWith("action:") -> a?.actions?.firstOrNull { "action:${it.id}" == z.id }?.label?.ifBlank { null } ?: "Button"
            else -> z.id
        }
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
                touchOutside = !onIsland(ex(e), ey(e))
                if (touchOutside) { listener?.onGesture(Gesture.SWIPE_UP, null, "outside"); return true }
                downX = ex(e); downY = ey(e); longFired = false
                downZone = zoneAt(ex(e), ey(e))
                animatePress(if (state.expanded) 0.985f else 0.94f)
                postDelayed(longPress, ViewConfiguration.getLongPressTimeout().toLong())
            }
            MotionEvent.ACTION_MOVE -> if (touchOutside) return true else if (hypot(ex(e) - downX, ey(e) - downY) > slop) removeCallbacks(longPress)
            MotionEvent.ACTION_CANCEL -> { removeCallbacks(longPress); animatePress(1f) }
            MotionEvent.ACTION_UP -> {
                if (touchOutside) return true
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
        if (isUnlockAnim(p)) return "Phone unlocked"
        val title = if (s.redact && p.sensitive) p.appName else p.title
        p.earbudBattery?.takeIf { p.showAccessoryBattery }?.let { levels ->
            fun percent(level: Int?) = if (level == null) "unavailable" else "$level%"
            return "$title, ${p.subtitle}, left ${percent(levels.left)}, case ${percent(levels.case)}, right ${percent(levels.right)}"
        }
        return listOfNotNull(p.appName.takeIf { it.isNotBlank() }, title, trailingText(p)).joinToString(", ")
    }

    companion object {
        const val GREEN = 0xFF34C759.toInt()
        const val RED = 0xFFD71921.toInt()
        private const val TINT_RED = 0xFFFF6961.toInt()
        private val CLOCK_TYPES = setOf(ActivityType.TIMER, ActivityType.STOPWATCH, ActivityType.TIMER_DONE, ActivityType.COUNTDOWN, ActivityType.RECORDING, ActivityType.WORKOUT)
        /** Shared layout grid, in dp. */
        private const val PAD = 24f
        /** Corner radius of every expanded card, in dp. */
        const val EXPANDED_RADIUS = 28f
        /** Gap above an expanded card and the smallest gap at its sides, in dp. */
        private const val EXPANDED_TOP_GAP = 10f
        /** Minimum room between an expanded card's top edge and the centre of its first row (dp). */
        private const val HEADER_INSET = 14f
        private const val NOTIF_AVATAR = 40f
        private const val NOTIF_AVATAR_GAP = 12f
        private const val NOTIF_ROW_GAP = 12f
        private const val NOTIF_BOTTOM = 16f
        /** Avatar centre below the camera row's centre, so it sits beside the name and the first message line. */
        private const val NOTIF_AVATAR_DY = 12f
        private const val MIN_SIDE_GAP = 16f
        private const val NAV_ARROW = 48f
        /** Smallest gap between the screen's top edge and the island, in dp. */
        private const val MIN_TOP_GAP = 6f
        private const val BODY_GAP = 10f
        private const val ACCESSORY_ART = 76f
        private const val EARBUD_TITLE = 29f
        private const val BOTTOM = 20f
        private const val LINE = 23f
        private const val DESCENT = 6f
        private const val ROW_GAP = 16f
        private const val BUTTON_H = 40f
        private const val STACK_ROW = 52f
        /** Glyphs for well-known action ids, so round buttons can show an icon. */
        private val ACTION_GLYPHS = mapOf(
            "pause" to Glyph.PAUSE, "resume" to Glyph.PLAY, "add" to Glyph.PLUS, "cancel" to Glyph.CLOSE, "stop" to Glyph.CLOSE,
            "sw-pause" to Glyph.PAUSE, "sw-start" to Glyph.PLAY, "sw-reset" to Glyph.CLOSE,
            "fit-pause" to Glyph.PAUSE, "fit-resume" to Glyph.PLAY, "fit-finish" to Glyph.CHECK,
            "fit-lap" to Glyph.PLUS, "fit-rest" to Glyph.TIMER,
            "hangup" to Glyph.PHONE_END, "decline" to Glyph.PHONE_END, "answer" to Glyph.PHONE,
        )
        private val WIDE_LABEL = setOf(ActivityType.SYSTEM, ActivityType.BLUETOOTH, ActivityType.MISSED_CALL, ActivityType.AUTH)
    }
}

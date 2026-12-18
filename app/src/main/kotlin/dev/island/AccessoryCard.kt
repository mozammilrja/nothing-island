package dev.island

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.PathInterpolator
import kotlin.math.abs
import kotlin.math.max

/**
 * The bottom card shown when earbuds or headphones connect: it slides up from the bottom of the screen with the
 * device name, a large drawing of earbuds and the battery the accessory reports. Swipe down, tap the close button
 * or wait a few seconds to dismiss. Drawn by hand: no product artwork is used.
 */
class AccessoryCard(private val context: Context, private val wm: WindowManager) {
    private val main = Handler(Looper.getMainLooper())
    private var view: CardView? = null
    private val hide = Runnable { dismiss() }

    /** [battery] 0..100 as reported by the accessory, or null when it reports none (nothing is shown then). */
    fun show(name: String, battery: Int?, onOpen: () -> Unit) {
        val v = view ?: CardView(context).also { add(it) }
        v.name = name; v.battery = battery; v.onOpen = onOpen
        v.invalidate()
        v.enter()
        main.removeCallbacks(hide)
        main.postDelayed(hide, SHOW_MS)
    }

    fun dismiss() {
        main.removeCallbacks(hide)
        val v = view ?: return
        v.exit { runCatching { wm.removeView(v) }; if (view === v) view = null }
    }

    fun destroy() { main.removeCallbacks(hide); view?.let { runCatching { wm.removeView(it) } }; view = null }

    private fun add(v: CardView) {
        val d = context.resources.displayMetrics.density
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, (CARD_H_DP * d + BOTTOM_GAP_DP * d).toInt(),
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.BOTTOM
            fitInsetsTypes = 0
            title = "Accessory"
        }
        wm.addView(v, lp)
        view = v
    }

    @SuppressLint("ViewConstructor")
    private inner class CardView(ctx: Context) : View(ctx) {
        var name = ""
        var battery: Int? = null
        var onOpen: () -> Unit = {}

        private val d = ctx.resources.displayMetrics.density
        private fun dp(v: Float) = v * d
        private val dark get() = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        private val surface get() = if (dark) 0xFF1C1C1E.toInt() else Color.WHITE
        private val ink get() = if (dark) Color.WHITE else 0xFF111111.toInt()
        private val dim get() = if (dark) 0xFF98989F.toInt() else 0xFF6E6E73.toInt()
        private val chip get() = if (dark) 0xFF2C2C2E.toInt() else 0xFFE9E9EB.toInt()

        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
        private val semibold = Typeface.create(Typeface.DEFAULT, 600, false)
        private val regular = Typeface.create(Typeface.DEFAULT, 400, false)
        private val card = RectF()
        private val close = RectF()
        private var offset = 1f // 0 = shown, 1 = below the screen
        private var anim: ValueAnimator? = null

        fun enter() = animateTo(0f, 340, PathInterpolator(0.15f, 1.15f, 0.3f, 1f), null)
        fun exit(done: () -> Unit) = animateTo(1f, 260, PathInterpolator(0.4f, 0f, 1f, 1f), done)

        private fun animateTo(target: Float, ms: Long, interp: android.view.animation.Interpolator, done: (() -> Unit)?) {
            anim?.cancel()
            anim = ValueAnimator.ofFloat(offset, target).apply {
                duration = ms; interpolator = interp
                addUpdateListener { offset = it.animatedValue as Float; invalidate() }
                if (done != null) addListener(object : AnimatorListenerAdapter() { override fun onAnimationEnd(a: Animator) = done() })
                start()
            }
        }

        override fun onDraw(c: Canvas) {
            val m = dp(10f)
            val h = dp(CARD_H_DP)
            val top = dp(4f) + offset * (h + dp(BOTTOM_GAP_DP))
            card.set(m, top, width - m, top + h)
            // Soft shadow, then the card.
            paint.shader = null
            paint.color = 0x33000000
            c.drawRoundRect(card.left, card.top + dp(2f), card.right, card.bottom + dp(2f), dp(40f), dp(40f), paint)
            paint.color = surface
            c.drawRoundRect(card, dp(38f), dp(38f), paint)

            val cx = card.centerX()
            text.typeface = semibold; text.textSize = dp(21f); text.color = ink
            c.drawText(ellipsize(name, card.width() - dp(110f)), cx, card.top + dp(48f), text)

            // Close button, top right.
            val r = dp(15f)
            close.set(card.right - dp(22f) - 2 * r, card.top + dp(22f), card.right - dp(22f), card.top + dp(22f) + 2 * r)
            paint.color = chip; c.drawCircle(close.centerX(), close.centerY(), r, paint)
            paint.color = dim; paint.strokeWidth = dp(2.2f); paint.strokeCap = Paint.Cap.ROUND
            val k = r * 0.38f
            c.drawLine(close.centerX() - k, close.centerY() - k, close.centerX() + k, close.centerY() + k, paint)
            c.drawLine(close.centerX() + k, close.centerY() - k, close.centerX() - k, close.centerY() + k, paint)

            drawEarbuds(c, cx, card.top + dp(160f), dp(150f))

            val b = battery
            val y = card.bottom - dp(38f)
            if (b != null) {
                // Battery: a small battery shape filled to the level, and the percentage.
                text.typeface = regular; text.textSize = dp(15f)
                val pct = "$b%"
                val tw = text.measureText(pct)
                val bw = dp(30f); val bh = dp(14f); val gap = dp(8f)
                val start = cx - (bw + dp(3f) + gap + tw) / 2
                paint.style = Paint.Style.STROKE; paint.strokeWidth = dp(1.4f); paint.color = dim
                c.drawRoundRect(start, y - bh / 2 - dp(5f), start + bw, y + bh / 2 - dp(5f), dp(4f), dp(4f), paint)
                paint.style = Paint.Style.FILL
                c.drawRoundRect(start + bw + dp(1.5f), y - dp(8.5f), start + bw + dp(3.5f), y - dp(1.5f), dp(1f), dp(1f), paint)
                paint.color = if (b <= 20) 0xFFFF3B30.toInt() else 0xFF34C759.toInt()
                val inner = (bw - dp(4f)) * b / 100f
                c.drawRoundRect(start + dp(2f), y - bh / 2 - dp(3f), start + dp(2f) + inner, y + bh / 2 - dp(7f), dp(2.5f), dp(2.5f), paint)
                text.color = ink; text.textAlign = Paint.Align.LEFT
                c.drawText(pct, start + bw + dp(3f) + gap, y, text)
                text.textAlign = Paint.Align.CENTER
            } else {
                text.typeface = regular; text.textSize = dp(15f); text.color = dim
                c.drawText("Connected", cx, y, text)
            }
        }

        /** Two earbuds with soft shading: a round head with a dark speaker mesh and a stem, tilted toward each other. */
        private fun drawEarbuds(c: Canvas, cx: Float, cy: Float, size: Float) {
            val head = size * 0.2f
            val stemW = size * 0.13f
            val stemH = size * 0.42f
            for (side in intArrayOf(-1, 1)) {
                val hx = cx + side * size * 0.22f
                val hy = cy - size * 0.2f
                c.save()
                c.rotate(-side * 14f, hx, hy)
                // Ground shadow.
                paint.shader = RadialGradient(hx, hy + stemH + head * 0.9f, size * 0.16f, 0x30000000, 0x00000000, Shader.TileMode.CLAMP)
                c.drawOval(hx - size * 0.16f, hy + stemH + head * 0.75f, hx + size * 0.16f, hy + stemH + head * 1.05f, paint)
                // Stem and head, lit from the top left.
                paint.shader = LinearGradient(hx - head, hy - head, hx + head, hy + stemH, 0xFFFFFFFF.toInt(), 0xFFD9D9DE.toInt(), Shader.TileMode.CLAMP)
                c.drawRoundRect(hx - stemW / 2, hy, hx + stemW / 2, hy + stemH + head * 0.3f, stemW / 2, stemW / 2, paint)
                paint.shader = RadialGradient(hx - head * 0.35f, hy - head * 0.4f, head * 1.4f, 0xFFFFFFFF.toInt(), 0xFFCFCFD4.toInt(), Shader.TileMode.CLAMP)
                c.drawCircle(hx, hy, head, paint)
                paint.shader = null
                // Outline so the white buds read on a white card.
                paint.style = Paint.Style.STROKE; paint.strokeWidth = dp(1f); paint.color = 0x22000000
                c.drawCircle(hx, hy, head, paint)
                c.drawRoundRect(hx - stemW / 2, hy + head * 0.85f, hx + stemW / 2, hy + stemH + head * 0.3f, stemW / 2, stemW / 2, paint)
                paint.style = Paint.Style.FILL
                // Speaker mesh, facing inward.
                paint.color = 0xFF3A3A3C.toInt()
                c.drawOval(hx - side * head * 0.05f - head * 0.42f, hy - head * 0.32f, hx - side * head * 0.05f + head * 0.42f, hy + head * 0.32f, paint)
                // Microphone dot at the stem's end.
                paint.color = 0xFF8E8E93.toInt()
                c.drawCircle(hx, hy + stemH + head * 0.08f, stemW * 0.18f, paint)
                c.restore()
            }
        }

        private fun ellipsize(s: String, maxW: Float): String {
            if (text.measureText(s) <= maxW) return s
            var t = s
            while (t.isNotEmpty() && text.measureText("$t…") > maxW) t = t.dropLast(1)
            return "$t…"
        }

        private var downY = 0f
        private var dragging = false

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    if (!card.contains(e.x, e.y)) return false
                    downY = e.y; dragging = false
                    main.removeCallbacks(hide)
                }
                MotionEvent.ACTION_MOVE -> {
                    val dy = e.y - downY
                    if (dy > dp(6f)) dragging = true
                    if (dragging) { anim?.cancel(); offset = max(0f, dy / (card.height() + dp(BOTTOM_GAP_DP))); invalidate() }
                }
                MotionEvent.ACTION_UP -> {
                    val dy = e.y - downY
                    when {
                        dragging && dy > dp(60f) -> dismiss()
                        dragging -> { enter(); main.postDelayed(hide, SHOW_MS) }
                        close.contains(e.x, e.y) || abs(dy) < dp(6f) && e.y < close.bottom + dp(8f) && e.x > close.left - dp(8f) -> dismiss()
                        else -> { dismiss(); onOpen() }
                    }
                }
                MotionEvent.ACTION_CANCEL -> { enter(); main.postDelayed(hide, SHOW_MS) }
            }
            return true
        }
    }

    companion object {
        private const val CARD_H_DP = 300f
        private const val BOTTOM_GAP_DP = 26f
        private const val SHOW_MS = 6_000L
    }
}

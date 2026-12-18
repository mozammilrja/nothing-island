package dev.island

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.PathInterpolator
import dev.island.model.AccessoryStyle
import dev.island.model.EarbudBattery
import dev.island.model.IslandActivity
import dev.island.overlay.AccessoryArtwork
import dev.island.overlay.EarbudBatteryRow
import dev.island.overlay.IslandPalette
import kotlin.math.roundToInt
import kotlin.math.abs
import kotlin.math.max

/**
 * The bottom card shown when earbuds or headphones connect: it slides up from the bottom of the screen with the
 * device name, a large drawing of earbuds and the battery the accessory reports. Swipe down, tap the close button
 * or wait a few seconds to dismiss. Drawn by hand: no product artwork is used.
 */
class AccessoryCard(private val context: Context, private val wm: WindowManager, private val onDismiss: () -> Unit) {
    private val main = Handler(Looper.getMainLooper())
    private var view: CardView? = null
    private val hide = Runnable { dismiss() }

    fun show(activity: IslandActivity, onOpen: () -> Unit) {
        val v = view ?: CardView(context).also { add(it) }
        v.name = activity.title
        v.style = activity.accessory ?: AccessoryStyle.resolve(activity.title, null)
        v.showBattery = activity.showAccessoryBattery
        v.battery = activity.progress
        v.parts = activity.earbudBattery
        v.onOpen = onOpen
        v.invalidate()
        v.enter()
        main.removeCallbacks(hide)
        main.postDelayed(hide, SHOW_MS)
    }

    fun dismiss() {
        main.removeCallbacks(hide)
        val v = view ?: return
        onDismiss()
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
        lateinit var style: AccessoryStyle
        private val artwork = AccessoryArtwork()
        private val earbuds by lazy { EarbudBatteryRow(artwork, resources) }
        var parts: EarbudBattery? = null
        var showBattery = true
        var battery: Float? = null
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

            parts?.takeIf { showBattery }?.let { levels ->
                val palette = if (dark) IslandPalette.Dark else IslandPalette.Light
                earbuds.draw(c, style, levels, cx, card.top + dp(103f), card.width() - dp(32f), dp(1.3f), palette)
                return
            }
            artwork.draw(c, style, cx, card.top + dp(160f), dp(150f))

            val b = battery
            val y = card.bottom - dp(38f)
            if (showBattery) {
                text.typeface = regular; text.textSize = dp(15f)
                val pct = if (b == null) "—" else "${(b * 100).roundToInt()}%"
                val tw = text.measureText(pct)
                val bw = dp(33f); val gap = dp(8f)
                val start = cx - (bw + gap + tw) / 2
                val tint = if (b != null && b <= 0.2f) IslandActivity.RED else IslandActivity.GREEN
                artwork.drawBattery(c, start + bw / 2, y - dp(5f), bw, b, dim, tint.toInt())
                text.color = if (b == null) dim else ink; text.textAlign = Paint.Align.LEFT
                c.drawText(pct, start + bw + gap, y, text)
                text.textAlign = Paint.Align.CENTER
            } else {
                text.typeface = regular; text.textSize = dp(15f); text.color = dim
                c.drawText("Connected", cx, y, text)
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

package dev.island

import android.accessibilityservice.AccessibilityService
import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.accessibility.AccessibilityWindowInfo
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent

class IslandService : AccessibilityService(), IslandHub.Sink, IslandView.Listener {

    companion object {
        var instance: IslandService? = null
            private set
        const val PREFS = "island"
        const val KEY_HIDE_IDLE = "hide_idle"
    }

    private val main = Handler(Looper.getMainLooper())
    private lateinit var wm: WindowManager
    private var view: IslandView? = null
    private lateinit var lp: WindowManager.LayoutParams

    private val queue = ArrayDeque<NotifInfo>()
    private var showingNotif: NotifInfo? = null
    private var charging = false
    private var userExpanded = false
    private var statusBarVisible = true
    private var landscape = false
    private var lastPlayingAt = 0L

    private val endTransient = Runnable { showingNotif = null; charging = false; nextOrRefresh() }
    private val collapseMedia = Runnable { userExpanded = false; refresh() }
    private val recheck = Runnable { refresh() }

    private val power = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            if (i.action == Intent.ACTION_POWER_CONNECTED) showCharging()
        }
    }

    override fun onServiceConnected() {
        instance = this
        wm = getSystemService(WindowManager::class.java)
        landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        build()
        IslandHub.sink = this
        registerReceiver(power, IntentFilter(Intent.ACTION_POWER_CONNECTED))
    }

    private fun geometry(): Geo {
        val metrics = wm.maximumWindowMetrics
        val b = metrics.bounds
        val w = minOf(b.width(), b.height())
        val cutout = metrics.windowInsets.displayCutout
        val p = cutout?.cutoutPath
        if (p != null && !p.isEmpty) {
            val r = RectF(); p.computeBounds(r, true)
            return Geo(r.centerX(), r.centerY(), maxOf(r.width(), r.height()) / 2, w)
        }
        val top = cutout?.boundingRectTop
        if (top != null && !top.isEmpty) {
            return Geo(top.exactCenterX(), top.exactCenterY(), minOf(top.width(), top.height()) / 2f, w)
        }
        val d = resources.displayMetrics.density
        return Geo(w / 2f, 14 * d, 10 * d, w)
    }

    private fun build() {
        view?.let { runCatching { wm.removeView(it) } }
        val g = geometry()
        val v = IslandView(this, g)
        v.listener = this
        lp = WindowManager.LayoutParams(
            2, 2,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            fitInsetsTypes = 0
            title = "Island"
        }
        wm.addView(v, lp)
        view = v
        refresh(force = true)
    }

    override fun onWindowRect(screenRect: Rect, touchable: Boolean) {
        val v = view ?: return
        lp.x = screenRect.left; lp.y = screenRect.top
        lp.width = screenRect.width(); lp.height = screenRect.height()
        lp.flags = if (touchable) lp.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        else lp.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        runCatching { wm.updateViewLayout(v, lp) }
    }

    // ---------- state ----------

    private fun desiredMode(): Mode {
        if (landscape || !statusBarVisible) return Mode.HIDDEN
        if (showingNotif != null) return Mode.NOTIF
        if (charging) return Mode.CHARGING
        val m = IslandHub.media
        if (m != null && userExpanded) return Mode.MEDIA
        if (m != null && (m.playing || System.currentTimeMillis() - lastPlayingAt < 60_000)) return Mode.COMPACT
        val hideIdle = getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(KEY_HIDE_IDLE, false)
        return if (hideIdle) Mode.HIDDEN else Mode.IDLE
    }

    fun refresh(force: Boolean = false) {
        val v = view ?: return
        v.media = IslandHub.media
        v.notif = showingNotif
        v.setMode(desiredMode(), force)
    }

    private fun nextOrRefresh() {
        val n = queue.removeFirstOrNull()
        if (n != null) show(n) else refresh()
    }

    private fun show(n: NotifInfo) {
        showingNotif = n
        main.removeCallbacks(endTransient)
        main.postDelayed(endTransient, 4500)
        refresh()
    }

    private fun showCharging() {
        val bm = getSystemService(BatteryManager::class.java)
        view?.batteryPct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        if (showingNotif != null) return
        charging = true
        main.removeCallbacks(endTransient)
        main.postDelayed(endTransient, 2800)
        refresh()
    }

    fun testCharging() = showCharging()

    override fun onNotification(n: NotifInfo) {
        val cur = showingNotif
        if (cur != null && cur.key == n.key) { show(n); return }
        queue.removeAll { it.key == n.key }
        if (cur == null) show(n) else queue.addLast(n)
    }

    override fun onNotificationRemoved(key: String) {
        queue.removeAll { it.key == key }
        if (showingNotif?.key == key) { main.removeCallbacks(endTransient); showingNotif = null; nextOrRefresh() }
    }

    override fun onMedia(m: MediaInfo?) {
        if (m?.playing == true) lastPlayingAt = System.currentTimeMillis()
        main.removeCallbacks(recheck)
        if (m != null && !m.playing) main.postDelayed(recheck, 61_000)
        if (m == null) userExpanded = false
        refresh()
    }

    // ---------- gestures ----------

    override fun onTap(mode: Mode, x: Float, y: Float) {
        when (mode) {
            Mode.NOTIF -> {
                val n = showingNotif
                main.removeCallbacks(endTransient)
                showingNotif = null
                launch(n?.intent)
                nextOrRefresh()
            }
            Mode.COMPACT -> { userExpanded = true; armCollapse(); refresh() }
            Mode.MEDIA -> {
                val m = IslandHub.media ?: return
                val t = m.controller.transportControls
                when (view?.mediaControlAt(x, y)) {
                    0 -> t.skipToPrevious()
                    1 -> if (m.playing) t.pause() else t.play()
                    2 -> t.skipToNext()
                    else -> { userExpanded = false; launch(m.controller.sessionActivity); refresh(); return }
                }
                armCollapse()
            }
            Mode.CHARGING -> endTransient.run()
            else -> {}
        }
    }

    private fun armCollapse() {
        main.removeCallbacks(collapseMedia)
        main.postDelayed(collapseMedia, 8000)
    }

    override fun onSwipeUp(mode: Mode) {
        when (mode) {
            Mode.NOTIF, Mode.CHARGING -> { main.removeCallbacks(endTransient); endTransient.run() }
            Mode.MEDIA -> collapseMedia.run()
            else -> {}
        }
    }

    override fun onOutside(mode: Mode) {
        if (mode == Mode.MEDIA) collapseMedia.run()
    }

    private fun launch(pi: PendingIntent?) {
        pi ?: return
        val opts = ActivityOptions.makeBasic()
        if (Build.VERSION.SDK_INT >= 36) {
            opts.setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOW_ALWAYS)
        } else {
            @Suppress("DEPRECATION")
            opts.setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
        }
        runCatching { pi.send(this, 0, null, null, null, null, opts.toBundle()) }
    }

    // ---------- system ----------

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val l = newConfig.orientation == Configuration.ORIENTATION_LANDSCAPE
        if (l != landscape) { landscape = l; refresh() }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val ws = runCatching { windows }.getOrNull()?.takeIf { it.isNotEmpty() } ?: return
        val r = Rect()
        val bar = ws.any { w ->
            w.getBoundsInScreen(r)
            w.type == AccessibilityWindowInfo.TYPE_SYSTEM && r.top <= 0 && r.height() in 1..400 &&
                r.width() >= resources.displayMetrics.widthPixels / 2
        }
        if (bar != statusBarVisible) {
            statusBarVisible = bar
            refresh()
        }
    }
    override fun onInterrupt() {}

    override fun onDestroy() {
        instance = null
        IslandHub.sink = null
        runCatching { unregisterReceiver(power) }
        view?.let { runCatching { wm.removeView(it) } }
        main.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}

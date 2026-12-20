package dev.island

import android.animation.ValueAnimator
import android.accessibilityservice.AccessibilityService
import android.app.ActivityOptions
import android.app.KeyguardManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Log
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import dagger.hilt.android.AndroidEntryPoint
import dev.island.fitness.sensors.FitnessTrackerEngine
import dev.island.integrations.ImageStore
import dev.island.integrations.TelecomProvider
import dev.island.model.ActivityType
import dev.island.model.Gesture
import dev.island.model.IslandActivity
import dev.island.model.IslandSettings
import dev.island.model.IslandUiState
import dev.island.overlay.CutoutGeometry
import dev.island.overlay.IslandRenderer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Hosts the island window. An accessibility overlay is used because it is the only public window type that
 * draws above the status bar and receives touches there; see docs/ANDROID_COMPATIBILITY.md.
 * Window content is never read: only the window list (types and bounds) and the foreground package name.
 */
@AndroidEntryPoint
class IslandAccessibilityService : AccessibilityService(), IslandRenderer.Listener {

    @Inject lateinit var runtime: IslandRuntime
    @Inject lateinit var images: ImageStore
    @Inject lateinit var telecom: TelecomProvider
    @Inject lateinit var trackerEngine: FitnessTrackerEngine

    private val main = Handler(Looper.getMainLooper())
    private var scope: CoroutineScope? = null
    private lateinit var wm: WindowManager
    private var view: IslandRenderer? = null
    private lateinit var lp: WindowManager.LayoutParams
    private var lastPrimary: String? = null
    private var foregroundPkg: String? = null
    private val healthCheck = object : Runnable {
        override fun run() { syncScreenOn(); runtime.checkHealth(); main.postDelayed(this, 30_000) }
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val e = runtime.environment()
            when (i.action) {
                Intent.ACTION_SCREEN_ON -> {
                    runtime.setEnvironment(e.copy(screenOn = true, locked = keyguard().isKeyguardLocked))
                    trackerEngine.syncIfStaleAsync(2_000L)
                }
                Intent.ACTION_SCREEN_OFF -> runtime.setEnvironment(e.copy(screenOn = false, locked = true))
                Intent.ACTION_USER_PRESENT -> {
                    runtime.setEnvironment(e.copy(locked = false))
                    trackerEngine.syncIfStaleAsync(2_000L)
                }
                PowerManager.ACTION_POWER_SAVE_MODE_CHANGED -> applySettings(runtime.settings.value)
            }
        }
    }

    /**
     * The display turning on is seen here right away; the SCREEN_ON broadcast can arrive noticeably later.
     * The broadcast stays registered as a fallback.
     */
    private val displayListener = object : android.hardware.display.DisplayManager.DisplayListener {
        override fun onDisplayAdded(id: Int) {}
        override fun onDisplayRemoved(id: Int) {}
        override fun onDisplayChanged(id: Int) {
            if (id != android.view.Display.DEFAULT_DISPLAY) return
            syncScreenOn()
            // A cutout or display-size change doesn't always arrive as a configuration change.
            main.removeCallbacks(refreshGeometry)
            main.postDelayed(refreshGeometry, 300)
        }
    }

    /**
     * Corrects a stale "screen off": if the display is actually on, say so. Called from the display listener, every
     * window event and the health check, so a missed broadcast or a start-up race can't keep the island hidden.
     */
    private fun syncScreenOn() {
        val e = runtime.environment()
        if (e.screenOn) return
        val on = getSystemService(android.hardware.display.DisplayManager::class.java)
            .getDisplay(android.view.Display.DEFAULT_DISPLAY)?.state == android.view.Display.STATE_ON
        if (on) runtime.setEnvironment(e.copy(screenOn = true, locked = keyguard().isKeyguardLocked))
    }

    override fun onServiceConnected() {
        instance = this
        wm = getSystemService(WindowManager::class.java)
        val card = AccessoryCard(this, wm, runtime.bluetooth::dismissPopup).also { accessoryCard = it }
        runtime.bluetooth.cardHost = { activity ->
            card.show(activity) {
                runCatching { startActivity(android.content.Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
            true
        }
        runtime.start()
        trackerEngine.startMonitoring()
        runtime.setEnvironment(
            runtime.environment().copy(
                screenOn = getSystemService(PowerManager::class.java).isInteractive ||
                    getSystemService(android.hardware.display.DisplayManager::class.java)
                        .getDisplay(android.view.Display.DEFAULT_DISPLAY)?.state == android.view.Display.STATE_ON,
                locked = keyguard().isKeyguardLocked,
                landscape = isLandscape(),
            )
        )
        buildWindow()
        registerReceiver(receiver, IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_SCREEN_OFF); addAction(Intent.ACTION_USER_PRESENT)
            addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
        }, RECEIVER_NOT_EXPORTED)
        getSystemService(android.hardware.display.DisplayManager::class.java).registerDisplayListener(displayListener, main)
        val s = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        scope = s
        s.launch { runtime.state.collect { render(it) } }
        s.launch { runtime.settings.collectLatest { applySettings(it) } }
        // "Remove animations" in system settings switches the island to reduced motion right away (Android 13+).
        if (Build.VERSION.SDK_INT >= 33) {
            val l = ValueAnimator.DurationScaleChangeListener { main.post { applySettings(runtime.settings.value) } }
            if (ValueAnimator.registerDurationScaleChangeListener(l)) durationScaleListener = l
        }
        main.postDelayed(healthCheck, 30_000)
        Log.i(TAG, "connected")
    }

    private fun keyguard() = getSystemService(KeyguardManager::class.java)

    /** From the display's rotation: the service's own configuration can lag behind during app transitions. */
    private fun isLandscape(): Boolean {
        val rot = getSystemService(android.hardware.display.DisplayManager::class.java).getDisplay(android.view.Display.DEFAULT_DISPLAY)?.rotation
        return rot == android.view.Surface.ROTATION_90 || rot == android.view.Surface.ROTATION_270
    }

    // ---------------- window ----------------

    private fun buildWindow() {
        view?.let { runCatching { wm.removeView(it) } }
        val v = IslandRenderer(this, images)
        v.listener = this
        v.geometry = geometry(runtime.settings.value)
        v.screenCornerRadius = screenCornerRadius()
        lp = WindowManager.LayoutParams(
            1, 1,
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
        v.render(runtime.state.value)
    }

    /** Camera cutout from the public DisplayCutout API, corrected by the user's calibration. */
    private fun geometry(s: IslandSettings): CutoutGeometry {
        val metrics = wm.maximumWindowMetrics
        val b = metrics.bounds
        val w = minOf(b.width(), b.height())
        val h = maxOf(b.width(), b.height())
        // The camera is on a side edge after rotation. Centre the island on the wide top edge.
        if (isLandscape()) return CutoutGeometry(h / 2f, 0f, 0f, h, w, false)
        val cutout = metrics.windowInsets.displayCutout
        val p = cutout?.cutoutPath
        val top = cutout?.boundingRectTop
        val d = resources.displayMetrics.density
        val g = if (p != null && !p.isEmpty) {
            // The path holds every cutout (some phones have one at the top and one at the bottom): keep only the
            // top one, or its bounds would span the whole screen. Clip to the top half of the screen, not to
            // boundingRectTop: some phones (this Nothing included) report only half the hole there.
            val topOnly = android.graphics.Path(p).apply {
                op(android.graphics.Path().apply { addRect(0f, 0f, w.toFloat(), h / 2f, android.graphics.Path.Direction.CW) }, android.graphics.Path.Op.INTERSECT)
            }
            val rf = RectF(); (if (topOnly.isEmpty) p else topOnly).computeBounds(rf, true)
            CutoutGeometry.forCutout(rf.centerX(), rf.centerY(), minOf(rf.width(), rf.height()) / 2, w, h, d)
        } else if (top != null && !top.isEmpty) {
            CutoutGeometry.forCutout(top.exactCenterX(), top.exactCenterY(), minOf(top.width(), top.height()) / 2f, w, h, d)
        } else CutoutGeometry.forCutout(null, 0f, 0f, w, h, d)
        if (!s.autoCalibrate && s.manualRadius > 0) {
            return CutoutGeometry(s.manualCenterX.toFloat() + s.offsetX, s.manualCenterY.toFloat() + s.offsetY, s.manualRadius.toFloat(), w, h, true)
        }
        return g.copy(cx = g.cx + s.offsetX, cy = g.cy + s.offsetY)
    }

    /** The screen's top-left corner radius in px, from the public Display API (0 if the screen reports none). */
    private fun screenCornerRadius(): Float =
        getSystemService(android.hardware.display.DisplayManager::class.java).getDisplay(android.view.Display.DEFAULT_DISPLAY)
            ?.getRoundedCorner(android.view.RoundedCorner.POSITION_TOP_LEFT)?.radius?.toFloat() ?: 0f

    fun detectedGeometry(): CutoutGeometry = geometry(IslandSettings())

    private fun applySettings(s: IslandSettings) {
        val v = view ?: return
        v.geometry = geometry(s)
        Log.i(TAG, "geometry ${v.geometry}")
        v.screenCornerRadius = screenCornerRadius()
        v.config = runtime.renderConfig(s)
        v.doubleTapEnabled = s.gesture(Gesture.DOUBLE_TAP) != dev.island.model.GestureAction.NONE
    }

    override fun onWindow(rect: Rect, touchable: Boolean) {
        val v = view ?: return
        // Portrait: the window never moves, it only grows or shrinks downwards. Android animates a change of window
        // position, which made the whole island slide sideways after a notification closed. A full-width strip from
        // the top only covers the status bar (nothing to tap there; the shade gesture is handled by the system).
        val screenRect = if (isLandscape()) rect else {
            val w = resources.displayMetrics.widthPixels
            Rect(0, 0, w, rect.bottom.coerceAtLeast(1))
        }
        if (lp.x == screenRect.left && lp.y == screenRect.top && lp.width == screenRect.width() && lp.height == screenRect.height() &&
            ((lp.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE) == 0) == touchable) return
        lp.x = screenRect.left; lp.y = screenRect.top
        lp.width = screenRect.width().coerceAtLeast(1); lp.height = screenRect.height().coerceAtLeast(1)
        lp.flags = if (touchable) lp.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        else lp.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        runCatching { wm.updateViewLayout(v, lp) }
    }

    private fun render(s: IslandUiState) {
        view?.idleTouchable = runtime.media.hasSession
        view?.render(s)
        val p = s.primary
        if (p?.id != lastPrimary && p != null && runtime.settings.value.haptics) {
            when (p.type) {
                ActivityType.INCOMING_CALL -> haptic(VibrationEffect.Composition.PRIMITIVE_THUD)
                ActivityType.NOTIFICATION, ActivityType.TIMER_DONE, ActivityType.CHARGING -> if (!p.persistent) haptic(VibrationEffect.Composition.PRIMITIVE_TICK)
                else -> {}
            }
        }
        lastPrimary = p?.id
    }

    // ---------------- gestures ----------------

    override fun onGesture(gesture: Gesture, target: IslandActivity?, zone: String?) {
        if (zone != "outside") Log.i(TAG, "gesture $gesture ${target?.type} $zone")
        if (runtime.settings.value.haptics && zone != "outside") {
            haptic(if (gesture == Gesture.LONG_PRESS) VibrationEffect.Composition.PRIMITIVE_CLICK else VibrationEffect.Composition.PRIMITIVE_TICK)
        }
        perform(runtime.onGesture(gesture, target, zone))
    }

    /** Carries out what a gesture asked for; also used by the in-app live preview so it behaves like the island. */
    fun perform(fx: HostEffect?) {
        when (fx) {
            is HostEffect.Launch -> if (!send(fx.intent)) fx.fallbackPackage?.let(::launchApp)
            is HostEffect.LaunchApp -> launchApp(fx.packageName)
            is HostEffect.Reply -> runCatching {
                startActivity(ReplyActivity.intent(this, fx.activityId, fx.actionId, fx.label).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            HostEffect.OpenTroubleshooting -> runCatching {
                startActivity(MainActivity.intent(this, MainActivity.ROUTE_TROUBLESHOOTING).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            HostEffect.InCallScreen -> telecom.showInCallScreen()
            HostEffect.OpenShade -> performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
            null -> {}
        }
    }

    private fun launchApp(packageName: String) {
        runCatching {
            packageManager.getLaunchIntentForPackage(packageName)?.let { startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
    }

    /** Fires a PendingIntent from the island; the user's tap is what allows it to open a screen. */
    private fun send(pi: PendingIntent): Boolean {
        val opts = ActivityOptions.makeBasic().apply {
            if (Build.VERSION.SDK_INT >= 36) {
                setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOW_ALWAYS)
            } else if (Build.VERSION.SDK_INT >= 34) {
                @Suppress("DEPRECATION")
                setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
            }
        }.toBundle()
        return runCatching { pi.send(this, 0, null, null, null, null, opts) }.isSuccess
    }

    private fun haptic(primitive: Int) {
        val v = getSystemService(Vibrator::class.java) ?: return
        if (!v.areAllPrimitivesSupported(primitive)) return
        runCatching { v.vibrate(VibrationEffect.startComposition().addPrimitive(primitive, 0.7f).compose()) }
    }

    // ---------------- system UI state ----------------

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val l = isLandscape()
        val e = runtime.environment()
        if (l != e.landscape) runtime.setEnvironment(e.copy(landscape = l))
        applySettings(runtime.settings.value)
        // Window metrics (and the cutout) can lag the configuration change by a frame or two: read them again.
        main.removeCallbacks(refreshGeometry)
        main.postDelayed(refreshGeometry, 500)
    }

    /** Re-reads the camera cutout and screen size; only redraws when they actually changed. */
    private val refreshGeometry = Runnable {
        val v = view ?: return@Runnable
        val g = geometry(runtime.settings.value)
        if (g != v.geometry) applySettings(runtime.settings.value)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        syncScreenOn()
        if (event?.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            event.packageName?.toString()?.let { if (it != packageName) foregroundPkg = it }
        }
        val ws = runCatching { windows }.getOrNull()?.takeIf { it.isNotEmpty() } ?: return
        val r = Rect()
        var bar = false
        var shade = false
        var secure = false
        val dm = resources.displayMetrics
        val landscape = isLandscape()
        val short = minOf(dm.widthPixels, dm.heightPixels)
        val long = maxOf(dm.widthPixels, dm.heightPixels)
        val sw = if (landscape) long else short
        val sh = if (landscape) short else long
        for (w in ws) {
            if (w.type == AccessibilityWindowInfo.TYPE_SYSTEM) {
                w.getBoundsInScreen(r)
                val title = w.title?.toString().orEmpty()
                if (SECURE_TITLES.any { title.contains(it, ignoreCase = true) }) secure = true
                if (r.top > 0 || r.width() < sw / 2) continue
                if (r.height() in 1..400) {
                    bar = true
                    if (!landscape) measureStatusBar(w, r)
                }
                if (r.height() > sh / 2) shade = true
            }
        }
        // The lock screen and the pulled-down shade are one full-height system window that draws its own status
        // bar row, so the status bar counts as visible (otherwise the island hid on the lock screen until unlock).
        if (shade) bar = true
        val locked = keyguard().isKeyguardLocked
        val fg = ws.firstOrNull { it.type == AccessibilityWindowInfo.TYPE_APPLICATION && it.isActive }
        val fgPkg = runCatching { fg?.root?.packageName?.toString() }.getOrNull() ?: foregroundPkg
        val visiblePkgs = if (shade || locked) emptySet() else buildSet {
            fgPkg?.let { add(it) }
            for (w in ws) {
                if (w.type == AccessibilityWindowInfo.TYPE_APPLICATION && w.isInPictureInPictureMode) {
                    runCatching { w.root?.packageName?.toString() }.getOrNull()?.let { add(it) }
                }
            }
        }
        runtime.media.setVisiblePackages(visiblePkgs)
        if (!shade && !locked && fgPkg != null && SECURE_PACKAGES.contains(fgPkg)) secure = true
        val e = runtime.environment()
        // Broadcasts can be missed while the process starts, so re-read lock state on every window change.
        val next = e.copy(statusBarVisible = bar, shadeOpen = shade, secureScreen = secure, landscape = landscape, locked = locked)
        if (next != e) runtime.setEnvironment(next)
    }

    /**
     * Finds how far the island may extend before reaching the clock on the left or the icons on the right, from
     * the bounds of the status bar's views. Only bounds are read, never text.
     */
    private fun measureStatusBar(w: AccessibilityWindowInfo, bar: Rect) {
        val v = view ?: return
        val root = runCatching { w.root }.getOrNull()
        if (root == null) { Log.i(TAG, "status bar root unavailable"); return }
        val cx = v.geometry.cx
        var left = 0f
        var right = Float.MAX_VALUE
        val r = Rect()
        val stack = ArrayDeque<android.view.accessibility.AccessibilityNodeInfo>()
        stack.add(root)
        var visited = 0
        while (stack.isNotEmpty() && visited < 300) {
            val n = stack.removeLast(); visited++
            n.getBoundsInScreen(r)
            // Any view (leaf or group, e.g. the icon area that also holds the network speed text) lying wholly on one
            // side of the camera marks content the island must not cover.
            if (n.isVisibleToUser && !r.isEmpty && r.width() < bar.width() / 2 && r.top < bar.bottom && !(r.left < cx && r.right > cx)) {
                if (r.right <= cx) left = maxOf(left, r.right.toFloat()) else right = minOf(right, r.left.toFloat())
            }
            for (i in 0 until n.childCount) n.getChild(i)?.let { stack.add(it) }
        }
        val margin = 8 * resources.displayMetrics.density
        val half = minOf(cx - left, right - cx) - margin
        val limit = if (half > 0 && (left > 0f || right < Float.MAX_VALUE)) half else Float.MAX_VALUE
        val leftLimit = if (left > 0f) cx - left - margin else limit
        v.maxLeftWidth = leftLimit
        if (kotlin.math.abs(limit - v.maxHalfWidth) > 2f) { Log.i(TAG, "status bar clear: left=$left right=$right visited=$visited half=$limit"); v.maxHalfWidth = limit }
    }

    override fun onInterrupt() {}

    /** Held as Any so the API 33 listener type is only touched on Android 13+. */
    private var durationScaleListener: Any? = null
    private var accessoryCard: AccessoryCard? = null

    override fun onDestroy() {
        if (Build.VERSION.SDK_INT >= 33) (durationScaleListener as? ValueAnimator.DurationScaleChangeListener)?.let {
            ValueAnimator.unregisterDurationScaleChangeListener(it)
        }
        instance = null
        runtime.bluetooth.cardHost = null
        accessoryCard?.destroy(); accessoryCard = null
        runCatching { getSystemService(android.hardware.display.DisplayManager::class.java).unregisterDisplayListener(displayListener) }
        scope?.cancel()
        main.removeCallbacksAndMessages(null)
        runCatching { unregisterReceiver(receiver) }
        view?.let { runCatching { wm.removeView(it) } }
        view = null
        runtime.stop()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "Island"
        @Volatile var instance: IslandAccessibilityService? = null
            private set

        /** Screens where nothing may be drawn over system security UI. */
        val SECURE_PACKAGES = setOf(
            "com.android.permissioncontroller", "com.google.android.permissioncontroller",
            "com.android.packageinstaller", "com.google.android.packageinstaller",
            "com.android.credentialmanager", "com.google.android.gms.auth",
        )
        val SECURE_TITLES = listOf("BiometricPrompt", "Bouncer", "Biometric")
    }
}


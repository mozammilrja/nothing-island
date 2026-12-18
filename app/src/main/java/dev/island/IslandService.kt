package dev.island

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.app.ActivityOptions
import android.app.KeyguardManager
import android.app.PendingIntent
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.media.AudioManager
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo

class IslandService : AccessibilityService(), IslandHub.Sink, IslandView.Listener {

    companion object {
        var instance: IslandService? = null
            private set
        const val PREFS = "island"
        const val KEY_HIDE_IDLE = "hide_idle"
        private const val ACTION_BT_BATTERY = "android.bluetooth.device.action.BATTERY_LEVEL_CHANGED"
        private const val EXTRA_BT_BATTERY = "android.bluetooth.device.extra.BATTERY_LEVEL"
    }

    private val main = Handler(Looper.getMainLooper())
    private lateinit var wm: WindowManager
    private var view: IslandView? = null
    private lateinit var lp: WindowManager.LayoutParams

    /** Short-lived things (notification, charging, ringer, unlock, headphones) shown over everything else. */
    private var transient: Content? = null
    private val notifQueue = ArrayDeque<NotifInfo>()
    /** "media" or a LiveInfo key the user expanded with a long press. */
    private var expandedKey: String? = null
    private var statusBar = true
    private var shadeOpen = false
    private var landscape = false
    private var locked = false
    private var screenOn = true
    private var lastPlayingAt = 0L
    private var lastBattery = -1
    private var btAddress: String? = null
    private var wasIncoming = false

    private val endTransient = Runnable { transient = null; nextOrRefresh() }
    private val collapse = Runnable { expandedKey = null; refresh() }
    private val recheck = Runnable { refresh() }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            when (i.action) {
                Intent.ACTION_POWER_CONNECTED -> showBattery()
                Intent.ACTION_BATTERY_CHANGED -> onBattery(i)
                AudioManager.RINGER_MODE_CHANGED_ACTION -> if (!isInitialStickyBroadcast) {
                    showTransient(Content.Ringer(i.getIntExtra(AudioManager.EXTRA_RINGER_MODE, AudioManager.RINGER_MODE_NORMAL)), 1800)
                }
                Intent.ACTION_SCREEN_ON -> { screenOn = true; locked = keyguard().isKeyguardLocked; refresh() }
                Intent.ACTION_SCREEN_OFF -> { screenOn = false; locked = true; expandedKey = null; refresh() }
                Intent.ACTION_USER_PRESENT -> {
                    locked = false
                    showTransient(Content.Lock(unlocked = true), 900)
                }
                BluetoothDevice.ACTION_ACL_CONNECTED -> onBluetooth(i)
                ACTION_BT_BATTERY -> onBluetoothBattery(i)
            }
        }
    }

    override fun onServiceConnected() {
        instance = this
        wm = getSystemService(WindowManager::class.java)
        landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        locked = keyguard().isKeyguardLocked
        screenOn = getSystemService(PowerManager::class.java).isInteractive
        build()
        IslandHub.sink = this
        val f = IntentFilter().apply {
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(AudioManager.RINGER_MODE_CHANGED_ACTION)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
            if (hasBtPermission()) {
                addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
                addAction(ACTION_BT_BATTERY)
            }
        }
        registerReceiver(receiver, f, RECEIVER_EXPORTED)
    }

    private fun keyguard() = getSystemService(KeyguardManager::class.java)

    private fun hasBtPermission() =
        checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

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
        val v = IslandView(this, geometry())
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
        refresh()
    }

    override fun onWindowRect(screenRect: Rect, touchable: Boolean) {
        val v = view ?: return
        lp.x = screenRect.left; lp.y = screenRect.top
        lp.width = screenRect.width(); lp.height = screenRect.height()
        lp.flags = if (touchable) lp.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        else lp.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        runCatching { wm.updateViewLayout(v, lp) }
    }

    // ---------------- deciding what to show ----------------

    private fun mediaActive(): MediaInfo? {
        val m = IslandHub.media ?: return null
        return if (m.playing || System.currentTimeMillis() - lastPlayingAt < 60_000) m else null
    }

    /** Ongoing activities, most important first. */
    private fun activities(): List<Content> {
        val lives = IslandHub.lives.values
        val out = mutableListOf<Content>()
        lives.filter { it.kind == LiveKind.CALL_ONGOING }.forEach { out += Content.LiveCompact(it) }
        lives.filter { it.kind == LiveKind.TIMER }.forEach { out += Content.LiveCompact(it) }
        mediaActive()?.let { out += Content.MediaCompact(it) }
        lives.filter { it.kind == LiveKind.LIVE }.forEach { out += Content.LiveCompact(it) }
        return out
    }

    private fun keyOf(c: Content): String? = when (c) {
        is Content.MediaCompact, is Content.MediaExpanded -> "media"
        is Content.LiveCompact -> c.l.key
        is Content.LiveExpanded -> c.l.key
        else -> null
    }

    private fun desiredScene(): Scene {
        if (landscape || shadeOpen || !screenOn) return Scene(Content.Hidden)
        IslandHub.lives.values.firstOrNull { it.kind == LiveKind.CALL_INCOMING }?.let { return Scene(Content.Incoming(it)) }
        transient?.let { return Scene(it) }
        if (!statusBar) return Scene(Content.Hidden)
        expandedKey?.let { k ->
            if (k == "media") IslandHub.media?.let { return Scene(Content.MediaExpanded(it)) }
            IslandHub.lives[k]?.let { return Scene(Content.LiveExpanded(it)) }
            expandedKey = null
        }
        val acts = activities()
        if (acts.isNotEmpty()) return Scene(acts[0], acts.getOrNull(1))
        if (locked) return Scene(Content.Lock(unlocked = false))
        val hideIdle = getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(KEY_HIDE_IDLE, false)
        return Scene(if (hideIdle) Content.Hidden else Content.Idle)
    }

    fun refresh() {
        val sc = desiredScene()
        android.util.Log.i("IslandDbg", "scene=${sc.main::class.simpleName}/${sc.bubble?.let { it::class.simpleName }} lives=${IslandHub.lives.values.map { it.kind.name + ":" + it.title }} bar=$statusBar shade=$shadeOpen")
        view?.setScene(sc)
    }

    private fun showTransient(c: Content, ms: Long) {
        if (transient is Content.Notif && c !is Content.Notif) return
        transient = c
        main.removeCallbacks(endTransient)
        main.postDelayed(endTransient, ms)
        refresh()
    }

    private fun nextOrRefresh() {
        val n = notifQueue.removeFirstOrNull()
        if (n != null) showNotif(n) else refresh()
    }

    private fun showNotif(n: NotifInfo) {
        transient = Content.Notif(n)
        main.removeCallbacks(endTransient)
        main.postDelayed(endTransient, 5000)
        tick(VibrationEffect.Composition.PRIMITIVE_TICK)
        refresh()
    }

    // ---------------- system events ----------------

    private fun onBattery(i: Intent) {
        val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        if (level < 0) return
        val pct = level * 100 / scale
        val plugged = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
        if (lastBattery > 0 && !plugged && ((lastBattery > 20 && pct <= 20) || (lastBattery > 10 && pct <= 10))) {
            showTransient(Content.Battery(pct, charging = false), 3000)
        }
        lastBattery = pct
    }

    private fun showBattery() {
        val pct = getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        showTransient(Content.Battery(pct, charging = true), 2800)
    }

    fun testCharging() = showBattery()
    fun testRinger() = showTransient(Content.Ringer(AudioManager.RINGER_MODE_SILENT), 1800)
    fun testLowBattery() = showTransient(Content.Battery(9, charging = false), 3000)

    @Suppress("MissingPermission")
    private fun onBluetooth(i: Intent) {
        val dev = i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java) ?: return
        val major = runCatching { dev.bluetoothClass?.majorDeviceClass }.getOrNull()
        if (major != BluetoothClass.Device.Major.AUDIO_VIDEO) return
        btAddress = dev.address
        val name = runCatching { dev.alias ?: dev.name }.getOrNull() ?: "Headphones"
        val battery = runCatching { dev.javaClass.getMethod("getBatteryLevel").invoke(dev) as Int }.getOrNull()?.takeIf { it in 0..100 }
        showTransient(Content.Bluetooth(name, battery), 3500)
    }

    @Suppress("MissingPermission")
    private fun onBluetoothBattery(i: Intent) {
        val dev = i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java) ?: return
        val t = transient as? Content.Bluetooth ?: return
        if (dev.address != btAddress) return
        val lvl = i.getIntExtra(EXTRA_BT_BATTERY, -1).takeIf { it in 0..100 } ?: return
        transient = t.copy(battery = lvl)
        refresh()
    }

    // ---------------- hub ----------------

    override fun onNotification(n: NotifInfo) {
        val cur = transient
        if (cur is Content.Notif && cur.n.key == n.key) { showNotif(n); return }
        notifQueue.removeAll { it.key == n.key }
        if (cur is Content.Notif) notifQueue.addLast(n) else showNotif(n)
    }

    override fun onNotificationRemoved(key: String) {
        notifQueue.removeAll { it.key == key }
        val cur = transient
        if (cur is Content.Notif && cur.n.key == key) { main.removeCallbacks(endTransient); transient = null; nextOrRefresh() }
    }

    override fun onStateChanged() {
        val m = IslandHub.media
        if (m?.playing == true) lastPlayingAt = System.currentTimeMillis()
        main.removeCallbacks(recheck)
        if (m != null && !m.playing) main.postDelayed(recheck, 61_000)
        val incoming = IslandHub.lives.values.any { it.kind == LiveKind.CALL_INCOMING }
        if (incoming && !wasIncoming) tick(VibrationEffect.Composition.PRIMITIVE_THUD)
        wasIncoming = incoming
        refresh()
    }

    // ---------------- gestures ----------------

    override fun onTap(c: Content, zone: String) {
        android.util.Log.i("IslandDbg", "tap ${c::class.simpleName} $zone")
        tick(VibrationEffect.Composition.PRIMITIVE_TICK)
        when (c) {
            is Content.Notif -> {
                main.removeCallbacks(endTransient)
                transient = null
                send(c.n.intent)
                nextOrRefresh()
            }
            is Content.MediaCompact -> if (zone == "bubble") expand("media") else send(c.m.controller.sessionActivity)
            is Content.LiveCompact -> if (zone == "bubble") expand(c.l.key) else send(c.l.intent)
            is Content.MediaExpanded -> {
                val m = c.m
                val t = m.controller.transportControls
                when (zone) {
                    "prev" -> t.skipToPrevious()
                    "play" -> if (m.playing) t.pause() else t.play()
                    "next" -> t.skipToNext()
                    else -> { expandedKey = null; send(m.controller.sessionActivity); refresh(); return }
                }
                armCollapse()
            }
            is Content.LiveExpanded -> {
                val l = c.l
                if (zone.startsWith("action")) {
                    val i = zone.removePrefix("action").toInt()
                    if (l.kind == LiveKind.CALL_ONGOING) send(l.hangUp)
                    else send(l.actions.filter { it.label.isNotBlank() && it.intent != null }.getOrNull(i)?.intent)
                    armCollapse()
                } else {
                    expandedKey = null; send(l.intent); refresh()
                }
            }
            is Content.Incoming -> when (zone) {
                "accept" -> send(c.l.answer)
                "decline" -> send(c.l.decline)
                else -> send(c.l.intent)
            }
            is Content.Battery, is Content.Ringer, is Content.Bluetooth, is Content.Lock -> {
                main.removeCallbacks(endTransient); endTransient.run()
            }
            else -> {}
        }
    }

    override fun onLongPress(c: Content) {
        android.util.Log.i("IslandDbg", "longPress ${c::class.simpleName}")
        val k = keyOf(c) ?: return
        tick(VibrationEffect.Composition.PRIMITIVE_CLICK)
        expand(k)
    }

    private fun expand(key: String) {
        expandedKey = key
        armCollapse()
        refresh()
    }

    private fun armCollapse() {
        main.removeCallbacks(collapse)
        main.postDelayed(collapse, 8000)
    }

    override fun onSwipeUp(c: Content) {
        when (c) {
            is Content.Notif, is Content.Battery, is Content.Ringer, is Content.Bluetooth -> {
                main.removeCallbacks(endTransient); endTransient.run()
            }
            is Content.MediaExpanded, is Content.LiveExpanded -> collapse.run()
            else -> {}
        }
    }

    override fun onOutside(c: Content) {
        if (c is Content.MediaExpanded || c is Content.LiveExpanded) collapse.run()
    }

    /** Fires a PendingIntent (open an app, pause a timer, answer a call...), allowed to open a screen. */
    private fun send(pi: PendingIntent?) {
        pi ?: return
        val opts = ActivityOptions.makeBasic().apply {
            if (Build.VERSION.SDK_INT >= 36) {
                setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOW_ALWAYS)
            } else {
                @Suppress("DEPRECATION")
                setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
            }
        }.toBundle()
        runCatching { pi.send(this, 0, null, null, null, null, opts) }
    }

    private fun tick(primitive: Int) {
        val v = getSystemService(Vibrator::class.java) ?: return
        if (!v.areAllPrimitivesSupported(primitive)) return
        runCatching { v.vibrate(VibrationEffect.startComposition().addPrimitive(primitive, 0.7f).compose()) }
    }

    // ---------------- system UI state ----------------

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val l = newConfig.orientation == Configuration.ORIENTATION_LANDSCAPE
        if (l != landscape) { landscape = l; refresh() }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val ws = runCatching { windows }.getOrNull()?.takeIf { it.isNotEmpty() } ?: return
        val r = Rect()
        var bar = false
        var shade = false
        val dm = resources.displayMetrics
        for (w in ws) {
            if (w.type != AccessibilityWindowInfo.TYPE_SYSTEM) continue
            w.getBoundsInScreen(r)
            if (r.top > 0 || r.width() < dm.widthPixels / 2) continue
            if (r.height() in 1..400) bar = true
            if (r.height() > dm.heightPixels / 2) shade = true
        }
        if (bar != statusBar || shade != shadeOpen) {
            statusBar = bar; shadeOpen = shade
            refresh()
        }
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        instance = null
        IslandHub.sink = null
        runCatching { unregisterReceiver(receiver) }
        view?.let { runCatching { wm.removeView(it) } }
        main.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}

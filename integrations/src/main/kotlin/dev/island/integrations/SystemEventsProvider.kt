package dev.island.integrations

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.media.AudioRecordingConfiguration
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.WindowManager
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.island.data.SettingsRepository
import dev.island.model.ActionStyle
import dev.island.model.ActivityAction
import dev.island.model.ActivityType
import dev.island.model.Chrono
import dev.island.model.Glyph
import dev.island.model.IslandActivity
import dev.island.model.IslandSettings
import dev.island.model.PriorityClass
import dev.island.model.SystemActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.util.function.Consumer
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Ringer mode, Do Not Disturb, flashlight, connectivity, microphone in use, screen recording and unlock.
 * Only public APIs are used. Hotspot state is not available to normal apps and is reported as unavailable.
 */
@Singleton
class SystemEventsProvider @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepo: SettingsRepository,
) : ActivityProvider {
    override val id = "sys"

    private val main = Handler(Looper.getMainLooper())
    private var sink: ActivitySink? = null
    private var scope: CoroutineScope? = null
    private var settings = IslandSettings()
    private var torchOn = false
    private var torchId: String? = null
    private var micSince: Long? = null
    private var screenRecSince: Long? = null
    private var networkReady = false
    private var lastNetwork: String? = null
    private var screenRecordingCallback: Consumer<Int>? = null

    /** Called by the app when DND changes, so notifications can respect it. */
    var onInterruptionFilter: ((Int) -> Unit)? = null

    private fun on(a: SystemActivity) = a in settings.systemActivities

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            when (i.action) {
                AudioManager.RINGER_MODE_CHANGED_ACTION -> if (!isInitialStickyBroadcast && on(SystemActivity.RINGER)) {
                    when (i.getIntExtra(AudioManager.EXTRA_RINGER_MODE, AudioManager.RINGER_MODE_NORMAL)) {
                        AudioManager.RINGER_MODE_SILENT -> post("ringer", "Silent", Glyph.BELL_OFF, IslandActivity.ORANGE, "Silent")
                        AudioManager.RINGER_MODE_VIBRATE -> post("ringer", "Vibrate", Glyph.VIBRATE, IslandActivity.WHITE, "Vibrate")
                        else -> post("ringer", "Ring", Glyph.BELL, IslandActivity.WHITE, "Ring")
                    }
                }
                NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED -> {
                    val f = context.getSystemService(NotificationManager::class.java).currentInterruptionFilter
                    onInterruptionFilter?.invoke(f)
                    if (on(SystemActivity.DND)) {
                        val dnd = f != NotificationManager.INTERRUPTION_FILTER_ALL
                        post("dnd", "Do Not Disturb", Glyph.MOON,
                            if (dnd) 0xFF8E7CFF else IslandActivity.WHITE, if (dnd) "On" else "Off")
                    }
                }
                // The phone was unlocked. Android doesn't say how (face, fingerprint, PIN), so the island only shows a
                // padlock opening: no text and no face graphic that would claim face unlock happened.
                Intent.ACTION_USER_PRESENT -> if (settings.unlockAnimation) {
                    sink?.post(IslandActivity(id = "$id:unlock", type = ActivityType.AUTH, priority = PriorityClass.BACKGROUND,
                        persistent = false, title = "", glyph = Glyph.UNLOCK, timeoutMs = 1_100))
                }
            }
        }
    }

    private val torch = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            torchId = cameraId
            if (enabled != torchOn) { torchOn = enabled; publish() }
        }
    }

    private val recording = object : AudioManager.AudioRecordingCallback() {
        override fun onRecordingConfigChanged(configs: MutableList<AudioRecordingConfiguration>) {
            val active = configs.isNotEmpty()
            if (active && micSince == null) micSince = SystemClock.elapsedRealtime()
            if (!active) micSince = null
            publish()
        }
    }

    private val network = object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(n: Network, caps: NetworkCapabilities) {
            val kind = when {
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile data"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
                else -> "Network"
            }
            main.post { onNetwork(kind) }
        }
        override fun onLost(n: Network) = main.post { onNetwork(null) }.let { }
    }

    private fun onNetwork(kind: String?) {
        val first = !networkReady
        networkReady = true
        if (kind == lastNetwork) return
        lastNetwork = kind
        if (first || !on(SystemActivity.CONNECTIVITY)) return
        if (kind == null) post("net", "Offline", Glyph.WIFI_OFF, IslandActivity.RED, "No internet")
        else post("net", kind, if (kind == "Wi-Fi") Glyph.WIFI else Glyph.WIFI, IslandActivity.WHITE, "Connected")
    }

    override fun start(sink: ActivitySink) {
        this.sink = sink
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main).also { s ->
            s.launch { settingsRepo.settings.collectLatest { settings = it; publish() } }
        }
        val f = IntentFilter().apply {
            addAction(AudioManager.RINGER_MODE_CHANGED_ACTION)
            addAction(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        context.registerReceiver(receiver, f, Context.RECEIVER_EXPORTED)
        context.getSystemService(CameraManager::class.java).registerTorchCallback(torch, main)
        val am = context.getSystemService(AudioManager::class.java)
        am.registerAudioRecordingCallback(recording, main)
        if (am.activeRecordingConfigurations.isNotEmpty()) micSince = SystemClock.elapsedRealtime()
        networkReady = false
        context.getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(network)
        registerScreenRecording()
        publish()
    }

    /** Android 15+: tells us when this app's windows (the island) are being screen-recorded. */
    private fun registerScreenRecording() {
        if (Build.VERSION.SDK_INT < 35) return
        val wm = context.getSystemService(WindowManager::class.java)
        val cb = Consumer<Int> { state ->
            main.post {
                val rec = state == WindowManager.SCREEN_RECORDING_STATE_VISIBLE
                screenRecSince = if (rec) screenRecSince ?: SystemClock.elapsedRealtime() else null
                publish()
            }
        }
        runCatching {
            val initial = wm.addScreenRecordingCallback(context.mainExecutor, cb)
            screenRecordingCallback = cb
            if (initial == WindowManager.SCREEN_RECORDING_STATE_VISIBLE) screenRecSince = SystemClock.elapsedRealtime()
        }
    }

    override fun stop() {
        runCatching { context.unregisterReceiver(receiver) }
        context.getSystemService(CameraManager::class.java).unregisterTorchCallback(torch)
        context.getSystemService(AudioManager::class.java).unregisterAudioRecordingCallback(recording)
        runCatching { context.getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(network) }
        if (Build.VERSION.SDK_INT >= 35) screenRecordingCallback?.let { cb ->
            runCatching { context.getSystemService(WindowManager::class.java).removeScreenRecordingCallback(cb) }
        }
        scope?.cancel()
        sink?.setPersistent(id, emptyList())
        sink = null
    }

    private fun publish() {
        val s = sink ?: return
        val list = ArrayList<IslandActivity>()
        if (torchOn && on(SystemActivity.FLASHLIGHT)) list += IslandActivity(
            id = "$id:torch", type = ActivityType.SYSTEM, priority = PriorityClass.BACKGROUND, persistent = true,
            title = "Flashlight", trailing = "On", glyph = Glyph.FLASHLIGHT, accent = IslandActivity.YELLOW,
            actions = listOf(ActivityAction("torch-off", "Turn off", ActionStyle.PRIMARY)),
        )
        val sr = screenRecSince
        if (sr != null && on(SystemActivity.SCREEN_RECORDING)) list += IslandActivity(
            id = "$id:screenrec", type = ActivityType.RECORDING, priority = PriorityClass.RECORDING, persistent = true,
            title = "Screen recording", glyph = Glyph.SCREEN_RECORD, accent = IslandActivity.RED, chrono = Chrono(zeroAtElapsed = sr),
        )
        val mic = micSince
        if (mic != null && on(SystemActivity.MIC_IN_USE)) list += IslandActivity(
            id = "$id:mic", type = ActivityType.RECORDING, priority = PriorityClass.RECORDING, persistent = true,
            title = "Microphone in use", subtitle = "An app is recording audio", glyph = Glyph.MIC, accent = IslandActivity.ORANGE,
            chrono = Chrono(zeroAtElapsed = mic),
        )
        s.setPersistent(id, list)
    }

    private fun post(kind: String, title: String, glyph: Glyph, accent: Long, trailing: String) {
        sink?.post(
            IslandActivity(
                id = "$id:$kind", type = ActivityType.SYSTEM, priority = PriorityClass.BACKGROUND, persistent = false,
                title = title, trailing = trailing, glyph = glyph, accent = accent, timeoutMs = 1_800,
            )
        )
    }

    override fun onAction(activityId: String, actionId: String, input: String?): ActionResult {
        if (actionId == "torch-off") {
            val idc = torchId ?: return ActionResult.NotHandled
            runCatching { context.getSystemService(CameraManager::class.java).setTorchMode(idc, false) }
            return ActionResult.Done
        }
        return ActionResult.NotHandled
    }

    /** For the settings screen's test button. */
    fun previewRinger() = post("ringer", "Silent", Glyph.BELL_OFF, IslandActivity.ORANGE, "Silent")
}

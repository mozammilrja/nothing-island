package dev.island.integrations

import android.annotation.SuppressLint
import androidx.core.content.IntentCompat
import android.Manifest
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.island.data.SettingsRepository
import dev.island.model.ActivityType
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
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Bluetooth audio connect/disconnect with battery level when the accessory reports it (standard HFP/BAS),
 * and audio output changes. Needs the BLUETOOTH_CONNECT runtime permission for device names.
 */
@Singleton
class BluetoothProvider @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepo: SettingsRepository,
) : ActivityProvider {
    override val id = "bt"

    private val main = Handler(Looper.getMainLooper())
    private var sink: ActivitySink? = null
    private var scope: CoroutineScope? = null
    private var settings = IslandSettings()
    private var registered = false
    private var lastAddress: String? = null
    private var lastName: String = ""
    private var audioReady = false

    fun hasPermission() = context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            if (!settings.bluetoothEnabled) return
            val dev = IntentCompat.getParcelableExtra(i, BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java) ?: return
            if (!isAudio(dev)) return
            when (i.action) {
                BluetoothDevice.ACTION_ACL_CONNECTED -> {
                    lastAddress = dev.address
                    lastName = name(dev)
                    connectedAt = android.os.SystemClock.elapsedRealtime()
                    show(lastName, "Connected", battery(dev), popup = true)
                }
                BluetoothDevice.ACTION_ACL_DISCONNECTED -> if (settings.bluetoothDisconnect) show(name(dev), "Disconnected", null, IslandActivity.GRAY)
                ACTION_BATTERY_LEVEL_CHANGED -> if (dev.address == lastAddress && settings.bluetoothBattery) {
                    val lvl = i.getIntExtra(EXTRA_BATTERY_LEVEL, -1).takeIf { it in 0..100 } ?: return
                    // The battery usually arrives a moment after connecting: refresh the popup then, later only the pill.
                    show(lastName, "Connected", lvl, popup = android.os.SystemClock.elapsedRealtime() - connectedAt < POPUP_WINDOW_MS)
                }
            }
        }
    }

    private val audioCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>) {
            // The first callback lists devices that were already connected; skip it.
            if (!audioReady) { audioReady = true; return }
            if (SystemActivity.AUDIO_OUTPUT !in settings.systemActivities) return
            val out = added.firstOrNull { it.isSink && it.type in HEADPHONE_TYPES } ?: return
            sink?.post(
                IslandActivity(
                    id = "$id:audio", type = ActivityType.SYSTEM, priority = PriorityClass.BACKGROUND, persistent = false,
                    title = out.productName?.toString()?.ifBlank { null } ?: "Headphones", trailing = "Audio",
                    glyph = Glyph.SPEAKER, timeoutMs = 2_200,
                )
            )
        }
    }

    override fun start(sink: ActivitySink) {
        this.sink = sink
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main).also { s ->
            s.launch { settingsRepo.settings.collectLatest { settings = it } }
        }
        register()
        audioReady = false
        context.getSystemService(AudioManager::class.java).registerAudioDeviceCallback(audioCallback, main)
    }

    /** Registers Bluetooth receivers; call again after the permission is granted. */
    fun register() {
        if (registered || !hasPermission()) return
        val f = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            addAction(ACTION_BATTERY_LEVEL_CHANGED)
        }
        context.registerReceiver(receiver, f, Context.RECEIVER_EXPORTED)
        registered = true
    }

    override fun stop() {
        if (registered) runCatching { context.unregisterReceiver(receiver) }
        registered = false
        context.getSystemService(AudioManager::class.java).unregisterAudioDeviceCallback(audioCallback)
        scope?.cancel()
        sink = null
    }

    @SuppressLint("MissingPermission") // guarded by hasPermission()
    private fun isAudio(dev: BluetoothDevice): Boolean = hasPermission() && runCatching {
        dev.bluetoothClass?.majorDeviceClass == BluetoothClass.Device.Major.AUDIO_VIDEO
    }.getOrDefault(false)

    @Suppress("MissingPermission")
    private fun name(dev: BluetoothDevice): String = runCatching { dev.alias ?: dev.name }.getOrNull() ?: "Headphones"

    /** Battery through the hidden getter isn't allowed; only the public battery broadcast is used. */
    private fun battery(dev: BluetoothDevice): Int? = null

    /** Shows what an earbuds connection looks like, from the app's test page (clearly named a preview). */
    fun preview() = show("Earbuds (preview)", "Connected", 80, popup = true)

    private var connectedAt = 0L

    /** Set by the overlay host: shows the bottom card. Returns false when it can't (then the island card is used). */
    var cardHost: ((name: String, battery: Int?) -> Boolean)? = null

    private fun show(name: String, status: String, battery: Int?, accent: Long = IslandActivity.WHITE, popup: Boolean = false) {
        val b = battery?.takeIf { settings.bluetoothBattery }
        if (popup && settings.bluetoothPopup && settings.bluetoothCard && cardHost?.invoke(name, b) == true) return
        sink?.post(
            IslandActivity(
                id = "$id:conn", type = ActivityType.BLUETOOTH, priority = PriorityClass.BACKGROUND, persistent = false,
                title = name, subtitle = status, appName = if (popup) "Bluetooth" else "", popup = popup && settings.bluetoothPopup,
                trailing = if (battery != null && settings.bluetoothBattery) "$battery%" else status,
                progress = battery?.div(100f), glyph = Glyph.HEADPHONES,
                accent = if (battery != null) (if (battery <= 20) IslandActivity.RED else IslandActivity.GREEN) else accent,
                timeoutMs = if (popup && settings.bluetoothPopup) 4_500 else 3_500,
            )
        )
    }

    companion object {
        private const val POPUP_WINDOW_MS = 8_000L
        const val ACTION_BATTERY_LEVEL_CHANGED = "android.bluetooth.device.action.BATTERY_LEVEL_CHANGED"
        const val EXTRA_BATTERY_LEVEL = "android.bluetooth.device.extra.BATTERY_LEVEL"
        private val HEADPHONE_TYPES = setOf(
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_USB_HEADSET,
        )
    }
}

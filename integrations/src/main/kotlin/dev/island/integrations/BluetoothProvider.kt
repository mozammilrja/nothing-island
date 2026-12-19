package dev.island.integrations

import android.annotation.SuppressLint
import android.Manifest
import android.app.PendingIntent
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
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
import android.os.SystemClock
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.island.data.SettingsRepository
import dev.island.model.AccessoryShape
import dev.island.model.AccessoryStyle
import dev.island.model.ActivityType
import dev.island.model.EarbudBattery
import dev.island.model.Glyph
import dev.island.model.IslandActivity
import dev.island.model.IslandSettings
import dev.island.model.PriorityClass
import dev.island.model.SystemActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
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
    private val batteryLevels = mutableMapOf<String, Int>()
    private var componentRead: Job? = null
    private var components: EarbudBattery? = null
    private var popupDismissed = false
    private var audioReady = false

    fun hasPermission() = context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val dev = IntentCompat.getParcelableExtra(i, BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java) ?: return
            if (i.action == BluetoothDevice.ACTION_ACL_DISCONNECTED) {
                batteryLevels.remove(dev.address)
                if (dev.address == lastAddress) resetPopup()
            }
            if (!settings.bluetoothEnabled) return
            if (!isAudio(dev)) return
            when (i.action) {
                BluetoothDevice.ACTION_ACL_CONNECTED -> {
                    // The audio route can arrive first. Replace it with the more useful connection card.
                    sink?.remove("$id:route")
                    showConnection(dev, device(dev))
                }
                BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                    if (settings.bluetoothDisconnect) show(device(dev), "Disconnected", null, IslandActivity.GRAY)
                }
                ACTION_BATTERY_LEVEL_CHANGED -> if (settings.bluetoothBattery) {
                    val lvl = i.getIntExtra(EXTRA_BATTERY_LEVEL, -1).takeIf { it in 0..100 } ?: return
                    // A report can precede the connection event, or arrive after a service restart.
                    if (batteryLevels.put(dev.address, lvl) == lvl) return
                    val current = dev.address == lastAddress
                    if (!current && (lastAddress != null || audioRoute()?.address != dev.address)) return
                    val refresh = current && SystemClock.elapsedRealtime() - connectedAt < POPUP_WINDOW_MS
                    if (refresh && popupDismissed) return
                    show(device(dev), "Connected", lvl, popup = refresh)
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
            // A second "Audio" alert would delay the return to the music island.
            val wireless = out.type in BLUETOOTH_TYPES
            if (wireless && settings.bluetoothEnabled && lastAddress != null && SystemClock.elapsedRealtime() - connectedAt < POPUP_WINDOW_MS) return
            val name = out.productName?.toString()?.ifBlank { null } ?: "Headphones"
            sink?.post(
                IslandActivity(
                    id = if (wireless) "$id:route" else "$id:audio", type = ActivityType.SYSTEM, priority = PriorityClass.BACKGROUND, persistent = false,
                    title = name, trailing = "Audio", accessory = if (wireless) AccessoryStyle.resolve(name, null) else null,
                    glyph = Glyph.SPEAKER, timeoutMs = 2_200,
                )
            )
        }
    }

    override fun start(sink: ActivitySink) {
        this.sink = sink
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main).also { s ->
            s.launch {
                settingsRepo.settings.collectLatest {
                    settings = it
                    if (!it.bluetoothEnabled || !it.bluetoothBattery) batteryLevels.clear()
                    if (!it.bluetoothEnabled || !it.bluetoothBattery || !it.bluetoothPopup) resetPopup()
                }
            }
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
        ContextCompat.registerReceiver(context, receiver, f, ContextCompat.RECEIVER_EXPORTED)
        registered = true
    }

    override fun stop() {
        if (registered) runCatching { context.unregisterReceiver(receiver) }
        registered = false
        resetPopup()
        batteryLevels.clear()
        context.getSystemService(AudioManager::class.java).unregisterAudioDeviceCallback(audioCallback)
        scope?.cancel()
        sink = null
    }

    @SuppressLint("MissingPermission") // guarded by hasPermission()
    private fun isAudio(dev: BluetoothDevice): Boolean = hasPermission() && runCatching {
        dev.bluetoothClass?.majorDeviceClass == BluetoothClass.Device.Major.AUDIO_VIDEO
    }.getOrDefault(false)

    private data class Device(val name: String, val style: AccessoryStyle)

    @SuppressLint("MissingPermission") // checked in isAudio
    private fun device(dev: BluetoothDevice): Device {
        val model = runCatching { dev.name }.getOrNull()?.takeIf { it.isNotBlank() }
        val alias = runCatching { dev.alias }.getOrNull()?.takeIf { it.isNotBlank() }
        val fallback = when (runCatching { dev.bluetoothClass?.deviceClass }.getOrNull()) {
            BluetoothClass.Device.AUDIO_VIDEO_LOUDSPEAKER, BluetoothClass.Device.AUDIO_VIDEO_HIFI_AUDIO -> AccessoryShape.SPEAKER
            BluetoothClass.Device.AUDIO_VIDEO_HEADPHONES -> AccessoryShape.HEADPHONES
            else -> AccessoryShape.EARBUDS
        }
        return Device(alias ?: model ?: "Bluetooth audio", AccessoryStyle.resolve(model, alias, fallback))
    }

    override fun openIntent(activityId: String): PendingIntent? {
        if (activityId != "$id:conn") return null
        val intent = Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE)
    }

    private fun audioRoute() = context.getSystemService(AudioManager::class.java)
        .getDevices(AudioManager.GET_DEVICES_OUTPUTS).firstOrNull { it.type in BLUETOOTH_TYPES }

    /** Prevent late readings from reopening a connection card after the user dismisses it. */
    fun dismissPopup() {
        resetPopup(lastAddress)
        popupDismissed = true
    }

    private fun resetPopup(address: String? = null) {
        componentRead?.cancel()
        componentRead = null
        components = null
        popupDismissed = false
        lastAddress = address
    }

    private fun showConnection(dev: BluetoothDevice?, info: Device) {
        resetPopup(dev?.address)
        connectedAt = SystemClock.elapsedRealtime()
        val readParts = settings.bluetoothEnabled && settings.bluetoothBattery && settings.bluetoothPopup &&
            info.style.shape == AccessoryShape.REALME_AIR
        if (readParts) components = EarbudBattery()
        show(info, "Connected", batteryLevels[lastAddress], popup = true)
        if (!readParts || dev == null || !hasPermission()) return
        componentRead = scope?.launch {
            // Let the audio profiles finish connecting before asking the buds for their own readings.
            delay(350)
            val levels = RealmeBatteryReader.read(dev) ?: return@launch
            if (dev.address != lastAddress || !settings.bluetoothBattery || !settings.bluetoothPopup) return@launch
            components = levels
            show(info, "Connected", batteryLevels[dev.address], popup = true)
        }
    }

    data class AudioSnapshot(
        val connected: Boolean,
        val permissionGranted: Boolean,
        val name: String,
        val overallBattery: Int?,
        val parts: EarbudBattery?,
        val style: AccessoryStyle,
    )

    /** Live Bluetooth audio device and battery snapshot for widgets and Smart Widget. */
    fun currentAudioSnapshot(): AudioSnapshot {
        if (!hasPermission()) {
            return AudioSnapshot(false, false, "Bluetooth", null, null, AccessoryStyle.resolve(null, null))
        }
        val route = audioRoute() ?: return AudioSnapshot(false, true, "No audio device", null, null, AccessoryStyle.resolve(null, null))
        val model = route.productName?.toString()?.takeIf { it.isNotBlank() }
        val address = route.address.takeIf { it.isNotBlank() }
        val dev = address?.let {
            runCatching { context.getSystemService(BluetoothManager::class.java).adapter?.getRemoteDevice(it) }.getOrNull()
        }
        val info = if (dev != null && isAudio(dev)) device(dev) else Device(model ?: "Bluetooth audio", AccessoryStyle.resolve(model, null))
        val overall = address?.let { batteryLevels[it] }
        val budParts = if (address != null && address == lastAddress) components else null
        return AudioSnapshot(true, true, info.name, overall, budParts, info.style)
    }

    /** Use the current audio route for previews, even if it connected before the service started. */
    fun preview() {
        val route = audioRoute()
        val model = route?.productName?.toString()?.takeIf { it.isNotBlank() }
        val name = model ?: "Earbuds"
        val address = route?.address?.takeIf { it.isNotBlank() && hasPermission() }
        val dev = address?.let {
            runCatching { context.getSystemService(BluetoothManager::class.java).adapter?.getRemoteDevice(it) }.getOrNull()
        }
        val info = if (dev != null && isAudio(dev)) device(dev) else Device(name, AccessoryStyle.resolve(model, null))
        showConnection(dev, info)
    }

    private var connectedAt = 0L

    /** Optional bottom presentation. The main island hosts connection cards by default. */
    var cardHost: ((IslandActivity) -> Boolean)? = null

    private fun show(device: Device, status: String, battery: Int?, accent: Long = IslandActivity.WHITE, popup: Boolean = false) {
        val b = battery?.takeIf { settings.bluetoothBattery }
        val expanded = popup && settings.bluetoothPopup
        val activity = IslandActivity(
            id = "$id:conn", type = ActivityType.BLUETOOTH, priority = PriorityClass.BACKGROUND, persistent = false,
            title = device.name, subtitle = status, appName = "Bluetooth", popup = expanded, accessory = device.style,
            showAccessoryBattery = settings.bluetoothBattery,
            earbudBattery = if (expanded && settings.bluetoothBattery) components else null,
            trailing = if (b != null) "$b%" else status, progress = b?.div(100f), glyph = Glyph.BLUETOOTH,
            accent = if (b == null) accent else if (b <= 20) IslandActivity.RED else IslandActivity.GREEN,
            timeoutMs = if (expanded) 4_500 else 3_500,
        )
        if (expanded && settings.bluetoothCard && cardHost?.invoke(activity) == true) return
        sink?.post(activity)
    }

    companion object {
        private const val POPUP_WINDOW_MS = 8_000L
        const val ACTION_BATTERY_LEVEL_CHANGED = "android.bluetooth.device.action.BATTERY_LEVEL_CHANGED"
        const val EXTRA_BATTERY_LEVEL = "android.bluetooth.device.extra.BATTERY_LEVEL"
        private val BLUETOOTH_TYPES = setOf(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLE_HEADSET)
        private val HEADPHONE_TYPES = BLUETOOTH_TYPES + setOf(
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_USB_HEADSET,
        )
    }
}

package dev.island.integrations

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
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
import kotlin.math.abs

/** Charging, unplugging, fully charged, low battery and battery saver events. All values are measured, never estimated. */
@Singleton
class BatteryProvider @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepo: SettingsRepository,
) : ActivityProvider {
    override val id = "battery"

    private val main = Handler(Looper.getMainLooper())
    private var sink: ActivitySink? = null
    private var scope: CoroutineScope? = null
    private var settings = IslandSettings()
    private var lastPct = -1
    private var lastStatus = -1
    private var plugged = 0
    private var temperature: Float? = null
    private var voltageMv = 0

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            when (i.action) {
                Intent.ACTION_BATTERY_CHANGED -> onBattery(i)
                Intent.ACTION_POWER_CONNECTED -> onPlugged()
                Intent.ACTION_POWER_DISCONNECTED -> if (settings.unplugAnimation) post(
                    "unplug", ActivityType.BATTERY, "Unplugged", pct(), IslandActivity.GRAY, Glyph.BATTERY, 2_200,
                )
                PowerManager.ACTION_POWER_SAVE_MODE_CHANGED -> if (SystemActivity.BATTERY_SAVER in settings.systemActivities) {
                    val on = context.getSystemService(PowerManager::class.java).isPowerSaveMode
                    post("saver", ActivityType.SYSTEM, "Battery saver", pct(),
                        if (on) IslandActivity.YELLOW else IslandActivity.WHITE, Glyph.LEAF, 2_200, showPct = false, status = if (on) "On" else "Off")
                }
            }
        }
    }

    override fun start(sink: ActivitySink) {
        this.sink = sink
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main).also { s ->
            s.launch { settingsRepo.settings.collectLatest { settings = it } }
        }
        val f = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
        }
        context.registerReceiver(receiver, f, Context.RECEIVER_NOT_EXPORTED)
    }

    override fun stop() {
        runCatching { context.unregisterReceiver(receiver) }
        main.removeCallbacksAndMessages(null)
        scope?.cancel()
        sink = null
    }

    private fun pct(): Int = context.getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)

    private fun onBattery(i: Intent) {
        val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        if (level < 0) return
        val p = level * 100 / scale
        val status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        plugged = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
        temperature = i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE).takeIf { it != Int.MIN_VALUE }?.div(10f)
        voltageMv = i.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0)
        val threshold = settings.lowBatteryThreshold
        if (lastPct > 0 && plugged == 0 && ((lastPct > threshold && p <= threshold) || (lastPct > 10 && p <= 10))) {
            post("low", ActivityType.BATTERY, "Low battery", p, IslandActivity.RED, Glyph.BATTERY, 3_500)
        }
        if (lastStatus != -1 && status == BatteryManager.BATTERY_STATUS_FULL && lastStatus != status && plugged != 0 && settings.fullyChargedAnimation) {
            post("full", ActivityType.CHARGING, "Fully charged", 100, IslandActivity.GREEN, Glyph.CHECK, 3_000)
        }
        lastPct = p
        lastStatus = status
    }

    private fun onPlugged() {
        if (!settings.chargingAnimation) return
        val show = {
            val label = when (plugged) {
                BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Wireless"
                else -> "Charging"
            }
            post("charging", ActivityType.CHARGING, label + extras(), pct(), IslandActivity.GREEN, Glyph.BOLT, 3_200)
        }
        show()
        // Current is unstable right at plug-in; refresh once with a settled reading if power is shown.
        if (settings.showChargingPower) main.postDelayed({ show() }, 1_500)
    }

    /** Optional temperature and measured power, only when the hardware reports them. */
    private fun extras(): String {
        val parts = ArrayList<String>()
        if (settings.showTemperature) temperature?.let { parts += "%.0f°C".format(it) }
        if (settings.showChargingPower) chargingWatts()?.let { parts += "%.1f W".format(it) }
        return if (parts.isEmpty()) "" else " · " + parts.joinToString(" · ")
    }

    /** Measured power from current × voltage, or null when the device doesn't report a usable current. */
    fun chargingWatts(): Float? {
        val ua = context.getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        if (ua == Int.MIN_VALUE || ua == 0 || voltageMv <= 0) return null
        // Some devices report mA instead of µA; values under 20 000 are treated as mA.
        val amps = if (abs(ua) < 20_000) abs(ua) / 1000f else abs(ua) / 1_000_000f
        val w = amps * voltageMv / 1000f
        return w.takeIf { it in 0.1f..250f }
    }

    private fun post(kind: String, type: ActivityType, title: String, pct: Int, accent: Long, glyph: Glyph, timeout: Long, showPct: Boolean = true, status: String? = null) {
        sink?.post(
            IslandActivity(
                id = "$id:$kind", type = type, priority = PriorityClass.CHARGING, persistent = false,
                title = title, trailing = status ?: if (showPct) "$pct%" else null, progress = if (showPct) pct / 100f else null,
                glyph = glyph, accent = accent, timeoutMs = timeout, origin = IslandActivity.Origin.SYSTEM,
            )
        )
    }

    data class Snapshot(
        val level: Int,
        val charging: Boolean,
        val pluggedLabel: String,
        val voltageMv: Int,
        val tempC: Float?,
        val watts: Float?,
        val timeToFullMs: Long,
        val powerSave: Boolean,
    )

    /** Live battery snapshot from sticky ACTION_BATTERY_CHANGED and BatteryManager. */
    fun snapshot(): Snapshot {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val rawLevel = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100)?.coerceAtLeast(1) ?: 100
        val level = if (rawLevel >= 0) (rawLevel * 100 / scale).coerceIn(0, 100) else pct().coerceIn(0, 100)
        val plug = intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val charging = plug != 0
        val plugLabel = when (plug) {
            BatteryManager.BATTERY_PLUGGED_AC -> "AC Fast"
            BatteryManager.BATTERY_PLUGGED_USB -> "USB"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Wireless"
            else -> "Discharging"
        }
        val mv = intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: voltageMv
        val temp = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
            ?.takeIf { it != Int.MIN_VALUE }?.div(10f) ?: temperature
        val bm = context.getSystemService(BatteryManager::class.java)
        val ttf = if (charging) bm?.computeChargeTimeRemaining()?.takeIf { it > 0 } ?: -1L else -1L
        val save = context.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true
        voltageMv = mv
        return Snapshot(level, charging, plugLabel, mv, temp, if (charging) chargingWatts() else null, ttf, save)
    }

    /** For the settings screen's test button. */
    fun preview() = post("charging", ActivityType.CHARGING, "Charging" + extras(), pct(), IslandActivity.GREEN, Glyph.BOLT, 3_200)
}

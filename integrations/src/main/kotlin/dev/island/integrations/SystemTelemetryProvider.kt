package dev.island.integrations

import android.app.ActivityManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.TrafficStats
import android.net.wifi.WifiInfo
import android.os.Environment
import android.os.PowerManager
import android.os.StatFs
import android.os.SystemClock
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** Real hardware and OS telemetry using public Android APIs and readable sysfs cpufreq nodes. */
@Singleton
class SystemTelemetryProvider @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    data class CpuSnapshot(
        val available: Boolean,
        val coreRatios: List<Float>,
        val avgMhz: Int,
        val maxMhz: Int,
        val thermalLabel: String,
        val thermalLevel: Int,
    )

    data class RamSnapshot(
        val totalBytes: Long,
        val usedBytes: Long,
        val availBytes: Long,
        val lowMemory: Boolean,
    ) {
        val usedFraction: Float get() = if (totalBytes > 0) (usedBytes.toFloat() / totalBytes).coerceIn(0f, 1f) else 0f
    }

    data class StorageSnapshot(
        val totalBytes: Long,
        val usedBytes: Long,
        val freeBytes: Long,
    ) {
        val usedFraction: Float get() = if (totalBytes > 0) (usedBytes.toFloat() / totalBytes).coerceIn(0f, 1f) else 0f
    }

    data class NetworkSnapshot(
        val connected: Boolean,
        val validated: Boolean,
        val transport: String,
        val downMbps: Int,
        val upMbps: Int,
        val signalLevel: Int,
        val linkSpeedMbps: Int?,
        val totalRxBytes: Long,
        val totalTxBytes: Long,
        val rxRateBytesPerSec: Long,
        val txRateBytesPerSec: Long,
        val historyRx: List<Float>,
        val historyTx: List<Float>,
    )

    private var prevSampleElapsed = 0L
    private var prevRx = -1L
    private var prevTx = -1L
    private val rxHistory = ArrayDeque<Float>()
    private val txHistory = ArrayDeque<Float>()

    fun cpu(): CpuSnapshot {
        val cores = Runtime.getRuntime().availableProcessors().coerceIn(1, 16)
        val ratios = mutableListOf<Float>()
        var sumCur = 0L
        var maxFreq = 0L
        for (i in 0 until cores) {
            val cur = readLong("/sys/devices/system/cpu/cpu$i/cpufreq/scaling_cur_freq")
            val max = readLong("/sys/devices/system/cpu/cpu$i/cpufreq/cpuinfo_max_freq")
            if (cur != null && max != null && max > 0L) {
                ratios += (cur.toFloat() / max).coerceIn(0.05f, 1f)
                sumCur += cur
                if (max > maxFreq) maxFreq = max
            }
        }
        val pm = context.getSystemService(PowerManager::class.java)
        val thermal = runCatching { pm?.currentThermalStatus ?: PowerManager.THERMAL_STATUS_NONE }
            .getOrDefault(PowerManager.THERMAL_STATUS_NONE)
        val thermalLabel = when (thermal) {
            PowerManager.THERMAL_STATUS_NONE -> "Nominal"
            PowerManager.THERMAL_STATUS_LIGHT -> "Warm"
            PowerManager.THERMAL_STATUS_MODERATE -> "Moderate"
            PowerManager.THERMAL_STATUS_SEVERE, PowerManager.THERMAL_STATUS_CRITICAL -> "Hot"
            else -> "Nominal"
        }
        return if (ratios.isEmpty()) {
            CpuSnapshot(false, emptyList(), 0, 0, thermalLabel, thermal)
        } else {
            CpuSnapshot(
                available = true,
                coreRatios = ratios,
                avgMhz = (sumCur / ratios.size / 1000L).toInt(),
                maxMhz = (maxFreq / 1000L).toInt(),
                thermalLabel = thermalLabel,
                thermalLevel = thermal,
            )
        }
    }

    fun ram(): RamSnapshot {
        val am = context.getSystemService(ActivityManager::class.java)
        val info = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(info)
        val total = info.totalMem.coerceAtLeast(1L)
        val avail = info.availMem.coerceIn(0L, total)
        return RamSnapshot(total, total - avail, avail, info.lowMemory)
    }

    fun storage(): StorageSnapshot {
        val st = StatFs(Environment.getDataDirectory().path)
        val total = st.totalBytes.coerceAtLeast(1L)
        val free = st.availableBytes.coerceIn(0L, total)
        return StorageSnapshot(total, total - free, free)
    }

    fun network(): NetworkSnapshot {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val net = cm?.activeNetwork
        val caps = net?.let { cm.getNetworkCapabilities(it) }
        val connected = caps != null
        val validated = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
        val transport = when {
            caps == null -> "Offline"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
            else -> "Connected"
        }
        val downMbps = ((caps?.linkDownstreamBandwidthKbps ?: 0) / 1000).coerceAtLeast(0)
        val upMbps = ((caps?.linkUpstreamBandwidthKbps ?: 0) / 1000).coerceAtLeast(0)
        val wifi = caps?.transportInfo as? WifiInfo
        val signal = wifi?.rssi?.let { rssi ->
            when {
                rssi >= -55 -> 4
                rssi >= -67 -> 3
                rssi >= -78 -> 2
                rssi >= -88 -> 1
                else -> 0
            }
        } ?: if (connected) 3 else 0
        val linkSpeed = wifi?.linkSpeed?.takeIf { it > 0 }

        val rx = TrafficStats.getTotalRxBytes().takeIf { it >= 0 } ?: 0L
        val tx = TrafficStats.getTotalTxBytes().takeIf { it >= 0 } ?: 0L
        val now = SystemClock.elapsedRealtime()
        var rxRate = 0L
        var txRate = 0L
        if (prevSampleElapsed > 0L && now > prevSampleElapsed && prevRx >= 0L && rx >= prevRx && tx >= prevTx) {
            val dt = (now - prevSampleElapsed) / 1000.0
            if (dt > 0.2) {
                rxRate = ((rx - prevRx) / dt).toLong()
                txRate = ((tx - prevTx) / dt).toLong()
            }
        }
        prevSampleElapsed = now
        prevRx = rx
        prevTx = tx
        recordHistory(rxRate.toFloat(), txRate.toFloat())
        return NetworkSnapshot(
            connected = connected,
            validated = validated,
            transport = transport,
            downMbps = downMbps,
            upMbps = upMbps,
            signalLevel = signal,
            linkSpeedMbps = linkSpeed,
            totalRxBytes = rx,
            totalTxBytes = tx,
            rxRateBytesPerSec = rxRate,
            txRateBytesPerSec = txRate,
            historyRx = rxHistory.toList(),
            historyTx = txHistory.toList(),
        )
    }

    @Synchronized
    private fun recordHistory(rx: Float, tx: Float) {
        if (rxHistory.size >= 16) rxHistory.removeFirst()
        if (txHistory.size >= 16) txHistory.removeFirst()
        rxHistory.addLast(rx)
        txHistory.addLast(tx)
    }

    private fun readLong(path: String): Long? =
        runCatching { File(path).readText().trim().toLongOrNull() }.getOrNull()
}

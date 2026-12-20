package dev.island

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.Intent
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import dev.island.widgets.NothingWeatherReading
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Independently enabled, read-only service restricted to the visible Nothing Weather header. */
class NothingWeatherService : AccessibilityService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var pending: Job? = null
    private var expiry: Job? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        connected.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.packageName != WEATHER_PACKAGE || pending?.isActive == true) return
        pending = scope.launch {
            // Let the city pager settle before looking for a single, complete header.
            delay(180)
            val next = runCatching { visibleReading() }.getOrNull() ?: return@launch
            val last = observation.value
            if (last != null && next.seenAtElapsedMs - last.seenAtElapsedMs < 60_000L &&
                next.copy(seenAtMs = last.seenAtMs, seenAtElapsedMs = last.seenAtElapsedMs) == last
            ) return@launch
            observation.value = next
            expiry?.cancel()
            expiry = scope.launch {
                delay(NothingWeatherReading.LIFETIME_MS)
                observation.value = null
            }
        }
    }

    private fun visibleReading(): NothingWeatherReading? {
        if (getSystemService(KeyguardManager::class.java).isKeyguardLocked) return null
        val root = rootInActiveWindow ?: return null
        if (root.packageName != WEATHER_PACKAGE) return null
        // Android can omit the parent layout from its accessibility tree. Reject ambiguous fields
        // while two pages are visible and read only the five named TextViews.
        fun text(id: String) = root.visibleField(id)?.text?.toString().orEmpty()
        // The app spells these resource IDs "temprature". Never scan arbitrary text if IDs change.
        return NothingWeatherReading.parse(
            text("title_txt"), text("temprature"), text("temprature_min"), text("temprature_max"),
            text("weather_phrase_des_txt"), System.currentTimeMillis(), SystemClock.elapsedRealtime(),
        )
    }

    private fun AccessibilityNodeInfo.visibleField(id: String): AccessibilityNodeInfo? =
        findAccessibilityNodeInfosByViewId("$WEATHER_PACKAGE:id/$id").singleOrNull {
            it.isVisibleToUser && it.packageName == WEATHER_PACKAGE
        }

    override fun onInterrupt() { pending?.cancel() }

    private fun disconnect() {
        pending?.cancel()
        expiry?.cancel()
        observation.value = null
        connected.value = false
    }

    override fun onUnbind(intent: Intent?): Boolean {
        disconnect()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        disconnect()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val WEATHER_PACKAGE = "com.nothing.weather"
        private val connected = MutableStateFlow(false)
        private val observation = MutableStateFlow<NothingWeatherReading?>(null)
        val enabled = connected.asStateFlow()
        val reading = observation.asStateFlow()
    }
}

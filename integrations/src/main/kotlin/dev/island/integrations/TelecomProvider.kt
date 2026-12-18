package dev.island.integrations

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.SystemClock
import android.telecom.TelecomManager
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Phone call state from Telephony (READ_PHONE_STATE). It adds missed-call alerts and covers dialers that
 * don't post a CallStyle notification. Answer/end use TelecomManager when ANSWER_PHONE_CALLS is granted;
 * otherwise the island opens the phone app. Speaker and mute are only possible for the default dialer,
 * which this app does not try to become.
 */
@Singleton
class TelecomProvider @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepo: SettingsRepository,
) : ActivityProvider {
    override val id = "tel"

    /** Supplied by the app: true when a CallStyle notification already shows the call. */
    var notificationShowsCall: () -> Boolean = { false }

    private var sink: ActivitySink? = null
    private var scope: CoroutineScope? = null
    private var settings = IslandSettings()
    private var registered = false
    private var state = TelephonyManager.CALL_STATE_IDLE
    private var wasAnswered = false
    private var offhookAt: Long? = null

    fun hasPhonePermission() = granted(Manifest.permission.READ_PHONE_STATE)
    fun hasAnswerPermission() = granted(Manifest.permission.ANSWER_PHONE_CALLS)
    private fun granted(p: String) = context.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

    private val callback = object : TelephonyCallback(), TelephonyCallback.CallStateListener {
        override fun onCallStateChanged(s: Int) {
            val prev = state
            state = s
            when (s) {
                TelephonyManager.CALL_STATE_RINGING -> wasAnswered = false
                TelephonyManager.CALL_STATE_OFFHOOK -> { wasAnswered = true; offhookAt = SystemClock.elapsedRealtime() }
                TelephonyManager.CALL_STATE_IDLE -> {
                    offhookAt = null
                    if (prev == TelephonyManager.CALL_STATE_RINGING && !wasAnswered && settings.callsEnabled && settings.missedCalls) {
                        sink?.post(
                            IslandActivity(
                                id = "$id:missed", type = ActivityType.MISSED_CALL, priority = PriorityClass.CRITICAL_ALERT,
                                persistent = false, title = "Missed call", trailing = "Missed", glyph = Glyph.PHONE_MISSED,
                                accent = IslandActivity.RED, timeoutMs = 5_000,
                            )
                        )
                    }
                }
            }
            publish()
        }
    }

    override fun start(sink: ActivitySink) {
        this.sink = sink
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main).also { s ->
            s.launch { settingsRepo.settings.collectLatest { settings = it; publish() } }
        }
        register()
    }

    /** Call again after READ_PHONE_STATE is granted. */
    fun register() {
        if (registered || !hasPhonePermission()) return
        runCatching {
            context.getSystemService(TelephonyManager::class.java).registerTelephonyCallback(context.mainExecutor, callback)
            registered = true
        }
    }

    override fun stop() {
        if (registered) runCatching { context.getSystemService(TelephonyManager::class.java).unregisterTelephonyCallback(callback) }
        registered = false
        scope?.cancel()
        sink?.setPersistent(id, emptyList())
        sink = null
    }

    /** Re-evaluates whether we need our own call activity (only when no call notification exists). */
    fun publish() {
        val s = sink ?: return
        if (!settings.callsEnabled || notificationShowsCall() || state == TelephonyManager.CALL_STATE_IDLE) {
            s.setPersistent(id, emptyList()); return
        }
        val canControl = settings.callControls && hasAnswerPermission()
        val a = if (state == TelephonyManager.CALL_STATE_RINGING) IslandActivity(
            id = "$id:call", type = ActivityType.INCOMING_CALL, priority = PriorityClass.INCOMING_CALL, persistent = true,
            title = "Incoming call", subtitle = "Phone", appName = "Phone", glyph = Glyph.PHONE, accent = IslandActivity.GREEN,
            actions = if (canControl) listOf(
                ActivityAction("decline", "Decline", ActionStyle.DESTRUCTIVE, Glyph.PHONE_END),
                ActivityAction("answer", "Answer", ActionStyle.ACCEPT, Glyph.PHONE),
            ) else emptyList(),
            origin = IslandActivity.Origin.NATIVE,
        ) else IslandActivity(
            id = "$id:call", type = ActivityType.ONGOING_CALL, priority = PriorityClass.ONGOING_CALL, persistent = true,
            title = "Call", appName = "Phone", glyph = Glyph.PHONE, accent = IslandActivity.GREEN,
            chrono = offhookAt?.let { Chrono(zeroAtElapsed = it) },
            actions = if (canControl) listOf(ActivityAction("hangup", "End", ActionStyle.DESTRUCTIVE, Glyph.PHONE_END)) else emptyList(),
            origin = IslandActivity.Origin.NATIVE,
        )
        s.setPersistent(id, listOf(a))
    }

    @SuppressLint("MissingPermission")
    override fun onAction(activityId: String, actionId: String, input: String?): ActionResult {
        val tm = context.getSystemService(TelecomManager::class.java)
        if (!hasAnswerPermission()) return ActionResult.NotHandled
        @Suppress("DEPRECATION")
        when (actionId) {
            "answer" -> tm.acceptRingingCall()
            "decline", "hangup" -> tm.endCall()
            else -> return ActionResult.NotHandled
        }
        return ActionResult.Done
    }

    /** No PendingIntent: the host calls [showInCallScreen], which returns to the real in-call screen. */
    override fun openIntent(activityId: String): PendingIntent? = null

    /** Returns to the system in-call screen; without READ_PHONE_STATE, falls back to opening the dialer. */
    @SuppressLint("MissingPermission")
    fun showInCallScreen(): Boolean {
        val shown = hasPhonePermission() && runCatching {
            context.getSystemService(TelecomManager::class.java).showInCallScreen(false); true
        }.getOrDefault(false)
        if (shown) return true
        return runCatching {
            context.startActivity(Intent(Intent.ACTION_DIAL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
        }.getOrDefault(false)
    }
}

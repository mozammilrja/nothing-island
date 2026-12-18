package dev.island.timer

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

private val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

/** Timer alarm, Stop and +1 min from the completion notification. */
@AndroidEntryPoint
class TimerReceiver : BroadcastReceiver() {
    @Inject lateinit var repo: TimerRepository

    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(EXTRA_ID, -1)
        if (id < 0) return
        val pending = goAsync()
        receiverScope.launch {
            try {
                when (intent.action) {
                    ACTION_FIRE -> repo.ring(id)
                    ACTION_STOP -> repo.stopRinging(id)
                    ACTION_ADD -> repo.addMinute(id)
                    ACTION_PAUSE -> repo.pause(id)
                    ACTION_RESUME -> repo.start(id)
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val EXTRA_ID = "timer_id"
        const val ACTION_FIRE = "dev.island.timer.FIRE"
        const val ACTION_STOP = "dev.island.timer.STOP"
        const val ACTION_ADD = "dev.island.timer.ADD"
        const val ACTION_PAUSE = "dev.island.timer.PAUSE"
        const val ACTION_RESUME = "dev.island.timer.RESUME"
    }
}

/** Re-arms running timers after a reboot. */
@AndroidEntryPoint
class TimerBootReceiver : BroadcastReceiver() {
    @Inject lateinit var repo: TimerRepository

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val pending = goAsync()
        receiverScope.launch { try { repo.repairAll() } finally { pending.finish() } }
    }
}

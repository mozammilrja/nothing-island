package dev.island.timer

import dev.island.data.StopwatchEntity
import dev.island.data.TimerEntity
import dev.island.data.TimerState

/** Pure timer arithmetic on the monotonic clock, kept separate so it can be unit-tested. */
object TimerMath {
    fun remaining(t: TimerEntity, nowElapsed: Long): Long = when (t.state) {
        TimerState.RUNNING -> (t.endAtElapsed - nowElapsed).coerceAtLeast(0)
        TimerState.PAUSED, TimerState.IDLE -> t.remainingMs
        TimerState.RINGING -> 0
    }

    fun start(t: TimerEntity, nowElapsed: Long, nowWall: Long, boot: Int): TimerEntity {
        val left = if (t.state == TimerState.IDLE || t.state == TimerState.RINGING) t.durationMs else t.remainingMs
        return t.copy(state = TimerState.RUNNING, endAtElapsed = nowElapsed + left, endAtWall = nowWall + left, bootCount = boot, remainingMs = left)
    }

    fun pause(t: TimerEntity, nowElapsed: Long): TimerEntity =
        if (t.state != TimerState.RUNNING) t else t.copy(state = TimerState.PAUSED, remainingMs = remaining(t, nowElapsed))

    fun reset(t: TimerEntity): TimerEntity = t.copy(state = TimerState.IDLE, remainingMs = t.durationMs, endAtElapsed = 0, endAtWall = 0)

    fun addMinute(t: TimerEntity, nowElapsed: Long, nowWall: Long, boot: Int): TimerEntity = when (t.state) {
        TimerState.RUNNING -> t.copy(endAtElapsed = t.endAtElapsed + 60_000, endAtWall = t.endAtWall + 60_000)
        TimerState.RINGING -> t.copy(state = TimerState.RUNNING, endAtElapsed = nowElapsed + 60_000, endAtWall = nowWall + 60_000, bootCount = boot)
        else -> t.copy(remainingMs = t.remainingMs + 60_000)
    }

    /** After a reboot the monotonic clock restarts; rebuild the deadline from wall time. */
    fun repairAfterBoot(t: TimerEntity, nowElapsed: Long, nowWall: Long, boot: Int): TimerEntity =
        if (t.state != TimerState.RUNNING || t.bootCount == boot) t
        else t.copy(endAtElapsed = nowElapsed + (t.endAtWall - nowWall), bootCount = boot)

    fun stopwatchElapsed(s: StopwatchEntity, nowElapsed: Long): Long =
        s.accumulatedMs + if (s.running) (nowElapsed - s.startAtElapsed).coerceAtLeast(0) else 0
}

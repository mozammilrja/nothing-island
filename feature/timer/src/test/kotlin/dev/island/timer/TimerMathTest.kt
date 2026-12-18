package dev.island.timer

import dev.island.data.StopwatchEntity
import dev.island.data.TimerEntity
import dev.island.data.TimerState
import org.junit.Assert.assertEquals
import org.junit.Test

class TimerMathTest {
    private val t = TimerEntity(id = 1, label = "Tea", durationMs = 180_000)

    @Test fun `start pause resume keeps remaining time`() {
        val running = TimerMath.start(t, nowElapsed = 1_000, nowWall = 50_000, boot = 3)
        assertEquals(181_000L, running.endAtElapsed)
        val paused = TimerMath.pause(running, nowElapsed = 61_000)
        assertEquals(TimerState.PAUSED, paused.state)
        assertEquals(120_000L, paused.remainingMs)
        val resumed = TimerMath.start(paused, nowElapsed = 500_000, nowWall = 900_000, boot = 3)
        assertEquals(620_000L, resumed.endAtElapsed)
        assertEquals(0L, TimerMath.remaining(resumed, 700_000))
    }

    @Test fun `add minute and reset`() {
        val running = TimerMath.start(t, 0, 0, 1)
        assertEquals(240_000L, TimerMath.addMinute(running, 0, 0, 1).endAtElapsed)
        val ringing = running.copy(state = TimerState.RINGING)
        val again = TimerMath.addMinute(ringing, 10_000, 10_000, 1)
        assertEquals(TimerState.RUNNING, again.state)
        assertEquals(70_000L, again.endAtElapsed)
        assertEquals(180_000L, TimerMath.reset(again).remainingMs)
    }

    @Test fun `repair after reboot uses wall clock`() {
        val running = TimerMath.start(t, nowElapsed = 9_000_000, nowWall = 1_000_000, boot = 1)
        val fixed = TimerMath.repairAfterBoot(running, nowElapsed = 5_000, nowWall = 1_060_000, boot = 2)
        assertEquals(5_000L + 120_000L, fixed.endAtElapsed)
        assertEquals(running, TimerMath.repairAfterBoot(running, 5_000, 1_060_000, 1))
    }

    @Test fun `stopwatch elapsed`() {
        val s = StopwatchEntity(running = true, startAtElapsed = 1_000, accumulatedMs = 500)
        assertEquals(2_500L, TimerMath.stopwatchElapsed(s, 3_000))
        assertEquals(500L, TimerMath.stopwatchElapsed(s.copy(running = false), 3_000))
    }
}

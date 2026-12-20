package dev.island.fitness

import dev.island.data.WorkoutSessionEntity
import dev.island.fitness.workout.LiveWorkoutUiState
import dev.island.fitness.workout.WorkoutStarter
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WorkoutStarterTest {
    private val live = MutableStateFlow(LiveWorkoutUiState())
    private val session = WorkoutSessionEntity(
        id = 1L, type = "HIIT", title = "Intervals", status = "ACTIVE", startedAtWallMs = 1L,
    )

    @Test
    fun quickStartWaitsForRecoveryAndPreservesPausedWorkout() = runTest {
        val recovery = CompletableDeferred<Unit>()
        val starter = WorkoutStarter(this, live, recovery)
        var starts = 0
        starter.start(skipCountdown = true) { starts++ }
        runCurrent()
        assertEquals(0, starts)
        live.value = LiveWorkoutUiState(session = session.copy(status = "PAUSED"))
        recovery.complete(Unit)
        runCurrent()
        starter.start(skipCountdown = false) { starts++ }
        advanceTimeBy(4_000L)
        assertEquals(0, starts)
    }

    @Test
    fun doubleTapAndLateCancelCannotDuplicateOrInterruptAnInsert() = runTest {
        val starter = WorkoutStarter(this, live, CompletableDeferred(Unit))
        val inserted = CompletableDeferred<Unit>()
        var starts = 0
        starter.start(skipCountdown = true) {
            starts++
            inserted.await()
            live.value = LiveWorkoutUiState(session = session)
        }
        starter.start(skipCountdown = true) { starts++ }
        runCurrent()
        starter.cancelCountdown()
        starter.start(skipCountdown = false) { starts++ }
        inserted.complete(Unit)
        runCurrent()
        starter.start(skipCountdown = true) { starts++ }
        advanceTimeBy(4_000L)
        assertEquals(1, starts)
        assertEquals(session, live.value.session)

        live.value = LiveWorkoutUiState()
        starter.start(skipCountdown = true) { starts++ }
        runCurrent()
        assertEquals(2, starts)
    }

    @Test
    fun countdownBlocksCompetingQuickStartsAndCanBeCancelledAndRetried() = runTest {
        val starter = WorkoutStarter(this, live, CompletableDeferred(Unit))
        var starts = 0
        starter.start(skipCountdown = false) { starts++ }
        advanceTimeBy(1_500L)
        assertEquals(2, live.value.countdownSeconds)
        starter.start(skipCountdown = true) { starts++ }
        starter.cancelCountdown()
        advanceTimeBy(4_000L)
        assertEquals(0, starts)
        assertEquals(0, live.value.countdownSeconds)

        starter.start(skipCountdown = false) { starts++ }
        advanceTimeBy(3_000L)
        runCurrent()
        assertEquals(1, starts)
        assertEquals(0, live.value.countdownSeconds)
    }
}

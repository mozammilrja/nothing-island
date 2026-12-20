package dev.island.fitness.workout

import androidx.annotation.MainThread
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** Keeps one start request in flight from session recovery through the database insert. */
internal class WorkoutStarter(
    private val scope: CoroutineScope,
    private val live: MutableStateFlow<LiveWorkoutUiState>,
    private val restoration: Job,
) {
    private var pending: Job? = null

    @MainThread
    fun start(skipCountdown: Boolean, createSession: suspend () -> Unit) {
        if (live.value.session != null || pending?.isActive == true) return
        pending = scope.launch {
            restoration.join()
            if (restoration.isCancelled || live.value.session != null) return@launch
            if (!skipCountdown) {
                for (seconds in 3 downTo 1) {
                    live.value = live.value.copy(countdownSeconds = seconds)
                    delay(1_000L)
                }
                live.value = live.value.copy(countdownSeconds = 0)
            }
            createSession()
        }
    }

    @MainThread
    fun cancelCountdown() {
        // After the countdown, cancelling an in-flight insert could orphan a saved session.
        if (live.value.countdownSeconds == 0) return
        pending?.cancel()
        live.value = live.value.copy(countdownSeconds = 0)
    }
}

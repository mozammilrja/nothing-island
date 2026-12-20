package dev.island.fitness.island

import android.app.PendingIntent
import android.os.SystemClock
import dev.island.integrations.ActionResult
import dev.island.integrations.ActivityProvider
import dev.island.integrations.ActivitySink
import dev.island.model.ActionStyle
import dev.island.model.ActivityAction
import dev.island.model.ActivityType
import dev.island.model.Chrono
import dev.island.model.Glyph
import dev.island.model.IslandActivity
import dev.island.model.PriorityClass
import dev.island.model.WorkoutType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

data class LiveFitnessIslandState(
    val workoutActive: Boolean = false,
    val workoutPaused: Boolean = false,
    val workoutType: WorkoutType = WorkoutType.OUTDOOR_RUN,
    val workoutTitle: String = "",
    val workoutStartElapsedMs: Long = 0L,
    val workoutPausedElapsedMs: Long = 0L,
    val distanceMeters: Float = 0f,
    val activeCalories: Float = 0f,
    val restRemainingMs: Long = 0L,
    val restTotalMs: Long = 0L,
    val restEndAtElapsedMs: Long = 0L,
    val hiitPhaseLabel: String? = null,
    val mindfulActive: Boolean = false,
    val mindfulLabel: String = "",
    val mindfulEndAtElapsedMs: Long = 0L,
    val mindfulTotalMs: Long = 0L,
)

@Singleton
class FitnessIslandProvider @Inject constructor() : ActivityProvider {
    override val id: String = "fitness"

    private var sink: ActivitySink? = null
    private val _live = MutableStateFlow(LiveFitnessIslandState())
    val live: StateFlow<LiveFitnessIslandState> = _live.asStateFlow()

    var openFitnessIntent: PendingIntent? = null
    var onActionCallback: ((actionId: String) -> Unit)? = null

    override fun start(sink: ActivitySink) {
        this.sink = sink
        publishCurrent()
    }

    override fun stop() {
        sink?.setPersistent(id, emptyList())
        sink = null
    }

    override fun openIntent(activityId: String): PendingIntent? = openFitnessIntent

    override fun onAction(activityId: String, actionId: String, input: String?): ActionResult {
        onActionCallback?.invoke(actionId)
        return ActionResult.Done
    }

    fun updateWorkout(
        active: Boolean,
        paused: Boolean,
        type: WorkoutType,
        title: String,
        elapsedMs: Long,
        distanceMeters: Float,
        calories: Float,
    ) {
        val now = SystemClock.elapsedRealtime()
        _live.value = _live.value.copy(
            workoutActive = active,
            workoutPaused = paused,
            workoutType = type,
            workoutTitle = title,
            workoutStartElapsedMs = if (active && !paused) now - elapsedMs else 0L,
            workoutPausedElapsedMs = if (active && paused) elapsedMs else 0L,
            distanceMeters = distanceMeters,
            activeCalories = calories,
        )
        publishCurrent()
    }

    fun updateRestTimer(remainingMs: Long, totalMs: Long, label: String = "Rest") {
        val now = SystemClock.elapsedRealtime()
        _live.value = _live.value.copy(
            restRemainingMs = remainingMs.coerceAtLeast(0L),
            restTotalMs = totalMs.coerceAtLeast(0L),
            restEndAtElapsedMs = if (remainingMs > 0L) now + remainingMs else 0L,
            hiitPhaseLabel = label,
        )
        publishCurrent()
    }

    fun updateMindfulness(active: Boolean, label: String, remainingMs: Long, totalMs: Long) {
        val now = SystemClock.elapsedRealtime()
        _live.value = _live.value.copy(
            mindfulActive = active,
            mindfulLabel = label,
            mindfulEndAtElapsedMs = if (active && remainingMs > 0L) now + remainingMs else 0L,
            mindfulTotalMs = totalMs.coerceAtLeast(0L),
        )
        publishCurrent()
    }

    fun postGoalCelebration(title: String, subtitle: String) {
        sink?.post(
            IslandActivity(
                id = "$id:goal:${title.hashCode()}",
                type = ActivityType.LIVE,
                priority = PriorityClass.WORKOUT,
                persistent = false,
                title = title,
                subtitle = subtitle,
                appName = "Fitness",
                glyph = Glyph.TROPHY,
                accent = 0xFFD71921L,
                timeoutMs = 4_500L,
                origin = IslandActivity.Origin.NATIVE,
            ),
        )
    }

    fun postHydrationReminder(currentMl: Int, goalMl: Int) {
        sink?.post(
            IslandActivity(
                id = "$id:hydration_reminder",
                type = ActivityType.LIVE,
                priority = PriorityClass.BACKGROUND,
                persistent = false,
                title = "Hydration check",
                subtitle = "$currentMl / $goalMl ml today",
                appName = "Fitness",
                glyph = Glyph.DROP,
                accent = 0xFFF5F5F5L,
                timeoutMs = 5_000L,
                origin = IslandActivity.Origin.NATIVE,
            ),
        )
    }

    private fun publishCurrent() {
        val s = sink ?: return
        val st = _live.value
        val items = mutableListOf<IslandActivity>()

        if (st.workoutActive) {
            val detail = buildString {
                if (st.workoutType.isOutdoorGps || st.distanceMeters >= 10f) {
                    append(String.format(Locale.US, "%.2f km · ", st.distanceMeters / 1000f))
                }
                append("${st.activeCalories.toInt()} kcal")
                if (st.workoutPaused) append(" · Paused")
            }
            items += IslandActivity(
                id = "$id:workout",
                type = ActivityType.WORKOUT,
                priority = PriorityClass.WORKOUT,
                persistent = true,
                title = st.workoutTitle.ifBlank { st.workoutType.label },
                subtitle = detail,
                appName = "Fitness",
                glyph = st.workoutType.glyph,
                accent = if (st.workoutPaused) 0xFFA0A0A0L else 0xFFD71921L,
                chrono = if (!st.workoutPaused) {
                    Chrono(zeroAtElapsed = st.workoutStartElapsedMs)
                } else {
                    Chrono(frozenMs = st.workoutPausedElapsedMs)
                },
                actions = listOf(
                    if (st.workoutPaused) {
                        ActivityAction("fit-resume", "Resume", ActionStyle.PRIMARY, Glyph.PLAY)
                    } else {
                        ActivityAction("fit-pause", "Pause", ActionStyle.PRIMARY, Glyph.PAUSE)
                    },
                    ActivityAction("fit-finish", "Finish", ActionStyle.ACCEPT, Glyph.CHECK),
                ),
                origin = IslandActivity.Origin.NATIVE,
            )
        }

        if (st.restRemainingMs > 0L && st.restEndAtElapsedMs > SystemClock.elapsedRealtime()) {
            items += IslandActivity(
                id = "$id:rest",
                type = ActivityType.TIMER,
                priority = PriorityClass.TIMER_COMPLETION,
                persistent = true,
                title = st.hiitPhaseLabel ?: "Rest Timer",
                subtitle = "Next set ready soon",
                appName = "Fitness",
                glyph = Glyph.TIMER,
                accent = 0xFFD71921L,
                chrono = Chrono(
                    zeroAtElapsed = st.restEndAtElapsedMs,
                    countDown = true,
                    totalMs = st.restTotalMs.coerceAtLeast(st.restRemainingMs),
                ),
                actions = listOf(
                    ActivityAction("fit-rest-skip", "Skip", ActionStyle.DEFAULT, Glyph.NEXT),
                ),
                origin = IslandActivity.Origin.NATIVE,
            )
        }

        if (st.mindfulActive && st.mindfulEndAtElapsedMs > SystemClock.elapsedRealtime()) {
            items += IslandActivity(
                id = "$id:mindful",
                type = ActivityType.WORKOUT,
                priority = PriorityClass.WORKOUT,
                persistent = true,
                title = st.mindfulLabel.ifBlank { "Mindfulness" },
                subtitle = "Guided session",
                appName = "Fitness",
                glyph = Glyph.LOTUS,
                accent = 0xFFF5F5F5L,
                chrono = Chrono(
                    zeroAtElapsed = st.mindfulEndAtElapsedMs,
                    countDown = true,
                    totalMs = st.mindfulTotalMs.coerceAtLeast(1000L),
                ),
                actions = listOf(
                    ActivityAction("fit-mindful-stop", "End", ActionStyle.DEFAULT, Glyph.CLOSE),
                ),
                origin = IslandActivity.Origin.NATIVE,
            )
        }

        s.setPersistent(id, items)
    }
}

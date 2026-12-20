package dev.island.fitness.data

import dev.island.data.ActivityDailyEntity

/** Consecutive days that met all three goals, using each day's saved targets. */
internal class ActivityStreaks(
    days: Collection<ActivityDailyEntity>,
    today: Long,
    steps: (Long) -> Int,
) {
    private val lengths = mutableMapOf<Long, Int>()
    val current: Int
    val best: Int

    init {
        for (day in days.sortedBy { it.epochDay }) {
            if (day.epochDay > today || day.moveKcal < day.moveGoalKcal ||
                day.exerciseMinutes < day.exerciseGoalMin || steps(day.epochDay) < day.stepsGoal
            ) continue
            lengths[day.epochDay] = lengthOn(day.epochDay - 1) + 1
        }
        // Today's rings may still be in progress. Yesterday's streak lasts until midnight.
        current = lengths[today] ?: lengthOn(today - 1)
        best = lengths.values.maxOrNull() ?: 0
    }

    fun lengthOn(day: Long): Int = lengths[day] ?: 0
}

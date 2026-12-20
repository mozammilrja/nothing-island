package dev.island.fitness

import dev.island.data.ActivityDailyEntity
import dev.island.fitness.data.ActivityStreaks
import org.junit.Assert.assertEquals
import org.junit.Test

class ActivityStreaksTest {
    private fun day(id: Long) = ActivityDailyEntity(
        epochDay = id, moveKcal = 500f, exerciseMinutes = 30, stepsGoal = 8_000,
    )

    @Test fun unfinishedTodayRetainsYesterdayButNeverReturnsStepsAsDays() {
        val history = listOf(day(3), day(1), day(2), day(4).copy(exerciseMinutes = 29))
        val streaks = ActivityStreaks(history, 4) { 9_000 }
        assertEquals(3, streaks.current)
        assertEquals(3, streaks.best)
        assertEquals(2, streaks.lengthOn(2))
        assertEquals(0, streaks.lengthOn(4))
        assertEquals(0, ActivityStreaks(history, 5) { 9_000 }.current)
    }

    @Test fun gapsAndMissedTargetsResetTheSeries() {
        val history = listOf(day(1), day(2), day(3).copy(stepsGoal = 9_000), day(4),
            day(5).copy(moveKcal = 499f), day(6), day(8), day(9))
        val streaks = ActivityStreaks(history, 8) { 8_000 }
        assertEquals(2, streaks.best)
        assertEquals(1, streaks.current)
        assertEquals(1, streaks.lengthOn(4))
        assertEquals(1, streaks.lengthOn(6))
        assertEquals(0, streaks.lengthOn(9))
    }
}

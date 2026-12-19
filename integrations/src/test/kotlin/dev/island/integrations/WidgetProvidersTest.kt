package dev.island.integrations

import android.content.Context
import dev.island.data.DailyStepsDao
import dev.island.data.DailyStepsEntity
import dev.island.data.HabitDao
import dev.island.data.HabitEntity
import dev.island.data.HabitLogEntity
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetProvidersTest {
    @Test fun `fitness step delta handles normal increments and reboot counter resets`() = runTest {
        val ctx = mockk<Context>(relaxed = true)
        val stored = mutableMapOf<Long, DailyStepsEntity>()
        val dao = mockk<DailyStepsDao> {
            coEvery { forDay(any()) } answers { stored[firstArg()] }
            coEvery { upsert(any()) } answers {
                val e = firstArg<DailyStepsEntity>()
                stored[e.epochDay] = e
            }
        }
        val provider = FitnessProvider(ctx, dao)
        val day = 20_000L
        stored[day - 1] = DailyStepsEntity(day - 1, 5000, 1000f, 6000f)

        val first = provider.recordRawSteps(day, 6450f)
        assertEquals(450, first.steps)

        val second = provider.recordRawSteps(day, 7200f)
        assertEquals(1200, second.steps)

        // Reboot resets hardware step counter back to 0..300
        val afterReboot = provider.recordRawSteps(day, 300f)
        assertEquals(1500, afterReboot.steps)

        val continued = provider.recordRawSteps(day, 550f)
        assertEquals(1750, continued.steps)
        coVerify(atLeast = 4) { dao.upsert(any()) }
    }

    @Test fun `habit provider computes today completion and 35-day fractions`() = runTest {
        val today = java.time.LocalDate.now().toEpochDay()
        val habits = listOf(HabitEntity(1, "Hydrate"), HabitEntity(2, "Walk"))
        val logs = listOf(
            HabitLogEntity(1, today, true),
            HabitLogEntity(1, today - 1, true),
            HabitLogEntity(2, today - 1, true),
        )
        val dao = mockk<HabitDao> {
            coEvery { allHabits() } returns habits
            coEvery { logsFrom(any()) } returns logs
        }
        val snap = HabitProvider(dao).snapshot(35)
        assertEquals(1, snap.todayDone)
        assertEquals(2, snap.total)
        assertEquals(0.5f, snap.todayProgress, 0.001f)
        assertEquals(35, snap.dayCompletionFractions.size)
        assertEquals(1.0f, snap.dayCompletionFractions[33], 0.001f)
        assertEquals(0.5f, snap.dayCompletionFractions[34], 0.001f)
    }
}

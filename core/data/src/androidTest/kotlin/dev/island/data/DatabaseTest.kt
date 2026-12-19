package dev.island.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DatabaseTest {
    private lateinit var db: IslandDatabase

    @Before fun open() {
        db = Room.inMemoryDatabaseBuilder(InstrumentationRegistry.getInstrumentation().targetContext, IslandDatabase::class.java).build()
    }

    @After fun close() = db.close()

    @Test fun timersRoundTrip() = runTest {
        val id = db.timers().insert(TimerEntity(label = "Tea", durationMs = 180_000))
        db.timers().upsert(db.timers().get(id)!!.copy(state = TimerState.RUNNING, endAtElapsed = 5))
        assertEquals(TimerState.RUNNING, db.timers().get(id)!!.state)
    }

    @Test fun diagnosticsAreBounded() = runTest {
        repeat(20) { db.diagnostics().insert(DiagnosticEvent(time = it.toLong(), kind = "k")) }
        db.diagnostics().keepLatest(5)
        db.diagnostics().insert(DiagnosticEvent(time = 100, kind = "last"))
        assertEquals(6, db.query("SELECT * FROM diagnostics", null).use { it.count })
    }

    @Test fun lapsAndRules() = runTest {
        db.stopwatch().insertLap(LapEntity(number = 1, lapMs = 1000, totalMs = 1000))
        db.stopwatch().insertLap(LapEntity(number = 2, lapMs = 900, totalMs = 1900))
        assertEquals(2, db.stopwatch().laps().first().number)
        db.appRules().upsert(AppRule("com.whatsapp", blocked = true))
        assertEquals(true, db.appRules().all().single().blocked)
    }

    @Test fun habitsAndDailyStepsRoundTrip() = runTest {
        val id = db.habits().insertHabit(HabitEntity(title = "Read"))
        db.habits().upsertLog(HabitLogEntity(habitId = id, epochDay = 20_000, completed = true))
        assertEquals(true, db.habits().logFor(id, 20_000)?.completed)
        db.dailySteps().upsert(DailyStepsEntity(epochDay = 20_000, steps = 4200, baselineRaw = 100f, lastRaw = 4300f))
        assertEquals(4200, db.dailySteps().forDay(20_000)?.steps)
    }
}

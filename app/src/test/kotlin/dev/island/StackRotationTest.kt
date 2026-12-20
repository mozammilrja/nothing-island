package dev.island

import dev.island.model.EarbudBattery
import dev.island.model.WidgetKind
import dev.island.widgets.StackRotation.preferred
import dev.island.widgets.WidgetSnapshot
import org.junit.Assert.assertEquals
import org.junit.Test

class StackRotationTest {
    private val live = WidgetSnapshot.studioPreview()
    private val idle = live.copy(
        timer = null, timerEndAtElapsed = null, music = null, calendarEvents = emptyList(),
        battery = live.battery.copy(charging = false), stopwatch = live.stopwatch.copy(running = false),
    )
    private val daily = WidgetKind.NOTHING_DAILY
    private val music = WidgetKind.MUSIC_ARTWORK
    private val agenda = WidgetKind.CALENDAR_AGENDA
    private val battery = WidgetKind.BATTERY_DASHBOARD
    private val timer = WidgetKind.PROD_POMODORO
    private val cards = listOf(daily, battery, agenda, music, timer)

    @Test fun activeCardsFollowPriorityAndIdleRestoresFirstCard() {
        assertEquals(timer, preferred(cards, live))
        assertEquals(music, preferred(cards, live.copy(timer = live.timer!!.copy(running = false))))
        assertEquals(music, preferred(cards, live.copy(nowElapsedMs = live.timerEndAtElapsed!!)))
        assertEquals(agenda, preferred(cards, live.copy(timer = null, music = live.music!!.copy(playing = false))))
        assertEquals(battery, preferred(cards, idle.copy(battery = live.battery)))
        assertEquals(daily, preferred(cards, idle))
    }

    @Test fun onlySelectedCardsAreEligibleAndOrderBreaksTies() {
        val focus = WidgetKind.PROD_FOCUS
        val vinyl = WidgetKind.MUSIC_VINYL
        assertEquals(focus, preferred(listOf(daily, focus, timer), live))
        assertEquals(vinyl, preferred(listOf(daily, vinyl, music), live))
        assertEquals(daily, preferred(listOf(daily, WidgetKind.PROD_COUNTDOWN, WidgetKind.CALENDAR_DATE_TYPO), live))
        assertEquals(daily, preferred(cards, idle.copy(music = live.music!!.copy(playbackKnown = false))))
    }

    @Test fun agendaRequiresPermissionAndAnUpcomingOrOngoingTimedEvent() {
        val start = idle.nowWallMs + 30 * 60_000L
        val event = live.calendarEvents.first().copy(beginMs = start, endMs = start + 60_000L)
        val due = idle.copy(calendarEvents = listOf(event))
        assertEquals(daily, preferred(cards, due.copy(nowWallMs = idle.nowWallMs - 1)))
        assertEquals(agenda, preferred(cards, due))
        assertEquals(agenda, preferred(cards, due.copy(nowWallMs = start + 1)))
        assertEquals(daily, preferred(cards, due.copy(nowWallMs = event.endMs)))
        assertEquals(daily, preferred(cards, due.copy(calendarPermitted = false)))
        assertEquals(daily, preferred(cards, due.copy(calendarEvents = listOf(event.copy(allDay = true)))))
    }

    @Test fun phoneAndEarbudsUseSeparateBatterySignals() {
        val buds = WidgetKind.BATTERY_EARBUDS
        val selected = listOf(daily, buds, battery)
        val low = idle.copy(
            islandSettings = idle.islandSettings.copy(lowBatteryThreshold = 12),
            battery = idle.battery.copy(level = 12),
        )
        assertEquals(battery, preferred(selected, low))
        assertEquals(daily, preferred(listOf(daily, buds), low))
        assertEquals(daily, preferred(selected, low.copy(battery = low.battery.copy(level = 13))))
        val earbud = idle.bluetooth.copy(parts = EarbudBattery(right = 5))
        assertEquals(buds, preferred(selected, idle.copy(bluetooth = earbud)))
        assertEquals(daily, preferred(selected, idle.copy(bluetooth = earbud.copy(connected = false))))
    }

    @Test fun workoutTimerAndStopwatchSurfaceOnlyWhileActive() {
        val workout = WidgetKind.FITNESS_WORKOUT_TIMER
        val selected = listOf(daily, workout, WidgetKind.PROD_FOCUS)
        assertEquals(daily, preferred(selected, idle))
        assertEquals(workout, preferred(selected, idle.copy(fitnessRich = idle.fitnessRich.copy(activeWorkoutTitle = "Run"))))
        assertEquals(WidgetKind.PROD_FOCUS, preferred(selected, idle.copy(stopwatch = live.stopwatch)))
    }
}

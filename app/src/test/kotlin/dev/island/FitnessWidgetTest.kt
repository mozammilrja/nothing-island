package dev.island

import dev.island.fitness.ui.FitnessRoutes
import dev.island.model.WidgetKind
import dev.island.widgets.WidgetSnapshot
import dev.island.widgets.fitnessWidgetRoute
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FitnessWidgetTest {
    @Test fun workoutLauncherDistinguishesAllThreePresets() {
        val launcher = WidgetKind.FITNESS_WORKOUT_LAUNCHER
        assertEquals("fitness/workouts/OUTDOOR_WALK", fitnessWidgetRoute(launcher, "action:fitness_walk", false))
        assertEquals("fitness/workouts/OUTDOOR_RUN", fitnessWidgetRoute(launcher, "action:fitness_run", false))
        assertEquals("fitness/workouts/STRENGTH", fitnessWidgetRoute(launcher, "action:fitness_lift", false))
        assertEquals(FitnessRoutes.WORKOUTS, fitnessWidgetRoute(launcher, "action:fitness_workouts", false))
    }

    @Test fun workoutTimerOpensCurrentSessionOnlyWhenActive() {
        val timer = WidgetKind.FITNESS_WORKOUT_TIMER
        assertEquals(FitnessRoutes.ACTIVE_WORKOUT, fitnessWidgetRoute(timer, "action:fitness_workouts", true))
        assertEquals(FitnessRoutes.WORKOUTS, fitnessWidgetRoute(timer, "action:fitness_workouts", false))
    }

    @Test fun metricAndJournalTapsOpenTheirOwnScreens() {
        val routes = mapOf(
            WidgetKind.FITNESS_STEPS to FitnessRoutes.detail("STEPS"),
            WidgetKind.FITNESS_CALORIES to FitnessRoutes.detail("MOVE"),
            WidgetKind.FITNESS_DISTANCE to FitnessRoutes.detail("DISTANCE"),
            WidgetKind.FITNESS_EXERCISE to FitnessRoutes.detail("EXERCISE"),
            WidgetKind.FITNESS_STREAK to FitnessRoutes.detail("STREAKS"),
            WidgetKind.FITNESS_HYDRATION to FitnessRoutes.HYDRATION,
            WidgetKind.FITNESS_NUTRITION to FitnessRoutes.NUTRITION,
            WidgetKind.FITNESS_SLEEP to FitnessRoutes.SLEEP,
            WidgetKind.FITNESS_WEIGHT to FitnessRoutes.BODY,
            WidgetKind.FITNESS_RECOVERY to FitnessRoutes.RECOVERY,
            WidgetKind.FITNESS_WEEKLY to FitnessRoutes.TRENDS,
            WidgetKind.FITNESS_SUMMARY to FitnessRoutes.SUMMARY,
            WidgetKind.FITNESS_GOALS to FitnessRoutes.GOAL_SETUP,
        )
        for ((kind, route) in routes) {
            assertEquals(route, fitnessWidgetRoute(kind, "action:fitness", false))
            assertEquals(route, fitnessWidgetRoute(kind, "open", false))
        }
    }

    @Test fun inlineActionsAndNonFitnessCardsAreNotIntercepted() {
        assertNull(fitnessWidgetRoute(WidgetKind.FITNESS_HYDRATION, "fitness:water:250", false))
        assertNull(fitnessWidgetRoute(WidgetKind.FITNESS_STEPS, "action:grant_fitness", false))
        assertNull(fitnessWidgetRoute(WidgetKind.MUSIC_ARTWORK, "open", false))
    }

    @Test fun missingMeasurementsNeverUsePreviewValues() {
        val unavailable = WidgetSnapshot.FitnessDetails()
        assertFalse(unavailable.available)
        assertEquals(0, unavailable.moveKcal)
        assertEquals(0, unavailable.waterMl)
        assertTrue(unavailable.activeDaysThisWeek.isEmpty())
        assertTrue(WidgetSnapshot.studioPreview().fitnessRich.available)
    }
}

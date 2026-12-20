package dev.island

import dev.island.fitness.ui.FitnessRoutes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IslandLaunchTest {
    @Test fun `tapping a live fitness activity opens its controls`() {
        assertEquals(FitnessRoutes.ACTIVE_WORKOUT, fitnessControlRoute("fitness:workout"))
        assertEquals(FitnessRoutes.REST_TIMER, fitnessControlRoute("fitness:rest"))
        assertEquals(FitnessRoutes.RECOVERY, fitnessControlRoute("fitness:mindful"))
        assertEquals(FitnessRoutes.HYDRATION, fitnessControlRoute("fitness:hydration_reminder"))
    }

    @Test fun `milestones and unrelated activities keep their original launch intent`() {
        assertNull(fitnessControlRoute("fitness:goal:123"))
        assertNull(fitnessControlRoute("timer:t:3"))
        assertNull(fitnessControlRoute("media:workout"))
    }
}

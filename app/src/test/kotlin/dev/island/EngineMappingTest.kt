package dev.island

import dev.island.model.ActivityType
import dev.island.model.IslandSettings
import dev.island.model.PriorityClass
import dev.island.model.PriorityOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EngineMappingTest {
    @Test fun `defaults enable everything`() {
        val e = IslandSettings().toEngineSettings()
        assertTrue(e.enabled)
        assertTrue(e.disabledTypes.isEmpty())
        assertEquals(8_000L, e.expandedTimeoutMs)
        assertEquals(PriorityOrder(), e.priorityOrder)
    }

    @Test fun `turning features off disables their activity types`() {
        val e = IslandSettings(notificationsEnabled = false, musicEnabled = false, callsEnabled = false, navigationEnabled = false, bluetoothEnabled = false)
            .toEngineSettings()
        assertEquals(
            setOf(ActivityType.NOTIFICATION, ActivityType.MEDIA, ActivityType.INCOMING_CALL, ActivityType.ONGOING_CALL,
                ActivityType.MISSED_CALL, ActivityType.NAVIGATION, ActivityType.BLUETOOTH),
            e.disabledTypes,
        )
    }

    @Test fun `missed calls can be off while calls stay on`() {
        val e = IslandSettings(missedCalls = false).toEngineSettings()
        assertEquals(setOf(ActivityType.MISSED_CALL), e.disabledTypes)
    }

    @Test fun `privacy, lock screen and priority are passed through`() {
        val order = PriorityOrder(PriorityClass.entries.reversed())
        val e = IslandSettings(
            privacyMode = true, redactOnLockScreen = false, showOnLockScreen = false, alertsOverFullscreen = false,
            expandedTimeoutSec = 3, priorityOrder = order.serialize(), idleVisible = false,
        ).toEngineSettings()
        assertTrue(e.privacyMode)
        assertFalse(e.redactOnLockScreen)
        assertFalse(e.showOnLockScreen)
        assertFalse(e.alertsOverFullscreen)
        assertFalse(e.idleVisible)
        assertEquals(3_000L, e.expandedTimeoutMs)
        assertEquals(order, e.priorityOrder)
    }

    @Test fun `corrupt priority string falls back to default order`() {
        assertEquals(PriorityOrder(), IslandSettings(priorityOrder = "garbage").toEngineSettings().priorityOrder)
    }
}

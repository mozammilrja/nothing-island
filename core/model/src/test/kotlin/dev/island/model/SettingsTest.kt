package dev.island.model

import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsTest {
    @Test fun `round trip keeps values`() {
        val s = IslandSettings(sizeScale = 1.2f, gestures = mapOf(Gesture.TAP to GestureAction.EXPAND), appFilterMode = AppFilterMode.BLOCKLIST)
        assertEquals(s, IslandSettings.decode(IslandSettings.encode(s)))
    }

    @Test fun `bad or old json falls back to defaults`() {
        assertEquals(IslandSettings(), IslandSettings.decode("not json"))
        assertEquals(IslandSettings(), IslandSettings.decode("{\"removedField\":1}"))
        assertEquals(false, IslandSettings.decode("{\"idleVisible\":false}").idleVisible)
    }

    @Test fun `the top island is the default and an explicit bottom choice survives reload`() {
        assertEquals(false, IslandSettings().bluetoothCard)
        assertEquals(false, IslandSettings.decode("""{"musicEnabled":false}""").bluetoothCard)
        val bottom = IslandSettings(bluetoothCard = true)
        assertEquals(bottom, IslandSettings.decode(IslandSettings.encode(bottom)))
    }

    @Test fun `missing gesture uses default`() {
        val s = IslandSettings(gestures = emptyMap())
        assertEquals(GestureAction.EXPAND, s.gesture(Gesture.LONG_PRESS))
    }

    @Test fun `chrono and media math`() {
        val c = Chrono(zeroAtElapsed = 10_000, countDown = true, totalMs = 10_000)
        assertEquals(4_000L, c.valueMs(6_000))
        assertEquals(0.6f, c.progress(6_000)!!, 0.001f)
        val m = MediaPayload(true, 1_000, 0, 1f, 5_000, true, true, true)
        assertEquals(5_000L, m.positionNow(10_000))
        assertEquals("1:01:01", formatDuration(3_661_000))
        assertEquals("0:05", formatDuration(4_200, roundUp = true))
    }

    @org.junit.Test
    fun backupRoundTripsAndRejectsOtherFiles() {
        val s = IslandSettings(themeMode = ThemeMode.AMOLED, sizeScale = 1.2f, haptics = false)
        val back = IslandSettings.importBackup(IslandSettings.exportBackup(s)).getOrThrow()
        org.junit.Assert.assertEquals(s, back)
        org.junit.Assert.assertTrue(IslandSettings.importBackup("{\"themeMode\":\"DARK\"}").isFailure)
        org.junit.Assert.assertTrue(IslandSettings.importBackup("not json").isFailure)
    }

    @org.junit.Test
    fun oldSettingsLoseLockActivityOnce() {
        val old = IslandSettings.decode("{\"systemActivities\":[\"RINGER\",\"LOCK\"]}")
        org.junit.Assert.assertFalse(SystemActivity.LOCK in old.systemActivities)
        // Turned back on by the user afterwards: stays on.
        val again = IslandSettings.decode(IslandSettings.encode(old.copy(systemActivities = old.systemActivities + SystemActivity.LOCK)))
        org.junit.Assert.assertTrue(SystemActivity.LOCK in again.systemActivities)
    }
}

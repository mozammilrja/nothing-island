package dev.island.model

import dev.island.model.ThemeResolver.Card
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeResolverTest {
    @Test fun followsSystemUnlessForced() {
        for (m in listOf(ThemeMode.SYSTEM, ThemeMode.MONOCHROME, ThemeMode.DYNAMIC, ThemeMode.CUSTOM)) {
            assertTrue(m.name, ThemeResolver.isDark(m, systemDark = true))
            assertFalse(m.name, ThemeResolver.isDark(m, systemDark = false))
        }
        assertFalse(ThemeResolver.isDark(ThemeMode.LIGHT, true))
        assertTrue(ThemeResolver.isDark(ThemeMode.DARK, false))
        assertTrue(ThemeResolver.isDark(ThemeMode.AMOLED, false))
    }

    @Test fun islandFollowsTheThemeByDefault() {
        assertEquals(Card.LIGHT, ThemeResolver.islandCard(IslandSettings(themeMode = ThemeMode.LIGHT), systemDark = false))
        assertEquals(Card.DARK, ThemeResolver.islandCard(IslandSettings(themeMode = ThemeMode.SYSTEM), systemDark = true))
        assertEquals(Card.BLACK, ThemeResolver.islandCard(IslandSettings(islandAppearance = IslandAppearance.ALWAYS_BLACK, themeMode = ThemeMode.LIGHT), false))
    }

    @Test fun islandFollowsAppOrSystemWhenAsked() {
        val app = IslandSettings(islandAppearance = IslandAppearance.FOLLOW_APP)
        assertEquals(Card.LIGHT, ThemeResolver.islandCard(app.copy(themeMode = ThemeMode.LIGHT), true))
        assertEquals(Card.DARK, ThemeResolver.islandCard(app.copy(themeMode = ThemeMode.DARK), false))
        assertEquals(Card.BLACK, ThemeResolver.islandCard(app.copy(themeMode = ThemeMode.AMOLED), false))
        val sys = IslandSettings(islandAppearance = IslandAppearance.FOLLOW_SYSTEM, themeMode = ThemeMode.DARK)
        assertEquals(Card.LIGHT, ThemeResolver.islandCard(sys, systemDark = false))
        assertEquals(Card.HIGH_CONTRAST, ThemeResolver.islandCard(sys.copy(highContrast = true), false))
    }

    @Test fun alertAccent() {
        assertEquals(ThemeResolver.NOTHING_RED, ThemeResolver.alertAccent(IslandSettings()))
        assertNull(ThemeResolver.alertAccent(IslandSettings(redAccent = false)))
        assertNull(ThemeResolver.alertAccent(IslandSettings(themeMode = ThemeMode.MONOCHROME)))
        assertEquals(0xFF2F80EDL, ThemeResolver.alertAccent(IslandSettings(themeMode = ThemeMode.CUSTOM, customAccent = 0xFF2F80ED)))
    }
}

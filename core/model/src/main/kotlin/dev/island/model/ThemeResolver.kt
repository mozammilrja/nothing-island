package dev.island.model

/**
 * Single place that turns appearance settings into concrete choices, shared by the app UI and the island overlay
 * (which applies it on every configuration change, so it follows the system even while the app is closed).
 */
object ThemeResolver {
    const val NOTHING_RED = 0xFFD71921

    /** Whether the app UI is dark. */
    fun isDark(mode: ThemeMode, systemDark: Boolean): Boolean = when (mode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK, ThemeMode.AMOLED -> true
        ThemeMode.SYSTEM, ThemeMode.MONOCHROME, ThemeMode.DYNAMIC, ThemeMode.CUSTOM -> systemDark
    }

    enum class Card { BLACK, DARK, LIGHT, HIGH_CONTRAST }

    /** Colour of expanded island cards. */
    fun islandCard(s: IslandSettings, systemDark: Boolean): Card = when {
        s.highContrast || s.islandAppearance == IslandAppearance.HIGH_CONTRAST -> Card.HIGH_CONTRAST
        s.islandAppearance == IslandAppearance.ALWAYS_BLACK -> Card.BLACK
        s.islandAppearance == IslandAppearance.FOLLOW_SYSTEM -> if (systemDark) Card.DARK else Card.LIGHT
        s.themeMode == ThemeMode.AMOLED -> Card.BLACK
        else -> if (isDark(s.themeMode, systemDark)) Card.DARK else Card.LIGHT
    }

    /**
     * Accent for alerts that are not semantic (recording dot, error mark, stack badge), or null for none (white/ink).
     * Monochrome and "red accent off" remove it; custom accent replaces Nothing red.
     */
    fun alertAccent(s: IslandSettings): Long? = when {
        !s.redAccent || s.themeMode == ThemeMode.MONOCHROME -> null
        s.themeMode == ThemeMode.CUSTOM -> s.customAccent or 0xFF000000
        else -> NOTHING_RED
    }
}

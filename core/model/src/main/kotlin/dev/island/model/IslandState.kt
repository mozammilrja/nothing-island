package dev.island.model

/** The island state machine's states, as listed in the spec (docs/STATE_MACHINE.md). */
enum class IslandMode {
    HIDDEN,
    IDLE,
    COMPACT,
    MINIMAL,
    EXPANDED,
    DUAL,
    MULTIPLE,
    NOTIFICATION,
    INTERACTIVE,
    CHARGING,
    ERROR,
    SUSPENDED,
}

/** Why the island is hidden or suspended, for diagnostics. */
enum class HideReason { NONE, SCREEN_OFF, SHADE_OPEN, FULLSCREEN, LANDSCAPE, SECURE_SCREEN, USER_PAUSED, DISABLED }

/** Immutable output of the orchestrator, rendered by the overlay. */
data class IslandUiState(
    val mode: IslandMode = IslandMode.HIDDEN,
    val primary: IslandActivity? = null,
    /** Second activity shown as a bubble in DUAL/MULTIPLE. */
    val secondary: IslandActivity? = null,
    /** All live activities, most important first (for the MULTIPLE stack view). */
    val stack: List<IslandActivity> = emptyList(),
    /** True when [primary] is shown in its expanded layout. */
    val expanded: Boolean = false,
    /** True when the expanded view is the activity stack list. */
    val showingStack: Boolean = false,
    /** Number of notifications waiting after the one shown. */
    val queued: Int = 0,
    val locked: Boolean = false,
    /** Hide sensitive text (lock screen or privacy mode). */
    val redact: Boolean = false,
    val hideReason: HideReason = HideReason.NONE,
    val landscape: Boolean = false,
)

package dev.island.widgets

import dev.island.model.WidgetCategory
import dev.island.model.WidgetKind

/** Pick a relevant card from this stack. The user's order breaks ties and sets the idle card. */
internal object StackRotation {
    private const val UPCOMING_MS = 30 * 60_000L

    fun preferred(cards: List<WidgetKind>, snap: WidgetSnapshot): WidgetKind = with(snap) {
        require(cards.isNotEmpty())

        if (timer?.running == true && (timer.remainingMs ?: 0L) > 0L &&
            (timerEndAtElapsed == null || timerEndAtElapsed > nowElapsedMs)
        ) {
            cards.firstOrNull { it == WidgetKind.PROD_POMODORO || it == WidgetKind.PROD_FOCUS }?.let { return it }
        }
        if (music?.playing == true && music.playbackKnown) {
            cards.firstOrNull { it.category == WidgetCategory.MUSIC }?.let { return it }
        }
        if (calendarPermitted && WidgetKind.CALENDAR_AGENDA in cards && calendarEvents.any {
                !it.allDay && it.endMs > nowWallMs && it.beginMs <= nowWallMs + UPCOMING_MS
            }
        ) return WidgetKind.CALENDAR_AGENDA

        if (battery.charging || battery.level in 0..islandSettings.lowBatteryThreshold) {
            cards.firstOrNull {
                it.category == WidgetCategory.BATTERY && it != WidgetKind.BATTERY_EARBUDS
            }?.let { return it }
        }
        if (fitnessRich.activeWorkoutTitle != null && WidgetKind.FITNESS_WORKOUT_TIMER in cards) {
            return WidgetKind.FITNESS_WORKOUT_TIMER
        }
        if (stopwatch.running && WidgetKind.PROD_FOCUS in cards) return WidgetKind.PROD_FOCUS
        if (bluetooth.connected && bluetooth.permissionGranted && WidgetKind.BATTERY_EARBUDS in cards) {
            val parts = bluetooth.parts
            val levels = listOfNotNull(bluetooth.overallBattery, parts?.left, parts?.right, parts?.case)
            if (levels.any { it in 0..islandSettings.lowBatteryThreshold }) return WidgetKind.BATTERY_EARBUDS
        }
        cards.first()
    }
}

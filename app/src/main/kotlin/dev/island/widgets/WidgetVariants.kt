package dev.island.widgets

import dev.island.model.WidgetKind
import dev.island.model.WidgetSizePreset

/**
 * Original variant indices for distinct layouts at [size], in Studio display order.
 * The first index represents the default layout. Keep these aligned with the renderer
 * branches for populated widgets so missing live data never changes the available choices.
 */
fun WidgetKind.layoutVariants(size: WidgetSizePreset): List<Int> {
    val short = size.rows == 1
    val wide = size.cols == 4
    val single = listOf(0)
    return when (this) {
        WidgetKind.CLOCK_ANALOG_DIAL, WidgetKind.CLOCK_RETRO_DIGITAL,
        WidgetKind.CLOCK_ORBITAL -> variants.indices.toList()
        WidgetKind.CLOCK_DOT_MATRIX -> if (short) listOf(0, 3) else variants.indices.toList()
        WidgetKind.CLOCK_WORLD, WidgetKind.CALENDAR_DOT_GRID -> if (short) single else listOf(0, 3)

        WidgetKind.WEATHER_DOT_ICON,
        WidgetKind.SYSTEM_RAM, WidgetKind.SYSTEM_STORAGE -> if (short) single else listOf(0, 1, 2)
        WidgetKind.WEATHER_FORECAST, WidgetKind.WEATHER_SUN_ARC,
        WidgetKind.PROD_POMODORO -> if (short) single else listOf(0, 2)
        WidgetKind.WEATHER_HOURLY_GRAPH, WidgetKind.MUSIC_WAVEFORM,
        WidgetKind.MUSIC_TIMELINE -> listOf(0, 1)

        WidgetKind.BATTERY_RING -> if (short) listOf(0, 1) else variants.indices.toList()
        WidgetKind.BATTERY_LED_METER -> if (short) listOf(0, 2) else listOf(0, 1, 2)
        WidgetKind.CALENDAR_MONTH -> if (wide && !short) listOf(0, 1) else single
        WidgetKind.CALENDAR_DATE_TYPO -> if (wide && !short) listOf(0, 2) else single
        WidgetKind.SYSTEM_CPU -> if (short) single else listOf(0, 1)
        WidgetKind.SYSTEM_THROUGHPUT -> if (wide || !short) listOf(0, 1) else single
        WidgetKind.PROD_COUNTDOWN -> if (wide && !short) listOf(0, 3) else single
        WidgetKind.PROD_HABITS -> if (wide) listOf(0, 1) else single
        WidgetKind.FITNESS_WEEKLY -> listOf(0, 2)

        WidgetKind.BATTERY_DASHBOARD, WidgetKind.BATTERY_EARBUDS,
        WidgetKind.MUSIC_VINYL, WidgetKind.MUSIC_ARTWORK, WidgetKind.MUSIC_COMPACT_CONTROLS,
        WidgetKind.CALENDAR_AGENDA, WidgetKind.SYSTEM_NETWORK,
        WidgetKind.PROD_FOCUS, WidgetKind.PROD_TIMELINE,
        WidgetKind.FITNESS_RINGS, WidgetKind.FITNESS_STEPS, WidgetKind.FITNESS_DISTANCE,
        WidgetKind.FITNESS_CALORIES, WidgetKind.FITNESS_EXERCISE,
        WidgetKind.FITNESS_WORKOUT_LAUNCHER, WidgetKind.FITNESS_WORKOUT_TIMER, WidgetKind.FITNESS_HYDRATION,
        WidgetKind.FITNESS_NUTRITION, WidgetKind.FITNESS_SLEEP, WidgetKind.FITNESS_WEIGHT,
        WidgetKind.FITNESS_STREAK, WidgetKind.FITNESS_RECOVERY, WidgetKind.FITNESS_SUMMARY,
        WidgetKind.FITNESS_WORKOUT_CALENDAR, WidgetKind.FITNESS_PERSONAL_RECORDS,
        WidgetKind.FITNESS_BREATHING_TIMER, WidgetKind.FITNESS_TRAINING_LOAD,
        WidgetKind.FITNESS_GOALS,
        WidgetKind.ISLAND_DASHBOARD, WidgetKind.ISLAND_CONTROLS, WidgetKind.ISLAND_LIVE,
        WidgetKind.ISLAND_PRESETS, WidgetKind.NOTHING_DAILY, WidgetKind.SMART_CONTEXT, WidgetKind.SMART_STACK -> single
    }
}

/** Select the equivalent visible layout for a saved [index] without rewriting its stored value. */
fun WidgetKind.visibleVariant(size: WidgetSizePreset, index: Int): Int {
    val representative = when (this) {
        WidgetKind.WEATHER_HOURLY_GRAPH, WidgetKind.MUSIC_WAVEFORM -> if (index == 2) 1 else index
        WidgetKind.SYSTEM_THROUGHPUT, WidgetKind.PROD_HABITS -> if (index in 2..3) 1 else index
        else -> index
    }
    return if (representative in layoutVariants(size)) representative else 0
}

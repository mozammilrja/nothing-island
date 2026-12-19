package dev.island.widgets

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle
import dev.island.model.WidgetKind

abstract class BaseIslandWidget(val kind: WidgetKind) : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) =
        WidgetUpdater.update(context, kind)

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, newOptions: Bundle) =
        WidgetUpdater.update(context, kind)

    override fun onDeleted(context: Context, appWidgetIds: IntArray) =
        WidgetUpdater.onDeleted(context, appWidgetIds)
}

// Legacy 9 receiver names preserved for seamless upgrades of already-pinned widgets:
class ClockWidget : BaseIslandWidget(WidgetKind.CLOCK_DOT_MATRIX)
class DialWidget : BaseIslandWidget(WidgetKind.CLOCK_ANALOG_DIAL)
class MusicWidget : BaseIslandWidget(WidgetKind.MUSIC_ARTWORK)
class BatteryWidget : BaseIslandWidget(WidgetKind.BATTERY_RING)
class TimerWidget : BaseIslandWidget(WidgetKind.PROD_POMODORO)
class CountdownWidget : BaseIslandWidget(WidgetKind.PROD_COUNTDOWN)
class CalendarWidget : BaseIslandWidget(WidgetKind.CALENDAR_MONTH)
class StopwatchWidget : BaseIslandWidget(WidgetKind.PROD_FOCUS)
class StorageWidget : BaseIslandWidget(WidgetKind.SYSTEM_STORAGE)

// Additional 31 providers completing all 40 distinct widgets:
class ClockRetroWidget : BaseIslandWidget(WidgetKind.CLOCK_RETRO_DIGITAL)
class ClockWorldWidget : BaseIslandWidget(WidgetKind.CLOCK_WORLD)
class ClockOrbitalWidget : BaseIslandWidget(WidgetKind.CLOCK_ORBITAL)

class WeatherIconWidget : BaseIslandWidget(WidgetKind.WEATHER_DOT_ICON)
class WeatherHourlyWidget : BaseIslandWidget(WidgetKind.WEATHER_HOURLY_GRAPH)
class WeatherForecastWidget : BaseIslandWidget(WidgetKind.WEATHER_FORECAST)
class WeatherSunWidget : BaseIslandWidget(WidgetKind.WEATHER_SUN_ARC)

class BatteryLedWidget : BaseIslandWidget(WidgetKind.BATTERY_LED_METER)
class BatteryDashboardWidget : BaseIslandWidget(WidgetKind.BATTERY_DASHBOARD)
class BatteryEarbudsWidget : BaseIslandWidget(WidgetKind.BATTERY_EARBUDS)

class MusicVinylWidget : BaseIslandWidget(WidgetKind.MUSIC_VINYL)
class MusicWaveformWidget : BaseIslandWidget(WidgetKind.MUSIC_WAVEFORM)
class MusicCompactWidget : BaseIslandWidget(WidgetKind.MUSIC_COMPACT_CONTROLS)
class MusicTimelineWidget : BaseIslandWidget(WidgetKind.MUSIC_TIMELINE)

class CalendarDotsWidget : BaseIslandWidget(WidgetKind.CALENDAR_DOT_GRID)
class CalendarDateTypoWidget : BaseIslandWidget(WidgetKind.CALENDAR_DATE_TYPO)
class CalendarAgendaWidget : BaseIslandWidget(WidgetKind.CALENDAR_AGENDA)

class SystemCpuWidget : BaseIslandWidget(WidgetKind.SYSTEM_CPU)
class SystemRamWidget : BaseIslandWidget(WidgetKind.SYSTEM_RAM)
class SystemNetworkWidget : BaseIslandWidget(WidgetKind.SYSTEM_NETWORK)
class SystemThroughputWidget : BaseIslandWidget(WidgetKind.SYSTEM_THROUGHPUT)

class ProdHabitsWidget : BaseIslandWidget(WidgetKind.PROD_HABITS)
class ProdTimelineWidget : BaseIslandWidget(WidgetKind.PROD_TIMELINE)

class FitnessRingsWidget : BaseIslandWidget(WidgetKind.FITNESS_RINGS)
class FitnessStepsWidget : BaseIslandWidget(WidgetKind.FITNESS_STEPS)
class FitnessWeeklyWidget : BaseIslandWidget(WidgetKind.FITNESS_WEEKLY)

class IslandDashboardWidget : BaseIslandWidget(WidgetKind.ISLAND_DASHBOARD)
class IslandControlsWidget : BaseIslandWidget(WidgetKind.ISLAND_CONTROLS)
class IslandLiveWidget : BaseIslandWidget(WidgetKind.ISLAND_LIVE)
class IslandPresetsWidget : BaseIslandWidget(WidgetKind.ISLAND_PRESETS)

class SmartContextWidget : BaseIslandWidget(WidgetKind.SMART_CONTEXT)

object WidgetProviderRegistry {
    fun providerClass(kind: WidgetKind): Class<out AppWidgetProvider> = when (kind) {
        WidgetKind.CLOCK_DOT_MATRIX -> ClockWidget::class.java
        WidgetKind.CLOCK_ANALOG_DIAL -> DialWidget::class.java
        WidgetKind.CLOCK_RETRO_DIGITAL -> ClockRetroWidget::class.java
        WidgetKind.CLOCK_WORLD -> ClockWorldWidget::class.java
        WidgetKind.CLOCK_ORBITAL -> ClockOrbitalWidget::class.java
        WidgetKind.WEATHER_DOT_ICON -> WeatherIconWidget::class.java
        WidgetKind.WEATHER_HOURLY_GRAPH -> WeatherHourlyWidget::class.java
        WidgetKind.WEATHER_FORECAST -> WeatherForecastWidget::class.java
        WidgetKind.WEATHER_SUN_ARC -> WeatherSunWidget::class.java
        WidgetKind.BATTERY_RING -> BatteryWidget::class.java
        WidgetKind.BATTERY_LED_METER -> BatteryLedWidget::class.java
        WidgetKind.BATTERY_DASHBOARD -> BatteryDashboardWidget::class.java
        WidgetKind.BATTERY_EARBUDS -> BatteryEarbudsWidget::class.java
        WidgetKind.MUSIC_VINYL -> MusicVinylWidget::class.java
        WidgetKind.MUSIC_ARTWORK -> MusicWidget::class.java
        WidgetKind.MUSIC_WAVEFORM -> MusicWaveformWidget::class.java
        WidgetKind.MUSIC_COMPACT_CONTROLS -> MusicCompactWidget::class.java
        WidgetKind.MUSIC_TIMELINE -> MusicTimelineWidget::class.java
        WidgetKind.CALENDAR_MONTH -> CalendarWidget::class.java
        WidgetKind.CALENDAR_DOT_GRID -> CalendarDotsWidget::class.java
        WidgetKind.CALENDAR_DATE_TYPO -> CalendarDateTypoWidget::class.java
        WidgetKind.CALENDAR_AGENDA -> CalendarAgendaWidget::class.java
        WidgetKind.SYSTEM_CPU -> SystemCpuWidget::class.java
        WidgetKind.SYSTEM_RAM -> SystemRamWidget::class.java
        WidgetKind.SYSTEM_STORAGE -> StorageWidget::class.java
        WidgetKind.SYSTEM_NETWORK -> SystemNetworkWidget::class.java
        WidgetKind.SYSTEM_THROUGHPUT -> SystemThroughputWidget::class.java
        WidgetKind.PROD_POMODORO -> TimerWidget::class.java
        WidgetKind.PROD_COUNTDOWN -> CountdownWidget::class.java
        WidgetKind.PROD_FOCUS -> StopwatchWidget::class.java
        WidgetKind.PROD_HABITS -> ProdHabitsWidget::class.java
        WidgetKind.PROD_TIMELINE -> ProdTimelineWidget::class.java
        WidgetKind.FITNESS_RINGS -> FitnessRingsWidget::class.java
        WidgetKind.FITNESS_STEPS -> FitnessStepsWidget::class.java
        WidgetKind.FITNESS_WEEKLY -> FitnessWeeklyWidget::class.java
        WidgetKind.ISLAND_DASHBOARD -> IslandDashboardWidget::class.java
        WidgetKind.ISLAND_CONTROLS -> IslandControlsWidget::class.java
        WidgetKind.ISLAND_LIVE -> IslandLiveWidget::class.java
        WidgetKind.ISLAND_PRESETS -> IslandPresetsWidget::class.java
        WidgetKind.SMART_CONTEXT -> SmartContextWidget::class.java
    }

    fun kindFor(providerClassName: String): WidgetKind? =
        WidgetKind.entries.firstOrNull { providerClass(it).name == providerClassName }
}

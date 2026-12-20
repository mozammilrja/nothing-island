package dev.island.widgets

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle
import dev.island.model.WidgetCategory
import dev.island.model.WidgetKind

abstract class BaseIslandWidget(
    val category: WidgetCategory,
    val defaultKind: WidgetKind,
) : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) =
        WidgetUpdater.updateIds(context, category, ids)

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, newOptions: Bundle) =
        WidgetUpdater.updateIds(context, category, intArrayOf(id))

    override fun onDeleted(context: Context, appWidgetIds: IntArray) =
        WidgetUpdater.onDeleted(context, appWidgetIds)
}

// One launcher entry per category, including the independently configurable Smart Stack.
class ClockWidget : BaseIslandWidget(WidgetCategory.CLOCK, WidgetKind.CLOCK_DOT_MATRIX)
class WeatherIconWidget : BaseIslandWidget(WidgetCategory.WEATHER, WidgetKind.WEATHER_DOT_ICON)
class BatteryWidget : BaseIslandWidget(WidgetCategory.BATTERY, WidgetKind.BATTERY_RING)
class MusicWidget : BaseIslandWidget(WidgetCategory.MUSIC, WidgetKind.MUSIC_ARTWORK)
class CalendarWidget : BaseIslandWidget(WidgetCategory.CALENDAR, WidgetKind.CALENDAR_MONTH)
class StorageWidget : BaseIslandWidget(WidgetCategory.SYSTEM, WidgetKind.SYSTEM_STORAGE)
class TimerWidget : BaseIslandWidget(WidgetCategory.PRODUCTIVITY, WidgetKind.PROD_POMODORO)
class FitnessRingsWidget : BaseIslandWidget(WidgetCategory.FITNESS, WidgetKind.FITNESS_RINGS)
class IslandDashboardWidget : BaseIslandWidget(WidgetCategory.ISLAND, WidgetKind.ISLAND_DASHBOARD)
class NothingDailyWidget : BaseIslandWidget(WidgetCategory.DAILY, WidgetKind.NOTHING_DAILY)
class SmartContextWidget : BaseIslandWidget(WidgetCategory.SMART, WidgetKind.SMART_CONTEXT)
class SmartStackWidget : BaseIslandWidget(WidgetCategory.STACK, WidgetKind.SMART_STACK)

object WidgetProviderRegistry {
    val widgetCategories: List<WidgetCategory> = listOf(
        WidgetCategory.DAILY,
        WidgetCategory.STACK,
        WidgetCategory.CLOCK,
        WidgetCategory.WEATHER,
        WidgetCategory.BATTERY,
        WidgetCategory.MUSIC,
        WidgetCategory.CALENDAR,
        WidgetCategory.SYSTEM,
        WidgetCategory.PRODUCTIVITY,
        WidgetCategory.FITNESS,
        WidgetCategory.ISLAND,
        WidgetCategory.SMART,
    )

    fun providerClass(category: WidgetCategory): Class<out AppWidgetProvider> = when (category) {
        WidgetCategory.STACK -> SmartStackWidget::class.java
        WidgetCategory.CLOCK -> ClockWidget::class.java
        WidgetCategory.WEATHER -> WeatherIconWidget::class.java
        WidgetCategory.BATTERY -> BatteryWidget::class.java
        WidgetCategory.MUSIC -> MusicWidget::class.java
        WidgetCategory.CALENDAR -> CalendarWidget::class.java
        WidgetCategory.SYSTEM -> StorageWidget::class.java
        WidgetCategory.PRODUCTIVITY -> TimerWidget::class.java
        WidgetCategory.FITNESS -> FitnessRingsWidget::class.java
        WidgetCategory.ISLAND -> IslandDashboardWidget::class.java
        WidgetCategory.DAILY -> NothingDailyWidget::class.java
        WidgetCategory.SMART, WidgetCategory.ALL -> SmartContextWidget::class.java
    }

    fun providerClass(kind: WidgetKind): Class<out AppWidgetProvider> = providerClass(kind.category)

    fun defaultKind(category: WidgetCategory): WidgetKind = when (category) {
        WidgetCategory.STACK -> WidgetKind.SMART_STACK
        WidgetCategory.CLOCK -> WidgetKind.CLOCK_DOT_MATRIX
        WidgetCategory.WEATHER -> WidgetKind.WEATHER_DOT_ICON
        WidgetCategory.BATTERY -> WidgetKind.BATTERY_RING
        WidgetCategory.MUSIC -> WidgetKind.MUSIC_ARTWORK
        WidgetCategory.CALENDAR -> WidgetKind.CALENDAR_MONTH
        WidgetCategory.SYSTEM -> WidgetKind.SYSTEM_STORAGE
        WidgetCategory.PRODUCTIVITY -> WidgetKind.PROD_POMODORO
        WidgetCategory.FITNESS -> WidgetKind.FITNESS_RINGS
        WidgetCategory.ISLAND -> WidgetKind.ISLAND_DASHBOARD
        WidgetCategory.DAILY -> WidgetKind.NOTHING_DAILY
        WidgetCategory.SMART, WidgetCategory.ALL -> WidgetKind.SMART_CONTEXT
    }

    fun categoryFor(providerClassName: String?): WidgetCategory? =
        widgetCategories.firstOrNull { providerClass(it).name == providerClassName }
}

package dev.island.ui.screens

import android.app.Application
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.island.data.WidgetRepository
import dev.island.integrations.HabitProvider
import dev.island.integrations.WeatherProvider
import dev.island.model.SmartSource
import dev.island.model.SmartWidgetConfig
import dev.island.model.WidgetCollection
import dev.island.model.WidgetKind
import dev.island.model.WidgetStudioState
import dev.island.model.WidgetStyleConfig
import dev.island.widgets.WidgetProviderRegistry
import dev.island.widgets.WidgetSnapshot
import dev.island.widgets.WidgetSnapshotBuilder
import dev.island.widgets.WidgetUpdater
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class PlacedWidgetItem(val kind: WidgetKind, val appWidgetId: Int)

@HiltViewModel
class WidgetStudioViewModel @Inject constructor(
    private val app: Application,
    private val widgetRepo: WidgetRepository,
    private val weatherProvider: WeatherProvider,
    private val habitProvider: HabitProvider,
    private val snapshotBuilder: WidgetSnapshotBuilder,
) : AndroidViewModel(app) {

    val studio: StateFlow<WidgetStudioState> = widgetRepo.studio
        .stateIn(viewModelScope, SharingStarted.Eagerly, WidgetStudioState())

    private val _liveSnapshot = MutableStateFlow<WidgetSnapshot?>(null)
    val liveSnapshot: StateFlow<WidgetSnapshot?> = _liveSnapshot.asStateFlow()

    private val _placed = MutableStateFlow<List<PlacedWidgetItem>>(emptyList())
    val placed: StateFlow<List<PlacedWidgetItem>> = _placed.asStateFlow()

    private val _cityResults = MutableStateFlow<List<WeatherProvider.CityMatch>>(emptyList())
    val cityResults: StateFlow<List<WeatherProvider.CityMatch>> = _cityResults.asStateFlow()

    private val _weatherBusy = MutableStateFlow(false)
    val weatherBusy: StateFlow<Boolean> = _weatherBusy.asStateFlow()

    private val _habits = MutableStateFlow<HabitProvider.Snapshot?>(null)
    val habits: StateFlow<HabitProvider.Snapshot?> = _habits.asStateFlow()

    fun refreshLive() {
        viewModelScope.launch {
            _liveSnapshot.value = snapshotBuilder.build(sampleFitness = true, refreshWeatherIfStale = false)
            _habits.value = habitProvider.snapshot(35)
        }
        refreshPlaced()
    }

    fun refreshPlaced() {
        val manager = AppWidgetManager.getInstance(app)
        val out = mutableListOf<PlacedWidgetItem>()
        for (kind in WidgetKind.entries) {
            val ids = manager.getAppWidgetIds(ComponentName(app, WidgetProviderRegistry.providerClass(kind)))
            for (id in ids) out += PlacedWidgetItem(kind, id)
        }
        _placed.value = out
    }

    fun updateStyle(kind: WidgetKind, appWidgetId: Int? = null, transform: (WidgetStyleConfig) -> WidgetStyleConfig) {
        viewModelScope.launch {
            if (appWidgetId != null) {
                val cur = studio.value.configFor(kind, appWidgetId)
                widgetRepo.setInstanceOverride(appWidgetId, kind, transform(cur))
            } else {
                widgetRepo.updateKindConfig(kind, transform)
            }
        }
    }

    fun applyCollectionToAll(collection: WidgetCollection) {
        viewModelScope.launch {
            widgetRepo.updateStudio { it.withCollection(collection) }
        }
    }

    fun resetStyle(kind: WidgetKind, appWidgetId: Int? = null) {
        viewModelScope.launch {
            if (appWidgetId != null) {
                widgetRepo.clearInstanceOverrides(listOf(appWidgetId))
            } else {
                widgetRepo.resetKind(kind)
            }
        }
    }

    fun toggleFavorite(kind: WidgetKind) {
        viewModelScope.launch { widgetRepo.toggleFavorite(kind) }
    }

    fun toggleSmartSource(source: SmartSource) {
        viewModelScope.launch {
            val cur = studio.value.smartConfig
            val nextSet = if (source in cur.enabledSources) cur.enabledSources - source else cur.enabledSources + source
            widgetRepo.updateSmartConfig(cur.copy(enabledSources = nextSet))
            WidgetUpdater.update(app, WidgetKind.SMART_CONTEXT)
            refreshLive()
        }
    }

    fun moveSmartSource(source: SmartSource, delta: Int) {
        viewModelScope.launch {
            val cur = studio.value.smartConfig
            val list = (cur.priorityOrder + SmartSource.entries).distinct().toMutableList()
            val idx = list.indexOf(source)
            val target = idx + delta
            if (idx in list.indices && target in list.indices) {
                list.removeAt(idx)
                list.add(target, source)
                widgetRepo.updateSmartConfig(cur.copy(priorityOrder = list))
                WidgetUpdater.update(app, WidgetKind.SMART_CONTEXT)
                refreshLive()
            }
        }
    }

    fun searchCities(query: String) {
        viewModelScope.launch {
            _cityResults.value = weatherProvider.searchCities(query)
        }
    }

    fun selectCity(match: WeatherProvider.CityMatch) {
        viewModelScope.launch {
            _weatherBusy.value = true
            widgetRepo.setWeatherLocation(match.displayName, match.latitude, match.longitude, useDeviceLocation = false)
            weatherProvider.refresh(force = true)
            _cityResults.value = emptyList()
            _weatherBusy.value = false
            refreshLive()
            WidgetUpdater.updateAll(app)
        }
    }

    fun useDeviceLocation(enable: Boolean) {
        viewModelScope.launch {
            widgetRepo.updateStudio { it.copy(useDeviceLocation = enable, weatherLat = if (enable) null else it.weatherLat, weatherLon = if (enable) null else it.weatherLon) }
            if (enable) {
                _weatherBusy.value = true
                weatherProvider.refresh(force = true)
                _weatherBusy.value = false
            }
            refreshLive()
            WidgetUpdater.updateAll(app)
        }
    }

    fun refreshWeatherNow() {
        viewModelScope.launch {
            _weatherBusy.value = true
            weatherProvider.refresh(force = true)
            _weatherBusy.value = false
            refreshLive()
            WidgetUpdater.updateAll(app)
        }
    }

    fun addHabit(title: String) {
        viewModelScope.launch {
            habitProvider.addHabit(title)
            refreshLive()
            WidgetUpdater.update(app, WidgetKind.PROD_HABITS)
            WidgetUpdater.update(app, WidgetKind.FITNESS_RINGS)
        }
    }

    fun toggleHabit(id: Long) {
        viewModelScope.launch {
            habitProvider.toggleToday(id)
            refreshLive()
            WidgetUpdater.update(app, WidgetKind.PROD_HABITS)
            WidgetUpdater.update(app, WidgetKind.FITNESS_RINGS)
        }
    }

    fun deleteHabit(id: Long) {
        viewModelScope.launch {
            habitProvider.deleteHabit(id)
            refreshLive()
            WidgetUpdater.update(app, WidgetKind.PROD_HABITS)
        }
    }

    fun setStepGoal(goal: Int) {
        viewModelScope.launch {
            widgetRepo.updateStudio { it.copy(dailyStepGoal = goal.coerceIn(1000, 50_000)) }
            refreshLive()
            WidgetUpdater.updateAll(app)
        }
    }
}

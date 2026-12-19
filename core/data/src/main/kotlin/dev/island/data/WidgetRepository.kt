package dev.island.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dev.island.model.SmartWidgetConfig
import dev.island.model.WidgetKind
import dev.island.model.WidgetStudioState
import dev.island.model.WidgetStyleConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.widgetStore: DataStore<Preferences> by preferencesDataStore(name = "widget_studio")

/** Cached weather telemetry fetched from Open-Meteo (HTTPS, no API key). */
@Serializable
data class WeatherSnapshot(
    val city: String,
    val latitude: Double,
    val longitude: Double,
    val tempC: Double,
    val feelsLikeC: Double,
    val highC: Double,
    val lowC: Double,
    val weatherCode: Int,
    val isDay: Boolean,
    val hourlyTempsC: List<Double> = emptyList(),
    val hourlyCodes: List<Int> = emptyList(),
    val hourlyTimesIso: List<String> = emptyList(),
    val dailyHighsC: List<Double> = emptyList(),
    val dailyLowsC: List<Double> = emptyList(),
    val dailyCodes: List<Int> = emptyList(),
    val dailyDaysIso: List<String> = emptyList(),
    val sunriseEpochMs: Long = 0L,
    val sunsetEpochMs: Long = 0L,
    val fetchedAtWallMs: Long = 0L,
) {
    companion object {
        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        fun encode(s: WeatherSnapshot): String = json.encodeToString(s)
        fun decode(raw: String?): WeatherSnapshot? =
            if (raw.isNullOrBlank()) null else runCatching { json.decodeFromString<WeatherSnapshot>(raw) }.getOrNull()
    }
}

/** Stores Widget Studio customization, favorites, per-instance overrides, smart config, and cached weather. */
class WidgetRepository(context: Context) {
    private val store = context.applicationContext.widgetStore
    private val studioKey = stringPreferencesKey("studio_json")
    private val weatherKey = stringPreferencesKey("weather_cache_json")

    val studio: Flow<WidgetStudioState> = store.data
        .map { WidgetStudioState.decode(it[studioKey]) }
        .distinctUntilChanged()

    val weather: Flow<WeatherSnapshot?> = store.data
        .map { WeatherSnapshot.decode(it[weatherKey]) }
        .distinctUntilChanged()

    suspend fun currentStudio(): WidgetStudioState = studio.first()
    suspend fun currentWeather(): WeatherSnapshot? = weather.first()

    suspend fun updateStudio(transform: (WidgetStudioState) -> WidgetStudioState) {
        store.edit { prefs ->
            val next = transform(WidgetStudioState.decode(prefs[studioKey]))
            prefs[studioKey] = WidgetStudioState.encode(next)
        }
    }

    suspend fun updateKindConfig(kind: WidgetKind, transform: (WidgetStyleConfig) -> WidgetStyleConfig) {
        updateStudio { state ->
            val cur = state.configFor(kind)
            state.copy(configs = state.configs + (kind.name to transform(cur).normalized(kind)))
        }
    }

    suspend fun setInstanceOverride(appWidgetId: Int, kind: WidgetKind, config: WidgetStyleConfig) {
        updateStudio { state ->
            state.copy(instanceOverrides = state.instanceOverrides + (appWidgetId.toString() to config.normalized(kind)))
        }
    }

    suspend fun clearInstanceOverrides(ids: Collection<Int>) {
        if (ids.isEmpty()) return
        val keys = ids.map { it.toString() }.toSet()
        updateStudio { state -> state.copy(instanceOverrides = state.instanceOverrides - keys) }
    }

    suspend fun resetKind(kind: WidgetKind) {
        updateStudio { it.copy(configs = it.configs - kind.name) }
    }

    suspend fun toggleFavorite(kind: WidgetKind) {
        updateStudio { state ->
            val next = if (kind.name in state.favorites) state.favorites - kind.name else state.favorites + kind.name
            state.copy(favorites = next)
        }
    }

    suspend fun updateSmartConfig(config: SmartWidgetConfig) {
        updateStudio { it.copy(smartConfig = config) }
    }

    suspend fun setWeatherLocation(city: String, lat: Double?, lon: Double?, useDeviceLocation: Boolean) {
        updateStudio { it.copy(weatherCity = city, weatherLat = lat, weatherLon = lon, useDeviceLocation = useDeviceLocation) }
    }

    suspend fun saveWeather(snapshot: WeatherSnapshot) {
        store.edit { prefs -> prefs[weatherKey] = WeatherSnapshot.encode(snapshot) }
    }

    suspend fun resetAll() {
        store.edit { prefs ->
            prefs.remove(studioKey)
        }
    }
}

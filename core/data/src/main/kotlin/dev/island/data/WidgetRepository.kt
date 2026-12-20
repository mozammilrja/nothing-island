package dev.island.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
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
    val usAqi: Int? = null,
    val pm25: Double? = null,
    val pm10: Double? = null,
    val no2: Double? = null,
    val o3: Double? = null,
    val aqiFetchedAtWallMs: Long = 0L,
) {
    companion object {
        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        fun encode(s: WeatherSnapshot): String = json.encodeToString(s)
        fun decode(raw: String?): WeatherSnapshot? =
            if (raw.isNullOrBlank()) null else runCatching { json.decodeFromString<WeatherSnapshot>(raw) }.getOrNull()
    }
}

/** Stores Widget Studio customization, favorites, per-instance overrides, smart config, and cached weather. */
class WidgetRepository(private val store: DataStore<Preferences>) {
    constructor(context: Context) : this(context.applicationContext.widgetStore)

    private val studioKey = stringPreferencesKey("studio_json")
    private val weatherKey = stringPreferencesKey("weather_cache_json")
    private val locationRevisionKey = longPreferencesKey("weather_location_revision")

    /** One consistent read of the selected target and its cached forecast. */
    data class WeatherState(val studio: WidgetStudioState, val snapshot: WeatherSnapshot?, internal val revision: Long)

    val studio: Flow<WidgetStudioState> = store.data
        .map { WidgetStudioState.decode(it[studioKey]) }
        .distinctUntilChanged()

    private val weatherState = store.data.map { prefs ->
        val studio = WidgetStudioState.decode(prefs[studioKey])
        // Older installations may still have a forecast from the previous manual city.
        val snapshot = WeatherSnapshot.decode(prefs[weatherKey])?.takeIf {
            when {
                studio.weatherLat != null && studio.weatherLon != null ->
                    it.latitude == studio.weatherLat && it.longitude == studio.weatherLon
                // A legacy switch to GPS could retain the manual city and its coordinates.
                studio.useDeviceLocation -> prefs[locationRevisionKey] != null ||
                    studio.weatherCity.isBlank() || it.city != studio.weatherCity
                else -> false
            }
        }
        WeatherState(studio, snapshot, prefs[locationRevisionKey] ?: 0L)
    }
    val weather: Flow<WeatherSnapshot?> = weatherState
        .map { it.snapshot }
        .distinctUntilChanged()

    suspend fun currentStudio(): WidgetStudioState = studio.first()
    suspend fun currentWeatherState(): WeatherState = weatherState.first()
    suspend fun currentWeather(): WeatherSnapshot? = weather.first()

    suspend fun updateStudio(transform: (WidgetStudioState) -> WidgetStudioState) {
        store.edit { prefs ->
            val previous = WidgetStudioState.decode(prefs[studioKey])
            val next = transform(previous)
            if (previous.useDeviceLocation != next.useDeviceLocation ||
                previous.weatherLat != next.weatherLat || previous.weatherLon != next.weatherLon ||
                previous.weatherCity != next.weatherCity
            ) {
                prefs.remove(weatherKey)
                prefs[locationRevisionKey] = (prefs[locationRevisionKey] ?: 0L) + 1
            }
            prefs[studioKey] = WidgetStudioState.encode(next)
        }
    }

    suspend fun updateKindConfig(kind: WidgetKind, transform: (WidgetStyleConfig) -> WidgetStyleConfig) {
        updateStudio { it.withKindConfig(kind, transform) }
    }

    suspend fun setInstanceOverride(appWidgetId: Int, kind: WidgetKind, config: WidgetStyleConfig) {
        updateStudio { state ->
            val tagged = config.copy(kindName = kind.name).normalized(kind)
            state.copy(instanceOverrides = state.instanceOverrides + (appWidgetId.toString() to tagged))
        }
    }

    suspend fun clearInstanceOverrides(ids: Collection<Int>) {
        if (ids.isEmpty()) return
        val keys = ids.map { it.toString() }.toSet()
        updateStudio { state -> state.copy(instanceOverrides = state.instanceOverrides - keys) }
    }

    suspend fun resetKind(kind: WidgetKind) {
        updateStudio { it.withoutKindConfig(kind) }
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
        updateStudio {
            if (useDeviceLocation) it.copy(weatherCity = "", weatherLat = null, weatherLon = null, useDeviceLocation = true)
            else it.copy(weatherCity = city, weatherLat = lat, weatherLon = lon, useDeviceLocation = false)
        }
    }

    /** Ignore late network responses, even if the user switched away and back while a request was running. */
    suspend fun saveWeather(snapshot: WeatherSnapshot, requested: WeatherState): Boolean {
        val saved = store.edit { prefs ->
            if ((prefs[locationRevisionKey] ?: 0L) == requested.revision) {
                prefs[locationRevisionKey] = requested.revision
                prefs[weatherKey] = WeatherSnapshot.encode(snapshot)
            }
        }
        return (saved[locationRevisionKey] ?: 0L) == requested.revision
    }

    suspend fun resetAll() {
        store.edit { prefs ->
            prefs.remove(studioKey)
            prefs.remove(weatherKey)
            prefs[locationRevisionKey] = (prefs[locationRevisionKey] ?: 0L) + 1
        }
    }
}

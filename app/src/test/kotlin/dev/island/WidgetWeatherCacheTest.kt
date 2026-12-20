package dev.island

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import dev.island.data.WeatherSnapshot
import dev.island.data.WidgetRepository
import dev.island.model.WidgetStudioState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetWeatherCacheTest {
    private val store = object : DataStore<Preferences> {
        override val data = MutableStateFlow(emptyPreferences())
        override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
            transform(data.value).also { data.value = it }
    }
    private val repo = WidgetRepository(store)
    private val forecast = WeatherSnapshot(
        city = "London", latitude = 51.5, longitude = -0.1, tempC = 12.0, feelsLikeC = 10.0,
        highC = 13.0, lowC = 7.0, weatherCode = 2, isDay = true, usAqi = 36,
    )

    @Test fun sameCityAndStyleChangesKeepOfflineWeatherAndAirQuality() = runTest {
        repo.setWeatherLocation("London", 51.5, -0.1, false)
        val request = repo.currentWeatherState()
        repo.updateStudio { it.copy(dailyStepGoal = 9_000) }
        assertTrue(repo.saveWeather(forecast, request))
        repo.setWeatherLocation("London", 51.5, -0.1, false)
        assertEquals(forecast, repo.currentWeather())
    }

    @Test fun switchingCitiesRejectsAnOldResponseEvenAfterSwitchingBack() = runTest {
        repo.setWeatherLocation("London", 51.5, -0.1, false)
        val request = repo.currentWeatherState()
        assertTrue(repo.saveWeather(forecast, request))
        repo.setWeatherLocation("Paris", 48.9, 2.4, false)
        assertNull(repo.currentWeather())
        assertFalse(repo.saveWeather(forecast, request))
        repo.setWeatherLocation("London", 51.5, -0.1, false)
        assertFalse(repo.saveWeather(forecast, request))
        assertNull(repo.currentWeather())
    }

    @Test fun deviceAndManualCoordinatesAreNeverReusedAcrossModes() = runTest {
        val device = repo.currentWeatherState()
        assertTrue(repo.saveWeather(forecast, device))
        repo.setWeatherLocation("London", 51.5, -0.1, false)
        assertNull(repo.currentWeather())
        val manual = repo.currentWeatherState()
        assertTrue(repo.saveWeather(forecast, manual))
        repo.setWeatherLocation("", null, null, true)
        assertNull(repo.currentWeather())
        assertFalse(repo.saveWeather(forecast, manual))
        assertFalse(repo.saveWeather(forecast, device))
    }

    @Test fun legacyDeviceModeIgnoresThePriorManualCityUntilFreshlyResolved() = runTest {
        store.edit {
            it[stringPreferencesKey("studio_json")] = WidgetStudioState.encode(
                WidgetStudioState(weatherCity = "London", useDeviceLocation = true),
            )
            it[stringPreferencesKey("weather_cache_json")] = WeatherSnapshot.encode(forecast)
        }
        assertNull(repo.currentWeather())
        repo.setWeatherLocation("", null, null, true)
        assertNull(repo.currentWeather())
        val request = repo.currentWeatherState()
        assertTrue(repo.saveWeather(forecast, request))
        assertEquals(forecast, repo.currentWeather())
        repo.resetAll()
        assertNull(repo.currentWeather())
        assertFalse(repo.saveWeather(forecast, request))
    }
}

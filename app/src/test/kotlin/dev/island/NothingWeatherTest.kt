package dev.island

import dev.island.data.WeatherSnapshot
import dev.island.integrations.WeatherProvider
import dev.island.model.DailyTempUnit
import dev.island.widgets.NothingWeatherReading
import dev.island.widgets.current
import org.junit.Assert.*
import org.junit.Test

class NothingWeatherTest {
    private val network = WeatherProvider.Status.Ready(
        WeatherSnapshot(
            city = "Gurugram, Haryana, India", latitude = 28.46, longitude = 77.03,
            tempC = 18.7, lowC = 9.6, highC = 20.9, feelsLikeC = 19.8, weatherCode = 3,
            isDay = true, fetchedAtWallMs = 500L, usAqi = 112, hourlyTempsC = listOf(19.2),
        ),
        stale = true,
    )

    private fun read(
        city: String = "Gurugram", temp: String = "15˚C", low: String = "10˚", high: String = "21˚",
        condition: String = "Hazy sunshine",
    ) = NothingWeatherReading.parse(city, temp, low, high, condition, wallMs = 800, elapsedMs = 100)

    @Test fun visibleHeaderTakesPrecedenceWithoutChangingNetworkCache() {
        val current = network.current(read(" gurugram "), 101)
        assertTrue(current.fromNothing)
        assertEquals(15.0, current.tempC, 0.01)
        assertEquals(10.0, current.lowC, 0.01)
        assertEquals(21.0, current.highC, 0.01)
        assertEquals("Hazy sunshine", current.condition)
        assertNull(current.feelsLikeC)
        assertFalse(current.stale)
        assertEquals(800L, current.updatedAtMs)
        assertEquals(18.7, network.snapshot.tempC, 0.01)
        assertEquals(112, network.snapshot.usAqi)
        assertEquals(listOf(19.2), network.snapshot.hourlyTempsC)
    }

    @Test fun noReadingWrongCityAndExpiredReadingReturnOriginalSource() {
        val original = network.current(null, 100)
        assertTrue(original.stale)
        assertFalse(original.fromNothing)
        assertEquals("Overcast", original.condition)
        assertEquals(original, network.current(read("Delhi"), 110))
        assertEquals(original, network.current(read("Gurugram West"), 110))
        assertEquals(original, network.current(read(), 99))
        val expiry = 100 + NothingWeatherReading.LIFETIME_MS
        assertTrue(network.current(read(), expiry - 1).fromNothing)
        assertEquals(original, network.current(read(), expiry))
    }

    @Test fun parsesBothUnitsAndUnlabeledLimits() {
        val f = read(temp = "59 °F", low = "50°", high = "70°")!!
        assertEquals(15, DailyTempUnit.CELSIUS.degrees(f.tempC))
        assertEquals(59, DailyTempUnit.FAHRENHEIT.degrees(f.tempC))
        assertEquals(10, DailyTempUnit.CELSIUS.degrees(f.lowC))
        assertEquals(70, DailyTempUnit.FAHRENHEIT.degrees(f.highC))
        val cold = read(temp = "−5,5°C", low = "−10°", high = "−1°")!!
        assertEquals(-5.5, cold.tempC, 0.01)
    }

    @Test fun rejectsIncompleteOrAmbiguousWeather() {
        assertNull(read(temp = "15°"))
        assertNull(read(temp = "--˚C"))
        assertNull(read(temp = "195°C"))
        assertNull(read(temp = "Now 15˚C"))
        assertNull(read(low = "10˚F"))
        assertNull(read(low = "40˚"))
        assertNull(read(city = " "))
        assertNull(read(condition = ""))
    }
}

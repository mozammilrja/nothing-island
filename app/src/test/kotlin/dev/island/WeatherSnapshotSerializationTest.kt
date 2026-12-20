package dev.island

import dev.island.data.WeatherSnapshot
import dev.island.fitness.data.FitnessBackupPayload
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class WeatherSnapshotSerializationTest {

    @Test
    fun weatherSnapshotRoundTripPreservesTelemetryAndAqi() {
        val sample = WeatherSnapshot(
            city = "Gurugram",
            latitude = 28.4595,
            longitude = 77.0266,
            tempC = 19.4,
            feelsLikeC = 18.8,
            highC = 22.0,
            lowC = 11.0,
            weatherCode = 2,
            isDay = true,
            hourlyTempsC = listOf(19.4, 20.1, 21.0),
            hourlyCodes = listOf(2, 1, 0),
            hourlyTimesIso = listOf("2026-12-20T11:00", "2026-12-20T12:00", "2026-12-20T13:00"),
            dailyHighsC = listOf(22.0, 23.0),
            dailyLowsC = listOf(11.0, 12.0),
            dailyCodes = listOf(2, 0),
            dailyDaysIso = listOf("2026-12-20", "2026-12-21"),
            sunriseEpochMs = 1766194200000L,
            sunsetEpochMs = 1766231400000L,
            fetchedAtWallMs = 1766209200000L,
            usAqi = 172,
            pm25 = 98.4,
            pm10 = 165.0,
            no2 = 42.1,
            o3 = 31.2,
            aqiFetchedAtWallMs = 1766209205000L,
        )

        val encoded = WeatherSnapshot.encode(sample)
        val decoded = WeatherSnapshot.decode(encoded)

        assertNotNull(decoded)
        assertEquals(sample, decoded)
    }

    @Test
    fun fitnessBackupPayloadSerializesCleanly() {
        val payload = FitnessBackupPayload(
            profileName = "Runner",
            heightCm = 176f,
            weightKg = 72f,
            targetWeightKg = 70f,
            moveGoalKcal = 500,
            exerciseGoalMin = 30,
            stepsGoal = 10_000,
            waterGoalMl = 2500,
            sleepGoalMin = 480,
            calorieGoalKcal = 2200,
        )

        val json = Json { encodeDefaults = true }
        val raw = json.encodeToString(payload)
        val parsed = json.decodeFromString<FitnessBackupPayload>(raw)

        assertEquals(payload, parsed)
    }
}

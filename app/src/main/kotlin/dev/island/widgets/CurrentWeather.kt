package dev.island.widgets

import dev.island.integrations.WeatherProvider

/** Visible values from one Nothing Weather header. Never persisted in the network weather cache. */
data class NothingWeatherReading(
    val city: String,
    val tempC: Double,
    val lowC: Double,
    val highC: Double,
    val condition: String,
    val seenAtMs: Long,
    val seenAtElapsedMs: Long,
) {
    fun appliesTo(location: String, elapsedMs: Long): Boolean =
        elapsedMs - seenAtElapsedMs in 0L until LIFETIME_MS &&
            city.equals(location.substringBefore(',').trim(), ignoreCase = true)

    companion object {
        const val LIFETIME_MS = 60 * 60_000L
        private val degrees = Regex("""([+-]?\d{1,3}(?:[.,]\d)?)\s*[˚°º]\s*([CF]?)""", RegexOption.IGNORE_CASE)

        /** Accept the unit on the large temperature, then apply it to both unlabeled limits. */
        fun parse(
            title: String, temperature: String, low: String, high: String, phrase: String,
            wallMs: Long, elapsedMs: Long,
        ): NothingWeatherReading? {
            val city = title.trim()
            val condition = phrase.trim()
            if (city.length !in 1..100 || condition.length !in 1..100) return null
            fun parts(raw: String) = degrees.matchEntire(raw.trim().replace('−', '-'))?.groupValues
            val unit = parts(temperature)?.get(2)?.uppercase()?.ifBlank { null } ?: return null
            fun celsius(raw: String): Double? {
                val fields = parts(raw) ?: return null
                if (fields[2].isNotEmpty() && !fields[2].equals(unit, ignoreCase = true)) return null
                val value = fields[1].replace(',', '.').toDoubleOrNull() ?: return null
                val result = if (unit == "F") (value - 32.0) * 5.0 / 9.0 else value
                return result.takeIf { it in -100.0..70.0 }
            }
            val tempC = celsius(temperature) ?: return null
            val lowC = celsius(low) ?: return null
            val highC = celsius(high) ?: return null
            if (lowC > highC) return null
            return NothingWeatherReading(city, tempC, lowC, highC, condition, wallMs, elapsedMs)
        }
    }
}

/** The same current conditions for every widget and Weather details. Forecast and AQI stay separate. */
internal data class CurrentWeather(
    val tempC: Double, val highC: Double, val lowC: Double, val feelsLikeC: Double?,
    val condition: String, val iconCode: Int, val isDay: Boolean,
    val fromNothing: Boolean, val updatedAtMs: Long, val stale: Boolean,
)

internal fun WeatherProvider.Status.Ready.current(
    reading: NothingWeatherReading?,
    elapsedMs: Long,
): CurrentWeather {
    val w = snapshot
    if (reading == null || !reading.appliesTo(w.city, elapsedMs)) {
        return CurrentWeather(w.tempC, w.highC, w.lowC, w.feelsLikeC, WeatherProvider.conditionLabel(w.weatherCode),
            w.weatherCode, w.isDay, false, w.fetchedAtWallMs, stale)
    }
    // Only the icon needs an approximation. Preserve the displayed phrase in its original language.
    val phrase = reading.condition.lowercase()
    val code = when {
        "thunder" in phrase || "storm" in phrase -> 95
        "snow" in phrase || "flurr" in phrase || "sleet" in phrase -> 71
        "rain" in phrase || "shower" in phrase || "drizzle" in phrase -> 61
        "fog" in phrase || "mist" in phrase -> 45
        "partly" in phrase || "mostly" in phrase || "hazy" in phrase -> 2
        "cloud" in phrase || "overcast" in phrase -> 3
        "clear" in phrase || "sun" in phrase -> 0
        else -> w.weatherCode
    }
    val day = when {
        "moon" in phrase -> false
        "sun" in phrase -> true
        else -> w.isDay
    }
    return CurrentWeather(reading.tempC, reading.highC, reading.lowC, null, reading.condition,
        code, day, true, reading.seenAtMs, false)
}

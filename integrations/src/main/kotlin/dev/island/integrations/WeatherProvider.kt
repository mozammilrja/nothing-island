package dev.island.integrations

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.island.data.WeatherSnapshot
import dev.island.data.WidgetRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/** Real weather data provider powered by Open-Meteo (HTTPS, no API key) with DataStore caching and deduplication. */
@Singleton
class WeatherProvider @Inject constructor(
    @ApplicationContext private val context: Context,
    private val widgetRepo: WidgetRepository,
) {
    sealed interface Status {
        data class Ready(val snapshot: WeatherSnapshot, val stale: Boolean) : Status
        data object NeedsLocation : Status
        data object PermissionDenied : Status
        data object Offline : Status
    }

    data class CityMatch(val name: String, val country: String, val admin: String, val latitude: Double, val longitude: Double) {
        val displayName: String get() = listOf(name, admin, country).filter { it.isNotBlank() }.distinct().joinToString(", ")
    }

    private val mutex = Mutex()

    fun hasLocationPermission(): Boolean =
        context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    suspend fun currentStatus(refreshIfStale: Boolean = false): Status {
        val studio = widgetRepo.currentStudio()
        val cached = widgetRepo.currentWeather()
        val now = System.currentTimeMillis()
        val stale = cached == null || (now - cached.fetchedAtWallMs) > STALE_MS

        if (refreshIfStale && stale) {
            val fresh = refresh(force = false)
            if (fresh != null) return Status.Ready(fresh, stale = false)
        }
        val latest = widgetRepo.currentWeather()
        if (latest != null) return Status.Ready(latest, stale = (now - latest.fetchedAtWallMs) > STALE_MS)

        if (studio.weatherLat != null && studio.weatherLon != null) return Status.Offline
        if (studio.useDeviceLocation && !hasLocationPermission()) return Status.PermissionDenied
        return Status.NeedsLocation
    }

    suspend fun refresh(force: Boolean = true): WeatherSnapshot? = mutex.withLock {
        val studio = widgetRepo.currentStudio()
        val cached = widgetRepo.currentWeather()
        val now = System.currentTimeMillis()
        if (!force && cached != null && (now - cached.fetchedAtWallMs) < THROTTLE_MS) {
            return@withLock cached
        }
        val target = resolveCoordinates(studio.weatherCity, studio.weatherLat, studio.weatherLon, studio.useDeviceLocation)
            ?: return@withLock null
        val fetched = withContext(Dispatchers.IO) { fetchOpenMeteo(target.first, target.second, target.third) }
            ?: return@withLock null
        widgetRepo.saveWeather(fetched)
        fetched
    }

    suspend fun searchCities(query: String): List<CityMatch> = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.length < 2) return@withContext emptyList()
        runCatching {
            val enc = URLEncoder.encode(q, "UTF-8")
            val url = "https://geocoding-api.open-meteo.com/v1/search?name=$enc&count=6&language=en&format=json"
            val body = httpGet(url) ?: return@withContext emptyList()
            val arr = JSONObject(body).optJSONArray("results") ?: return@withContext emptyList()
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        CityMatch(
                            name = o.optString("name"),
                            country = o.optString("country"),
                            admin = o.optString("admin1"),
                            latitude = o.optDouble("latitude"),
                            longitude = o.optDouble("longitude"),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    @SuppressLint("MissingPermission")
    private suspend fun resolveCoordinates(
        savedCity: String,
        savedLat: Double?,
        savedLon: Double?,
        useDeviceLocation: Boolean,
    ): Triple<String, Double, Double>? {
        if (savedLat != null && savedLon != null) {
            return Triple(savedCity.ifBlank { "Selected city" }, savedLat, savedLon)
        }
        if (!useDeviceLocation || !hasLocationPermission()) return null
        val lm = context.getSystemService(LocationManager::class.java) ?: return null
        val loc: Location = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER, LocationManager.GPS_PROVIDER)
            .firstNotNullOfOrNull { p -> runCatching { lm.getLastKnownLocation(p) }.getOrNull() }
            ?: return null
        val city = withContext(Dispatchers.IO) {
            runCatching {
                @Suppress("DEPRECATION")
                Geocoder(context).getFromLocation(loc.latitude, loc.longitude, 1)?.firstOrNull()
                    ?.let { it.locality ?: it.subAdminArea ?: it.adminArea }
            }.getOrNull()
        } ?: "Current location"
        return Triple(city, loc.latitude, loc.longitude)
    }

    private fun fetchOpenMeteo(city: String, lat: Double, lon: Double): WeatherSnapshot? = runCatching {
        val url = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
            "&current=temperature_2m,apparent_temperature,is_day,weather_code" +
            "&hourly=temperature_2m,weather_code&forecast_hours=12" +
            "&daily=weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset&forecast_days=5" +
            "&timezone=auto"
        val body = httpGet(url) ?: return null
        val root = JSONObject(body)
        val cur = root.getJSONObject("current")
        val hourly = root.getJSONObject("hourly")
        val daily = root.getJSONObject("daily")
        val zoneId = runCatching { ZoneId.of(root.optString("timezone")) }.getOrDefault(ZoneId.systemDefault())

        val hTemps = hourly.getJSONArray("temperature_2m").let { a -> List(a.length()) { a.getDouble(it) } }
        val hCodes = hourly.getJSONArray("weather_code").let { a -> List(a.length()) { a.getInt(it) } }
        val hTimes = hourly.getJSONArray("time").let { a -> List(a.length()) { a.getString(it) } }

        val dHighs = daily.getJSONArray("temperature_2m_max").let { a -> List(a.length()) { a.getDouble(it) } }
        val dLows = daily.getJSONArray("temperature_2m_min").let { a -> List(a.length()) { a.getDouble(it) } }
        val dCodes = daily.getJSONArray("weather_code").let { a -> List(a.length()) { a.getInt(it) } }
        val dDays = daily.getJSONArray("time").let { a -> List(a.length()) { a.getString(it) } }
        val sunriseIso = daily.optJSONArray("sunrise")?.optString(0).orEmpty()
        val sunsetIso = daily.optJSONArray("sunset")?.optString(0).orEmpty()

        WeatherSnapshot(
            city = city,
            latitude = lat,
            longitude = lon,
            tempC = cur.getDouble("temperature_2m"),
            feelsLikeC = cur.optDouble("apparent_temperature", cur.getDouble("temperature_2m")),
            highC = dHighs.firstOrNull() ?: cur.getDouble("temperature_2m"),
            lowC = dLows.firstOrNull() ?: cur.getDouble("temperature_2m"),
            weatherCode = cur.getInt("weather_code"),
            isDay = cur.optInt("is_day", 1) == 1,
            hourlyTempsC = hTemps,
            hourlyCodes = hCodes,
            hourlyTimesIso = hTimes,
            dailyHighsC = dHighs,
            dailyLowsC = dLows,
            dailyCodes = dCodes,
            dailyDaysIso = dDays,
            sunriseEpochMs = parseLocalIso(sunriseIso, zoneId),
            sunsetEpochMs = parseLocalIso(sunsetIso, zoneId),
            fetchedAtWallMs = System.currentTimeMillis(),
        )
    }.getOrNull()

    private fun parseLocalIso(iso: String, zone: ZoneId): Long = runCatching {
        if (iso.isBlank()) return 0L
        LocalDateTime.parse(iso).atZone(zone).toInstant().toEpochMilli()
    }.getOrDefault(0L)

    private fun httpGet(url: String): String? {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 6_000
            readTimeout = 6_000
            requestMethod = "GET"
        }
        return try {
            if (conn.responseCode !in 200..299) null
            else conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        private const val THROTTLE_MS = 20 * 60_000L
        private const val STALE_MS = 60 * 60_000L

        fun conditionLabel(code: Int): String = when (code) {
            0 -> "Clear"
            1, 2 -> "Partly cloudy"
            3 -> "Overcast"
            45, 48 -> "Fog"
            51, 53, 55, 56, 57 -> "Drizzle"
            61, 63, 65, 66, 67, 80, 81, 82 -> "Rain"
            71, 73, 75, 77, 85, 86 -> "Snow"
            95, 96, 99 -> "Storm"
            else -> "Cloudy"
        }
    }
}

package dev.island.integrations

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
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
        var state = widgetRepo.currentWeatherState()
        val cached = state.snapshot
        if (refreshIfStale && (cached == null || cached.isStale() || cached.aqiFetchedAtWallMs == 0L)) {
            refresh(force = false)
            state = widgetRepo.currentWeatherState()
        }
        state.snapshot?.let { return Status.Ready(it, stale = it.isStale()) }

        val studio = state.studio
        if (studio.weatherLat != null && studio.weatherLon != null) return Status.Offline
        if (studio.useDeviceLocation && !hasLocationPermission()) return Status.PermissionDenied
        return Status.NeedsLocation
    }

    private fun WeatherSnapshot.isStale() = System.currentTimeMillis() - fetchedAtWallMs !in 0L..STALE_MS

    suspend fun refresh(force: Boolean = true): WeatherSnapshot? = mutex.withLock {
        val state = widgetRepo.currentWeatherState()
        val studio = state.studio
        val cached = state.snapshot
        val now = System.currentTimeMillis()
        if (!force && cached != null && (now - cached.fetchedAtWallMs) in 0L until THROTTLE_MS && cached.aqiFetchedAtWallMs > 0L) {
            return@withLock cached
        }
        val target = resolveCoordinates(studio.weatherCity, studio.weatherLat, studio.weatherLon, studio.useDeviceLocation, cached)
            ?: return@withLock null
        val fetched = withContext(Dispatchers.IO) { fetchOpenMeteo(target.first, target.second, target.third) }
            ?: return@withLock null
        val aqi = withContext(Dispatchers.IO) { fetchAirQuality(target.second, target.third) }
        val combined = if (aqi != null) {
            fetched.copy(
                usAqi = aqi.usAqi,
                pm25 = aqi.pm25,
                pm10 = aqi.pm10,
                no2 = aqi.no2,
                o3 = aqi.o3,
                aqiFetchedAtWallMs = aqi.fetchedAtWallMs,
            )
        } else fetched
        combined.takeIf { widgetRepo.saveWeather(it, state) }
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
        cached: WeatherSnapshot? = null,
    ): Triple<String, Double, Double>? {
        if (savedLat != null && savedLon != null) {
            return Triple(savedCity.ifBlank { "Selected city" }, savedLat, savedLon)
        }
        if (!useDeviceLocation || !hasLocationPermission()) return null
        val lm = context.getSystemService(LocationManager::class.java)
        val providers = buildList {
            if (Build.VERSION.SDK_INT >= 31) add(LocationManager.FUSED_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
            add(LocationManager.PASSIVE_PROVIDER)
            add(LocationManager.GPS_PROVIDER)
        }
        val loc: Location? = lm?.let { mgr ->
            providers.firstNotNullOfOrNull { p -> runCatching { mgr.getLastKnownLocation(p) }.getOrNull() }
        }
        if (loc == null) {
            // Android 12+ denies background LocationManager noteOp without ACCESS_BACKGROUND_LOCATION;
            // reuse coordinates previously resolved while foregrounded so background widget syncs keep working.
            return cached?.let { Triple(it.city.ifBlank { "Current location" }, it.latitude, it.longitude) }
        }
        val city = withContext(Dispatchers.IO) {
            runCatching {
                @Suppress("DEPRECATION")
                Geocoder(context).getFromLocation(loc.latitude, loc.longitude, 1)?.firstOrNull()
                    ?.let { it.locality ?: it.subAdminArea ?: it.adminArea }
            }.getOrNull()
        } ?: cached?.takeIf { it.latitude == loc.latitude && it.longitude == loc.longitude }
            ?.city?.takeIf { it.isNotBlank() } ?: "Current location"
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

    private data class AirQualitySample(
        val usAqi: Int?,
        val pm25: Double?,
        val pm10: Double?,
        val no2: Double?,
        val o3: Double?,
        val fetchedAtWallMs: Long,
    )

    private fun fetchAirQuality(lat: Double, lon: Double): AirQualitySample? = runCatching {
        val url = "https://air-quality-api.open-meteo.com/v1/air-quality?latitude=$lat&longitude=$lon" +
            "&current=us_aqi,pm2_5,pm10,nitrogen_dioxide,ozone&timezone=auto"
        val body = httpGet(url) ?: return null
        val cur = JSONObject(body).getJSONObject("current")
        fun optNum(key: String): Double? = if (cur.has(key) && !cur.isNull(key)) cur.optDouble(key) else null
        val usAqi = if (cur.has("us_aqi") && !cur.isNull("us_aqi")) cur.optInt("us_aqi") else null
        AirQualitySample(
            usAqi = usAqi,
            pm25 = optNum("pm2_5"),
            pm10 = optNum("pm10"),
            no2 = optNum("nitrogen_dioxide"),
            o3 = optNum("ozone"),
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

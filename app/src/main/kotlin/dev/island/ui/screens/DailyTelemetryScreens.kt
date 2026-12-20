package dev.island.ui.screens

import android.Manifest
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.island.NothingWeatherService
import dev.island.SystemStatus
import dev.island.openSettings
import dev.island.widgets.current
import dev.island.designsystem.IslandScreen
import dev.island.designsystem.RowCard
import dev.island.designsystem.section
import dev.island.integrations.WeatherProvider
import dev.island.model.AirQualityStandard
import dev.island.model.AqiEvaluator
import dev.island.model.DailyTempUnit
import java.util.Date
import kotlin.math.roundToInt

/**
 * Weather details destination opened from tapping Weather on the Nothing Daily widget.
 */
@Composable
fun DailyWeatherDetailScreen(
    onBack: () -> Unit,
    studioVm: WidgetStudioViewModel = hiltViewModel(),
) {
    val studio by studioVm.studio.collectAsStateWithLifecycle()
    val liveSnap by studioVm.liveSnapshot.collectAsStateWithLifecycle()
    val busy by studioVm.weatherBusy.collectAsStateWithLifecycle()
    val cityResults by studioVm.cityResults.collectAsStateWithLifecycle()
    var search by remember { mutableStateOf("") }

    LaunchedEffect(Unit) { studioVm.refreshLive() }
    val locLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) studioVm.useDeviceLocation(true)
    }

    val daily = studio.nothingDaily.normalized()
    val status = liveSnap?.weather ?: WeatherProvider.Status.NeedsLocation

    IslandScreen(
        title = "Weather",
        onBack = onBack,
        actions = {
            IconButton(onClick = { studioVm.refreshWeatherNow() }, enabled = !busy) {
                Icon(Icons.Default.Refresh, contentDescription = "Refresh weather")
            }
        },
    ) {
        item {
            Spacer(Modifier.height(6.dp))
            RowCard {
                when (status) {
                    is WeatherProvider.Status.Ready -> {
                        val w = status.snapshot
                        val now = status.current(liveSnap?.nothingWeather, liveSnap?.nowElapsedMs ?: 0L)
                        val temp = daily.tempUnit.degrees(now.tempC)
                        val feels = now.feelsLikeC?.let { " · Feels ${daily.tempUnit.degrees(it)}°" }.orEmpty()
                        val hi = daily.tempUnit.degrees(now.highC)
                        val lo = daily.tempUnit.degrees(now.lowC)
                        val source = if (now.fromNothing) "Nothing Weather" else "Open-Meteo"
                        val time = weatherTime(now.updatedAtMs, showDate = now.stale)
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Default.LocationOn, null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(16.dp))
                                    Text(w.city.ifBlank { "Current Location" }, style = MaterialTheme.typography.titleMedium)
                                }
                                Text(
                                    if (now.stale) "Cached · $time" else time,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (now.stale) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                                Text(
                                    "$temp${daily.tempUnit.symbol}",
                                    fontSize = 44.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                                Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                                    Text(now.condition, style = MaterialTheme.typography.titleSmall)
                                    Text("H $hi° · L $lo°$feels", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Text(source, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    WeatherProvider.Status.PermissionDenied -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Location permission off", style = MaterialTheme.typography.titleMedium)
                        Text("Grant location permission or select a manual city below.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        StudioActionButton("Allow location", onClick = { locLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION) }, primary = true)
                    }
                    WeatherProvider.Status.Offline -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Weather offline", style = MaterialTheme.typography.titleMedium)
                        Text("Connect to the internet and tap refresh to update weather & AQI.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        StudioActionButton("Retry sync", onClick = { studioVm.refreshWeatherNow() }, primary = true)
                    }
                    WeatherProvider.Status.NeedsLocation -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("No weather location set", style = MaterialTheme.typography.titleMedium)
                        Text("Enable automatic GPS location or choose a city manually.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        StudioActionButton("Use device location", onClick = { locLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION) }, primary = true)
                    }
                }
            }
        }

        item { WeatherSyncCard() }

        if (status is WeatherProvider.Status.Ready && status.snapshot.dailyDaysIso.isNotEmpty()) {
            section("5-day forecast · Open-Meteo")
            item {
                val w = status.snapshot
                RowCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        w.dailyDaysIso.forEachIndexed { i, dayIso ->
                            val hi = AqiEvaluator.convertTemp(w.dailyHighsC.getOrElse(i) { w.highC }, daily.tempUnit)
                            val lo = AqiEvaluator.convertTemp(w.dailyLowsC.getOrElse(i) { w.lowC }, daily.tempUnit)
                            val cond = WeatherProvider.conditionLabel(w.dailyCodes.getOrElse(i) { w.weatherCode })
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(if (i == 0) "Today ($dayIso)" else dayIso, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1.2f))
                                Text(cond, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                                Text("$hi° / $lo°", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }
        }

        section("Units & location")
        item {
            RowCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Temperature Unit", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    ChipRow(
                        items = DailyTempUnit.entries.map { it to "${it.label} (${it.symbol})" },
                        selected = daily.tempUnit,
                        onSelect = { unit -> studioVm.updateNothingDaily { it.copy(tempUnit = unit) } },
                    )
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it; studioVm.searchCities(it) },
                        label = { Text("Search city") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.background,
                            unfocusedContainerColor = MaterialTheme.colorScheme.background,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    cityResults.forEach { match ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .clickable { studioVm.selectCity(match); search = "" }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                        ) {
                            Text(match.displayName, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }
}

/** Show the opt-in and a direct link to its own Android settings, separate from the island overlay. */
@Composable
internal fun WeatherSyncCard() {
    val context = LocalContext.current
    val launch = remember(context) {
        context.packageManager.getLaunchIntentForPackage(NothingWeatherService.WEATHER_PACKAGE)
    } ?: return
    val enabled by NothingWeatherService.enabled.collectAsStateWithLifecycle()
    val reading by NothingWeatherService.reading.collectAsStateWithLifecycle()
    RowCard {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Nothing Weather sync", style = MaterialTheme.typography.titleMedium)
            val detail = when {
                !enabled -> "With your permission, the accessibility service reads only the visible city, temperature, high, low and condition in Nothing Weather. The reading stays in memory for one hour. Open-Meteo is used otherwise."
                reading == null -> "Open Nothing Weather and view the same city to sync its current conditions for one hour."
                else -> "Last seen in ${reading?.city}. Only widgets set to the same city use this reading. After one hour they return to Open-Meteo."
            }
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (enabled) {
                    StudioActionButton("Open weather", { runCatching { context.startActivity(launch) } }, primary = true)
                }
                StudioActionButton(
                    if (enabled) "Manage" else "Set up sync",
                    {
                        context.openSettings(
                            SystemStatus.accessibilityDetails(context, NothingWeatherService::class.java),
                            SystemStatus.accessibilitySettings(),
                        )
                    },
                    primary = !enabled,
                )
            }
        }
    }
}

/** Air quality details opened from Nothing Daily. */
@Composable
fun DailyAqiDetailScreen(
    onBack: () -> Unit,
    studioVm: WidgetStudioViewModel = hiltViewModel(),
) {
    val studio by studioVm.studio.collectAsStateWithLifecycle()
    val liveSnap by studioVm.liveSnapshot.collectAsStateWithLifecycle()
    val busy by studioVm.weatherBusy.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { studioVm.refreshLive() }

    val daily = studio.nothingDaily.normalized()
    val status = liveSnap?.weather ?: WeatherProvider.Status.NeedsLocation
    val w = (status as? WeatherProvider.Status.Ready)?.snapshot
    val reading = w?.takeIf { it.aqiFetchedAtWallMs > 0L || it.usAqi != null || it.pm25 != null }?.let {
        AqiEvaluator.evaluate(daily.aqiStandard, it.usAqi, it.pm25, it.pm10, it.no2, it.o3)
    }

    IslandScreen(
        title = "Air Quality",
        onBack = onBack,
        actions = {
            IconButton(onClick = { studioVm.refreshWeatherNow() }, enabled = !busy) {
                Icon(Icons.Default.Refresh, contentDescription = "Refresh AQI")
            }
        },
    ) {
        item {
            Spacer(Modifier.height(6.dp))
            RowCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(w?.city?.ifBlank { "Current Location" } ?: "Air Quality Monitor", style = MaterialTheme.typography.titleMedium)
                        Text(
                            daily.aqiStandard.shortLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }
                    if (reading != null && w != null) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                            Text(
                                "${reading.value} AQI",
                                fontSize = 42.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (reading.isWarning) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onBackground,
                            )
                            Column(horizontalAlignment = Alignment.End) {
                                Text(reading.category, style = MaterialTheme.typography.titleSmall, color = if (reading.isWarning) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onBackground)
                                Text(
                                    "${reading.severityGlyph} · ${weatherTime(w.aqiFetchedAtWallMs.takeIf { it > 0L } ?: w.fetchedAtWallMs)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    } else {
                        Text("AQI Data Unavailable", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Ensure location is set and internet access is enabled, then tap refresh to pull live Open-Meteo air quality metrics.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        section("AQI standard")
        item {
            RowCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChipRow(
                        items = AirQualityStandard.entries.map { it to it.label },
                        selected = daily.aqiStandard,
                        onSelect = { std -> studioVm.updateNothingDaily { it.copy(aqiStandard = std) } },
                    )
                    Text(
                        if (daily.aqiStandard == AirQualityStandard.INDIA_NAQI) {
                            "India NAQI computes CPCB sub-indices from PM2.5, PM10, NO2 & O3 (0–500)."
                        } else {
                            "US AQI follows US EPA breakpoints across PM2.5 & ozone concentration."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (w != null && (w.pm25 != null || w.pm10 != null || w.no2 != null || w.o3 != null)) {
            section("Particulates & gases")
            item {
                RowCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        PollutantRow("PM2.5", w.pm25, "µg/m³")
                        PollutantRow("PM10", w.pm10, "µg/m³")
                        PollutantRow("NO2", w.no2, "µg/m³")
                        PollutantRow("Ozone (O3)", w.o3, "µg/m³")
                    }
                }
            }
        }
    }
}

@Composable
private fun PollutantRow(name: String, value: Double?, unit: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondary),
            )
            Text(name, style = MaterialTheme.typography.bodyMedium)
        }
        Text(
            if (value != null) "${value.roundToInt()} $unit" else "--",
            style = MaterialTheme.typography.titleSmall,
        )
    }
}

@Composable
private fun weatherTime(wallMs: Long, showDate: Boolean = false): String {
    val context = LocalContext.current
    val date = Date(wallMs)
    val time = DateFormat.getTimeFormat(context).format(date)
    return if (showDate) "${DateFormat.getMediumDateFormat(context).format(date)} · $time" else time
}

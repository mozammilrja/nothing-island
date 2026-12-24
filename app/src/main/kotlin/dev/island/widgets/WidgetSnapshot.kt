package dev.island.widgets

import dev.island.data.WeatherSnapshot
import dev.island.integrations.BatteryProvider
import dev.island.integrations.BluetoothProvider
import dev.island.integrations.CalendarProvider
import dev.island.integrations.FitnessProvider
import dev.island.integrations.HabitProvider
import dev.island.integrations.SystemTelemetryProvider
import dev.island.integrations.WeatherProvider
import dev.island.model.AccessoryStyle
import dev.island.model.ActivityType
import dev.island.model.EarbudBattery
import dev.island.model.IslandMode
import dev.island.model.IslandSettings
import dev.island.model.IslandUiState
import dev.island.model.NothingDailyConfig
import dev.island.model.SmartWidgetConfig
import dev.island.model.WaveformStyle
import dev.island.model.WidgetStyleConfig
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/** Unified read-only data bundle rendered by all widgets and Smart Context. */
data class WidgetSnapshot(
    val nowWallMs: Long,
    val nowElapsedMs: Long,
    val is24Hour: Boolean,
    val worldTimeZones: List<String>,
    val weather: WeatherProvider.Status,
    val battery: BatteryProvider.Snapshot,
    val bluetooth: BluetoothProvider.AudioSnapshot,
    val music: WidgetArt.Music?,
    val musicSessionId: String?,
    val musicPackage: String?,
    val timer: WidgetArt.Timer?,
    val timerId: Long?,
    val timerEndAtElapsed: Long?,
    val stopwatch: WidgetArt.Stopwatch,
    val countdown: WidgetArt.Countdown?,
    val countdowns: List<WidgetArt.Countdown>,
    val calendarPermitted: Boolean,
    val calendarEvents: List<CalendarProvider.EventItem>,
    val cpu: SystemTelemetryProvider.CpuSnapshot,
    val ram: SystemTelemetryProvider.RamSnapshot,
    val storage: SystemTelemetryProvider.StorageSnapshot,
    val network: SystemTelemetryProvider.NetworkSnapshot,
    val habits: HabitProvider.Snapshot,
    val fitness: FitnessProvider.Snapshot,
    val fitnessRich: FitnessDetails = FitnessDetails(),
    val islandState: IslandUiState,
    val islandSettings: IslandSettings,
    val smartConfig: SmartWidgetConfig,
    val dailyConfig: NothingDailyConfig = NothingDailyConfig(),
    val weatherLoading: Boolean = false,
    val nothingWeather: NothingWeatherReading? = null,
    val cardStyles: Map<String, WidgetStyleConfig> = emptyMap(),
) {
    data class FitnessDetails(
        val available: Boolean = false,
        val moveKcal: Int = 0,
        val moveGoalKcal: Int = 0,
        val exerciseMin: Int = 0,
        val exerciseGoalMin: Int = 0,
        val distanceKm: Float = 0f,
        val waterMl: Int = 0,
        val waterGoalMl: Int = 0,
        val caloriesEaten: Int = 0,
        val caloriesGoal: Int = 0,
        val proteinG: Int = 0,
        val carbsG: Int = 0,
        val fatG: Int = 0,
        val sleepHours: Float = 0f,
        val sleepGoalHours: Float = 0f,
        val weightKg: Float = 0f,
        val targetWeightKg: Float = 0f,
        val streakDays: Int = 0,
        val recoveryScore: Int = 0,
        val recoveryLabel: String = "",
        val activeWorkoutTitle: String? = null,
        val activeWorkoutMinutes: Int = 0,
        val workoutsLast7d: Int = 0,
        val activeDaysThisWeek: List<Boolean> = emptyList(),
        val topPrLabel: String = "",
        val topPrWeightKg: Float = 0f,
        val acuteLoadRatio: Float = 0f,
    )
    fun zoneTimes(): List<Triple<String, String, Boolean>> = worldTimeZones.take(4).map { id ->
        val z = runCatching { ZoneId.of(id) }.getOrElse { ZoneId.systemDefault() }
        val zdt = ZonedDateTime.now(z)
        val rawCity = id.substringAfterLast('/').replace('_', ' ').uppercase()
        val time = if (is24Hour) {
            "%02d:%02d".format(zdt.hour, zdt.minute)
        } else {
            val h12 = zdt.hour % 12
            "%d:%02d".format(if (h12 == 0) 12 else h12, zdt.minute)
        }
        val city = if (is24Hour) rawCity else "$rawCity · ${if (zdt.hour < 12) "AM" else "PM"}"
        val isDay = zdt.hour in 6..18
        Triple(city, time, isDay)
    }

    companion object {
        /**
         * Gallery preview data: the phone's live readings wherever they exist (battery, music, earbuds, steps,
         * calendar, timers, system stats, weather), and [studioPreview] sample content only for what is absent,
         * so nothing on screen contradicts the phone (e.g. a made-up battery level next to the real one).
         */
        fun preview(live: WidgetSnapshot?): WidgetSnapshot {
            val sample = studioPreview(live?.is24Hour ?: false)
            if (live == null) return sample
            val fitnessReady = live.fitness.availability == FitnessProvider.Availability.READY
            return live.copy(
                worldTimeZones = live.worldTimeZones.ifEmpty { sample.worldTimeZones },
                weather = if (live.weather is WeatherProvider.Status.Ready) live.weather else sample.weather,
                bluetooth = if (live.bluetooth.connected) live.bluetooth else sample.bluetooth,
                music = live.music ?: sample.music,
                musicSessionId = if (live.music != null) live.musicSessionId else sample.musicSessionId,
                musicPackage = if (live.music != null) live.musicPackage else sample.musicPackage,
                timer = live.timer ?: sample.timer,
                timerId = if (live.timer != null) live.timerId else sample.timerId,
                timerEndAtElapsed = if (live.timer != null) live.timerEndAtElapsed else sample.timerEndAtElapsed,
                countdown = live.countdown ?: sample.countdown,
                countdowns = live.countdowns.ifEmpty { sample.countdowns },
                calendarPermitted = live.calendarPermitted || sample.calendarPermitted,
                calendarEvents = if (live.calendarPermitted && live.calendarEvents.isNotEmpty()) live.calendarEvents else sample.calendarEvents,
                fitness = if (fitnessReady) live.fitness else sample.fitness,
                fitnessRich = if (live.fitnessRich.available) live.fitnessRich else sample.fitnessRich,
            )
        }

        /** Representative sample snapshot strictly for Widget Studio previews & visual gallery tests (never used on live widgets). */
        fun studioPreview(is24Hour: Boolean = false): WidgetSnapshot {
            val now = System.currentTimeMillis()
            val today = LocalDate.now()
            val baseMidnight = today.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            val weatherSnap = WeatherSnapshot(
                city = "London",
                latitude = 51.5,
                longitude = -0.12,
                tempC = 19.0,
                feelsLikeC = 18.0,
                highC = 22.0,
                lowC = 13.0,
                weatherCode = 1,
                isDay = true,
                hourlyTempsC = listOf(16.0, 17.0, 18.5, 19.0, 21.0, 22.0, 21.5, 20.0, 18.0, 17.0, 15.5, 14.5),
                hourlyCodes = listOf(2, 1, 1, 0, 0, 1, 2, 3, 61, 2, 1, 0),
                hourlyTimesIso = (0 until 12).map { "%02d:00".format((10 + it) % 24) },
                dailyHighsC = listOf(22.0, 20.0, 18.0, 21.0, 23.0),
                dailyLowsC = listOf(13.0, 12.0, 11.0, 13.0, 14.0),
                dailyCodes = listOf(1, 3, 61, 2, 0),
                dailyDaysIso = (0 until 5).map { today.plusDays(it.toLong()).toString() },
                sunriseEpochMs = baseMidnight + 6 * 3600_000L + 24 * 60_000L,
                sunsetEpochMs = baseMidnight + 19 * 3600_000L + 42 * 60_000L,
                fetchedAtWallMs = now,
                usAqi = 176,
                pm25 = 104.2,
                pm10 = 178.0,
                no2 = 42.0,
                o3 = 58.0,
                aqiFetchedAtWallMs = now,
            )
            val events = listOf(
                CalendarProvider.EventItem(1, "Design Review", now + 25 * 60_000L, now + 85 * 60_000L, false),
                CalendarProvider.EventItem(2, "Team Sync", now + 2 * 3600_000L, now + 3 * 3600_000L, false),
                CalendarProvider.EventItem(3, "Acoustic Lab", now + 5 * 3600_000L, now + 6 * 3600_000L, false),
            )
            val weekSteps = (6 downTo 0).map { d ->
                FitnessProvider.DaySteps(today.minusDays(d.toLong()).toEpochDay(), listOf(6400, 8200, 5100, 9400, 7800, 10200, 6840)[6 - d])
            }
            val habitDays = List(35) { i -> ((i * 37) % 5) / 4f }
            val music = WidgetArt.Music(
                app = "Metrolist",
                title = "Midnight Telemetry",
                artist = "Nothing Audio",
                art = null,
                playing = true,
                progress = 0.42f,
                canPrev = true,
                canNext = true,
            )
            val primaryIsland = dev.island.model.IslandActivity(
                id = "preview:music",
                type = ActivityType.MEDIA,
                priority = dev.island.model.PriorityClass.MUSIC,
                persistent = true,
                title = "Midnight Telemetry",
                subtitle = "Nothing Audio",
                appName = "Metrolist",
            )
            return WidgetSnapshot(
                nowWallMs = now,
                nowElapsedMs = 500_000L,
                is24Hour = is24Hour,
                worldTimeZones = listOf("America/New_York", "Europe/London", "Asia/Tokyo"),
                weather = WeatherProvider.Status.Ready(weatherSnap, stale = false),
                battery = BatteryProvider.Snapshot(78, true, "AC Fast", 4280, 32.4f, 24.5f, 38 * 60_000L, false),
                bluetooth = BluetoothProvider.AudioSnapshot(
                    connected = true,
                    permissionGranted = true,
                    name = "Nothing Ear (a)",
                    overallBattery = 85,
                    parts = EarbudBattery(left = 88, right = 82, case = 95),
                    style = AccessoryStyle.resolve("Nothing Ear (a) Yellow", null),
                ),
                music = music,
                musicSessionId = "preview:music",
                musicPackage = "com.metrolist.music",
                timer = WidgetArt.Timer("Focus", 14 * 60_000L + 22_000L, 25 * 60_000L, true, ours = true),
                timerId = 1L,
                timerEndAtElapsed = 500_000L + 14 * 60_000L,
                stopwatch = WidgetArt.Stopwatch(83_400L, true),
                countdown = WidgetArt.Countdown("Launch Day", "12", "DAYS", "Dec 31"),
                countdowns = listOf(
                    WidgetArt.Countdown("Launch Day", "12", "DAYS", "Dec 31"),
                    WidgetArt.Countdown("Half Marathon", "28", "DAYS", "Jan 16"),
                ),
                calendarPermitted = true,
                calendarEvents = events,
                cpu = SystemTelemetryProvider.CpuSnapshot(true, listOf(0.42f, 0.58f, 0.35f, 0.64f, 0.78f, 0.45f, 0.86f, 0.52f), 1420, 2200, "Nominal", 0),
                ram = SystemTelemetryProvider.RamSnapshot(8L shl 30, (4.9 * (1L shl 30)).toLong(), (3.1 * (1L shl 30)).toLong(), false),
                storage = SystemTelemetryProvider.StorageSnapshot(128L shl 30, 79L shl 30, 49L shl 30),
                network = SystemTelemetryProvider.NetworkSnapshot(
                    connected = true, validated = true, transport = "Wi-Fi",
                    downMbps = 240, upMbps = 95, signalLevel = 4, linkSpeedMbps = 866,
                    totalRxBytes = 3_420_000_000L, totalTxBytes = 890_000_000L,
                    rxRateBytesPerSec = 1_420_000L, txRateBytesPerSec = 340_000L,
                    historyRx = listOf(120f, 340f, 280f, 510f, 890f, 620f, 1120f, 1420f),
                    historyTx = listOf(40f, 90f, 120f, 110f, 240f, 180f, 310f, 340f),
                ),
                habits = HabitProvider.Snapshot(
                    items = listOf(
                        HabitProvider.HabitItem(1, "Hydrate", true),
                        HabitProvider.HabitItem(2, "Deep Work", true),
                        HabitProvider.HabitItem(3, "Walk 8k", false),
                    ),
                    dayCompletionFractions = habitDays,
                    todayDone = 2,
                    total = 3,
                ),
                fitness = FitnessProvider.Snapshot(FitnessProvider.Availability.READY, 6840, 8000, weekSteps),
                fitnessRich = FitnessDetails(
                    available = true,
                    moveKcal = 420, moveGoalKcal = 500, exerciseMin = 26, exerciseGoalMin = 30,
                    distanceKm = 5.2f, waterMl = 1_750, waterGoalMl = 2_500,
                    caloriesEaten = 1_640, caloriesGoal = 2_200, proteinG = 98, carbsG = 185, fatG = 52,
                    sleepHours = 7.4f, sleepGoalHours = 8f, weightKg = 70.4f, targetWeightKg = 68f,
                    streakDays = 6, recoveryScore = 82, recoveryLabel = "Ready", workoutsLast7d = 4,
                    activeDaysThisWeek = listOf(true, true, false, true, true, true, false),
                    topPrLabel = "Bench Press", topPrWeightKg = 82.5f, acuteLoadRatio = 1.15f,
                ),
                islandState = IslandUiState(mode = IslandMode.COMPACT, primary = primaryIsland, stack = listOf(primaryIsland)),
                islandSettings = IslandSettings(waveformStyle = WaveformStyle.BARS),
                smartConfig = SmartWidgetConfig(),
                dailyConfig = NothingDailyConfig(),
            )
        }
    }
}

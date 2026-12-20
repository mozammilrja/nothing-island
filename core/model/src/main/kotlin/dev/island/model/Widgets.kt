package dev.island.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
enum class WidgetCategory(val label: String) {
    ALL("All"),
    DAILY("Daily"),
    SMART("Smart"),
    CLOCK("Clock"),
    WEATHER("Weather"),
    BATTERY("Battery"),
    MUSIC("Music"),
    CALENDAR("Calendar"),
    SYSTEM("System"),
    PRODUCTIVITY("Productivity"),
    FITNESS("Fitness"),
    ISLAND("Dynamic Island"),
    STACK("Stack"),
}

@Serializable
enum class WidgetCollection(val label: String, val tagline: String) {
    NOTHING_CLASSIC("Nothing Classic", "Matte surfaces, dot typography, signature red"),
    DOT_MATRIX("Dot Matrix", "Grid-first telemetry and perforated displays"),
    PURE_MINIMAL("Pure Minimal", "Editorial whitespace and stripped-back forms"),
    INDUSTRIAL("Industrial", "Technical hairlines, gauges, and precision grids"),
    RETRO_DIGITAL("Retro Digital", "Seven-segment readouts and phosphor bezels"),
    AMOLED_BLACK("AMOLED Black", "True black in dark mode, black on white in light mode"),
    MONOCHROME("Monochrome", "High-contrast black and white without color"),
    RED_ACCENT("Red Accent", "Bold Nothing Red #D71921 focal accents"),
    TRANSPARENT("Transparent", "Smoked glass floating cleanly over wallpaper"),
    FUTURISTIC("Futuristic", "Orbital rings, radar sweeps, and HUD geometry"),
    MATERIAL_YOU("Material You", "Adaptive wallpaper tinting on Android 12+"),
}

@Serializable
enum class WidgetSizePreset(val label: String, val cols: Int, val rows: Int, val widthDp: Float, val heightDp: Float) {
    COMPACT_2X1("2x1", 2, 1, 168f, 80f),
    SQUARE_2X2("2x2", 2, 2, 168f, 168f),
    WIDE_4X1("4x1", 4, 1, 344f, 82f),
    WIDE_4X2("4x2", 4, 2, 344f, 168f),
    LARGE_4X3("4x3", 4, 3, 344f, 256f),
    EXPANDED_4X4("4x4", 4, 4, 344f, 344f),
}

@Serializable
enum class WidgetTypographyStyle(val label: String) {
    DOT_MATRIX("Dot Matrix"),
    SANS_CLEAN("Clean Sans"),
    MONO_TECH("Tech Mono"),
}

@Serializable
enum class WidgetBorderStyle(val label: String) {
    NONE("None"),
    HAIRLINE("Hairline"),
    DASHED_TECH("Technical"),
    DOUBLE_FRAME("Instrument"),
}

@Serializable
enum class SmartSource(val label: String) {
    MUSIC("Music playback"),
    CHARGING("Charging status"),
    CALENDAR("Upcoming calendar"),
    WEATHER("Weather conditions"),
    TIMER("Active timers"),
    BLUETOOTH("Connected Bluetooth"),
    ISLAND("Dynamic Island activity"),
}

@Serializable
data class SmartWidgetConfig(
    val enabledSources: Set<SmartSource> = SmartSource.entries.toSet(),
    val priorityOrder: List<SmartSource> = SmartSource.entries.toList(),
) {
    fun orderedEnabled(): List<SmartSource> =
        (priorityOrder + SmartSource.entries).distinct().filter { it in enabledSources }
}

@Serializable
enum class WidgetKind(
    val title: String,
    val category: WidgetCategory,
    val defaultSize: WidgetSizePreset,
    val description: String,
    val variants: List<String>,
    val defaultCollection: WidgetCollection = WidgetCollection.NOTHING_CLASSIC,
) {
    // Clock (5)
    CLOCK_DOT_MATRIX("Dot-Matrix Clock", WidgetCategory.CLOCK, WidgetSizePreset.WIDE_4X2,
        "Oversized dot-matrix digital timepiece with live date telemetry",
        listOf("Classic Split", "Stacked Hero", "Seconds Strip", "Date Badge")),
    CLOCK_ANALOG_DIAL("Minimal Analog", WidgetCategory.CLOCK, WidgetSizePreset.SQUARE_2X2,
        "Precision dot-dial analog watch face with sweep geometry",
        listOf("60-Dot Dial", "Crosshair Instrument", "Classic Ticks", "Minimal Hands")),
    CLOCK_RETRO_DIGITAL("Retro Digital", WidgetCategory.CLOCK, WidgetSizePreset.WIDE_4X1,
        "Segment-inspired digital readout with technical bezel",
        listOf("7-Segment LED", "Flip-Tile Matrix", "LCD Bezel", "Telemetry Strip"),
        WidgetCollection.RETRO_DIGITAL),
    CLOCK_WORLD("World Clock", WidgetCategory.CLOCK, WidgetSizePreset.WIDE_4X2,
        "Multi-timezone dashboard with day/night indicators",
        listOf("Dual City", "Tri-City Grid", "Day/Night Ring", "Offset Table"),
        WidgetCollection.INDUSTRIAL),
    CLOCK_ORBITAL("Orbital Clock", WidgetCategory.CLOCK, WidgetSizePreset.SQUARE_2X2,
        "Concentric orbital rings tracking hours and minutes",
        listOf("Concentric Rings", "Orbital Dot Track", "Sector Dial", "Radar Sweep"),
        WidgetCollection.FUTURISTIC),

    // Weather (5)
    WEATHER_DOT_ICON("Weather Glyph", WidgetCategory.WEATHER, WidgetSizePreset.SQUARE_2X2,
        "Dot-matrix weather illustration with live condition readout",
        listOf("Hero Dot Glyph", "Split Temp", "Minimal Badge", "Dot Grid Weather"),
        WidgetCollection.DOT_MATRIX),
    WEATHER_HOURLY_GRAPH("Hourly Graph", WidgetCategory.WEATHER, WidgetSizePreset.WIDE_4X2,
        "12-hour temperature curve rendered as dot-matrix telemetry",
        listOf("Dot Curve", "Bar Sparkline", "Step Telemetry", "Min/Max Band"),
        WidgetCollection.INDUSTRIAL),
    WEATHER_FORECAST("Forecast Timeline", WidgetCategory.WEATHER, WidgetSizePreset.WIDE_4X2,
        "Minimal multi-day and hourly weather forecast strip",
        listOf("5-Day Dot Row", "4-Slot Hourly", "Vertical Agenda", "Condition Matrix")),
    WEATHER_SUN_ARC("Sunrise & Sunset", WidgetCategory.WEATHER, WidgetSizePreset.WIDE_4X2,
        "Solar horizon arc showing daylight progression and twilight",
        listOf("Solar Arc", "Horizon Gauge", "Daylight Bar", "Golden Hour"),
        WidgetCollection.FUTURISTIC),

    // Battery (5)
    BATTERY_RING("Battery Ring", WidgetCategory.BATTERY, WidgetSizePreset.SQUARE_2X2,
        "Circular dot-ring battery gauge with remaining charge readout",
        listOf("Dot Ring", "Continuous Arc", "Dual Temp Ring", "Minimal Gauge")),
    BATTERY_LED_METER("LED Battery Meter", WidgetCategory.BATTERY, WidgetSizePreset.WIDE_4X1,
        "Segmented LED charge meter styled after hardware indicators",
        listOf("Horizontal LED", "Vertical Stack", "10-Segment Block", "Telemetry Strip"),
        WidgetCollection.INDUSTRIAL),
    BATTERY_DASHBOARD("Battery Dashboard", WidgetCategory.BATTERY, WidgetSizePreset.WIDE_4X2,
        "Device power telemetry: level, voltage, temperature and status",
        listOf("Power Matrix", "Health & Voltage", "Drain Telemetry", "Compact Trio")),
    BATTERY_EARBUDS("Earbuds Battery", WidgetCategory.BATTERY, WidgetSizePreset.WIDE_4X2,
        "Left bud, case, and right bud battery levels from connected audio",
        listOf("L/C/R Triple Gauges", "Split Earbud Art", "Dot Matrix Trio", "Compact Connected")),

    // Music (5)
    MUSIC_VINYL("Vinyl Player", WidgetCategory.MUSIC, WidgetSizePreset.WIDE_4X2,
        "Vinyl-inspired sleeve and spindle view for your music player",
        listOf("Spinning Sleeve", "Tonearm Minimal", "Center Label Art", "Compact Turntable")),
    MUSIC_ARTWORK("Album Artwork", WidgetCategory.MUSIC, WidgetSizePreset.WIDE_4X2,
        "Album art and tactile rounded-square playback controls",
        listOf("Classic Card", "Full-Bleed Art", "Keycap Controls", "Compact Strip")),
    MUSIC_WAVEFORM("Waveform Player", WidgetCategory.MUSIC, WidgetSizePreset.WIDE_4X2,
        "Spectrum bars and dot equalizers synced to playback state",
        listOf("Dot Equalizer", "Bar Spectrum", "Pulse Timeline", "Minimal Wave"),
        WidgetCollection.DOT_MATRIX),
    MUSIC_COMPACT_CONTROLS("Compact Controls", WidgetCategory.MUSIC, WidgetSizePreset.WIDE_4X1,
        "Sleek 4x1 music strip with Previous, Play/Pause, and Next keys",
        listOf("Keycap Trio", "Capsule Transport", "Minimal Title", "Studio Deck")),
    MUSIC_TIMELINE("Media Timeline", WidgetCategory.MUSIC, WidgetSizePreset.WIDE_4X2,
        "Dotted track scrubber with elapsed and total track timing",
        listOf("Dotted Scrubber", "Segmented Track", "Chapter Telemetry", "Sleek Bar")),

    // Calendar (5)
    CALENDAR_MONTH("Monthly Calendar", WidgetCategory.CALENDAR, WidgetSizePreset.WIDE_4X2,
        "Current month grid highlighting today and next calendar event",
        listOf("Month + Next Event", "Clean Grid", "Bold Header", "Compact Month")),
    CALENDAR_DOT_GRID("Dot-Grid Calendar", WidgetCategory.CALENDAR, WidgetSizePreset.SQUARE_2X2,
        "Every day of the month rendered as a calibrated dot matrix",
        listOf("31-Dot Matrix", "Busy-Day Dots", "Density Map", "Minimal Ring"),
        WidgetCollection.DOT_MATRIX),
    CALENDAR_DATE_TYPO("Date Typography", WidgetCategory.CALENDAR, WidgetSizePreset.SQUARE_2X2,
        "Oversized dot-matrix day numeral and weekday editorial card",
        listOf("Oversized Day", "Stacked Day/Month", "Editorial Split", "Minimal Stamp"),
        WidgetCollection.PURE_MINIMAL),
    CALENDAR_AGENDA("Daily Agenda", WidgetCategory.CALENDAR, WidgetSizePreset.LARGE_4X3,
        "Structured daily schedule with event blocks and free slots",
        listOf("Time-Block List", "Free/Busy Timeline", "Today + Next", "Compact Agenda")),

    // System Monitoring (5)
    SYSTEM_CPU("CPU Instrument", WidgetCategory.SYSTEM, WidgetSizePreset.WIDE_4X2,
        "Per-core frequency scaling bars and thermal status from sysfs",
        listOf("Core Freq Bars", "Radial Gauge", "Thermal & Cores", "Compact Meter"),
        WidgetCollection.INDUSTRIAL),
    SYSTEM_RAM("RAM Graph", WidgetCategory.SYSTEM, WidgetSizePreset.SQUARE_2X2,
        "Live system memory usage and available RAM telemetry",
        listOf("Dot Grid Memory", "Segmented Bar", "Ring Gauge", "Memory Breakdown"),
        WidgetCollection.INDUSTRIAL),
    SYSTEM_STORAGE("Storage Matrix", WidgetCategory.SYSTEM, WidgetSizePreset.SQUARE_2X2,
        "100-dot internal storage matrix showing used and free capacity",
        listOf("100-Dot Matrix", "Free/Used Split", "Radial Ring", "Volume Breakdown"),
        WidgetCollection.DOT_MATRIX),
    SYSTEM_NETWORK("Network Status", WidgetCategory.SYSTEM, WidgetSizePreset.SQUARE_2X2,
        "Wi-Fi / cellular transport status, signal bars and link speed",
        listOf("Wi-Fi/5G Signal", "Connected Matrix", "Interface Card", "Compact Signal")),
    SYSTEM_THROUGHPUT("Network Throughput", WidgetCategory.SYSTEM, WidgetSizePreset.WIDE_4X2,
        "Measured Rx/Tx traffic counters and interface rate bars",
        listOf("Rx/Tx Sparkline", "Dual Up/Down Bars", "Session Totals", "Speed Gauge"),
        WidgetCollection.FUTURISTIC),

    // Productivity (5)
    PROD_POMODORO("Pomodoro Timer", WidgetCategory.PRODUCTIVITY, WidgetSizePreset.SQUARE_2X2,
        "Focus timer dot ring with 1/5/25m quick starts and live countdown",
        listOf("25/5 Dot Ring", "Session Counter", "Focus Dial", "Quick-Start Pad"),
        WidgetCollection.RED_ACCENT),
    PROD_COUNTDOWN("Minimal Countdown", WidgetCategory.PRODUCTIVITY, WidgetSizePreset.SQUARE_2X2,
        "Days remaining to your next milestone in dot-matrix digits",
        listOf("Big Dot Days", "Milestone Ring", "Target Date Card", "Multi-Countdown")),
    PROD_FOCUS("Focus Dashboard", WidgetCategory.PRODUCTIVITY, WidgetSizePreset.WIDE_4X2,
        "Combined active timer and stopwatch console with quick controls",
        listOf("Timer + Stopwatch", "Today Focus", "Active Session", "Minimal Focus")),
    PROD_HABITS("Habit Grid", WidgetCategory.PRODUCTIVITY, WidgetSizePreset.WIDE_4X2,
        "Interactive daily habit checklist and 35-day streak dot matrix",
        listOf("7x5 Streak Matrix", "Daily Checklist", "Ring Progress", "Compact Dots"),
        WidgetCollection.DOT_MATRIX),
    PROD_TIMELINE("Productivity Timeline", WidgetCategory.PRODUCTIVITY, WidgetSizePreset.WIDE_4X2,
        "Daylight progress, active timers, habits, and upcoming agenda",
        listOf("Day Progress Bar", "Tasks & Timers", "Focus Score Ring", "Compact Strip")),

    // Fitness (15)
    FITNESS_RINGS("Activity Rings", WidgetCategory.FITNESS, WidgetSizePreset.SQUARE_2X2,
        "Concentric rings for Move, Exercise and daily step goals",
        listOf("Dual Goal Rings", "Triple Rings", "Concentric Dots", "Minimal Rings"),
        WidgetCollection.RED_ACCENT),
    FITNESS_STEPS("Step Counter", WidgetCategory.FITNESS, WidgetSizePreset.SQUARE_2X2,
        "Hardware step sensor readout with dot-matrix counter",
        listOf("Dot Step Counter", "Progress Arc", "Distance & Steps", "Compact Step")),
    FITNESS_DISTANCE("Step & Workout Distance", WidgetCategory.FITNESS, WidgetSizePreset.SQUARE_2X2,
        "Combined daily walking and GPS workout distance",
        listOf("Dot Distance", "Split KM")),
    FITNESS_CALORIES("Active Calories", WidgetCategory.FITNESS, WidgetSizePreset.SQUARE_2X2,
        "Move ring calories vs daily active burn target",
        listOf("Move Gauge", "Bar Target")),
    FITNESS_EXERCISE("Exercise Minutes", WidgetCategory.FITNESS, WidgetSizePreset.SQUARE_2X2,
        "Active exercise minutes toward daily ring goal",
        listOf("Exercise Ring", "Minutes Bar")),
    FITNESS_WEEKLY("Weekly Activity", WidgetCategory.FITNESS, WidgetSizePreset.WIDE_4X2,
        "7-day step history bar chart and daily average",
        listOf("7-Day Bar Graph", "Dot Matrix Week", "Streak Sparkline", "Average & Peak"),
        WidgetCollection.DOT_MATRIX),
    FITNESS_WORKOUT_LAUNCHER("Workout Launcher", WidgetCategory.FITNESS, WidgetSizePreset.WIDE_4X1,
        "Quick-launch outdoor walk, run or strength session",
        listOf("Quick Launch", "Compact Launch")),
    FITNESS_WORKOUT_TIMER("Workout Timer", WidgetCategory.FITNESS, WidgetSizePreset.WIDE_4X2,
        "Live workout chrono mirror and calorie readout",
        listOf("Live Chrono", "Minimal Timer")),
    FITNESS_HYDRATION("Hydration", WidgetCategory.FITNESS, WidgetSizePreset.WIDE_4X2,
        "Daily water progress with one-tap +250 ml and +500 ml actions",
        listOf("Quick Add Deck", "Water Gauge"),
        WidgetCollection.RED_ACCENT),
    FITNESS_NUTRITION("Nutrition Macros", WidgetCategory.FITNESS, WidgetSizePreset.WIDE_4X2,
        "Daily calories and Protein/Carbs/Fat macro bars",
        listOf("Macro Bars", "Calorie Focus")),
    FITNESS_SLEEP("Sleep Summary", WidgetCategory.FITNESS, WidgetSizePreset.SQUARE_2X2,
        "Latest sleep duration against your nightly goal",
        listOf("Sleep Readout", "Sleep Bar")),
    FITNESS_WEIGHT("Body Weight", WidgetCategory.FITNESS, WidgetSizePreset.SQUARE_2X2,
        "Current logged body weight and target progress",
        listOf("Weight & Target", "BMI Card")),
    FITNESS_STREAK("Fitness Streak", WidgetCategory.FITNESS, WidgetSizePreset.SQUARE_2X2,
        "Consecutive days hitting your daily ring or step goal",
        listOf("Streak Counter", "Dot Streak")),
    FITNESS_RECOVERY("Recovery Readiness", WidgetCategory.FITNESS, WidgetSizePreset.SQUARE_2X2,
        "Estimated training readiness from sleep, load & check-ins",
        listOf("Readiness Score", "Load Split")),
    FITNESS_SUMMARY("Fitness Summary", WidgetCategory.FITNESS, WidgetSizePreset.WIDE_4X2,
        "Combined rings, steps, calories, water & sleep overview",
        listOf("Summary Card", "Minimal Summary")),
    FITNESS_WORKOUT_CALENDAR("Workout Calendar", WidgetCategory.FITNESS, WidgetSizePreset.WIDE_4X2,
        "7-day active ring and workout completion dot strip",
        listOf("7-Day Dot Strip", "Compact Strip")),
    FITNESS_PERSONAL_RECORDS("Personal Records", WidgetCategory.FITNESS, WidgetSizePreset.SQUARE_2X2,
        "Top estimated 1RM lift milestone from logged strength sets",
        listOf("Top 1RM Badge", "Compact PR")),
    FITNESS_BREATHING_TIMER("Breathing Timer", WidgetCategory.FITNESS, WidgetSizePreset.SQUARE_2X2,
        "Quick-launch 4-4-4-4 box breathing cadence for Island",
        listOf("Box Cadence", "Minimal Breath")),
    FITNESS_TRAINING_LOAD("Training Load", WidgetCategory.FITNESS, WidgetSizePreset.SQUARE_2X2,
        "7-day acute workload ratio and weekly workout density",
        listOf("Acute Load Gauge", "Minimal Ratio")),
    FITNESS_GOALS("Fitness Goals", WidgetCategory.FITNESS, WidgetSizePreset.WIDE_4X2,
        "Daily Move, Exercise and Steps targets progress dashboard",
        listOf("Triple Goal Bar", "Compact Targets")),

    // Dynamic Island (4)
    ISLAND_DASHBOARD("Island Dashboard", WidgetCategory.ISLAND, WidgetSizePreset.WIDE_4X2,
        "Live mirror of active Dynamic Island activities and mode status",
        listOf("Active Stack", "Live Pill Mirror", "Priority Summary", "Compact Status")),
    ISLAND_CONTROLS("Quick Controls", WidgetCategory.ISLAND, WidgetSizePreset.WIDE_4X1,
        "One-tap actions for active music, timers, and island settings",
        listOf("Media & Timer Pad", "Quick Toggles", "Preview & Expand", "Minimal Actions")),
    ISLAND_LIVE("Live Summary", WidgetCategory.ISLAND, WidgetSizePreset.SQUARE_2X2,
        "Active island queue count, health state, and primary event",
        listOf("Active Count", "Next Up Card", "Telemetry Feed", "Compact Pill")),
    ISLAND_PRESETS("Island Presets", WidgetCategory.ISLAND, WidgetSizePreset.WIDE_4X2,
        "Quick switch between Waveform, Red Accent, and Outline presets",
        listOf("Theme Switcher", "Compact/Expanded", "4-Preset Grid", "Minimal Toggle"),
        WidgetCollection.AMOLED_BLACK),

    // Flagship Daily All-in-One
    NOTHING_DAILY("Nothing Daily", WidgetCategory.DAILY, WidgetSizePreset.LARGE_4X3,
        "Flagship all-in-one daily telemetry: dot-matrix clock, date, weather, AQI gauge, and daily steps",
        listOf("Balanced 4-Quad", "Telemetry Line", "Dense Matrix"),
        WidgetCollection.AMOLED_BLACK),

    // Smart Context (1)
    SMART_CONTEXT("Smart Context", WidgetCategory.SMART, WidgetSizePreset.WIDE_4X2,
        "Context-aware widget adapting to music, charging, calendar, weather, timers, Bluetooth, and island state",
        listOf("Adaptive Hero", "Priority Card", "Dual Context", "Compact Glance")),
    SMART_STACK("Smart Stack", WidgetCategory.STACK, WidgetSizePreset.WIDE_4X2,
        "Swipe up or down between cards, or let Smart Rotate bring relevant cards to the front.",
        listOf("Vertical stack")),
    ;

    companion object {
        fun byName(name: String?): WidgetKind? = entries.firstOrNull { it.name == name }
    }
}

/** Names let a saved stack survive the removal of a widget kind without losing Studio settings. */
@Serializable
data class SmartStackConfig(
    val cards: List<String> = defaultKinds.map { it.name },
    val smartRotate: Boolean = true,
) {
    fun kinds(): List<WidgetKind> {
        val selected = cards.asSequence()
            .mapNotNull { WidgetKind.byName(it) }
            .filterNot { it == WidgetKind.SMART_STACK }
            .distinct()
            .take(MAX_CARDS)
            .toList()
        return if (selected.size >= MIN_CARDS) selected
        else (selected + defaultKinds).distinct().take(MIN_CARDS)
    }

    fun normalized(): SmartStackConfig = copy(cards = kinds().map { it.name })

    companion object {
        const val MIN_CARDS = 2
        const val MAX_CARDS = 6
        private val defaultKinds = listOf(
            WidgetKind.NOTHING_DAILY,
            WidgetKind.MUSIC_ARTWORK,
            WidgetKind.BATTERY_DASHBOARD,
            WidgetKind.CALENDAR_AGENDA,
            WidgetKind.PROD_POMODORO,
        )
    }
}

@Serializable
data class WidgetStyleConfig(
    val collection: WidgetCollection = WidgetCollection.NOTHING_CLASSIC,
    val variantIndex: Int = 0,
    val typography: WidgetTypographyStyle = WidgetTypographyStyle.DOT_MATRIX,
    val accentArgb: Long? = null,
    val transparency: Float = 0f,
    val border: WidgetBorderStyle = WidgetBorderStyle.HAIRLINE,
    val sizePreset: WidgetSizePreset = WidgetSizePreset.WIDE_4X2,
    val kindName: String? = null,
    val stack: SmartStackConfig? = null,
) {
    fun stackConfig(): SmartStackConfig = stack?.normalized() ?: SmartStackConfig()

    fun normalized(kind: WidgetKind): WidgetStyleConfig = copy(
        variantIndex = variantIndex.coerceIn(0, (kind.variants.size - 1).coerceAtLeast(0)),
        transparency = transparency.coerceIn(0f, 0.85f),
        stack = if (kind == WidgetKind.SMART_STACK) stack?.normalized() else null,
    )
}

@Serializable
data class WidgetStudioState(
    val configs: Map<String, WidgetStyleConfig> = emptyMap(),
    val instanceOverrides: Map<String, WidgetStyleConfig> = emptyMap(),
    val favorites: Set<String> = emptySet(),
    val smartConfig: SmartWidgetConfig = SmartWidgetConfig(),
    val weatherCity: String = "",
    val weatherLat: Double? = null,
    val weatherLon: Double? = null,
    val useDeviceLocation: Boolean = true,
    val worldCities: List<String> = listOf("America/New_York", "Europe/London", "Asia/Tokyo"),
    val dailyStepGoal: Int = 8_000,
    val nothingDaily: NothingDailyConfig = NothingDailyConfig(),
) {
    fun kindFor(defaultKind: WidgetKind, appWidgetId: Int? = null): WidgetKind {
        val overrideKind = appWidgetId?.let { instanceOverrides[it.toString()]?.kindName }
            ?.let { WidgetKind.byName(it) }
        return overrideKind?.takeIf { it.category == defaultKind.category } ?: defaultKind
    }

    fun configFor(kind: WidgetKind, appWidgetId: Int? = null): WidgetStyleConfig {
        val override = appWidgetId?.let { instanceOverrides[it.toString()] }
        val resolvedKind = override?.kindName?.let { WidgetKind.byName(it) }
            ?.takeIf { it.category == kind.category } ?: kind
        val base = configs[resolvedKind.name] ?: WidgetStyleConfig(
            collection = resolvedKind.defaultCollection,
            sizePreset = resolvedKind.defaultSize,
        )
        val style = when {
            override == null -> base
            resolvedKind == WidgetKind.SMART_STACK && override.stack == null -> override.copy(stack = base.stack)
            else -> override
        }
        return style.normalized(resolvedKind)
    }

    /** A pinned stack inherits the Studio card list and rotation until the user edits them on this instance. */
    fun withInstanceConfig(
        kind: WidgetKind,
        appWidgetId: Int,
        transform: (WidgetStyleConfig) -> WidgetStyleConfig,
    ): WidgetStudioState {
        val key = appWidgetId.toString()
        val current = configFor(kind, appWidgetId)
        val updated = transform(current).copy(kindName = kind.name).normalized(kind)
        val inherit = kind == WidgetKind.SMART_STACK && instanceOverrides[key]?.stack == null &&
            updated.stackConfig() == current.stackConfig()
        val stored = if (inherit) updated.copy(stack = null) else updated
        return copy(instanceOverrides = instanceOverrides + (key to stored))
    }

    /** Update global styling for [kind] and propagate to pinned Home Screen instances of [kind]. */
    fun withKindConfig(kind: WidgetKind, transform: (WidgetStyleConfig) -> WidgetStyleConfig): WidgetStudioState {
        val current = configFor(kind)
        val updated = transform(current).normalized(kind)
        val nextOverrides = instanceOverrides.mapValues { (_, ov) ->
            if (ov.kindName != kind.name) return@mapValues ov
            // Apply edits against the global card order, preserving each instance's independent choices.
            transform(ov.copy(stack = current.stack)).copy(kindName = kind.name, stack = ov.stack).normalized(kind)
        }
        return copy(
            configs = configs + (kind.name to updated),
            instanceOverrides = nextOverrides,
        )
    }

    /** Reset [kind] styling and any pinned Home Screen instances of [kind] back to defaults. */
    fun withoutKindConfig(kind: WidgetKind): WidgetStudioState {
        val defaultStyle = WidgetStyleConfig(
            collection = kind.defaultCollection,
            sizePreset = kind.defaultSize,
            kindName = kind.name,
        )
        return copy(
            configs = configs - kind.name,
            instanceOverrides = instanceOverrides.mapValues { (_, ov) ->
                if (ov.kindName == kind.name) defaultStyle.copy(stack = ov.stack).normalized(kind) else ov
            },
        )
    }

    /** Apply a collection to the gallery and pinned widgets, preserving each instance's other choices. */
    fun withCollection(collection: WidgetCollection): WidgetStudioState {
        val syncedDailyTheme = when (collection) {
            WidgetCollection.AMOLED_BLACK -> NothingDailyTheme.AMOLED_BLACK
            WidgetCollection.TRANSPARENT -> NothingDailyTheme.TRANSPARENT
            WidgetCollection.INDUSTRIAL -> NothingDailyTheme.DARK_GRAY
            else -> NothingDailyTheme.SYSTEM_ADAPTIVE
        }
        return copy(
            configs = WidgetKind.entries.associate { it.name to configFor(it).copy(collection = collection) },
            instanceOverrides = instanceOverrides.mapValues { it.value.copy(collection = collection) },
            nothingDaily = nothingDaily.copy(theme = syncedDailyTheme),
        )
    }

    fun isFavorite(kind: WidgetKind): Boolean = kind.name in favorites

    companion object {
        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        fun encode(state: WidgetStudioState): String = json.encodeToString(state)
        fun decode(raw: String?): WidgetStudioState =
            if (raw.isNullOrBlank()) WidgetStudioState()
            else runCatching { json.decodeFromString<WidgetStudioState>(raw) }.getOrDefault(WidgetStudioState())
    }
}

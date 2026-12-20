package dev.island.model

/** What kind of thing an island activity represents. */
enum class ActivityType {
    INCOMING_CALL, ONGOING_CALL, MISSED_CALL,
    NAVIGATION,
    TIMER, STOPWATCH, TIMER_DONE, COUNTDOWN,
    RECORDING,
    CHARGING, BATTERY,
    MEDIA,
    NOTIFICATION,
    BLUETOOTH,
    SYSTEM,
    LIVE,
    WORKOUT,
    AUTH,
    ERROR,
}

/**
 * Priority classes, in the spec's default order (first = most important).
 * Users can reorder them; see [PriorityOrder].
 */
enum class PriorityClass(val label: String) {
    INCOMING_CALL("Incoming calls"),
    CRITICAL_ALERT("Critical alerts"),
    ONGOING_CALL("Ongoing calls"),
    NAVIGATION("Navigation"),
    WORKOUT("Workouts"),
    TIMER_COMPLETION("Timers"),
    RECORDING("Recording"),
    CHARGING("Charging & battery"),
    MUSIC("Music"),
    NOTIFICATION("Notifications"),
    BACKGROUND("Background activities"),
}

/** A user-orderable ranking of [PriorityClass]es. Index 0 is the most important. */
data class PriorityOrder(val order: List<PriorityClass> = PriorityClass.entries.toList()) {
    init {
        require(order.toSet() == PriorityClass.entries.toSet()) { "Priority order must list every class once" }
    }

    fun rank(p: PriorityClass): Int = order.indexOf(p)

    companion object {
        /** Parses a comma-separated list of names, falling back to the default for anything invalid. */
        fun parse(s: String?): PriorityOrder {
            if (s.isNullOrBlank()) return PriorityOrder()
            val parsed = s.split(',').mapNotNull { n -> PriorityClass.entries.firstOrNull { it.name == n.trim() } }.distinct()
            val missing = PriorityClass.entries.filter { it !in parsed }
            return PriorityOrder(parsed + missing)
        }
    }

    fun serialize(): String = order.joinToString(",") { it.name }
}

/** Monochrome glyphs the renderer knows how to draw. */
enum class Glyph {
    PHONE, PHONE_END, PHONE_MISSED, TIMER, STOPWATCH, PLAY, PAUSE, PLAY_PAUSE, PREV, NEXT, CLOSE, PLUS,
    BELL, BELL_OFF, VIBRATE, MOON, LOCK, UNLOCK, BOLT, BATTERY, LEAF, THERMOMETER,
    HEADPHONES, BLUETOOTH, SPEAKER, WIFI, WIFI_OFF, FLASHLIGHT, MIC, SCREEN_RECORD,
    NAV_ARROW, CALENDAR, DOWNLOAD, CHECK, ERROR, FINGERPRINT, REPLY, MESSAGE, APP,
    WALK, RUN, BIKE, DUMBBELL, FLAME, DROP, LOTUS, TROPHY, HEART_PULSE,
}

enum class ActionStyle { DEFAULT, PRIMARY, ACCEPT, DESTRUCTIVE }

/** A button the user can press on an expanded activity. [id] is resolved by the activity's provider. */
data class ActivityAction(
    val id: String,
    val label: String,
    val style: ActionStyle = ActionStyle.DEFAULT,
    val glyph: Glyph? = null,
    /** True when pressing it needs text input (notification quick reply). */
    val needsInput: Boolean = false,
)

/**
 * A chronometer based on a monotonic clock (Android's elapsedRealtime), so wall-clock changes don't skew it.
 * Either [zeroAtElapsed] (running) or [frozenMs] (paused) is set.
 */
data class Chrono(
    val zeroAtElapsed: Long? = null,
    val countDown: Boolean = false,
    val frozenMs: Long? = null,
    /** Total length for count-down timers, used for progress rings. */
    val totalMs: Long? = null,
) {
    fun valueMs(nowElapsed: Long): Long? {
        frozenMs?.let { return it }
        val z = zeroAtElapsed ?: return null
        return if (countDown) (z - nowElapsed).coerceAtLeast(0) else (nowElapsed - z).coerceAtLeast(0)
    }

    val running: Boolean get() = zeroAtElapsed != null && frozenMs == null

    fun progress(nowElapsed: Long): Float? {
        val total = totalMs ?: return null
        if (total <= 0) return null
        val v = valueMs(nowElapsed) ?: return null
        return if (countDown) 1f - v.toFloat() / total else v.toFloat() / total
    }
}

/** Playback details for media activities. Position is extrapolated from [positionAtElapsed]. */
data class MediaPayload(
    val playing: Boolean,
    val positionMs: Long,
    val positionAtElapsed: Long,
    val speed: Float,
    val durationMs: Long,
    val canSeek: Boolean,
    val canSkipPrev: Boolean,
    val canSkipNext: Boolean,
    /** Media-button-only sessions do not say whether they are playing or paused. */
    val playbackKnown: Boolean = true,
) {
    fun positionNow(nowElapsed: Long): Long {
        var p = positionMs
        if (playing) p += ((nowElapsed - positionAtElapsed) * speed).toLong()
        return if (durationMs > 0) p.coerceIn(0, durationMs) else p.coerceAtLeast(0)
    }
}

/**
 * One thing the island can show: a call, a timer, a song, a notification, a charging event...
 * Instances are immutable; providers publish new copies when something changes.
 */
data class IslandActivity(
    /** Stable id, unique across providers (providers prefix it with their own id). */
    val id: String,
    val type: ActivityType,
    val priority: PriorityClass,
    /** Persistent activities stay until their provider removes them; others are transient. */
    val persistent: Boolean,
    val title: String,
    val subtitle: String = "",
    val appName: String = "",
    val packageName: String? = null,
    /** Keys into the platform icon/image cache. */
    val iconKey: String? = null,
    val imageKey: String? = null,
    val glyph: Glyph? = null,
    /** ARGB accent colour for glyphs, time text and waveforms. */
    val accent: Long = WHITE,
    /** Short text for the right side of the compact pill (e.g. "12 min", "84%"). */
    val trailing: String? = null,
    val chrono: Chrono? = null,
    val progress: Float? = null,
    val media: MediaPayload? = null,
    val actions: List<ActivityAction> = emptyList(),
    /** How long a transient activity stays before it is dismissed automatically. */
    val timeoutMs: Long = 4_500,
    /** Content that must be hidden on the lock screen or when privacy mode is on. */
    val sensitive: Boolean = false,
    /** Number of grouped items (e.g. 3 unread messages from one chat). */
    val count: Int = 1,
    /** Opens as a big card when it arrives (accessory connected), then goes away on its own. */
    val popup: Boolean = false,
    /** Shape and finish resolved from the connected audio device, without retaining its address. */
    val accessory: AccessoryStyle? = null,
    /** Keep the battery visible while waiting for a reading, unless the user disabled it. */
    val showAccessoryBattery: Boolean = true,
    /** Separate readings for compatible earbud sets. The overall level remains in [progress]. */
    val earbudBattery: EarbudBattery? = null,
    /** Where the data comes from, shown in diagnostics: native, notification-derived or system. */
    val origin: Origin = Origin.SYSTEM,
) {
    enum class Origin { NATIVE, NOTIFICATION, SYSTEM }

    companion object {
        const val WHITE = 0xFFFFFFFF
        const val RED = 0xFFD71921
        const val GREEN = 0xFF34C759
        const val ORANGE = 0xFFFF9F0A
        const val YELLOW = 0xFFFFD60A
        const val GRAY = 0xFF8E8E93
    }
}

fun formatDuration(ms: Long, roundUp: Boolean = false): String {
    var s = ms / 1000
    if (roundUp && ms % 1000 > 0) s++
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}

package dev.island.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** What a gesture on the island does. */
@Serializable
enum class GestureAction(val label: String) {
    NONE("Do nothing"),
    OPEN_APP("Open the app"),
    EXPAND("Expand"),
    COLLAPSE("Collapse"),
    DISMISS("Dismiss alert"),
    NEXT("Next activity"),
    PREVIOUS("Previous activity"),
    PLAY_PAUSE("Play / pause music"),
    SHOW_STACK("Show all activities"),
    MINIMIZE("Minimize"),
}

@Serializable
enum class Gesture(val label: String) {
    TAP("Single tap"), DOUBLE_TAP("Double tap"), LONG_PRESS("Long press"),
    SWIPE_LEFT("Swipe left"), SWIPE_RIGHT("Swipe right"), SWIPE_UP("Swipe up"), SWIPE_DOWN("Swipe down"),
}

/** App appearance. Every mode except LIGHT, DARK and AMOLED follows the system's light/dark setting. */
@Serializable
enum class ThemeMode(val label: String) {
    SYSTEM("Follow system"), LIGHT("Light"), DARK("Dark"), AMOLED("AMOLED black"),
    MONOCHROME("Nothing monochrome"), DYNAMIC("Material You"), CUSTOM("Custom accent"),
}

/** How expanded island cards are coloured. The compact island is always black around the camera. */
@Serializable
enum class IslandAppearance(val label: String) {
    ALWAYS_BLACK("Always black"), FOLLOW_APP("Follow app theme"), FOLLOW_SYSTEM("Follow system theme"), HIGH_CONTRAST("High contrast"),
}
@Serializable enum class WaveformStyle { DOTS, BARS }
@Serializable enum class AppFilterMode { ALL, ALLOWLIST, BLOCKLIST }

/** Optional system activities a user can switch on or off. */
@Serializable
enum class SystemActivity(val label: String) {
    RINGER("Silent & vibrate mode"),
    DND("Do Not Disturb"),
    FLASHLIGHT("Flashlight"),
    BATTERY_SAVER("Battery saver"),
    CONNECTIVITY("Network & Wi-Fi"),
    MIC_IN_USE("Voice recording (microphone in use)"),
    SCREEN_RECORDING("Screen recording"),
    LOCK("Lock & unlock"),
    AUDIO_OUTPUT("Audio output changes"),
}

/** Live-activity sources a user can switch on or off. */
@Serializable
enum class LiveSource(val label: String, val origin: String) {
    LIVE_UPDATES("Android Live Updates (deliveries, rides, flights, scores…)", "Notification-derived"),
    DOWNLOADS("Downloads & uploads with progress", "Notification-derived"),
    CALENDAR("Upcoming calendar meetings", "Native (calendar permission)"),
    COUNTDOWNS("Your custom countdowns", "Native"),
    TIMERS("Island timers & stopwatch", "Native"),
    CLOCK_APPS("Other clock apps' timers", "Notification-derived"),
}

@Serializable
data class IslandSettings(
    // General
    val enabled: Boolean = true,
    /** Check GitHub for new builds and install them (see Updater). */
    val autoUpdate: Boolean = true,
    /** Notification card for running timers on the lock screen (adds a status-bar icon, so off by default). */
    val timerLockScreenCard: Boolean = false,
    val onboardingDone: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    /** ARGB accent used by [ThemeMode.CUSTOM] in the app and for island alerts. */
    val customAccent: Long = 0xFFD71921,
    val islandAppearance: IslandAppearance = IslandAppearance.ALWAYS_BLACK,
    // Appearance
    val idleVisible: Boolean = true,
    val sizeScale: Float = 1f,
    val expandedMarginDp: Int = 10,
    val outline: Boolean = false,
    val redAccent: Boolean = true,
    val dotMatrixDigits: Boolean = true,
    // Calibration (pixels; 0 radius = automatic)
    val autoCalibrate: Boolean = true,
    val offsetX: Int = 0,
    val offsetY: Int = 0,
    val manualCenterX: Int = 0,
    val manualCenterY: Int = 0,
    val manualRadius: Int = 0,
    // Animation
    val reducedMotion: Boolean = false,
    val bounciness: Float = 0.3f,
    val animationSpeed: Float = 1f,
    val waveformStyle: WaveformStyle = WaveformStyle.DOTS,
    val expandedTimeoutSec: Int = 8,
    // Gestures
    val gestures: Map<Gesture, GestureAction> = DEFAULT_GESTURES,
    val haptics: Boolean = true,
    // Notifications
    val notificationsEnabled: Boolean = true,
    val notificationSeconds: Int = 5,
    val showNotificationContent: Boolean = true,
    val quickReply: Boolean = true,
    val notificationActions: Boolean = true,
    val groupNotifications: Boolean = true,
    val skipSilentNotifications: Boolean = true,
    val appFilterMode: AppFilterMode = AppFilterMode.ALL,
    // Music
    val musicEnabled: Boolean = true,
    val showAlbumArt: Boolean = true,
    val showProgress: Boolean = true,
    val keepPausedSeconds: Int = 60,
    // Calls
    val callsEnabled: Boolean = true,
    val showCallerNumber: Boolean = false,
    val callControls: Boolean = true,
    val missedCalls: Boolean = true,
    // Battery
    val chargingAnimation: Boolean = true,
    val unplugAnimation: Boolean = true,
    val fullyChargedAnimation: Boolean = true,
    val lowBatteryThreshold: Int = 20,
    val showTemperature: Boolean = false,
    val showChargingPower: Boolean = false,
    // Bluetooth
    val bluetoothEnabled: Boolean = true,
    val bluetoothBattery: Boolean = true,
    val bluetoothDisconnect: Boolean = true,
    /** Big card (earbuds drawing, name, battery) when earbuds or headphones connect. */
    val bluetoothPopup: Boolean = true,
    /** Popup style: the bottom card that slides up (true) or the island opening into a card (false). */
    val bluetoothCard: Boolean = false,
    // Navigation
    val navigationEnabled: Boolean = true,
    // Live activities & system activities
    val liveSources: Set<LiveSource> = LiveSource.entries.toSet(),
    /** One-time migration marker: Lock & unlock was switched off for everyone (user feedback, Dec 2026). */
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault
    val lockActivityMigrated: Boolean = true,
    /** Set once the SMS app has been switched off by default (user choice: every app on except Messages). */
    val smsDefaultOffApplied: Boolean = false,
    /** Lock & unlock is off by default: no padlock on the idle pill and no "Unlocked" text. */
    val systemActivities: Set<SystemActivity> = SystemActivity.entries.toSet() - SystemActivity.CONNECTIVITY - SystemActivity.LOCK,
    // Priority
    val priorityOrder: String = PriorityOrder().serialize(),
    // Privacy & lock screen
    val redactOnLockScreen: Boolean = true,
    val privacyMode: Boolean = false,
    val appLock: Boolean = false,
    val showOnLockScreen: Boolean = true,
    // Do Not Disturb
    val respectDnd: Boolean = true,
    // Performance
    val alertsOverFullscreen: Boolean = true,
    /** Hide the island while the notification shade is pulled down (off: it stays on top, like Apple's). */
    val hideInShade: Boolean = false,
    /** Brief opening-padlock animation on the island when the phone is unlocked (icon only, no text). */
    val unlockAnimation: Boolean = true,
    val maxAnimationFps: Int = 0,
    val lowPowerAnimations: Boolean = true,
    // Accessibility
    val largeText: Boolean = false,
    val highContrast: Boolean = false,
) {
    fun gesture(g: Gesture): GestureAction = gestures[g] ?: DEFAULT_GESTURES[g] ?: GestureAction.NONE

    companion object {
        val DEFAULT_GESTURES: Map<Gesture, GestureAction> = mapOf(
            Gesture.TAP to GestureAction.OPEN_APP,
            Gesture.DOUBLE_TAP to GestureAction.NONE,
            Gesture.LONG_PRESS to GestureAction.EXPAND,
            Gesture.SWIPE_LEFT to GestureAction.NEXT,
            Gesture.SWIPE_RIGHT to GestureAction.PREVIOUS,
            Gesture.SWIPE_UP to GestureAction.DISMISS,
            Gesture.SWIPE_DOWN to GestureAction.EXPAND,
        )

        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false; coerceInputValues = true }

        fun decode(s: String?): IslandSettings =
            if (s.isNullOrBlank()) IslandSettings()
            else runCatching { json.decodeFromString(serializer(), s).migrated(s) }.getOrDefault(IslandSettings())

        /** Upgrades settings saved by older versions (which lack the marker key). Each step happens once. */
        private fun IslandSettings.migrated(raw: String): IslandSettings =
            if ("\"lockActivityMigrated\"" in raw) this
            else copy(systemActivities = systemActivities - SystemActivity.LOCK)

        fun encode(s: IslandSettings): String = json.encodeToString(serializer(), s)

        private const val BACKUP_FORMAT = "nothing-island-settings"
        private val pretty = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = true; coerceInputValues = true }

        /** Settings backup file: every value written out, wrapped with a format marker and version. */
        fun exportBackup(s: IslandSettings): String {
            val body = pretty.encodeToJsonElement(serializer(), s)
            return pretty.encodeToString(
                kotlinx.serialization.json.JsonObject.serializer(),
                kotlinx.serialization.json.buildJsonObject {
                    put("format", kotlinx.serialization.json.JsonPrimitive(BACKUP_FORMAT))
                    put("version", kotlinx.serialization.json.JsonPrimitive(1))
                    put("settings", body)
                },
            )
        }

        /**
         * Reads a backup made by [exportBackup]. Fails (instead of silently resetting) when the file is not a backup,
         * so a wrong file can't wipe the user's settings. Unknown keys from newer versions are ignored.
         */
        fun importBackup(text: String): Result<IslandSettings> = runCatching {
            val root = pretty.parseToJsonElement(text) as? kotlinx.serialization.json.JsonObject
                ?: error("Not a settings backup")
            val format = (root["format"] as? kotlinx.serialization.json.JsonPrimitive)?.content
            require(format == BACKUP_FORMAT) { "Not a Nothing Island settings backup" }
            val body = root["settings"] ?: error("The backup has no settings")
            pretty.decodeFromJsonElement(serializer(), body)
        }
    }
}

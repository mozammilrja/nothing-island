package dev.island.ui.screens

import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.unit.dp
import dev.island.designsystem.Gap
import dev.island.designsystem.PillButton
import dev.island.designsystem.SwatchRow
import dev.island.model.IslandSettings
import dev.island.model.IslandAppearance
import android.Manifest
import android.app.NotificationManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.island.AppViewModel
import dev.island.SystemStatus
import dev.island.designsystem.ChoiceRow
import dev.island.designsystem.InfoRow
import dev.island.designsystem.IntSliderRow
import dev.island.designsystem.IslandScreen
import dev.island.designsystem.NavRow
import dev.island.designsystem.SliderRow
import dev.island.designsystem.StatusRow
import dev.island.designsystem.SwitchRow
import dev.island.designsystem.section
import dev.island.model.AppFilterMode
import dev.island.model.Gesture
import dev.island.model.GestureAction
import dev.island.model.LiveSource
import dev.island.model.SystemActivity
import dev.island.model.ThemeMode
import dev.island.model.WaveformStyle
import dev.island.openSettings
import dev.island.ui.Routes
import kotlin.math.roundToInt

@Composable
fun AppearanceScreen(vm: AppViewModel, back: () -> Unit) {
    val s = vm.settingsOrNull() ?: return
    IslandScreen("Appearance", back) {
        section("App")
        item { ChoiceRow("Theme", ThemeMode.entries, s.themeMode, { it.label }, { v -> vm.update { it.copy(themeMode = v) } }) }
        if (s.themeMode == ThemeMode.CUSTOM) item {
            SwatchRow("Accent", ACCENTS, s.customAccent) { v -> vm.update { it.copy(customAccent = v) } }
        }
        section("Island", "The island stays black around the camera. Expanded cards can follow a theme.")
        item { ChoiceRow("Expanded cards", IslandAppearance.entries, s.islandAppearance, { it.label }, { v -> vm.update { it.copy(islandAppearance = v) } }) }
        item { SwitchRow("Show when idle", s.idleVisible, { v -> vm.update { it.copy(idleVisible = v) } }, "A small ring around the camera when nothing is happening") }
        item { SwitchRow("Outline", s.outline, { v -> vm.update { it.copy(outline = v) } }, "Thin border, useful on dark wallpapers") }
        item { SwitchRow("Red accent", s.redAccent, { v -> vm.update { it.copy(redAccent = v) } }, "Recording dot, alerts and badges use the accent (Nothing red, or your custom accent)") }
        item { SwitchRow("Dot-matrix digits", s.dotMatrixDigits, { v -> vm.update { it.copy(dotMatrixDigits = v) } }, "Timers and clocks use the dot font") }
        item {
            Gap(8.dp)
            PillButton("Reset appearance", onClick = {
                val d = IslandSettings()
                vm.update {
                    it.copy(themeMode = d.themeMode, customAccent = d.customAccent, islandAppearance = d.islandAppearance, idleVisible = d.idleVisible,
                        outline = d.outline, redAccent = d.redAccent, dotMatrixDigits = d.dotMatrixDigits)
                }
            })
        }
    }
}

/** Accent presets for the custom theme; each is readable on both black and white. */
private val ACCENTS = listOf(
    "Nothing red" to 0xFFD71921, "Orange" to 0xFFE8590C, "Amber" to 0xFFB7791F, "Green" to 0xFF2F9E44,
    "Teal" to 0xFF0C8599, "Blue" to 0xFF1C7ED6, "Violet" to 0xFF7048E8, "Pink" to 0xFFD6336C,
)

@Composable
fun PositionScreen(vm: AppViewModel, back: () -> Unit, go: (String) -> Unit) {
    val s = vm.settingsOrNull() ?: return
    IslandScreen("Position & size", back) {
        section("Size")
        item { SliderRow("Island size", s.sizeScale, 0.8f..1.3f, { v -> vm.update { it.copy(sizeScale = v) } }, format = { "${(it * 100).roundToInt()}%" }) }
        item { IntSliderRow("Expanded side margin", s.expandedMarginDp, 4..32, { v -> vm.update { it.copy(expandedMarginDp = v) } }, " dp") }
        section("Position")
        item { NavRow("Calibrate around the camera", "Offsets: ${s.offsetX}, ${s.offsetY} px") { go(Routes.CALIBRATION) } }
    }
}

@Composable
fun AnimationScreen(vm: AppViewModel, back: () -> Unit) {
    val s = vm.settingsOrNull() ?: return
    IslandScreen("Animation", back) {
        section("Motion")
        item { SwitchRow("Reduce motion", s.reducedMotion, { v -> vm.update { it.copy(reducedMotion = v) } }, "Cross-fade instead of springing. Also follows the system animation setting.") }
        item { SliderRow("Bounciness", s.bounciness, 0f..1f, { v -> vm.update { it.copy(bounciness = v) } }, format = { "${(it * 100).roundToInt()}%" }) }
        item { SliderRow("Speed", s.animationSpeed, 0.5f..2f, { v -> vm.update { it.copy(animationSpeed = v) } }, format = { "%.1f×".format(it) }) }
        section("Behaviour")
        item { IntSliderRow("Collapse expanded island after", s.expandedTimeoutSec, 3..30, { v -> vm.update { it.copy(expandedTimeoutSec = v) } }, " s") }
        item { ChoiceRow("Music waveform", WaveformStyle.entries, s.waveformStyle, { it.name.lowercase().replaceFirstChar(Char::uppercase) }, { v -> vm.update { it.copy(waveformStyle = v) } }, "Decorative; follows play state, not the audio") }
    }
}

@Composable
fun GesturesScreen(vm: AppViewModel, back: () -> Unit) {
    val s = vm.settingsOrNull() ?: return
    IslandScreen("Gestures", back) {
        section("On the island", "Buttons inside the expanded island always do what they show.")
        Gesture.entries.forEach { g ->
            item(key = g.name) {
                ChoiceRow(g.label, GestureAction.entries, s.gesture(g), { it.label }, { v -> vm.update { it.copy(gestures = it.gestures + (g to v)) } })
            }
        }
        section("Feedback")
        item { SwitchRow("Haptics", s.haptics, { v -> vm.update { it.copy(haptics = v) } }) }
        item { NavRow("Restore defaults") { vm.update { it.copy(gestures = dev.island.model.IslandSettings.DEFAULT_GESTURES) } } }
    }
}

@Composable
fun NotificationsScreen(vm: AppViewModel, back: () -> Unit, go: (String) -> Unit) {
    val s = vm.settingsOrNull() ?: return
    IslandScreen("Notifications", back) {
        item { SwitchRow("Show notifications", s.notificationsEnabled, { v -> vm.update { it.copy(notificationsEnabled = v) } }) }
        section("Preview")
        item { IntSliderRow("Show for", s.notificationSeconds, 2..15, { v -> vm.update { it.copy(notificationSeconds = v) } }, " s") }
        item { SwitchRow("Show message text", s.showNotificationContent, { v -> vm.update { it.copy(showNotificationContent = v) } }, "Off shows only the app and sender") }
        item { SwitchRow("Action buttons", s.notificationActions, { v -> vm.update { it.copy(notificationActions = v) } }) }
        item { SwitchRow("Quick reply", s.quickReply, { v -> vm.update { it.copy(quickReply = v) } }, "Reply from the island when the app supports it") }
        item { SwitchRow("Group bursts", s.groupNotifications, { v -> vm.update { it.copy(groupNotifications = v) } }, "Several messages from one app show as one with a count") }
        item { SwitchRow("Skip silent notifications", s.skipSilentNotifications, { v -> vm.update { it.copy(skipSilentNotifications = v) } }) }
        section("Apps")
        item { ChoiceRow("Which apps", AppFilterMode.entries, s.appFilterMode, { when (it) { AppFilterMode.ALL -> "All apps"; AppFilterMode.ALLOWLIST -> "Only selected"; AppFilterMode.BLOCKLIST -> "All except blocked" } }, { v -> vm.update { it.copy(appFilterMode = v) } }) }
        item { NavRow("Choose apps") { go(Routes.APPS) } }
    }
}

@Composable
fun MusicScreen(vm: AppViewModel, back: () -> Unit) {
    val s = vm.settingsOrNull() ?: return
    IslandScreen("Music", back) {
        item { SwitchRow("Show music", s.musicEnabled, { v -> vm.update { it.copy(musicEnabled = v) } }, "From any app with a media session") }
        section("Display")
        item { SwitchRow("Album art", s.showAlbumArt, { v -> vm.update { it.copy(showAlbumArt = v) } }) }
        item { SwitchRow("Progress bar", s.showProgress, { v -> vm.update { it.copy(showProgress = v) } }) }
        item { ChoiceRow("Waveform", WaveformStyle.entries, s.waveformStyle, { it.name.lowercase().replaceFirstChar(Char::uppercase) }, { v -> vm.update { it.copy(waveformStyle = v) } }) }
        item { IntSliderRow("Keep paused music for", s.keepPausedSeconds, 0..300, { v -> vm.update { it.copy(keepPausedSeconds = v) } }, " s") }
    }
}

@Composable
fun CallsScreen(vm: AppViewModel, back: () -> Unit) {
    val s = vm.settingsOrNull() ?: return
    val st by vm.status.collectAsStateWithLifecycle()
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { vm.onPermissionsChanged() }
    IslandScreen("Calls", back) {
        item { SwitchRow("Show calls", s.callsEnabled, { v -> vm.update { it.copy(callsEnabled = v) } }) }
        item { SwitchRow("Answer & end buttons", s.callControls, { v -> vm.update { it.copy(callControls = v) } }) }
        item { SwitchRow("Show number for unknown callers", s.showCallerNumber, { v -> vm.update { it.copy(showCallerNumber = v) } }) }
        item { SwitchRow("Missed calls", s.missedCalls, { v -> vm.update { it.copy(missedCalls = v) } }) }
        section("Permissions", "Calls from the phone app's notification work without these. They add call state for dialers that don't post one, and answering from the island.")
        item {
            StatusRow("Phone state", st.phone, "Know when a call starts and ends", "Allow") { request.launch(arrayOf(Manifest.permission.READ_PHONE_STATE)) }
        }
        item {
            StatusRow("Answer calls", st.answerCalls, "Accept and end calls from the island", "Allow") { request.launch(arrayOf(Manifest.permission.ANSWER_PHONE_CALLS)) }
        }
    }
}

@Composable
fun BatteryScreen(vm: AppViewModel, back: () -> Unit) {
    val s = vm.settingsOrNull() ?: return
    IslandScreen("Battery & charging", back) {
        item { SwitchRow("Charging animation", s.chargingAnimation, { v -> vm.update { it.copy(chargingAnimation = v) } }) }
        item { SwitchRow("Unplugged", s.unplugAnimation, { v -> vm.update { it.copy(unplugAnimation = v) } }) }
        item { SwitchRow("Fully charged", s.fullyChargedAnimation, { v -> vm.update { it.copy(fullyChargedAnimation = v) } }) }
        item { IntSliderRow("Low battery alert at", s.lowBatteryThreshold, 5..50, { v -> vm.update { it.copy(lowBatteryThreshold = v) } }, "%") }
        section("Details", "Shown only when your phone reports them. No estimates are made up.")
        item { SwitchRow("Battery temperature", s.showTemperature, { v -> vm.update { it.copy(showTemperature = v) } }) }
        item {
            val w = vm.runtime.battery.chargingWatts()
            SwitchRow("Measured charging power", s.showChargingPower, { v -> vm.update { it.copy(showChargingPower = v) } },
                if (w != null) "Now: %.1f W (from current × voltage)".format(w) else "Not reported right now")
        }
        item { NavRow("Preview charging") { vm.runtime.battery.preview() } }
    }
}

@Composable
fun BluetoothScreen(vm: AppViewModel, back: () -> Unit) {
    val s = vm.settingsOrNull() ?: return
    val st by vm.status.collectAsStateWithLifecycle()
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { vm.onPermissionsChanged() }
    IslandScreen("Bluetooth", back) {
        item { StatusRow("Bluetooth permission", st.bluetooth, "Needed to see device names", "Allow") { request.launch(Manifest.permission.BLUETOOTH_CONNECT) } }
        item { SwitchRow("Earbuds & speakers", s.bluetoothEnabled, { v -> vm.update { it.copy(bluetoothEnabled = v) } }) }
        item { SwitchRow("Battery level", s.bluetoothBattery, { v -> vm.update { it.copy(bluetoothBattery = v) } }, "When the device reports it to Android") }
        item { SwitchRow("Popup when connected", s.bluetoothPopup, { v -> vm.update { it.copy(bluetoothPopup = v) } }, "Show the device name and available battery level") }
        if (s.bluetoothPopup) {
            item {
                ChoiceRow("Popup position", listOf(false, true), s.bluetoothCard,
                    { bottom -> if (bottom) "Bottom" else "Top island" },
                    { bottom -> vm.update { it.copy(bluetoothCard = bottom) } })
            }
            if (s.bluetoothEnabled && st.overlayRunning && s.enabled) {
                item { NavRow("Preview earbuds popup") { vm.runtime.bluetooth.preview() } }
            }
        }
        item { SwitchRow("Disconnect", s.bluetoothDisconnect, { v -> vm.update { it.copy(bluetoothDisconnect = v) } }) }
    }
}

@Composable
fun NavigationScreen(vm: AppViewModel, back: () -> Unit) {
    val s = vm.settingsOrNull() ?: return
    val ctx = LocalContext.current
    // Re-checked each time the screen resumes, so returning from system settings updates the list.
    var blocked by remember { mutableStateOf(emptyList<Pair<String, String>>()) }
    PollWhileResumed(2_000) { blocked = blockedNavigationApps(ctx) }
    IslandScreen("Navigation", back) {
        item { SwitchRow("Turn-by-turn", s.navigationEnabled, { v -> vm.update { it.copy(navigationEnabled = v) } }) }
        if (blocked.isNotEmpty()) {
            section("Needs your attention", "These apps can't post notifications, so their directions can't reach the island.")
            blocked.forEach { (pkg, label) ->
                item(key = "nav-$pkg") {
                    StatusRow("$label notifications are off", false, "Allow them to see turns on the island", "Allow") {
                        runCatching {
                            ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, pkg)
                                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                    }
                }
            }
        }
        section("How it works")
        item { InfoText("Directions come from the navigation app's ongoing notification (Google Maps, Waze and others): the turn arrow, distance and street. If an app doesn't post one, there's nothing to show.") }
    }
}

@Composable
fun LiveActivitiesScreen(vm: AppViewModel, back: () -> Unit, go: (String) -> Unit) {
    val s = vm.settingsOrNull() ?: return
    val st by vm.status.collectAsStateWithLifecycle()
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { vm.onPermissionsChanged() }
    IslandScreen("Live activities", back) {
        section("Sources")
        LiveSource.entries.forEach { src ->
            item(key = src.name) {
                SwitchRow(src.label, src in s.liveSources, { on -> vm.update { it.copy(liveSources = if (on) it.liveSources + src else it.liveSources - src) } }, src.origin)
            }
        }
        if (LiveSource.CALENDAR in s.liveSources) item {
            StatusRow("Calendar permission", st.calendar, "Needed for meetings", "Allow") { request.launch(Manifest.permission.READ_CALENDAR) }
        }
        section("Your countdowns")
        item { NavRow("Manage countdowns") { go(Routes.COUNTDOWNS) } }
        item { NavRow("Timer & stopwatch") { go(Routes.TIMER) } }
    }
}

@Composable
fun SystemActivitiesScreen(vm: AppViewModel, back: () -> Unit) {
    val s = vm.settingsOrNull() ?: return
    IslandScreen("System activities", back) {
        section("Show in the island")
        SystemActivity.entries.forEach { a ->
            item(key = a.name) {
                SwitchRow(a.label, a in s.systemActivities, { on -> vm.update { it.copy(systemActivities = if (on) it.systemActivities + a else it.systemActivities - a) } },
                    when (a) {
                        SystemActivity.SCREEN_RECORDING -> "Android 15+: only when this app is being recorded"
                        SystemActivity.MIC_IN_USE -> "Shows that an app is recording, not what"
                        else -> null
                    })
            }
        }
    }
}

@Composable
fun PrivacyScreen(vm: AppViewModel, back: () -> Unit) {
    val s = vm.settingsOrNull() ?: return
    val context = LocalContext.current
    IslandScreen("Privacy", back) {
        item { SwitchRow("Privacy mode", s.privacyMode, { v -> vm.update { it.copy(privacyMode = v) } }, "Hide message text and names everywhere") }
        item { SwitchRow("Hide content on lock screen", s.redactOnLockScreen, { v -> vm.update { it.copy(redactOnLockScreen = v) } }) }
        item {
            SwitchRow("App lock", s.appLock, { enabled ->
                if (enabled && !SystemStatus.hasDeviceLock(context)) context.openSettings(SystemStatus.securitySettings())
                else vm.update { it.copy(appLock = enabled) }
            }, "Use a fingerprint, face or screen lock to open the app. Set up a screen lock first.")
        }
        section("What is kept")
        item { InfoText("Notification content stays in memory. Settings, timers, countdowns, app rules, widget preferences, fitness records and diagnostic events are stored on this device. Weather, album artwork and update checks can use the internet.") }
    }
}

@Composable
fun LockScreenSettings(vm: AppViewModel, back: () -> Unit) {
    val s = vm.settingsOrNull() ?: return
    IslandScreen("Lock screen", back) {
        item { SwitchRow("Show on lock screen", s.showOnLockScreen, { v -> vm.update { it.copy(showOnLockScreen = v) } }) }
        item { SwitchRow("Hide content when locked", s.redactOnLockScreen, { v -> vm.update { it.copy(redactOnLockScreen = v) } }) }
        item {
            SwitchRow("Lock & unlock animation", SystemActivity.LOCK in s.systemActivities, { on ->
                vm.update { it.copy(systemActivities = if (on) it.systemActivities + SystemActivity.LOCK else it.systemActivities - SystemActivity.LOCK) }
            })
        }
        section("Security screens")
        item { InfoText("The island always hides over PIN entry, biometric prompts, permission dialogs and the package installer.") }
    }
}

@Composable
fun DndScreen(vm: AppViewModel, back: () -> Unit) {
    val s = vm.settingsOrNull() ?: return
    val context = LocalContext.current
    val filter = context.getSystemService(NotificationManager::class.java).currentInterruptionFilter
    IslandScreen("Do Not Disturb", back) {
        item { InfoRow("Now", if (filter == NotificationManager.INTERRUPTION_FILTER_ALL) "Off" else "On") }
        item { SwitchRow("Respect Do Not Disturb", s.respectDnd, { v -> vm.update { it.copy(respectDnd = v) } }, "Silence notification previews that Android would silence") }
        item {
            SwitchRow("Show when DND turns on or off", SystemActivity.DND in s.systemActivities, { on ->
                vm.update { it.copy(systemActivities = if (on) it.systemActivities + SystemActivity.DND else it.systemActivities - SystemActivity.DND) }
            })
        }
        item { NavRow("Do Not Disturb settings") { context.openSettings(SystemStatus.dndSettings()) } }
    }
}

@Composable
fun AccessibilityScreen(vm: AppViewModel, back: () -> Unit) {
    val s = vm.settingsOrNull() ?: return
    IslandScreen("Accessibility", back) {
        item { SwitchRow("Larger text", s.largeText, { v -> vm.update { it.copy(largeText = v) } }, "Increase text size in menus and settings") }
        item { SwitchRow("Reduce motion", s.reducedMotion, { v -> vm.update { it.copy(reducedMotion = v) } }) }
        item { SwitchRow("High contrast island", s.highContrast, { v -> vm.update { it.copy(highContrast = v) } }, "Adds an outline so the island stands out") }
        item { SwitchRow("Haptics", s.haptics, { v -> vm.update { it.copy(haptics = v) } }) }
        section("Screen readers")
        item { InfoText("The island describes its content to TalkBack. Its buttons can be reached and activated by touch exploration.") }
    }
}

/** Installed navigation apps whose notifications are blocked (the island reads directions from them). */
private fun blockedNavigationApps(ctx: android.content.Context): List<Pair<String, String>> {
    val pm = ctx.packageManager
    return dev.island.integrations.NotificationProvider.NAV_PACKAGES.mapNotNull { pkg ->
        val info = runCatching { pm.getApplicationInfo(pkg, 0) }.getOrNull() ?: return@mapNotNull null
        val granted = pm.checkPermission(android.Manifest.permission.POST_NOTIFICATIONS, pkg) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (granted) null else pkg to pm.getApplicationLabel(info).toString()
    }
}

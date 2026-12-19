# Feature matrix

Device used for verification: Nothing Phone (2a), Android 17 (API 37), over wireless adb.

Statuses:
**Verified** = Implemented and verified ·
**Needs device check** = Implemented but requires physical device verification ·
**Partial (Android)** = Partially supported by Android ·
**External** = Requires external integration ·
**Restricted** = Restricted by Android ·
**Not implemented**

## Island core
| Feature | Status | Notes |
|---|---|---|
| Island anchored to the camera cutout | Verified | From `DisplayCutout`; UI Automator checks position |
| Manual calibration (offsets, manual cutout) | Verified | Applied live from settings |
| Idle ring | Verified | |
| Compact / dual (bubble) layouts | Verified | Timer + stopwatch shown together |
| Expanded / interactive layouts with buttons | Verified | Timer and stopwatch actions tapped on device |
| Multiple / stack list | Needs device check | Unit-tested in the orchestrator |
| Minimal mode | Needs device check | Unit-tested |
| Error state (notification access off) | Needs device check | Health check every 30 s |
| Spring morphing, reduced-motion cross-fade | Verified | Follows system animator scale |
| Stays above the notification shade (hide is optional) | Verified | Seen on the Phone (2a); Privacy & behaviour setting "Hide when the shade is open" restores hiding |
| Landscape island | Verified | Two test players appeared at the top centre. The bubble opened the selected player's controls |
| Show over fullscreen apps | Needs device check | Controls alerts in both orientations and media in landscape. The engine test covers both switch settings |
| Hide over security screens | Needs device check | Package and window-title based |
| Lock-screen redaction | Needs device check | Unit-tested |
| Gesture configuration (7 gestures, 10 actions) | Verified | Tap, long press, outside-tap collapse used on device |
| Haptics | Verified | |
| Live preview inside the app | Verified | |
| Settings export / import | Needs device check | JSON file through the system file picker; a file that is not a backup is rejected and settings stay as they were (unit-tested) |
| Bottom navigation (Home, Activities, Appearance, Settings) | Verified | Seen on the Phone (2a) |

## Integrations
| Feature | Status | Notes |
|---|---|---|
| Notification previews | Verified | Shell test notification shown expanded with two wrapped lines on the Phone (2a) |
| Notification actions | Needs device check | |
| Quick reply (RemoteInput) | Needs device check | Needs a messaging app that offers reply |
| App allow/block lists | Needs device check | |
| Respect Do Not Disturb | Needs device check | Uses listener interruption filter |
| Two media sessions | Verified | `DualPlayerTest` checked separate artwork, pause and launch targets for two sessions from one app in portrait and landscape |
| Browser and music app | Partial (Android) | Each player needs its own session. Reopening a specific tab depends on a launch action from the browser |
| Music progress, seek and widget controls | Needs device check | Verify the displayed track and controls when playback switches apps |
| Incoming / ongoing / missed calls | Needs device check | Needs a real call |
| Answer / end from the island | Partial (Android) | Uses the call notification's actions, or `TelecomManager` with ANSWER_PHONE_CALLS |
| Native timers (start, pause, +1 min, cancel, ring, stop) | Verified | Exact alarm, rings with alarm sound, Stop from island |
| Stopwatch (start, pause, lap, reset) | Verified | |
| Timers survive app update / reboot | Partial (Android) | Survived reinstall on device; reboot repair is unit-tested. Android clears alarms on update, they are re-armed on boot only |
| Other clock apps' timers | Partial (Android) | Works for apps that post a chronometer or Android 16+ MetricStyle notification (Google Clock verified earlier) |
| Navigation turn-by-turn | Verified (Google Maps) | Read from the ongoing `navigation` notification (Maps 2026 uses `ProgressStyle`: title = turn, sub text = arrival). Compact: arrow + arrival time; expanded: turn, arrival, Exit navigation (tapped on device, ended the route). Needs the navigation app's notifications to be allowed: the Navigation screen warns when they are blocked |
| Android Live Updates | Partial (Android) | Android 16+ promoted ongoing notifications only |
| Downloads / uploads with progress | Partial (Android) | From progress notifications |
| Calendar meetings | Needs device check | READ_CALENDAR |
| Custom countdowns | Needs device check | CRUD screen built |
| Charging, unplugged, full, low battery | Verified (charging, low) | Simulated with `dumpsys battery` on the Phone (2a): low-battery and charging pills shown; full not captured because a battery-saver alert took its place |
| Charging power in watts | Partial (Android) | Only when the device reports current and voltage; never estimated |
| Charging time remaining | Restricted | Not exposed reliably; not shown |
| Bluetooth audio connect / disconnect | Needs device check | |
| Earbuds popup preview | Verified | Top island showed “realme Buds Air6 Pro” without a preview suffix |
| realme Buds Air6 Pro batteries | Verified | The top card showed separate left bud, case and right bud icons and percentages. Missing readings show a dash |
| Other Bluetooth battery levels | Partial (Android) | Only when the headset reports a level to Android |
| Ringer / silent | Verified | Silent and Vibrate pills seen on the Phone (2a) |
| DND on/off, flashlight, battery saver | Needs device check | |
| Microphone in use | Partial (Android) | Shows that some app records, not which |
| Screen recording | Restricted | Android 15+ only reports recording of this app |
| Unlock animation / app lock | Needs device check | System BiometricPrompt only |

## Widgets & Widget Studio (40 widgets)
| Feature | Status | Notes |
|---|---|---|
| 40 widgets × size-distinct layout variants (`CLOCK_*`, `WEATHER_*`, `BATTERY_*`, `MUSIC_*`, `CALENDAR_*`, `SYSTEM_*`, `PROD_*`, `FITNESS_*`, `ISLAND_*`, `SMART_CONTEXT`) | Verified (gallery & JVM) | `WidgetGalleryTest` renders and bounds-checks 264 PNGs (`0` issues); duplicate widgets removed (`44 -> 40`) |
| 11 per-widget design collections & custom accent/transparency/border/typography | Verified (gallery & JVM) | `WidgetThemes`, `WidgetStyleConfig`, `SmartWidgetTest` |
| **Smart Context** priority-ordered adaptive widget | Verified (gallery & JVM) | Adapts to Music, Charging, Calendar, Weather, Timers, Bluetooth, Island; `WidgetGalleryTest.smartContextSwitchesByPriorityAndFallback` |
| Widget Studio (search, category/favorite filters, collections, Smart Config) | Verified (UI & visual) | Live mini-widget previews per collection; `WidgetStudioUiTest` 1/1 & `ComponentsUiTest` 3/3 passed on Phone (2a); visually inspected on device (`studio_v3_top.png`) |
| Weather telemetry (`Open-Meteo` forecast & city search) | Needs device check | `WeatherProvider` unit-tested with cached snapshots; live HTTP fetch requires unlocked network verification |
| System telemetry (CPU core freqs/thermal, RAM, storage, network link & Rx/Tx) | Partial (Android) | On Phone (2a), `/proc/stat` is SELinux-denied, so CPU widget reports real `/sys/devices/system/cpu/cpu*/cpufreq` frequencies and thermal state rather than fabricated utilization |
| Habits & daily step history (`Room` v2 `MIGRATION_1_2`) | Verified (Room DAO) | `DatabaseTest` 4/4 passed on Phone (2a); `TYPE_STEP_COUNTER` widget requires `ACTIVITY_RECOGNITION` grant |

## Platform
| Feature | Status | Notes |
|---|---|---|
| Drawing above the status bar with `TYPE_APPLICATION_OVERLAY` | Restricted | Taps go to the shade; accessibility overlay used instead |
| Replacing System UI / reading other apps' state | Restricted | Not attempted |
| Root / hidden APIs | Not implemented | By design |

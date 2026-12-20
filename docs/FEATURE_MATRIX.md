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

## Widgets & Widget Studio (52 widgets)
| Feature | Status | Notes |
|---|---|---|
| 52 widgets × size-distinct layout variants (`CLOCK_*`, `WEATHER_*`, `BATTERY_*`, `MUSIC_*`, `CALENDAR_*`, `SYSTEM_*`, `PROD_*`, `FITNESS_*` (15 kinds), `ISLAND_*`, `SMART_CONTEXT`) | Verified (gallery, device & JVM) | Consolidated into 10 category AppWidget providers (`Clock`, `Weather`, `Battery`, `Music`, `Calendar`, `System`, `Productivity`, `Fitness`, `Dynamic Island`, `Smart Context`) with `WidgetConfigureActivity` style picker and grouped Widget Studio sections; `WidgetGalleryTest` renders/checks 312 PNGs (`0` issues) |
| 11 per-widget design collections & custom accent/transparency/border/typography | Verified (gallery & JVM) | `WidgetThemes`, `WidgetStyleConfig`, `SmartWidgetTest` |
| **Smart Context** priority-ordered adaptive widget | Verified (gallery & JVM) | Adapts to Music, Charging, Calendar, Weather, Timers, Bluetooth, Island; `WidgetGalleryTest.smartContextSwitchesByPriorityAndFallback` |
| Widget Studio (search, category/favorite filters, collections, Smart Config) | Verified (UI & visual) | Live mini-widget previews per collection; `WidgetStudioUiTest` 1/1 & `ComponentsUiTest` 3/3 passed on Phone (2a) |
| Nothing Weather sync | Verified | Phone (2a), Nothing Weather 3.6.2. An optional service reads five visible fields for the matching city. Current conditions fall back to Open-Meteo after one hour, when disabled or when the city differs |
| Weather telemetry (Open-Meteo) | Verified for local forecast and fallback | Unit tests cover location changes, late responses and offline cache. Search and AQI use Open-Meteo independently of weather sync |
| System telemetry (CPU core freqs/thermal, RAM, storage, network link & Rx/Tx) | Partial (Android) | On Phone (2a), `/proc/stat` is SELinux-denied, so CPU widget reports real `/sys/devices/system/cpu/cpu*/cpufreq` frequencies and thermal state rather than fabricated utilization |
| Room v3 (`MIGRATION_2_3`, 18 Fitness tables + habits/steps/countdowns) | Verified (Room DAO) | `DatabaseTest` 6/6 passed on Phone (2a) including `MIGRATION_2_3` table verification & DAO round-trips |

## Apple Fitness-Inspired Module (`:feature:fitness`)
| Feature | Status | Notes |
|---|---|---|
| Single **Fitness** primary navigation tab (no secondary bottom bar) | Verified (device & UI test) | Visually verified on Phone (2a) (`live_fitness/fitness.png`); `FitnessScreenUiTest` 5/5 passed |
| Summary dashboard (Activity Rings, Move/Exercise/Steps metrics, Weekly Rings, card reorder/hide/restore) | Verified (UI & visual) | Persisted in Room `fitness_profile`; `Edit Summary` sheet verified in `FitnessScreenUiTest` |
| Recent Activity and workout history | Verified on Phone (2a) and emulator | Two latest completed workouts, day labels, details and All Workouts. Run and strength examples are test fixtures only. |
| Workout shortcuts and session controls | Verified on emulator | Walk, Run and Lift open distinct presets. An open goal has no fabricated target. Tested pause, resume, finish and history. Outdoor GPS accuracy remains a field check. |
| Step counter, hourly aggregation, active & resting BMR calories, weekday goals | Verified (JVM & UI) | `FitnessTrackerEngine` (`TYPE_STEP_COUNTER`/`DETECTOR`); unit tests verify BMR & MET calorie math |
| Workout hub (21 types), GPS engine, km splits, GPX export, Epley 1RM, 30+ exercises, interactive `FitnessMuscleMap`, 4 routines | Verified (JVM, UI & visual) | Live `Exercise Library` + `Workouts` visually verified on Phone (2a); `FitnessEngineTest` covers 1RM, overload hints & GPX |
| Offline Nutrition (42 Indian & international foods, barcodes, recipes) & Hydration (+200..750 ml, undo, beverage factors) | Verified (UI & visual) | Visually verified (`live_fitness/fitness_nutrition.png`, `fitness_hydration.png`); `FitnessScreenUiTest` covers Indian food filtering & quick hydration |
| Manual Sleep, Body Measurements, Recovery Score & Guided Box Breathing on Nothing Island | Verified (device & visual) | Live box-breathing countdown (`4:59` + cyan lotus glyph) captured on Phone (2a) notch (`island_mindful_compact.png`); never fabricates unavailable vitals |
| Trends, Calendar & 19 data-driven metallic/etched Awards | Verified (JVM & visual) | `First Workout` badge unlock observed on Phone (2a) (`fitness_awards.png`); `AwardCatalog` unit-tested |
| 15 Fitness home-screen widgets (Dark & Light, `2x1` / `4x1` / `2x2` / `4x2`) | Verified (gallery) | 312 PNG gallery run cleanly (`sheet_fitness_2x2.png`, `sheet_fitness_4x1.png`, `sheet_fitness_light.png`) |

## Platform
| Feature | Status | Notes |
|---|---|---|
| Drawing above the status bar with `TYPE_APPLICATION_OVERLAY` | Restricted | Taps go to the shade; accessibility overlay used instead |
| Replacing System UI / reading other apps' state | Restricted | Not attempted |
| Root / hidden APIs | Not implemented | By design |

# Visual test report

Both `IslandGalleryTest` methods passed on the Nothing Phone (2a) for the earbud battery update on 2026-12-19.
`renderGallery()` includes the realme Buds Air6 Pro popup with all three readings, a missing case level and
pending readings. `renderDeviceProfiles()` renders selected layouts with several simulated displays and cutouts.
Each writes a `manifest.tsv` alongside the PNGs. Checks cover clipping at the top and bottom edges, content under
the portrait camera and the single battery icon's outline and fill. There is no screenshot baseline comparison.

For the current list of images and profiles, see
[`IslandGalleryTest.kt`](../core/overlay/src/androidTest/kotlin/dev/island/overlay/IslandGalleryTest.kt).
The separate [two-player tests](TESTING.md#two-players) exercise taps and launches in both orientations.

<details>
<summary>Original 16-layout test plan, retained for reference</summary>

## The original test
`core/overlay/src/androidTest/kotlin/dev/island/overlay/IslandGalleryTest.kt`, one test: `renderGallery()`.

For each sample state it creates an `IslandRenderer` with `screenSpace = false`, sets a geometry modelled on the
Nothing Phone (2a) (camera centre (540.25, 62.25) px, radius 29.25 px, screen 1084 x 2412) and a status-bar limit
`maxHalfWidth = 226.7` px, lays it out at 1084 x 900 px, calls `show(state)` (no animation), and draws it onto a
light gray (`#E9E9EE`) bitmap with a fake status bar ("9:41" on the left, "84%" on the right) for reference.
Each bitmap is saved as `<name>.png`.

Sample content is fake: a green oval for app icons, purple squares for album art and avatars, fixed names.
Chronometers are relative to `SystemClock.elapsedRealtime()`, so clock digits differ slightly between runs.

The only assertion is that the output folder is not empty. The class comment says it "also checks that content
stays inside the island shape"; **that check is not implemented**.

## Layouts rendered (16)
| File | Mode | Content |
|---|---|---|
| `01_idle.png` | IDLE | Resting pill |
| `02_incoming_compact.png` | COMPACT | Incoming call "Mom" |
| `03_incoming_expanded.png` | INTERACTIVE, expanded | Incoming call with Decline / Answer |
| `04_call_compact.png` | COMPACT | Ongoing call, 1:23 |
| `05_call_expanded.png` | EXPANDED | Ongoing call with End |
| `06_notification.png` | NOTIFICATION, expanded | WhatsApp message, Reply / Mark as read |
| `07_media_compact.png` | COMPACT | "Blinding Lights", playing |
| `08_media_expanded.png` | EXPANDED | Media with art, progress, controls |
| `09_timer_compact.png` | COMPACT | Timer "Pasta", 4:14 left of 10:00 |
| `10_timer_expanded.png` | EXPANDED | Timer with Pause / Cancel |
| `11_stopwatch_expanded.png` | EXPANDED | Stopwatch with Lap / Pause |
| `12_charging.png` | CHARGING | Charging 64 % |
| `13_bluetooth.png` | COMPACT | "Nothing Ear (2)" connected, 80 % |
| `14_nav_expanded.png` | EXPANDED | Navigation "200 m", "Turn right onto MG Road", Exit navigation |
| `15_dual.png` | DUAL | Timer pill with media bubble |
| `16_stack.png` | EXPANDED, `showingStack` | Stack list: timer, media, stopwatch |

Not covered: MINIMAL, MULTIPLE (compact with "+N" badge), ERROR, SUSPENDED/HIDDEN, TIMER_DONE, missed call,
countdown, recording, Live Update, calendar, system events, redacted (lock screen) variants, landscape, the
outline / high-contrast option, bars waveform, non-dot-matrix digits, other screen sizes, and any animation frame.

</details>

## How to run
```sh
export JAVA_HOME=/home/l041/Android/jdk
./gradlew :core:overlay:assembleDebugAndroidTest
adb install -r -t core/overlay/build/outputs/apk/androidTest/debug/overlay-debug-androidTest.apk
adb shell am instrument -w -e class dev.island.overlay.IslandGalleryTest \
    dev.island.overlay.test/androidx.test.runner.AndroidJUnitRunner
mkdir -p build/gallery
adb exec-out run-as dev.island.overlay.test tar -cf - -C files gallery devices | tar -xf - -C build/gallery
```
`./gradlew :core:overlay:connectedDebugAndroidTest` also runs it, but uninstalls the test APK afterwards, which
deletes the PNGs. The test does not need the app, the accessibility service or any permission.

## Results
| Date | Device | Suite | Result |
|---|---|---|---|
| 2026-12-20 | Android 35 Emulator (`1084×2412`, 420 dpi) | Stitch UI + `WidgetGalleryTest` (57 widgets / 332 frames) | Pass — captured & visually inspected all 10 side-by-side comparison sheets (`artifacts/screenshots/comparison/*.png`) covering Summary, Focus Selection, Goal Setup, Categories, Active Workout, Rest Timer, Nutrition, Hydration, Live Island States, and 20 Fitness Widgets. Fixed duplicate `/km` pace suffix on Active Workout, tightened header spacing/ellipsis on Expanded Island simulation, applied `FontWeight.Bold` to `DotMatrix` screen titles, and unified `FITNESS_HYDRATION` widget to `WidgetCollection.RED_ACCENT` (`manifest.tsv`: 332 PNGs, 0 bounds/overlap issues) |
| 2026-12-19 | Nothing Phone (2a) | `IslandGalleryTest` | Pass (2 tests, 22.664 s) — cutout, compact/dual/expanded island & multi-device profiles |
| 2026-12-19 | Nothing Phone (2a) | `WidgetGalleryTest` (52 widgets) & Apple Fitness UI pass | Pass (13/13 app tests in 20.947 s, 312 PNGs) — 0 bounds/overlap defects across all 52 widgets (`sheet_fitness_2x2.png`, `sheet_fitness_4x1.png`, `sheet_fitness_light.png`). Added Apple Fitness directional cap arrows (`→`, `»`, `↑`), paired `00..18` Step Count/Distance hourly charts, 2×2 Trends chevron grid, 3-up Awards showcase card, `Modifier.weight(1f)` + `softWrap = false` overlap guards, and today crimson pill highlight on Calendar; verified across scrolled `summary_top.png`, `summary_mid.png`, `summary_bot.png`, `detail_move.png`, and `calendar.png` |
| 2026-12-19 | Nothing Phone (2a) | `WidgetGalleryTest` (40 widgets) | Pass (2 tests, 264 PNGs) — prior 40-widget baseline |

## Widget gallery inspection
Pulling generated widget screenshots after running `WidgetGalleryTest`:
```sh
mkdir -p build/widget-gallery
adb exec-out "run-as dev.island tar -cf - -C files widget_gallery" | tar -xf - -C build/widget-gallery/
```

# Visual test report

**Status: the gallery test exists and its APK builds, but it has not been run on a device yet. No PNGs have been
produced or reviewed.** There is no screenshot-diff tool (Roborazzi, Paparazzi, Shot or similar) in the build, so
nothing compares renders against a baseline.

## The test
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

## How to run
```sh
export JAVA_HOME=/home/l041/Android/jdk
./gradlew :core:overlay:assembleDebugAndroidTest
adb install -r -t core/overlay/build/outputs/apk/androidTest/debug/overlay-debug-androidTest.apk
adb shell am instrument -w -e class dev.island.overlay.IslandGalleryTest \
    dev.island.overlay.test/androidx.test.runner.AndroidJUnitRunner
adb pull /sdcard/Android/data/dev.island.overlay.test/files/gallery
```
`./gradlew :core:overlay:connectedDebugAndroidTest` also runs it, but uninstalls the test APK afterwards, which
deletes the PNGs. The test does not need the app, the accessibility service or any permission.

## Results
| Date | Device | Result |
|---|---|---|
| - | - | Not run |

## Next steps
1. Run the test on the Nothing Phone (2a) and review all 16 PNGs; record the result above.
2. Implement the "content stays inside the shape" check the class comment promises.
3. Add the missing states listed above.
4. Consider a JVM screenshot tool (Roborazzi with Robolectric, or Paparazzi) with checked-in baselines so changes
   to `IslandRenderer` are diffed in CI. Not set up today.

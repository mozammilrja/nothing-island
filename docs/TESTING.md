# Testing

| Suite | Where | Runs on | Count | Result (2026-12-19) |
|---|---|---|---|---|
| Models, widgets & Smart Config | `core/model/src/test` | JVM | 18 | Pass (`SettingsTest` 7, `AccessoryStyleTest` 5, `ThemeResolverTest` 4, `WidgetsModelTest` 2) |
| Orchestrator / state machine | `core/engine/src/test` | JVM | 25 | Pass (`OrchestratorTest`) |
| Timer math (start, pause, +1 min, reboot repair, stopwatch) | `feature/timer/src/test` | JVM | 4 | Pass (`TimerMathTest`) |
| Integrations & widget providers | `integrations/src/test` | JVM | 16 | Pass (`MediaSessionsTest` 8, `RealmeBatteryProtocolTest` 6, `WidgetProvidersTest` 2) |
| App mapping, music launch/widget & Smart Widget | `app/src/test` | JVM | 15 | Pass (`EngineMappingTest` 5, `MusicWidgetTest` 4, `MusicLaunchTest` 3, `SmartWidgetTest` 3) |
| Room DAOs (v2 schema, habits, steps, countdowns) | `core/data/src/androidTest` | Device | 4 | Pass (`DatabaseTest`, 0.475 s) |
| Island gallery (cutout & multi-device PNGs) | `core/overlay/src/androidTest` | Device | 2 | Pass (`IslandGalleryTest`, 22.664 s) |
| Widget gallery & Smart Context switching (264 PNGs incl. 40 × `2x1`/`4x1` audit) | `app/src/androidTest` | Device | 2 | Pass (`WidgetGalleryTest`, 0 issues) |
| Compose UI (`ComponentsUiTest`, `WidgetStudioUiTest`) | `app/src/androidTest` | Device | 4 | Pass (`ComponentsUiTest` 3, `WidgetStudioUiTest` 1 — 3.103 s rerun) |
| UI Automator (`uitest`, including `DualPlayerTest`) | `uitest` | Device | — | Not re-run after final widget changes (device locked) |

## Two players

Enable accessibility, notification access, **Show music** and **Album art**. Install the app and UI test APKs
with the commands below. Run just the two player tests with the screen awake and other players stopped.

```sh
adb shell am instrument -w -e class dev.island.uitest.DualPlayerTest dev.island.uitest/androidx.test.runner.AndroidJUnitRunner
```

`DualPlayerTest` creates two silent sessions in one test app. It identifies the bubble by its artwork, taps it
and checks that only that session receives Pause and opens its activity. Both orientations passed on the
Phone (2a) on 2026-12-19. JVM coverage in `MediaSessionsTest` includes reordering, separate tokens in one app
and taps on a session that has ended.

For a live check, start browser audio and a music app such as Metrolist. Confirm both publish a session.
Long-press the pill for one player and tap the bubble for the other. Check play, pause and the artwork tap
for each, including after the primary player changes. In landscape, turn **Show over fullscreen apps** off
and confirm the controls hide only while the status bar is hidden. Re-enable it and check fullscreen controls.

## Earbuds

With Bluetooth earbuds connected and **Top island** selected, tap **Preview earbuds popup**.
Check that the top card shows the device name without “(preview)”. In a debug build,
`adb shell am broadcast -n dev.island/.widgets.DebugEarbuds` triggers the same popup.
With a paired realme Buds Air6 Pro and **Battery level** enabled, check the **LEFT**, **CASE**, **RIGHT** icons
and percentages. A missing reading should show a dash. Disable **Battery level** and confirm the readings
disappear. The [gallery tests](VISUAL_TEST_REPORT.md) cover a missing case level, unavailable readings and disabled
battery display. Other device checks are listed in [FEATURE_MATRIX.md](FEATURE_MATRIX.md).

## Commands
```sh
./gradlew test                                     # all JVM tests
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest :uitest:assembleDebug :core:data:assembleDebugAndroidTest
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb install -r -t uitest/build/outputs/apk/debug/uitest-debug.apk
adb shell am instrument -w dev.island.uitest/androidx.test.runner.AndroidJUnitRunner
adb shell am instrument -w dev.island.test/androidx.test.runner.AndroidJUnitRunner
```

## Notes
- `connectedAndroidTest` uninstalls the app afterwards, which drops the accessibility and notification grants;
  install the test APKs and use `am instrument` instead.
- App-module instrumentation restarts the app process and Android does not re-bind its accessibility service, so
  overlay tests live in the separate self-instrumenting `uitest` module. After running app-module instrumentation,
  toggle Nothing Island off and back on in Android's accessibility settings.
- UI Automator is configured with `FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES` so the island keeps running.
- The device must be unlocked and awake.

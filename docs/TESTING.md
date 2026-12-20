# Testing

## Full phone verification, 2026-12-20

- Fixed the three lint `NonObservableLocale` errors in `feature:fitness` by reading the locale from
  `LocalConfiguration` through `rememberLocale()` in `feature/fitness/src/main/kotlin/dev/island/fitness/ui/LocaleUtil.kt`.
  `./gradlew lint` now reports 0 errors in every module.
- JVM suite: 125 tests, 0 failures. `:app:assembleDebug`, `:app:assembleRelease` (unsigned) and lint all pass.
- Nothing Phone (2a), Android 17, wireless debugging (`192.168.0.104:5555`):
  - `uitest` (8 tests) passed: launch, timer deep link, troubleshooting, workout shortcuts, overlay position, shade.
  - App instrumentation with `-e widgetHost true` (25 tests) passed: components, fitness screens, Smart Stack
    editor, widget gallery, Widget Studio, widget theme.
  - `core:data` `DatabaseTest` (6 tests) and `core:overlay` `IslandGalleryTest` (2 tests) passed.
  - Walked Home, Activities, Fitness, Widget Studio and Settings on the phone; the accessibility service rebound
    after instrumentation and the island window is drawn over the camera cut-out.
  - Remember: app-module instrumentation leaves the accessibility service enabled but unbound. Toggle it off/on,
    or run `settings put secure enabled_accessibility_services` with the service then without, to rebind.

## Manual device checks, 2026-12-20 (Phone 2a, Android 17)

- System events driven from adb: DND on/off showed the crescent pill; battery saver showed the yellow pill;
  a simulated 9% battery showed the red battery pill; simulated AC charging showed the green bolt/percentage
  pill and the power widget switched to CHARGING with a real watt reading. Battery simulation was reset afterwards.
- Calendar: inserted two events through `content://com.android.calendar/events`; the island showed the calendar
  pill and the agenda widget listed both events with their times. The events were soft-deleted afterwards.
  `READ_CALENDAR` is granted to `dev.island`.
- Settings export/import: saved `nothing-island-settings.json` through the system picker and imported it back;
  the app reported "Settings exported" and "Settings imported". The test file was removed from Downloads.
- Notification path: a shell-posted notification logged `IslandNotif: show com.android.shell` and the runtime
  went `mode NOTIFICATION hide=NONE`, returning to IDLE after the timeout. The heads-up banner covers the island
  at the same screen position, so the pill itself could not be photographed; the state transition confirms the
  listener/provider/runtime path. Notification actions and RemoteInput quick reply remain unit-tested.
- Home screen: the app's Smart Stack rendered live Metrolist, weather/AQI and power telemetry cards correctly.
- Smart Stack swap: the home widget now uses `StackView` instead of `AdapterViewFlipper`, so a vertical fling
  actually switches cards (flick up = previous, down = next). Card canvases are sized to StackView's child frame
  (90% minus 4 dp) so nothing is clipped, and the transparent edge taps still work. Verified on the Phone 2a:
  swipe up went from card 1 to card 5, swipe down returned to card 1, and tapping a card still opened the app.
  Home-screen widget sizes were restored after they were accidentally resized while testing the old widget.

Still need user involvement: an incoming/outgoing call, a real Bluetooth headset transition, music playback from a
third-party player, an active Maps route, and a second device on Android 12/13.

## App and Fitness regression checks, 2026-12-20

- The JVM suite passed 125 tests covering the engine, timer, model, integrations, fitness and app.
- The Android 15 emulator ran 25 app tests with widget binding, 6 Room tests, 2 overlay gallery
  tests and 8 system tests. The system tests cover two media sessions in both orientations, the
  notification shade, launch, timer, troubleshooting and the three workout shortcuts.
- For the full app suite, use a disposable emulator. Grant widget binding with
  `adb shell appwidget grantbind --package dev.island`, run
  `adb shell am instrument -w -e widgetHost true dev.island.test/androidx.test.runner.AndroidJUnitRunner`
  and revoke binding with `adb shell appwidget revokebind --package dev.island`.
  Complete onboarding and enable the island service and notification access before running the system tests.
- Verified Recent Activity with a run and a strength session at 360dp and 397dp widths.
  The test checks the two newest rows, metrics, date labels, equal heights and tap destinations.
  The Android 15 emulator also completed a walk with pause and resume, a timer with a one-minute
  extension, and a stopwatch lap and reset. No sample workouts were added to the physical phone.
- On the Phone (2a), checked timer, troubleshooting, the strength shortcut, recent workout details
  and All Workouts. Confirmed the island service was bound and the step sensor had access.
  Walk with the phone to verify real step increments and GPS accuracy. Check calls and Bluetooth
  with real devices separately.


## Weather sync and widget checks, 2026-12-20

- `./gradlew test` passed 100 JVM tests including four in `NothingWeatherTest` and four in
  `WidgetWeatherCacheTest`. Coverage includes Celsius and Fahrenheit, negative values, incomplete
  headers, the one-hour boundary, different cities, resets and delayed network responses.
- Android 15 emulator, `WidgetGalleryTest` and `WidgetStudioUiTest` passed 4 tests. The 368 render
  checks included the synced Nothing Daily state and reported zero hit-target or bounds issues.
- A local test screen with matching field IDs changed weather details from 19°C to 15°C. A different
  city or turning off the service restored the original 19°C. The test screen ran only on the emulator.
- On the Phone (2a), open **Nothing Weather sync** in Android Accessibility and review its permission.
  With it enabled, open the matching city in Nothing Weather, return home and tap Nothing Daily's
  weather area. Compare the current temperature, condition, high and low on all three screens. Verify
  that the details card names the source and that the back button clears the title. This passed on
  Android 17 with Nothing Weather 3.6.2.

## Earlier test runs

| Suite | Where | Runs on | Count | Result (2026-12-20 Stitch Redesign) |
|---|---|---|---|---|
| Models, widgets & Smart Config | `core/model/src/test` | JVM | 19 | Pass (`SettingsTest` 7, `AccessoryStyleTest` 5, `ThemeResolverTest` 4, `WidgetsModelTest` 3 — 57 total widgets) |
| Orchestrator / state machine | `core/engine/src/test` | JVM | 25 | Pass (`OrchestratorTest`) |
| Timer math (start, pause, +1 min, reboot repair, stopwatch) | `feature/timer/src/test` | JVM | 4 | Pass (`TimerMathTest`) |
| Fitness engine, awards, workouts & catalogs | `feature/fitness/src/test` | JVM | 7 | Pass (`FitnessEngineTest` — 20 Fitness widgets / 57 total widgets verified) |
| Integrations & widget providers | `integrations/src/test` | JVM | 16 | Pass (`MediaSessionsTest` 8, `RealmeBatteryProtocolTest` 6, `WidgetProvidersTest` 2) |
| App mapping, music launch/widget & Smart Widget | `app/src/test` | JVM | 15 | Pass (`EngineMappingTest` 5, `MusicWidgetTest` 4, `MusicLaunchTest` 3, `SmartWidgetTest` 3) |
| Android Lint (`debug` + `vitalRelease`) | `:app:lintDebug`, `:app:lintVitalRelease` | JVM | — | Pass (0 errors) |
| Room DAOs (v3 schema, 18 Fitness tables & `MIGRATION_2_3`) | `core/data/src/androidTest` | Android 35 Emulator | 6 | Pass (`DatabaseTest`, 0.163 s) |
| Widget gallery & Smart Context (332 PNGs across 57 widgets + Fitness sheet) | `app/src/androidTest` | Android 35 Emulator | 3 | Pass (`WidgetGalleryTest`, `manifest.tsv`: 0 overlap/clip issues) |
| Compose UI (`ComponentsUiTest` 3, `FitnessScreenUiTest` 14, `WidgetStudioUiTest` 1, `WidgetThemeTest` 1) | `app/src/androidTest` | Android 35 Emulator | 19 | 18 Pass, 1 assumption-skip (`WidgetThemeTest.pinnedWidgetsTrackAppAndSystemTheme` skipped via `assumeTrue` without launcher pin; 41.664 s total `dev.island.test`) |
| Island gallery (`IslandGalleryTest`) & `uitest` (`DualPlayerTest`) | `core/overlay`, `uitest` | Physical Phone (2a) | — | Prior Phone (2a) passes from 2026-12-19; physical device offline (`No route to host`) during 2026-12-20 Stitch pass |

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

# Testing

| Suite | Where | Runs on | Count | Result (2026-12-18) |
|---|---|---|---|---|
| Settings serialization | `core/model/src/test` | JVM | 4 | Pass |
| Orchestrator / state machine | `core/engine/src/test` | JVM | 23 | Pass |
| Timer math (start, pause, +1 min, reboot repair, stopwatch) | `feature/timer/src/test` | JVM | 4 | Pass |
| Settings → engine mapping | `app/src/test` | JVM | 5 | Pass |
| Room DAOs | `core/data/src/androidTest` | Device | 3 | Pass |
| Compose UI (switch, choice dialog, screen frame) | `app/src/androidTest` | Device | 3 | Pass |
| Island gallery (renders 16 layouts to PNG) | `core/overlay/src/androidTest` | Device | 1 | Not run yet |
| UI Automator (launch, deep links, troubleshooting, overlay position, hide under shade) | `uitest` | Device | 5 | Pass |

Manual device checks are listed in [FEATURE_MATRIX.md](FEATURE_MATRIX.md).

With Bluetooth earbuds connected and **Top island** selected, tap **Preview earbuds popup**.
Check that the top card shows the device name without “(preview)”. In a debug build,
`adb shell am broadcast -n dev.island/.widgets.DebugEarbuds` triggers the same popup.

## Commands
```sh
./gradlew test                                     # all JVM tests
./gradlew :app:assembleDebugAndroidTest :uitest:assembleDebug :core:data:assembleDebugAndroidTest
adb install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb install -r -t uitest/build/outputs/apk/debug/uitest-debug.apk
adb shell am instrument -w dev.island.test/androidx.test.runner.AndroidJUnitRunner
adb shell am instrument -w dev.island.uitest/androidx.test.runner.AndroidJUnitRunner
```

## Notes
- `connectedAndroidTest` uninstalls the app afterwards, which drops the accessibility and notification grants;
  install the test APKs and use `am instrument` instead.
- App-module instrumentation restarts the app process and Android does not re-bind its accessibility service, so
  overlay tests live in the separate self-instrumenting `uitest` module. After running app-module instrumentation,
  toggle the service: `adb shell settings delete secure enabled_accessibility_services` then put it again.
- UI Automator is configured with `FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES` so the island keeps running.
- The device must be unlocked and awake.

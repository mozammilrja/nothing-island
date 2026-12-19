# Nothing Island

A Dynamic-Island-style live activity surface around the front camera for Android 12+ phones, tuned for Nothing OS.
Independent project; not affiliated with Nothing Technology Limited or Apple Inc.

The island shows music, calls, timers and stopwatch, notifications with actions and quick reply, navigation,
Android Live Updates, downloads, meetings, countdowns, charging, Bluetooth and system events. It morphs between
idle, compact, dual, expanded and interactive layouts with spring motion.

When two players have separate Android media sessions, long-press the main pill or tap the smaller bubble to
control that player. Tap its artwork to reopen it. In landscape, the island sits at the top centre of the screen.
**Show over fullscreen apps** keeps alerts and landscape player controls available over videos and games.
The island hides on security screens. Hiding under the notification shade is optional.

## Build

Requirements: JDK 21, Android SDK with platform `android-37.2` and build-tools 36+.

```sh
./gradlew :app:assembleDebug          # debug APK
./gradlew :app:assembleRelease        # minified, unsigned release APK
./gradlew :app:bundleRelease          # release AAB
./gradlew test                        # JVM unit tests
```

## Install and grant (adb, no root)

```sh
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell settings put secure enabled_accessibility_services dev.island/dev.island.IslandAccessibilityService
adb shell cmd notification allow_listener dev.island/dev.island.IslandNotificationListener
```

Or open the app and follow the setup screens. On Android 13+ sideloaded apps must first be allowed
"restricted settings" in App info before accessibility and notification access can be enabled.

## Modules

| Module | Purpose |
|---|---|
| `core:model` | Activities, island state, settings (pure Kotlin) |
| `core:engine` | Activity orchestrator / state machine (pure Kotlin, unit-tested) |
| `core:data` | DataStore settings, Room database |
| `core:designsystem` | Nothing-style Compose theme and components, Doto dot-matrix font |
| `core:overlay` | Island renderer: layouts, spring morphing, glyphs, gestures |
| `integrations` | Media, notifications, telecom, battery, Bluetooth, system events, calendar |
| `feature:timer` | Native timers and stopwatch with exact alarms |
| `app` | Accessibility overlay host, notification listener, runtime wiring, 36 screens |
| `uitest` | UI Automator tests run from a separate process |

See [docs/](docs) for the PRD, architecture, feature matrix, compatibility notes, testing and performance results.

## Automatic updates

Every push to `main` runs `.github/workflows/release.yml`: tests, builds the APK and publishes it as a GitHub
release tagged `build-<N>` (N = commit count, also the APK's versionCode). The app checks the latest release
every few hours (and when you open About), downloads a newer APK and installs it through Android's
PackageInstaller. Android asks you to confirm the first update; later ones usually install on their own.

One-time setup:
1. On the phone allow **Install unknown apps** for Nothing Island (About → Updates → Allow).
2. In GitHub → Settings → Secrets and variables → Actions, add `SIGNING_KEYSTORE` = `base64 -w0 ~/.android/debug.keystore`
   (the key that signed the APK already on the phone; Android rejects updates signed with another key).

Turn it off in About → Update automatically.

# Agent guide

Notes for people and coding agents working in this repo. Product context is in [README.md](README.md) and
[docs/](docs); this file covers building, testing and the conventions the code already follows.

## Toolchain
- JDK 21 (Temurin) at `/home/l041/Android/jdk`. Gradle needs it: `export JAVA_HOME=/home/l041/Android/jdk`.
- Android SDK path comes from `local.properties` (`sdk.dir=...`, git-ignored). Platform `android-37.2`.
- Gradle 9.9 wrapper, AGP 9.5, Kotlin 2.4, KSP. All versions live in `gradle/libs.versions.toml`.
- Every module compiles with `compileSdk { version = release(37) { minorApiLevel = 2 } }`, `minSdk = 31`,
  Java/Kotlin target 17.

## Build
```sh
./gradlew :app:assembleDebug          # app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:assembleRelease        # R8-minified, unsigned
./gradlew :app:bundleRelease          # AAB
```

## Test
```sh
./gradlew test                        # all JVM unit tests (model, engine, timer, app)
./gradlew :core:engine:test           # one module
./gradlew lint                        # Android lint, default variant of every Android module
./gradlew :app:lintDebug              # report: app/build/reports/lint-results-debug.{txt,html}
```
Lint currently reports 0 errors in every module (warnings remain).

Device tests need an unlocked, awake device over adb. Read [docs/TESTING.md](docs/TESTING.md) first.
- **uitest** (UI Automator, self-instrumenting `com.android.test` module that targets `:app`). Install and run
  with `am instrument` instead of `connectedAndroidTest`, which uninstalls the app and drops its grants:
  ```sh
  ./gradlew :app:assembleDebug :uitest:assembleDebug
  adb install -r app/build/outputs/apk/debug/app-debug.apk
  adb install -r -t uitest/build/outputs/apk/debug/uitest-debug.apk
  adb shell am instrument -w dev.island.uitest/androidx.test.runner.AndroidJUnitRunner
  ```
- **core/overlay androidTest** (`IslandGalleryTest`, renders every island layout to PNG). It only installs its own
  test APK, so `./gradlew :core:overlay:connectedDebugAndroidTest` is safe, but the uninstall at the end deletes
  the PNGs. To keep them:
  ```sh
  ./gradlew :core:overlay:assembleDebugAndroidTest
  adb install -r -t core/overlay/build/outputs/apk/androidTest/debug/overlay-debug-androidTest.apk
  adb shell am instrument -w dev.island.overlay.test/androidx.test.runner.AndroidJUnitRunner
  adb pull /sdcard/Android/data/dev.island.overlay.test/files/gallery
  ```
- **app** and **core/data** androidTests: see the commands in [docs/TESTING.md](docs/TESTING.md). App-module
  instrumentation restarts the process; toggle the accessibility service afterwards.

## Module map
| Module | Kind | Main entry points |
|---|---|---|
| `core:model` | Kotlin/JVM | `IslandActivity`, `IslandUiState`, `IslandMode`, `PriorityClass`, `IslandSettings` |
| `core:engine` | Kotlin/JVM | `Orchestrator`, `Environment`, `EngineSettings`, `UserIntent` |
| `core:data` | Android lib | `SettingsRepository` (DataStore JSON), `IslandDatabase` (Room), `DiagnosticsLog` |
| `core:designsystem` | Android lib, Compose | `IslandTheme`, `IslandColors`, `DotMatrix`, `Components.kt` |
| `core:overlay` | Android lib, Views | `IslandRenderer`, `Spring`, `Glyphs`, `RenderConfig`, `CutoutGeometry`, `ImageSource` |
| `integrations` | Android lib, Hilt | `ActivityProvider`, `ActivitySink`, `ImageStore`, the `*Provider` classes |
| `feature:timer` | Android lib, Compose, Hilt | `TimerRepository`, `TimerProvider`, `TimerScreen`, receivers |
| `app` | Application | `IslandAccessibilityService`, `IslandRuntime`, `IslandNotificationListener`, `MainActivity`, `ui/` |
| `uitest` | Test module | `IslandDeviceTest` |

Dependency direction: `app` → everything; `feature:timer` → `integrations`, `core:designsystem`;
`integrations` → `core:data`, `core:overlay`, `core:model`; `core:engine` and `core:data` → `core:model`.
`core:model` and `core:engine` must stay free of Android imports so they test on the JVM.

## Conventions seen in the code
- Package per module: `dev.island`, `dev.island.engine`, `dev.island.overlay`, `dev.island.integrations`, ...
  Sources under `src/main/kotlin`.
- Hilt everywhere outside the pure modules. Providers, repositories and `IslandRuntime` are `@Singleton` with
  `@Inject constructor`. `core:data` binds through `DataModule`.
- The orchestrator, renderer and provider callbacks run on the main thread. Work from other threads is posted
  back (`Handler(Looper.getMainLooper())`, `Dispatchers.Main`); IO uses `Dispatchers.IO` or an executor.
- Activity ids are prefixed with the owning provider id (`"media:<pkg>"`, `"timer:t:3"`); routing depends on it.
- Platform calls that can throw on some OEMs or versions are wrapped in `runCatching`.
- API-level differences: guard with `Build.VERSION.SDK_INT`, or use `BundleCompat` / `IntentCompat` instead of the
  API 33 typed `getParcelable*` overloads (minSdk is 31).
- New settings are fields with defaults on `IslandSettings`; the JSON decoder ignores unknown keys and fills
  defaults, so no migration is needed. Room is at schema version 1 with the schema exported to
  `core/data/schemas`; changing an entity needs a version bump and a migration.
- Logging: `Log.i` with tag `Island` (Nothing OS drops `Log.d`). Never log or persist notification text, titles,
  or other content. `DiagnosticsLog` stores event kinds and short technical details only.
- PendingIntents are `FLAG_IMMUTABLE`; activities are launched from the island only on a user tap.
- KDoc on public types; comments explain why, not what.
- Docs are short and plain. Feature status must be honest: use the statuses in
  [docs/FEATURE_MATRIX.md](docs/FEATURE_MATRIX.md) and update it, [docs/PROGRESS.md](docs/PROGRESS.md) and
  [docs/TESTING.md](docs/TESTING.md) when behaviour or tests change.

## Gotchas
- `core/engine/bin` and `core/model/bin` are stale IDE build output (ignored by `.gitignore`); edit `src/`.
- `core/model/src/test.kt` is an empty tracked file with no purpose.
- After a force-stop Android does not re-bind the accessibility service until it is toggled off and on.

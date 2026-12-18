# Changelog

No release has been tagged yet. `app/build.gradle.kts` says `versionName 1.0.0`, `versionCode 2`.
Entries below the Unreleased section come from `git log`; commit hashes are given for reference.

## Unreleased (working tree, not committed)

### Fixed
- **Crashes on Android 12 and 13.** The typed `Bundle.getParcelable(key, Class)`, `getParcelableArray`,
  `getParcelableArrayList` and `Intent.getParcelableExtra(key, Class)` overloads only exist on API 33+ (minSdk is
  31). `NotificationProvider` now uses `BundleCompat` and `BluetoothProvider` uses `IntentCompat`.
- **PendingIntent launch on Android 12/13.** `IslandAccessibilityService.send()` called
  `ActivityOptions.setPendingIntentBackgroundActivityStartMode` on every version; it is now called only on API 34+
  (`MODE_BACKGROUND_ACTIVITY_START_ALLOWED`) and 36+ (`MODE_BACKGROUND_ACTIVITY_START_ALLOW_ALWAYS`).
- `BluetoothProvider.isAudio()` checks `BLUETOOTH_CONNECT` before reading the device class.

### Added
- `integrations/src/main/AndroidManifest.xml` declares the permissions the providers use directly:
  `ACCESS_NETWORK_STATE` (network callback in `SystemEventsProvider`), `BLUETOOTH_CONNECT`,
  `DETECT_SCREEN_RECORDING`. They are merged into the app manifest.
- Navigation notifications from apps that put the turn text only in a custom layout (Google Maps style) are read
  by inflating the notification's public `RemoteViews` and collecting its visible `TextView` text
  (`NotificationProvider.remoteViewTexts`). Known navigation packages (Maps, Waze, HERE, OsmAnd, Organic Maps,
  Sygic, TomTom, Yandex Navigator) are treated as navigation even without `CATEGORY_NAVIGATION`.
- `IslandRenderer.show(state)` draws a state without animating, for previews and screenshot tests.
- `core/overlay/src/androidTest/.../IslandGalleryTest.kt`: renders 16 island layouts with sample content to PNG.
  Not yet run on a device; see [docs/VISUAL_TEST_REPORT.md](docs/VISUAL_TEST_REPORT.md).

### Changed
- Expanded island layouts redesigned on one shared grid in `IslandRenderer`: a header row beside the camera (app
  identity left, status right), body starting a fixed gap below the resting pill, 20 dp side padding, 16 dp bottom
  padding. Buttons come in two shapes only (round glyph buttons and full-width capsule rows). Layout height
  (`expandedExtra`) now mirrors the drawing code, so the shape and its content agree. Incoming call, ongoing call,
  clock (timer/stopwatch/countdown/recording: controls left, large clock right), navigation, notification and media
  layouts are now separate draw functions on that grid.
- The resting pill's vertical position keeps Apple's 11.33 pt top gap but never lets the camera hole show above it.
- Lint is now error-free in every module (warnings remain).
- Timer screen: the stopwatch digits and dot ring read the clock only in the draw phase (`CanvasDigits`,
  `DotRing(progress = { ... })`), so a tick no longer recomposes the card. CPU not yet re-measured on device.
  (This edit was still in progress in the working tree when this entry was written.)

## 2026-12-18

- `ceac39c` Reliable taps (no dead zone between tap and swipe), the resting pill reopens recent music, swipe down
  on it opens the shade; troubleshooting screen redesigned; performance and progress docs.
- `566ba48` Island sized in Apple proportions (126 x 37.33 pt scaled to screen width) and kept clear of the status
  bar clock and icons; lighter timer clock.
- `0c33d10` Timer and stopwatch redesigned (tabs, dot-ring dial, steppers, laps); Apple-style idle pill; light-mode
  theme fixes; polling only while a screen is resumed; docs.
- `260f444` Tests: engine mapping unit tests, Compose UI tests, UI Automator tests in the self-instrumenting
  `uitest` module.
- `f86f58f` App module: accessibility overlay host, runtime wiring, notification listener, quick reply, all
  settings screens.
- `ff53d16` `feature:timer`: native timers and stopwatch with exact alarms, boot repair, island provider and screen.
- `dc7f8e7` `integrations`: media, notifications (calls, navigation, Live Updates, clock apps), telecom, battery,
  Bluetooth, system events, calendar and countdowns.
- `5ec8c80` `core:overlay`: renderer for all island states, glyphs, spring motion, gestures.
- `e75f733` `core:data` (DataStore settings, Room) and `core:designsystem` (Nothing-style theme, Doto font).
- `2bc1834` Restructured into modules: `core:model` and `core:engine` orchestrator with unit tests.
- `4e9e45e` Apple-style island prototype: calls, timers, live updates, bubble, spring motion, system events.
- `3eabaf5` First island: a pill around the front camera.

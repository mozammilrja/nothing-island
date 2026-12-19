# Progress log

## 2026-12-19
- **40-widget Nothing-grade ecosystem & Widget Studio**:
  - Built 13 shared `WidgetPrimitives` canvas components (dot-matrix displays, LED indicators, circular dot rings, continuous/segmented bars, sparklines, 7-segment counters, analog dials, waveform visualizers, radial gauges, vector glyphs, dot-grid textures, status badges, tactile keycap/pill buttons) and 11 selectable per-widget collections (`Nothing Classic`, `Dot Matrix`, `Pure Minimal`, `Industrial`, `Retro Digital`, `AMOLED Black`, `Monochrome`, `Red Accent`, `Transparent`, `Futuristic`, `Material You`).
  - Implemented all 40 distinct `WidgetKind`s across Clock (5), Weather (4), Battery (4), Music (5), Calendar (4), System (5), Productivity (5), Fitness (3), Dynamic Island (4), and Smart Context (1), with size-distinct layout variants (`WidgetVariants.kt`), 5 size presets (`2x1`, `2x2`, `4x1`, `4x2`, `4x3`), typography/accent/transparency/border overrides, and DataStore + Room v2 persistence (`habits`, `habit_logs`, `daily_steps`, `WeatherSnapshot` cache).
  - Rebuilt `WidgetsScreen` into **Widget Studio** (`WidgetStudioViewModel`, `WidgetStudioCustomizer`) with featured collections, search/category/favorite filters, live canvas previews, Smart Context source priority/toggle configuration, habit/city management, and active home-screen widget editing.
  - Added `WidgetGalleryTest` rendering 264 PNGs across all 40 widgets, distinct variants, 11 collections, themes, sizes, densities, `1.3x` font scale, and empty/denied states (`0` defects; `app:androidTest` 8/8 in `12.701 s` on Phone (2a)). Removed 4 duplicate widgets (`WEATHER_TEMP_HERO`, `BATTERY_CHARGING`, `CALENDAR_UPCOMING`, `FITNESS_GOAL`), moved `CLOCK_DOT_MATRIX` `PM` to top-right, and reduced unlit 7-segment alpha to `45`.
  - Measured on Nothing Phone (2a) after accessibility bind settle: `0.0%` CPU, `112,218 KB` PSS, `214,012 KB` RSS. Built debug (`73M`) and unsigned release (`4.4M`) APKs; `lintDebug` clean across all modules.
- Each media session has a stable target for its artwork, controls and launch action. The music widget also
  targets the displayed session. A matching media notification can supply the launch action.
- The island stays centred at the top in landscape. **Show over fullscreen apps** allows alerts in both
  orientations and media controls in landscape. Other persistent activities stay hidden during fullscreen playback,
  except incoming calls.
- On the Phone (2a), `DualPlayerTest` selected, paused and opened the second of two silent test sessions in
  portrait and landscape.
- The earbuds popup opens at the top by default. The Phone (2a) showed separate battery icons and percentages
  for the left bud, case and right bud of a paired realme Buds Air6 Pro.

## 2026-12-18
- v1 island and Apple-style single-module prototype verified on device (media, calls layout, timers, charging, ringer).
- Accessibility overlay chosen over application overlay after a proof of concept (taps reached the shade).
- Restructured into modules: model, engine (23 tests), data, design system, overlay, integrations, timer, app, uitest.
- App module: overlay host, runtime, notification listener, quick reply, 36 screens with onboarding.
- Verified on device: idle pill, notification preview, timers (start, +1 min, ring, stop from island), stopwatch,
  dual layout with bubble, expand/collapse, shade and fullscreen hiding, live preview, deep links.
- Tests: 36 JVM, 3 Room, 3 Compose UI, 5 UI Automator — all passing.
- Performance: background polling and timer-screen recomposition fixed; service idles at 0 % CPU and 33 MB PSS.
- Feedback round: timer/stopwatch redesigned (tabs, dot-ring dial, steppers, laps with best/worst); light-theme
  button bug fixed; system bars follow the app theme; island sized in Apple proportions (126 × 37.33 pt scaled to
  screen width) and kept clear of the status bar clock and icons; taps no longer dropped when the finger moves
  slightly; resting pill reopens recent music and swipe-down opens the shade; troubleshooting redesigned.

- Later the same day (no device connected; build-only):
  - Expanded island layouts moved onto one shared grid (header row beside the camera, body, round or capsule
    buttons); navigation text read from Maps-style custom notification layouts; `IslandGalleryTest`
    (core/overlay androidTest) renders 16 layouts to PNG — written and compiled, not yet run on a device.
  - Fixed Android 12/13 crashes found by lint: API-33 `Bundle`/`Intent` parcelable getters replaced with
    `BundleCompat`/`IntentCompat`; `ActivityOptions` background-start mode now set only on API 34+ (island taps
    that open an app would have thrown on Android 12–13). Lint is now error-free in every module.
  - Stopwatch digits and dot ring draw from the clock in the draw phase only (no recomposition per tick).
    CPU not yet re-measured on device.

- Evening, phone on USB:
  - `IslandGalleryTest` ran on the Nothing Phone (2a): all layouts pass the automatic checks (nothing cut off by the
    rounded shape, nothing under the camera). Images are in `build/gallery/A142-api37/`.
  - Island now floats below the top edge like Apple's (11.33 pt gap, about 29 px on this phone) while still covering
    the camera. Checked on the phone with a screenshot.
  - Split island: the main pill now ends just past the camera and grows to the left, where the status bar has more
    room, so the timer or call time no longer sits under the camera. The "+N" badge is drawn on the bubble.
  - Compact labels either fit whole or are left out (no "Cha…"); duplicated words such as "Silent Silent" are gone;
    charging shows bolt and percentage left of the camera, dots on the right.
  - App theme modes: system, light, dark, AMOLED, Nothing monochrome, Material You and custom accent; expanded island
    cards can stay black or follow the app or system theme.
  - Four-tab bottom navigation (Home, Activities, Appearance, Settings). Built and installed; not yet looked at on
    screen because the phone was locked and the emulator's screenshot tool failed.

- Over Wi‑Fi (phone at 192.168.0.101:5555): bottom tabs, notification preview, low battery, charging, Silent and
  Vibrate pills checked on the phone. Battery saver and Do Not Disturb alerts now read "icon + On/Off". Settings
  backup (export/import JSON) added under Settings → Backup & restore.

- User feedback: the camera looked off-centre after the top gap was added, and the island vanished with the shade.
  The pill is now vertically centred on the camera and a bit thinner when needed to keep a 6 dp gap above it
  (Phone (2a): 18–107 px, camera centre 62 px). The island stays above the shade by default (like iPhone); hiding
  is a setting. Both checked on the phone.

- Feedback: the island appeared late after turning the screen on, and the lock/unlock text was unwanted.
  Cause: the lock screen draws its status bar inside its full-height window, so the island treated it like a
  fullscreen app and hid until unlock. Now it shows about 70 ms after wake (measured from the wake key in logcat),
  appears at full size instead of growing from a dot, and screen-on is read from the display state.
  "Lock & unlock" (padlock and "Unlocked" text) is off by default and switched off once for existing installs.

- Verified on the Phone (2a) that the earbuds preview opens in the top island and shows the device name without “(preview)”.

## Next
- Try Settings → Backup & restore export and import on the phone; start a Google Maps route and confirm the island shows it.
- Review the latest gallery PNGs and re-measure stopwatch-screen CPU.
- Re-verify music, calls, quick reply, Bluetooth, navigation and calendar with real apps (see FEATURE_MATRIX
  "Needs device check").
- Test on an Android 12 or 13 device or emulator (none available yet) to confirm the compatibility fixes.
- Sign release with a real key.

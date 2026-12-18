# Progress log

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

## Next
- Connect the phone and run `IslandGalleryTest`, then review the PNGs; re-measure stopwatch-screen CPU.
- Re-verify music, calls, quick reply, Bluetooth, navigation and calendar with real apps (see FEATURE_MATRIX
  "Needs device check").
- Test on an Android 12 or 13 device or emulator (none available yet) to confirm the compatibility fixes.
- Sign release with a real key.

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

## Next
- Re-verify music, calls, quick reply, Bluetooth and calendar with real apps (see FEATURE_MATRIX "Needs device check").
- Reduce stopwatch-screen CPU (render digits on a canvas instead of re-shaping the variable font).
- Sign release with a real key.

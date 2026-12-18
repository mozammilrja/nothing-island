# Performance

Measured on Nothing Phone (2a) (MediaTek Dimensity 7200 Pro, 1084 × 2412, 120 Hz), Android 17, release build
(R8-minified), 2026-12-18. CPU is `top` percentage of one core; memory is `dumpsys meminfo`.

| Scenario | CPU | Notes |
|---|---|---|
| Island idle (service only, app UI closed) | 0–1 % | No frames are drawn while nothing animates |
| Stopwatch ticking in the island, app closed | 1–3 % | The island redraws once a second |
| Timer screen open, nothing running | 0 % | No polling, no frames |
| Stopwatch screen open and running | ~60 % | 20 digit updates/s of the variable dot-matrix font plus the dial; only while visible |

| Memory | Value |
|---|---|
| Service only, total PSS | 33 MB (Java heap 2 MB, native 14 MB, graphics 4 MB) |
| With the settings UI open | ~125–180 MB PSS (Compose UI; released when the activity closes) |

| Frames (island transitions + timer screen) | Value |
|---|---|
| Janky frames | 0.4–3.9 % |
| 50th / 90th / 99th percentile | 8–13 ms / 16 ms / 26–40 ms |

| Size | Value |
|---|---|
| Release APK (unsigned) | 3.9 MB |
| Release AAB | 5.4 MB |
| Debug APK | 72 MB (unminified) |

## Fixes made from measurements
- Status polling and the timer clock ran while screens were in the background (~20 % CPU with the app closed). All
  polling now runs only while the screen is resumed (`repeatOnLifecycle`).
- The timer clock was read at the top of the screen, recomposing the whole list every frame (~160 % in debug).
  Clock reads are now scoped to the digit cards, and the clock ticks at 20 Hz with a plain delay instead of
  awaiting every 120 Hz frame.
- The renderer schedules frames only while something animates: music waveform at the display rate or the user's
  cap, timers once a second, nothing for static states. Battery saver caps animation at 30 fps with no bounce.

## How to measure
```sh
adb shell top -b -n 3 -d 4 -p $(adb shell pidof dev.island)
adb shell dumpsys meminfo dev.island
adb shell dumpsys gfxinfo dev.island reset; sleep 5; adb shell dumpsys gfxinfo dev.island
```

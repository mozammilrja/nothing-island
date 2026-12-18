# Device compatibility

What the code does to fit different phones, and what has actually been tried. Android version behaviour is in
[ANDROID_COMPATIBILITY.md](ANDROID_COMPATIBILITY.md); feature status is in [FEATURE_MATRIX.md](FEATURE_MATRIX.md).

## Tested devices
| Device | Android | Result |
|---|---|---|
| Nothing Phone (2a), 1084 x 2412, 120 Hz | 17 (API 37) | Used for all device verification and performance numbers |

No other phone, Android version, OEM skin, tablet or foldable has been tested. The Android 12/13 crash fixes in
[CHANGELOG.md](../CHANGELOG.md) were made from code review and lint, not from running on those versions.

## Finding the camera
`IslandAccessibilityService.geometry()` builds a `CutoutGeometry` (centre, radius, screen size) from public APIs:
1. `WindowMetrics.windowInsets.displayCutout.cutoutPath` bounds, if the device reports a path.
2. Otherwise `displayCutout.boundingRectTop`.
3. Otherwise a fallback: centred horizontally, 14 dp from the top, 10 dp radius, with `detected = false`.

Width and height are taken as the short and long sides of `maximumWindowMetrics`, so geometry is always computed
for portrait. The user's calibration is applied on top:
- `offsetX` / `offsetY` (pixels) always shift the centre.
- With "Automatic" off and `manualRadius > 0`, `manualCenterX/Y` and `manualRadius` replace the detected values.

The calibration screen (`Onboarding.kt`, route `CALIBRATION`) shows the detected values; the compatibility screen
shows "Camera cutout detected" as a status row.

## Sizing
`IslandRenderer` sizes the island in "Apple points" scaled to the phone: `pt = shortSide / 393 * sizeScale`.
- Height: `max(37.33 pt, cutout diameter + 8 dp)`, so a large camera hole is always covered.
- Resting pill: 126 pt wide. Compact activities: 200 pt, or 220 pt for charging, battery, Bluetooth, system,
  missed call, auth and navigation.
- Expanded: `min(screenWidth - 2 * expandedMarginDp, 420 dp)` wide.
- Top gap: 11.33 pt, moved up or down so the camera hole never peeks out of the pill.

## Status bar clearance
On each window change the service finds the status bar window (a `TYPE_SYSTEM` window at the top, 1-400 px tall,
at least half the screen wide) and walks up to 300 of its accessibility nodes, reading bounds only. Views wholly
left or right of the camera mark how far a compact island may grow (`maxHalfWidth`, minus a 6 dp margin). In DUAL
mode the main pill narrows further to leave room for the bubble. If the status bar root cannot be read, the last limit is
kept (no limit until one has been measured). Expanded layouts are not limited; they cover the status bar while open.

## Screen states the island reacts to
| Condition | How it is detected |
|---|---|
| Landscape | Display rotation (`ROTATION_90` / `ROTATION_270`) of `DEFAULT_DISPLAY` |
| Fullscreen app | No status bar window found in the window list |
| Notification shade | A `TYPE_SYSTEM` window at the top taller than half the screen |
| Security screens | Foreground package in `SECURE_PACKAGES` or a system window title containing `BiometricPrompt`, `Bouncer` or `Biometric` |
| Lock | `KeyguardManager.isKeyguardLocked`, re-read on every window event |

In landscape the island is centred on the screen 8 dp from the top instead of on the camera; it only appears there
for alerts when "alerts over fullscreen" is on.

## Not handled
- **No cutout / under-display camera**: the fallback geometry is used; the user must calibrate. Not tested.
- **Corner or off-centre cameras**: the island centres on whatever `cx` is reported. Not tested.
- **Multiple displays and foldables**: only `DEFAULT_DISPLAY` rotation is read and geometry is not recomputed per
  display. Not tested.
- **OEM shade or status bar layouts** that differ from AOSP may defeat shade, fullscreen and clearance detection.
- **Unusual security UIs** outside the package and title lists are not recognised.

## OEM notes
- Nothing OS filters `Log.d`; the app logs with `Log.i` under tag `Island`.
- Aggressive battery managers can kill the service; onboarding asks for unrestricted battery use.

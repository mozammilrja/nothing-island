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

Portrait uses the short side of `maximumWindowMetrics` as the width and the long side as the height.
The user's calibration applies in portrait.
- `offsetX` / `offsetY` (pixels) always shift the centre.
- With "Automatic" off and `manualRadius > 0`, `manualCenterX/Y` and `manualRadius` replace the detected values.

The calibration screen (`Onboarding.kt`, route `CALIBRATION`) shows the detected values; the compatibility screen
shows "Camera cutout detected" as a status row.

## Sizing
`IslandRenderer` sizes the island in "Apple points" scaled to the phone: `pt = shortSide / 393 * sizeScale`.
- In portrait the 37.33 pt pill stays centred on the camera. Its height adjusts to keep a 6 dp top gap where
  possible and a minimum 4 dp rim around the lens.
- The resting pill is 126 pt wide. Compact media uses 196 pt in portrait and 126 pt in landscape.
  Other compact activities use 200 or 220 pt before status bar limits.
- Expanded cards use the available width after side margins, up to 480 dp.

## Status bar clearance
In portrait the service finds the status bar window (a `TYPE_SYSTEM` window at the top, 1-400 px tall,
at least half the screen wide) and walks up to 300 of its accessibility nodes, reading bounds only. Views wholly
left or right of the camera mark how far a compact island may grow (`maxHalfWidth`, minus an 8 dp margin). In DUAL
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

Landscape uses the long side as the width. The pill and bubble sit together at the centre of the wide edge,
4 scaled dp below the top, clear of the side camera. With the status bar visible, all ordinary activities
are available. **Show over fullscreen apps** keeps alerts and landscape media visible when the bar disappears.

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

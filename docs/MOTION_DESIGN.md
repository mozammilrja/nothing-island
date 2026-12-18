# Motion design

How the island and the app move. Island motion is in `core/overlay` (`Spring.kt`, `IslandRenderer.kt`); app motion
is plain Compose. Performance measurements are in [PERFORMANCE.md](PERFORMANCE.md).

## Island shape morph
Every `IslandRenderer.render(state)` computes a target rectangle, an optional bubble rectangle and a corner radius,
then animates from the current shape with one `ValueAnimator` (0 to 1) driven by a `Spring` interpolator.
- **Spring** (`Spring.kt`): a damped harmonic oscillator used as a `TimeInterpolator`. `zeta` is damping
  (below 1 overshoots), `response` is the period in seconds. Duration is the settle time (amplitude below 0.1 %),
  clamped to 0.2-1.6 s.
- **Growing vs shrinking** (`Spring.of(bounciness, speed, growing)`):

  | | Damping `zeta` | Response |
  |---|---|---|
  | Growing (wider or taller) | `1 - 0.55 * bounciness` | `0.5 s / speed` |
  | Shrinking | `1 - 0.25 * bounciness` | `0.42 s / speed` |

  `bounciness` is clamped to 0-1 (default 0.3) and `speed` to 0.3-3 (default 1). Collapsing is quicker and
  bounces less than expanding.
- **What interpolates**: the main rect, the bubble rect and the corner radius, linearly by the spring value.
  Compact shapes are full capsules; expanded shapes use a ~44 pt radius.
- **Interruptions**: a new state cancels the running animation and starts from the current in-between shape, so
  there is no jump.
- **Window**: before animating, the host window is resized to the union of the start and end shapes; when the
  animation ends it shrinks to the final shape (`Listener.onWindow`).

## Content transition
Content cross-fades inside the clipped shape, on the animator's linear fraction:
- Old content fades out over the first 22 %.
- New content fades in from 28 % to 70 %.
- Bubble content fades in from 30 % to 70 %.
- If only the data changed (same mode, primary id, expanded and stack flags), the old content is not drawn again.
Buttons become tappable once the new content is more than half visible.

## Press feedback
On touch-down the island scales to 0.94 (compact) or 0.985 (expanded) over 110 ms, then springs back with
`Spring(0.55, 0.32)` over 360 ms. A long press springs back immediately when it fires.

## Ambient animation
| Element | Motion | Rate |
|---|---|---|
| Music waveform (dots or bars) | Sines of time per column; decorative, not audio-driven | Display rate, or `maxFps` |
| Charging dots | Next dot pulses (`sin(t / 380 ms)`) | Display rate in CHARGING mode |
| Recording dot | Red dot pulses (`sin(t / 450 ms)`) | Display rate |
| Incoming call | Ring pulse around the avatar, 1.6 s period | Display rate |
| Timers, stopwatch, media progress | Redraw on the next whole second | 1 Hz |

`scheduleFrame()` posts a frame only while one of these is on screen; static states, HIDDEN and SUSPENDED draw no
frames.

## Reduced motion and power saving
`IslandRuntime.renderConfig()` sets:
- `reducedMotion = settings.reducedMotion || !ValueAnimator.areAnimatorsEnabled()` (follows the system
  "remove animations" / animator scale 0). The morph becomes a 160 ms cross-fade with the shape snapping to its
  target, and press feedback is off.
- With battery saver on and "low-power animations" enabled: `bounciness = 0` and `maxFps = 30`.
- `maxFps` (user setting, 0 = display rate) caps ambient animation.

Not implemented: reduced motion does not stop the ambient animations (waveform, pulses); they still run, subject
to `maxFps`.

## Haptics (with motion)
`IslandAccessibilityService` plays composition primitives when haptics are on: `THUD` when an incoming call
becomes primary, `TICK` for a new transient notification, timer-done or charging event, `CLICK` for a long press
and `TICK` for other gestures. Skipped when the device does not support the primitive.

## App (Compose) motion
- Material 3 defaults for navigation, dialogs, switches and sliders.
- `DotField`: `animateFloatAsState` on its `highlight` value (onboarding).
- Troubleshooting FAQ rows: `animateContentSize()` when opening.
- Timer tabs: `animateColorAsState` on the segmented control.
- Timer and stopwatch digits tick at 20 Hz (`delay(50)`) only while the screen is visible.

The app's Compose animations do not read the "Reduce motion" setting; they follow the system animator scale
through Compose's defaults.

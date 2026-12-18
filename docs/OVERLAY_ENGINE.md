# Overlay engine

How the island gets on screen: the window host in `app` and the renderer in `core:overlay`. Why an accessibility
overlay is used is explained in [ARCHITECTURE.md](ARCHITECTURE.md) and
[ANDROID_COMPATIBILITY.md](ANDROID_COMPATIBILITY.md). Motion is in [MOTION_DESIGN.md](MOTION_DESIGN.md).

## Pieces
| Class | File | Role |
|---|---|---|
| `IslandAccessibilityService` | `app/src/main/kotlin/dev/island/IslandAccessibilityService.kt` | Owns the window, detects the environment, plays haptics, runs host effects |
| `IslandRuntime` | `app/src/main/kotlin/dev/island/IslandRuntime.kt` | Owns the `Orchestrator` and providers; maps gestures to effects; builds `RenderConfig` |
| `IslandRenderer` | `core/overlay/src/main/kotlin/dev/island/overlay/IslandRenderer.kt` | A `View` that draws an `IslandUiState` and turns touches into gestures |
| `CutoutGeometry`, `RenderConfig`, `ImageSource` | `core/overlay/.../RenderConfig.kt` | Inputs to the renderer |
| `Spring` | `core/overlay/.../Spring.kt` | Spring interpolator |
| `Glyphs` | `core/overlay/.../Glyphs.kt` | Monochrome icons drawn with paths (no assets) |

`core:overlay` has no Hilt and no knowledge of providers; it depends only on `core:model` and the Doto font.

## Service lifecycle
`onServiceConnected()`:
1. `runtime.start()` (creates the orchestrator, starts every provider, checks health).
2. Seeds `Environment` with screen on, locked and landscape.
3. `buildWindow()` adds one `IslandRenderer` as a `TYPE_ACCESSIBILITY_OVERLAY` window: 1 x 1 px at first,
   `FLAG_NOT_FOCUSABLE | FLAG_LAYOUT_IN_SCREEN | FLAG_LAYOUT_NO_LIMITS | FLAG_WATCH_OUTSIDE_TOUCH |
   FLAG_NOT_TOUCHABLE`, gravity top-start, `LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS`, no inset fitting, title `Island`.
4. Registers for screen on/off, user present and power-save changes (not exported).
5. Collects `runtime.state` into `render()` and `runtime.settings` into `applySettings()`.
6. Schedules `runtime.checkHealth()` every 30 s (notification access check).

`onDestroy()` removes the window, unregisters everything and calls `runtime.stop()`.

## Window sizing
The renderer draws in screen coordinates and tells the host which rectangle it needs through
`Listener.onWindow(screenRect, touchable)`. The host moves and resizes the window to that rect and clears or sets
`FLAG_NOT_TOUCHABLE`. It skips `updateViewLayout` when nothing changed. The rect is the island (plus bubble, plus
the start shape while animating) with 4 dp padding. Result: the window never covers more than the island, and
it ignores touches when HIDDEN, SUSPENDED or IDLE (IDLE is touchable only while a media session exists, so a tap
can reopen music).

## Environment detection
`onAccessibilityEvent` (window-state and windows-changed events only) re-reads the window list and updates
`Environment`: status bar visible, shade open, secure screen, landscape, locked. It reads window types, bounds and
titles, the foreground package, and bounds of the status bar's nodes (see
[DEVICE_COMPATIBILITY.md](DEVICE_COMPATIBILITY.md)). It never reads node text. `onConfigurationChanged` updates
landscape and re-applies settings.

## Rendering
`render(state)` (animated) or `show(state)` (no animation; previews and tests):
1. `targets()` picks the main and bubble rects from the mode:
   - HIDDEN, SUSPENDED: a zero-size point at the camera.
   - IDLE, ERROR, MINIMAL: the resting pill.
   - COMPACT, DUAL, MULTIPLE, CHARGING: a compact pill sized per activity type; DUAL/MULTIPLE add a round bubble.
   - EXPANDED, INTERACTIVE, NOTIFICATION: the expanded card when `expanded` or `showingStack`, else compact.
2. `expandedExtra()` gives each expanded layout's height from the shared grid constants (`PAD` 20, `BODY_GAP` 6,
   `BOTTOM` 16, `LINE` 21, `ROW_GAP` 12, `BUTTON_H` 42, `STACK_ROW` 52, all dp), so the shape matches what is drawn.
3. `onDraw` fills the black shape, clips to it and draws the content. Expanded content dispatches by type:
   `drawMediaExpanded`, `drawIncoming`, `drawCall`, `drawNotification`, `drawNavigation`, `drawClock` (timer,
   stopwatch, timer done, countdown, recording), `drawStack`, else `drawGeneric`.
4. Redaction: when `state.redact` and the activity is `sensitive`, titles become the app name, text becomes
   "Unlock to view" and actions are hidden.
5. `contentDescription` is set from the app name, title and time, so TalkBack can read the island.

## Touch
`onTouchEvent` records the zone under the finger at touch-down. Zones are registered while drawing: `action:<id>`,
`media:play|prev|next`, `seek` (becomes `seek:<fraction>`), `stack:<id>`, `bubble`, `error`, and `body`.
- Swipe: more than 32 dp; the larger axis wins.
- Anything shorter is a tap (no dead zone). Long press uses the system timeout and is cancelled by movement
  beyond touch slop.
- Double tap is only detected on the body and only when a double-tap action is configured (otherwise taps fire
  at once).
- A touch outside the window arrives as `SWIPE_UP` with zone `outside` and collapses an expanded island.

The host forwards each gesture to `IslandRuntime.onGesture()`, which returns a `HostEffect`:
`Launch(PendingIntent)`, `LaunchApp(pkg)`, `Reply(...)` (opens `ReplyActivity`), `OpenTroubleshooting`,
`InCallScreen`, `OpenShade` (`GLOBAL_ACTION_NOTIFICATIONS`). PendingIntents are sent with
`MODE_BACKGROUND_ACTIVITY_START_ALLOWED` on API 34-35 and `ALLOW_ALWAYS` on 36+; nothing is set on 31-33.

## Frame budget
The renderer posts frames only while something moves (see [MOTION_DESIGN.md](MOTION_DESIGN.md)). Images come
from `ImageSource` (`ImageStore`, an in-memory LRU) by key; the renderer never loads files or network itself.

## Other hosts
- `PreviewScreen` in `app/.../ui/screens/Dashboard.kt` embeds an `IslandRenderer` in an `AndroidView` with
  `screenSpace = false` and forwards its gestures to the runtime.
- `IslandGalleryTest` renders into a bitmap; see [VISUAL_TEST_REPORT.md](VISUAL_TEST_REPORT.md).

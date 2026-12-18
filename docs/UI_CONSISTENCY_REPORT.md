# UI consistency report

**Method:** a read of the source on 2026-12-18 (`core/designsystem`, `core/overlay/IslandRenderer.kt`,
`app/.../ui/screens/*`, `feature/timer/TimerScreen.kt`). No screenshots were compared: the island gallery test has
not been run yet (see [VISUAL_TEST_REPORT.md](VISUAL_TEST_REPORT.md)) and there is no screenshot test for the
app screens. Findings are what the code says, not what was seen on a device.

## What is consistent
- **Screen frame.** 35 of the 36 app screens use `IslandScreen` (dot-matrix upper-case title, back arrow, lazy
  list with 16 dp side padding). The exception is `WelcomeScreen` (`Onboarding.kt`), which is a custom full-bleed
  hero by design.
- **Rows.** Settings use the library rows (`SwitchRow` 47, `NavRow` 37, `StatusRow` 19, `InfoRow` 16,
  `IntSliderRow`/`SliderRow` 14, `ChoiceRow` 5 call sites), all built on `RowCard` (18 dp corners,
  `surfaceContainer`).
- **Section labels.** `section()` is used 59 times; always upper-case, red, `labelMedium`.
- **Buttons.** `PillButton` (16 call sites) is the only text button style in the app.
- **Colour in the app.** Screens use `MaterialTheme.colorScheme` or `IslandColors`; two hard-coded colours remain
  (below).
- **Island expanded layouts.** As of the uncommitted renderer change, all expanded layouts share one grid
  (`PAD` 20, `BODY_GAP` 6, `BOTTOM` 16, `LINE` 21, `ROW_GAP` 12, `BUTTON_H` 42 dp), one header row (app identity
  left of the camera, status right of it), and two button shapes (round glyph buttons, full-width capsule rows).
  Layout height is computed from the same constants as the drawing. Whether this removes every overflow has not
  been checked visually yet.
- **Island accents.** One colour per meaning across providers: green calls and charging, orange timers and
  stopwatch, red recording and missed/low, yellow flashlight and battery saver, album-derived for media.

## Inconsistencies found
| # | Where | Issue | Suggested fix |
|---|---|---|---|
| 1 | `IslandRenderer.GRAY` `#98989F` vs `IslandColors.Gray` / `IslandActivity.GRAY` `#8E8E93` | Two secondary grays | Pick one; the island is always on black, so a separate island token is fine if documented |
| 2 | `IslandRenderer.outline` `#3A3A3A`, onboarding hero border `#3A3A3A` vs `IslandColors.Outline` `#2E2E2E` | Two outline colours | Add an island outline token to `IslandColors` or align values |
| 3 | `Dashboard.kt` preview frame `Color(0xFF2A2A2A)` | Hard-coded, same in light and dark | Use a scheme colour, or document it as a fixed "wallpaper" backdrop |
| 4 | Card radii: `RowCard` 18 dp, Troubleshooting `ActionTile` 22, `Panel` 24, timer `Card` 24, `HealthCard` 28, preview frame 28, reply dialog 28, label field 16 | Five radii for card-like surfaces | Define 2-3 shape tokens in `core:designsystem` |
| 5 | `TimerScreen.kt` private `Card`, `Segmented`, `ChipGrid`, `RoundButton`, `TextRound`, `SmallIcon`; `Troubleshooting.kt` private `Panel`, `Chip`, `CheckRow`, `ActionTile`, `Faq`, `HealthCard` | Component-like code outside the library | Move the reusable ones (segmented control, round button, panel, chip) into `Components.kt` |
| 6 | `ReplyActivity` | Always `IslandTheme(dark = true)`, ignores the theme setting | Use the same `themeMode` resolution as `MainActivity`, or document that the dialog is always dark |
| 7 | Island text | Fixed dp sizes; ignores the app's "Larger text" and the system font scale | Decide whether the island should scale text; it has fixed height, so probably cap the scale |
| 8 | `PillButton` | `clickable` without `Role.Button`; other rows set roles | Add `role = Role.Button` |
| 9 | Island accessibility | One `View` with one `contentDescription`; the buttons inside it are not separate accessibility nodes | Add an `ExploreByTouchHelper` exposing the zones |
| 10 | `IslandSettings.redAccent` | Only changes the "+N" stack badge; the setting name suggests more | Rename the setting label or extend its effect |

## Not checked
- Rendering on any device other than Nothing Phone (2a).
- Light and dark themes on every screen; still an open item in [RELEASE_CHECKLIST.md](RELEASE_CHECKLIST.md).
- RTL layouts. `supportsRtl="true"` is set, but the island draws with absolute left/right coordinates and has not
  been tried in an RTL locale.

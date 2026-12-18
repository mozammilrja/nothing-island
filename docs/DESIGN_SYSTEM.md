# Design system

Nothing-inspired, built from scratch (no Nothing or Apple assets).

## Colour
| Token | Value | Use |
|---|---|---|
| Black | `#000000` | Island, dark background |
| Surface / SurfaceHigh | `#111111` / `#1C1C1C` | Cards |
| Outline | `#2E2E2E` (app) / `#3A3A3A` (island renderer) | Borders, optional island outline |
| White / Gray | `#FFFFFF` / `#8E8E93` (app), `#98989F` (island renderer) | Text |
| Red | `#D71921` | Accent: section labels, switches, recording, alerts |
| Green / Orange | `#34C759` / `#FF9F0A` | Calls and charging / timers |
| Paper / Ink | `#F2F2F0` / `#111111` | Light theme |

## Type
- **Doto** (Google Fonts, SIL OFL 1.1), variable font at weight 700 / round 100, for screen titles and island digits.
- System sans for body text.

## Components (`core:designsystem`)
`IslandScreen` (dot-matrix title, back arrow, lazy list), `section`, `RowCard`, `SwitchRow`, `NavRow`, `InfoRow`,
`StatusRow` (green/red dot with a fix action), `SliderRow` / `IntSliderRow` (commit on release), `ChoiceRow`
(radio dialog), `PillButton` (outlined capsule, filled when primary), `DotField` (decorative dot grid), `Gap`.

## Island
- Height = max(37.33 pt scaled to screen width, cutout diameter + 8 dp), centred on the camera; compact widths per activity type.
- Expanded: up to 420 dp wide with user-set side margins.
- Motion: damped spring (bounciness and speed are user settings); 160 ms cross-fade with reduced motion.
- Accent per activity: orange timers, green calls and charging, red recording, media accent from album art.

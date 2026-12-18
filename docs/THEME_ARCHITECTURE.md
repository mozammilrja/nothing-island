# Theme architecture

How light/dark theming and colour flow through the app. Token values are listed in
[DESIGN_SYSTEM.md](DESIGN_SYSTEM.md); components in [COMPONENT_LIBRARY.md](COMPONENT_LIBRARY.md).

## Two separate rendering stacks
| Surface | Stack | Theme source |
|---|---|---|
| Settings app (`MainActivity`, `TimerScreen`, `ReplyActivity`) | Jetpack Compose + Material 3 | `IslandTheme` in `core/designsystem/.../Theme.kt` |
| The island overlay | A custom `View` drawing on `Canvas` (`IslandRenderer`) | Hard-coded colours in `IslandRenderer.Companion` and `IslandActivity` accents |

The resting (compact) island is always black so it blends with the camera hole. Expanded cards are black by default too
(`IslandAppearance.ALWAYS_BLACK`): a white card around the camera stops looking like an island. "Follow app theme",
"Follow system" and "High contrast" are opt-in options in Appearance. On a light card a small black ring is drawn just around the lens.
Colours come from `IslandPalette` (resolved by `ThemeResolver.islandCard`), not from `MaterialTheme`.

## Compose theme
`IslandTheme(dark: Boolean? = null, largeText: Boolean = false, content)`:
- `dark = null` follows `isSystemInDarkTheme()`.
- Picks one of two fixed `ColorScheme`s built from `IslandColors`:
  - **Dark**: black background and surface, `Surface` / `SurfaceHigh` for containers, white primary, red
    secondary/tertiary/error, gray `onSurfaceVariant`.
  - **Light**: `Paper` background, white containers, `Ink` primary, red secondary/tertiary/error.
- Typography: Material 3 defaults, with display and `headlineMedium` styles switched to `DotMatrix` (Doto, weight
  700, `ROND` 100). `largeText = true` scales every style by 1.15.
- No dynamic (Material You) colour. No custom shapes object; shapes are set per component.

## Where the theme is chosen
`MainActivity` reads `IslandSettings.themeMode` (`SYSTEM`, `DARK`, `LIGHT`) and:
1. Resolves `isDark`.
2. Sets light/dark status and navigation bar icons with `isAppearanceLightStatusBars` / `NavigationBars`.
3. Sets the window background to black or `#F2F2F0` to avoid a flash of the wrong colour.
4. Wraps the nav host in `IslandTheme(dark = isDark, largeText = s.largeText)`.

`ReplyActivity` (quick reply dialog) always uses `IslandTheme(dark = true)`.
`TimerScreen` lives in `feature:timer` and inherits the theme from the app's nav host.

## XML themes (`app/src/main/res/values/themes.xml`)
- `Theme.Island`: `android:Theme.Material.NoActionBar`, black window, transparent system bars (edge-to-edge).
- `Theme.Island.Starting`: splash screen on black, then `Theme.Island`.
- `Theme.Island.Dialog`: translucent dialog window for `ReplyActivity`.

These only cover the window before Compose draws. There is no `values-night` resource folder.

## Island colours
| Constant | Value | Where |
|---|---|---|
| Island body | `#000000` | `IslandRenderer.black` |
| Outline (optional, or with high contrast) | `#3A3A3A`, 1 dp stroke | `IslandRenderer.outline` |
| Secondary text | `#98989F` | `IslandRenderer.GRAY` |
| Button fill | `#2C2C2E` | `IslandRenderer.BUTTON` |
| Accents | green `#34C759`, red `#D71921`, orange `#FF9F0A`, yellow `#FFD60A` | `IslandActivity` companion |
| Media accent | Most saturated colour of a 12 x 12 downscale of the album art, brightened; white for gray art | `MediaProvider.accentOf` |

`RenderConfig.redAccent` only switches the "+N" stack count badge between red and white.
`RenderConfig.outline` is on when either "outline" or "high contrast island" is enabled
(`IslandRuntime.renderConfig`).

## Settings that affect appearance
| Setting | Effect |
|---|---|
| `themeMode` | App light/dark only |
| `largeText` | App typography x1.15 only; island text size is unchanged |
| `highContrast`, `outline` | Island outline |
| `redAccent` | Island badge colour |
| `dotMatrixDigits` | Island clock digits in Doto vs system sans |
| `sizeScale` | Island size |

## Known gaps
- Island grays (`#98989F`, `#3A3A3A`) differ from the design tokens (`#8E8E93`, `#2E2E2E`); see
  [UI_CONSISTENCY_REPORT.md](UI_CONSISTENCY_REPORT.md).
- `largeText` does not affect the island.

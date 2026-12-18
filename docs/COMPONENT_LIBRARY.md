# Component library (`core:designsystem`)

All shared Compose UI lives in two files:
- `core/designsystem/src/main/kotlin/dev/island/designsystem/Theme.kt`: `IslandColors`, `DotMatrix`, `IslandTheme`
  (see [THEME_ARCHITECTURE.md](THEME_ARCHITECTURE.md)).
- `core/designsystem/src/main/kotlin/dev/island/designsystem/Components.kt`: the components below.

The module exposes Compose UI, Material 3 and extended Material icons as `api` dependencies, and ships one
resource: `res/font/doto.ttf` (Doto, SIL OFL 1.1). The island overlay does not use these components; it draws
with `Canvas` in `core:overlay`.

## Components
Usage counts are call sites in `app/src/main` and `feature/timer/src/main` at the time of writing.

| Component | Signature (short) | What it is | Uses |
|---|---|---|---|
| `IslandScreen` | `(title, onBack?, modifier, actions, content: LazyListScope.() -> Unit)` | `Scaffold` + `TopAppBar` with the title upper-cased in `headlineMedium` (Doto), a back arrow when `onBack` is set, and a `LazyColumn` with 16 dp side padding and 2 dp row spacing | 35 |
| `section` | `LazyListScope.section(title, note?)` | Upper-case `labelMedium` label in the secondary (red) colour, optional note below. Item key `section-<title>` | 59 |
| `RowCard` | `(modifier, onClick?, content)` | Full-width box, 18 dp corners, `surfaceContainer` background, 18 x 14 dp padding; clickable when `onClick` is set. Base of every row below | 1 direct |
| `SwitchRow` | `(title, checked, onChange, subtitle?, enabled)` | Whole row is `toggleable` with `Role.Switch`; Material `Switch` with red checked track | 47 |
| `NavRow` | `(title, subtitle?, icon?, trailing?, onClick)` | Optional leading icon, trailing value text, chevron | 37 |
| `InfoRow` | `(title, value, valueColor)` | Read-only label and value | 16 |
| `StatusRow` | `(title, ok, detail?, actionLabel?, onAction?)` | 10 dp green/red dot; shows the action label only when not ok | 19 |
| `SliderRow` | `(title, value, range, onChange, steps, format, subtitle?)` | Slider with live value text; keeps local state while dragging and calls `onChange` once on release | 3 |
| `IntSliderRow` | `(title, value, range: IntRange, onChange, unit, subtitle?)` | `SliderRow` with integer steps (at most 100) and a unit suffix | 11 |
| `ChoiceRow` | `<T>(title, options, selected, label, onSelect, subtitle?)` | `NavRow` that opens an `AlertDialog` of radio rows (`Role.RadioButton`); closes on select | 5 |
| `PillButton` | `(text, onClick, modifier, primary, enabled)` | 52 dp capsule, 1 dp outline, upper-case label; filled with `onBackground` when `primary`; dimmed when disabled | 16 |
| `DotField` | `(modifier, dot = 3.dp, gap = 14.dp, color, highlight)` | Decorative `Canvas` grid of dots, brighter towards the centre; `highlight` animates brightness | 1 |
| `Gap` | `(h: Dp)` | Vertical `Spacer` | 12 |

## Rules the components follow
- Colours come from `MaterialTheme.colorScheme`, so every component works in light and dark. Exceptions:
  `StatusRow` uses `IslandColors.Green` / `Red` directly, and `SwitchRow`'s checked thumb is `Color.White`.
- Upper-case is applied in code (`title.uppercase()`), not in strings.
- Rows are whole-row tap targets with semantic roles (`Switch`, `RadioButton`) where Material provides one.
  `PillButton` uses `clickable` without a role.
- Settings writes are debounced by design: sliders commit on release so DataStore is not written every frame.

## Tests
`app/src/androidTest/kotlin/dev/island/ComponentsUiTest.kt` (Compose UI, device):
- `switchRowTogglesWhenRowIsTapped`
- `choiceRowOpensDialogAndSelects`
- `screenTitleIsUppercase`

No other component has a test, and there are no `@Preview` functions in the module.

## Not in the library
These are built ad hoc in screens rather than shared: the onboarding hero layouts (`Onboarding.kt`), the
troubleshooting action tiles (`ActionTile` in `Troubleshooting.kt`), the timer tabs, dial, steppers and lap list
(`TimerScreen.kt`), and the live preview frame (`Dashboard.kt`). See
[UI_CONSISTENCY_REPORT.md](UI_CONSISTENCY_REPORT.md).

## Adding a component
1. Put it in `Components.kt` (or a new file in the same package) as a top-level `@Composable`.
2. Read colours and type from `MaterialTheme`; add a token to `IslandColors` only if both schemes need it.
3. Give clickable rows a semantic `Role`.
4. Add a case to `ComponentsUiTest` if it has behaviour.
5. List it here and in [DESIGN_SYSTEM.md](DESIGN_SYSTEM.md).

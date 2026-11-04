# dark-mode report

Spec: `docs/dark-mode-spec.md` (the command named `docs/dark-mode.md`, which does not exist). Not committed. Presentation-only plus the settings field: no schema change, no new dependency, no layout change, `ClaudeAiClient.kt` and `local.properties` untouched.

## Verify (real output)
`.\gradlew.bat assembleDebug testDebugUnitTest` -> `BUILD SUCCESSFUL`. **485 tests, 0 failures, 0 errors** (477 before). New: `ThemeTest` 6, plus 2 in `SettingsRepositoryTest` (now 9). No existing test was changed.

## Grep check (outside `presentation/theme/`)
- `AutoFitColors` references: **0** (the object is deleted; before: 301 uses in 36 files).
- `Color(0x` literals: **0** (before: 3, `FillPressed` in Cards, `InkSecondaryText` in Today, `LaterTickOutline` in Workout; these are now palette tokens).
- Also removed: `Color.White` for the highlighted chart dot (now `Surface`), the sheet scrim (now the `Scrim` token), and the baked-in `TextSecondary` in the typography.
- Remaining colour literals: only the `backgroundColor = 0xFF0B0B0B` argument of the dark `@Preview` annotations (a preview-canvas colour, not UI) and the dark window background in `res/values-night/themes.xml`.
- Reads now go through `AutoFitTheme.colors.<token>` (280 sites).

## Contrast (WCAG ratios, computed from the palette values; flag tint composited over Surface)
| | Light | Dark |
|---|---|---|
| Ink / Surface | 21.0 | 19.7 |
| TextBody / Surface | 6.9 | 10.5 |
| TextSecondary / Surface (Fill) | 4.54 (4.13) | 6.99 (6.19) |
| Recovered on Surface / on tinted card | 6.02 / 5.51 | 8.89 / 7.23 |
| Moderate on Surface / on tinted card | **4.06 / 3.79** | 9.30 / 7.51 |
| Fatigued on Surface / on tinted card | 6.58 / 6.01 | 6.74 / 5.73 |
| Flag text-on-tint, on card (pill) Recovered | 7.35 (6.76) | 10.05 (8.54) |
| Moderate | 5.32 (4.84) | 10.07 (8.40) |
| Fatigued | 7.87 (7.16) | 8.48 (7.42) |
Dark meets >= 4.5:1 everywhere, and `ThemeTest` asserts it (including the prominent card's text and caption). **Light mode has two pre-existing values under 4.5:1**: the amber Moderate headline (4.06 on white, 3.79 on its tinted card) and TextSecondary on Fill (4.13). Light was required to look exactly as before, so I left it; they are the first thing to change if light contrast matters.

## What changed
- New `presentation/theme/AutoFitPalette.kt`: immutable `AutoFitPalette`, `LightPalette` (the original values), `DarkPalette` (the spec table), `LocalAutoFitPalette`. Beyond the spec's tokens it carries `FatiguedOutline`, `SheetHandle`, `FillPressed`, `LaterTickOutline`, `Scrim`, the four tint alphas, and the `InkCard*` tokens.
- `Theme.kt`: `AutoFitTheme.colors`, `AutoFitTheme(choice)` (SYSTEM follows `isSystemInDarkTheme`), palette -> Material colour scheme (so dialogs, pickers and switches follow), no dynamic colour. `Type.kt`: typography is built per theme (`autoFitTypography`) because the muted label styles carried a fixed grey.
- A mechanical `AutoFitColors.X` -> `AutoFitTheme.colors.X` swap in 38 files. `ReadinessColors.kt` helpers became `@Composable @ReadOnlyComposable`; charts, `PlateDiagram` and the completion ring read the palette once, outside their draw lambdas.
- `InkCard` (Today's "Up next" / "Workout in progress", Readiness' prescription): black in light; in dark it is the Fill colour with a 1 dp Outline border (a transparent border in light, drawn over the edge so no layout change). Text and buttons inside use `OnInkCard`, `OnInkCardSecondary`, `InkCardCaption`.
- Flag tints in dark: card 14%, pill 22% (Moderate pill also 22%). Scrim: black 60% in dark (Ink 40% in light, as before).
- Setting: `ThemeChoice { SYSTEM, LIGHT, DARK }` (domain, with `resolveDark`), `AppSettings.theme`, stored as a string with exhaustive `when` mappers (unknown or missing value -> SYSTEM). Settings has an "Appearance" section with three `ChoiceChip`s.
- `MainActivity`: observes the theme (initial value read up front so a saved Dark never flashes light), re-applies edge-to-edge when the active theme changes so status/navigation bar icons are light on dark.
- `res/values-night/themes.xml`: dark window background to avoid a white flash at start when the system is dark.
- Dark `@Preview`s (uiMode night) added next to the existing previews for Today, Readiness (Green and Red deload), Workout mid-session, Swap sheet (AI suggestion), History and Summary.

## Choices beyond the spec
- Token names stay capitalised (Ink, Fill, ...) so the swap was mechanical and they match the v3 names.
- `OnInkCard` is the same in both themes (white, intended); every other token differs (tested).
- Dark `InactiveSegmentAlpha` 0.16 and `FatiguedOutline`/`SheetHandle`/`FillPressed`/`LaterTickOutline` dark values are mine (the spec did not list them).
- If the user picks Dark on a light-system phone, the very first launch frame uses the light window background (the XML night qualifier only follows the system); Compose draws dark immediately after.

## Could not verify
Everything on the owner emulator checklist (section 6): I have not seen any screen in dark or confirmed that light looks identical to before (the light palette values, tint alphas and scrim are the original numbers). Specifically unchecked: charts, PR and flag pills, tick circles, the Material date/time pickers, the swap and plates sheets, and the bar icon colours in dark. The dark previews compile but were not rendered. Hard-coded colours inside Material components I did not override (for example default ripple or disabled alphas) may still look off in dark.

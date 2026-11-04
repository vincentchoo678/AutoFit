# Spec: dark-mode (theme-aware tokens, dark palette, theme setting)

Save as `docs/dark-mode-spec.md`. Run with `/implement-spec docs/dark-mode-spec.md`.
Report to `docs/reports/dark-mode-report.md`. Run order: 4 of 5.

## 0. Ground rules (repeat of CLAUDE.md, all apply)
- Follow `CLAUDE.md`. Presentation-only (plus the settings field). No schema change, no new dependencies, no layout changes.
- Never weaken or delete existing tests.
- Plan first: count the direct uses of `AutoFitColors.*` (and raw `Color(0x...)`) outside the theme files, and list the screens/components that use them.

## 1. Theme-aware tokens
- Replace direct references to the light colour constants with a theme-aware token set: an immutable `AutoFitPalette` (same token names as restyle-a: Ink, OnInk, Surface, Fill, Divider, Outline, TextSecondary, TextBody, TextDisabled, Recovered, Moderate, Fatigued, and the three Dark/text-on-tint variants) provided through a `CompositionLocal` and read as `AutoFitTheme.colors.<token>`. `ReadinessColors.kt` helpers read from it. Charts, sheets, the bottom bar, the launcher-independent splash/status bars all use it.
- No component may keep a hard-coded light colour (a grep check in the report: zero `Color(0x` and zero `AutoFitColors.` uses outside the theme files).

## 2. Dark palette (monochrome, inverted)
| Token | Light | Dark |
|---|---|---|
| Ink (primary text, primary button fill) | #000000 | #FFFFFF |
| OnInk | #FFFFFF | #000000 |
| Surface | #FFFFFF | #0B0B0B |
| Fill | #F4F4F4 | #1A1A1A |
| Divider | #EFEFEF | #242424 |
| Outline | #DFDFDF | #3A3A3A |
| TextSecondary | #767676 | #9A9A9A |
| TextBody | #5A5A5A | #BDBDBD |
| TextDisabled | #9C9C9C | #5E5E5E |
| Recovered | #12714A | #4CC38A |
| Moderate | #A8741A | #E0A940 |
| Fatigued | #A8342A | #F0705F |
| Recovered/Moderate/Fatigued text-on-tint | #0E5C3C / #8A5E12 / #8A2A22 | #7FE0B0 / #F2C875 / #F7A397 |
Flag tints in dark: card 14% alpha, pill 22% alpha. The black prescription card ("InkCard") becomes the Fill-on-dark card with a 1 dp Outline border in dark mode (a white card would glare). Scrim: black 60% in dark.
Check contrast: body text and flag headlines >= 4.5:1 on their backgrounds in both themes (state the measured ratios for the flag colours in the report).

## 3. Theme setting
- `AppSettings.theme: ThemeChoice { SYSTEM, LIGHT, DARK }` (default SYSTEM) in Settings: section "Appearance", three `ChoiceChip`s.
- Status and navigation bar icons follow the active theme (light icons on dark).
- Dynamic colour stays off (the design is monochrome).

## 4. Previews and tests
- Add dark `@Preview`s (uiMode night) for Today, Readiness (Green and Red), Workout mid-session, Swap sheet, History, Summary.
- JVM tests: `ThemeChoice` resolution (SYSTEM follows the system flag), settings round-trip, and a palette test that every token differs between light and dark except where intended (flag hues may share hue).

## 5. Verification and report
Build + unit tests, real results, do not commit. Report: grep check result, contrast ratios, files, test counts.

## 6. Owner emulator checklist
1. Settings -> Dark: every screen readable (Today, Readiness each flag, Routines, editor, Workout with warm-ups, swap sheet, plates sheet, Summary, History, calendar, progress chart, measurements, Profile, library, Settings, dialogs).
2. System mode: toggle the emulator's dark theme in quick settings -> app follows.
3. Charts, PR pills, flag pills and the tick circles are visible in dark.
4. Light mode looks exactly as before.

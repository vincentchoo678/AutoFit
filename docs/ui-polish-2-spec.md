# ui-polish-2 spec

Five small UI changes. **No schema change, no AI change, no new dependency.** CLAUDE.md applies in full.

## 1. Tapping the current tab goes to its root
Bug: History -> exercise progress (e.g. Incline Bench Press) -> tap History in the bar: nothing happens. `tabForRoute` maps
`EXERCISE_PROGRESS` and `WORKOUT_DETAIL` to HISTORY, so `navigateToTab(HISTORY)` with `launchSingleTop` + `restoreState` keeps the detail.
Fix in `AutoFitNavHost`: the bar's `onSelect` calls a new `onTabTapped(tab)`: if `tab == selectedTab`, `popBackStack(tabRoute(tab), inclusive = false)`;
if that returns false (the tab root is not on the stack, e.g. exercise progress opened from Today's PBs), fall back to `navigateToTab(tab)`.
Other taps unchanged. Applies to all four tabs. Do not change `tabForRoute` or `navigateToTab`.

## 2. Routines screen: collapsible list, New routine at the top
- "Other routines" becomes a header row "Other routines (n)" with a chevron; tap toggles. Collapsed by default when n > 3, expanded when
  n <= 3; the choice survives rotation (`rememberSaveable`). Row menu (Set as active, Edit, Rename, Duplicate, Delete) unchanged.
- The bottom "New routine" button moves to the top: a compact "+ New routine" button at the right of the screen header, opening the existing
  New routine sheet (Generate with AI / Build my own / Duplicate). Remove the bottom button. The empty state (no routines) is unchanged.

## 3. Green "done" ticks and bars on Today
- New palette token `Done` (and `OnDone` for the icon on it) in both light and dark palettes, based on the existing Fresh green.
  Contrast (add to the existing palette tests): `Done` vs Surface >= 3:1 and `OnDone` vs `Done` >= 3:1 (non-text UI), in both themes.
- "This week" circles: a done day uses `Done` fill and `OnDone` check (today's outline ring unchanged).
- Workouts-per-week chart: bars use `Done`. `BarChart` gets an optional `barColor` parameter; its default stays the current colour, so other
  callers are unchanged. The goal line stays as it is.

## 4. Generation progress instead of a spinner (`GenerateScreen` loading state)
- A determinate progress bar driven by a pure `estimatedProgress(elapsedMs)`: eases from 0 to 0.90 over `GENERATION_EXPECTED_MS`
  (constant, 20,000), then creeps toward 0.95 and never reaches 1 by itself; on success it animates to 1.0 within 400 ms, then continues to
  the existing next step. It is an estimate: say so in a code comment.
- A stage line from a pure `generationStage(progress)`: "Reading your profile" (< 0.15), "Choosing exercises for your equipment" (< 0.55),
  "Setting sets and rep ranges" (< 0.80), "Checking every exercise against the library" (>= 0.80). Keep "Only your last two sessions are sent".
- A small looping animation above it, drawn in Compose (no image or Lottie dependency): e.g. three bars rising and falling like a bar chart,
  in Ink with the active bar in `Done`. Respect reduced motion (system animator scale 0): no loop, static bars; the progress bar still updates.
- Back / cancel and the failure screens are unchanged.

## 4b. Day preview sheet: "Start workout" always visible
Routines -> tap a day card: on a day with 6+ exercises the sheet's "Start workout" button is below the screen until the sheet is dragged up.
`DayPreviewContent` already gives its `LazyColumn` `weight(1f, fill = false)`, so the likely cause is the sheet opening PARTIALLY expanded
(the content is laid out full height but shifted down). Fix: open this sheet fully expanded (`skipPartiallyExpanded = true` on its sheet
state; if the shared sheet in `common/ui/Sheet.kt` is used, add a parameter with default unchanged rather than changing every sheet),
keep the list scrolling above a pinned footer (status line + Start workout) and give the footer navigation-bar padding.
Verify the actual cause first and say in the report which it was.

## 5. Tests
- JVM: `estimatedProgress` (0 at 0 ms, about 0.90 at the expected time, below 0.95 at 3x, monotonic), `generationStage` boundaries.
- Palette contrast tests for `Done` / `OnDone`.
- Instrumented `SmokeTest`: routines screen with 5 other routines shows "Other routines (5)" collapsed and expands on tap; "+ New routine"
  is displayed without scrolling. Day preview with 8 exercises: "Start workout" is displayed without scrolling.
- Navigation (item 1) is checked on the emulator (no NavHost test harness exists); say so in the report.

## 6. Verification and report
`assembleDebug`, `testDebugUnitTest`, `assembleDebugAndroidTest`; instrumented via `adb install -r` + `am instrument` (NEVER a Gradle
`connected*` task). Report `docs/reports/ui-polish-2-report.md`. Do not commit.

## 7. Owner emulator checklist
1. History -> an exercise's progress -> tap History: back on the History list. Same from a workout detail. Today -> a PB -> tap Today: Today.
2. Routines: "+ New routine" at the top opens the sheet; "Other routines (n)" collapses and expands.
3. Today: done days are green circles with a check; the weekly bars are green; check light and dark mode.
4. Routines -> tap a day with 6+ exercises (e.g. Legs A): "Start workout" is visible right away; the list scrolls above it.
5. Generate a routine: animation, moving bar and changing stage text; it completes to 100 % before the result appears.

# Report: ui-polish-2 (13 Nov 2026)

No schema change, no AI change, no new dependency. Not committed.

## Changes
1. **Tab re-tap** (`navigation/AutoFitNavHost.kt`): `onTabTapped(tab, selected)`; tapping the selected tab does `popBackStack(tabPopRoute(tab), inclusive = false)` and falls back to `navigateToTab(tab)` if that returns false. `tabForRoute` and `navigateToTab` are unchanged. The Routine tab pops with `ROUTINE_SELECTION_PATTERN` (its registered route has an optional argument), the other tabs with their plain route.
2. **Routines** (`routine/RoutineSelectionScreen.kt`): "Other routines (n)" header row with a chevron, collapsed by default when n > 3 (`rememberSaveable`, so it survives rotation); row menu unchanged. "+ New routine" is a compact button at the right of the routine header (main view only), opening the existing New routine sheet; the bottom button is removed. Empty state unchanged.
3. **Done green**: palette tokens `Done` / `OnDone` (both themes), used for done circles and check on Today and for the weekly bars (`BarChart(barColor = Color.Unspecified)`, so other callers still get Ink). Goal line and the 35 % current-week bar are unchanged.
4. **Generation progress** (`routine/GenerationProgress.kt`, `GenerateScreen.kt`, `AutoFitConstants`): pure `estimatedProgress` (ease-out to 0.90 at `GENERATION_EXPECTED_MS` = 20 s, then creeps toward 0.95 and is capped just below it) and `generationStage` (four stages). The loading block shows a bars animation (Ink bars, the tallest one in `Done`; static when the system animator scale is 0), a determinate bar and the stage line; "Only your last two sessions are sent" stays. On success the screen keeps showing the loading state, fills the bar to 100 % in 400 ms, then continues. Back/cancel and failure screens unchanged. The code comment says the bar is an estimate.
4b. **Day preview sheet**: `AutoFitSheet(skipPartiallyExpanded = false)` parameter (default unchanged for all other sheets); new `DayPreviewSheet` opens fully expanded; footer (status line + Start workout) is pinned under the scrolling list with navigation-bar padding.

## Cause of the 4b bug
Verified before fixing: I wrote the instrumented test against the production sheet (8 exercises, no scrolling) and ran it first. It failed ("Start workout" not displayed) while the other new tests passed. After `skipPartiallyExpanded = true` it passes. So the cause was the partially expanded sheet, as the spec suspected; the existing `weight(1f, fill = false)` layout was not the problem.

## A bug found by driving the emulator (item 1)
My first version used `onSelect = ::onTabTapped`, a reference to a local function that read `selectedTab`. A temporary log showed it always saw `selected=TODAY`: Compose memoized the reference and it never saw later values, so the tap did nothing (the original bug). Fix: pass the selected tab in explicitly (`onSelect = { tab -> onTabTapped(tab, selectedTab) }`). The log line was removed.

## Tests and verification (real output, filtered)
- `assembleDebug`, `testDebugUnitTest`, `assembleDebugAndroidTest`: BUILD SUCCESSFUL.
- Unit tests: 1,060 (1,052 before; +7 `GenerationProgressTest`, +1 `ThemeTest` Done contrast), 0 failures, 0 errors, 0 skipped.
- Instrumented on emulator-5554 (`adb install -r` + `am instrument`, no `connected*`): OK (97 tests; +4 new SmokeTests: 5 other routines collapsed and expand on tap, 3 others start expanded, "+ New routine" displayed without scrolling, day sheet with 8 exercises shows Start workout without scrolling). NFR-01 still passes.
- `ThemeTest` additions: `Done` vs Surface >= 3:1 and `OnDone` vs `Done` >= 3:1 in light and dark; both tokens are added to the "differs between themes" list.
- Emulator, driven with adb taps: History -> workout detail -> exercise progress -> tap History returns to the History list; from workout detail too; tapping History on the History list, Routine twice, Today twice stays put. A screenshot of the Routines screen (dark) shows the header with the button and the menu.

## Choices beyond / different from the spec
- The spec says "existing Fresh green"; the palette has no such token, so `Done` uses the `Recovered` values (light `0xFF12714A`, dark `0xFF4CC38A`), `OnDone` white / black.
- Pop route pattern for the Routine tab (above); `DayPreviewSheet` extracted so the test exercises the production sheet.
- `estimatedProgress` is capped 0.001 below 0.95 so float rounding cannot reach the ceiling (my first version failed a 100x test).
- Leaving the Generate screen during the 400 ms finishing animation clears the pending success flag (the routine is already saved).
- On a narrow screen a long routine name wraps in the header column next to the button (seen with "6-Day PPL Hypertrophy"); acceptable, not changed.

## Not verified
- The generation screen (animation, moving bar, stage text, finishing to 100 % before the result) was not run: it needs a real API call. Only the pure functions are tested.
- Today's green circles and bars in light and dark were not looked at; contrast is covered by the unit test only.
- Item 1's fallback (exercise progress opened from Today's PBs, History root not on the stack) was not driven on the emulator.
- The pinned footer's navigation-bar padding was not checked with a screenshot (the sheet is covered by the instrumented test, which does not model gesture-bar insets).

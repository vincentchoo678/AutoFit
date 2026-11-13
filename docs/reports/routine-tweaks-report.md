# Report: routine-tweaks (13 Nov 2026)

No schema change, no AI change, no new dependency. Not committed.

## Changes
1. **No reminders card on the Routines screen** (`RoutineSelectionScreen.kt`): the `GentleRemindersCard` call is removed. `GentleRemindersCard.kt`, `routineReminders` and the editor's use of them are untouched.
2. **No back arrow**: `BackTopAppBar` removed from the Routine tab root; the content gets 8 dp top padding so the header does not touch the status bar. System Back is unchanged.
3. **"+ New routine" under "Start an empty workout"**: the ui-polish-2 header button is reverted (the routine name has the full header width again, next to the menu). Both rows are text actions in one `Column`, so they sit together (first try left them 20 dp apart, like page sections). It opens the existing New routine sheet. Empty state unchanged.
4. **Calendar** (`CalendarSheet.kt`): workout days use `Done` fill and `OnDone` text; today's ring and other days unchanged.

## Tests
- `SmokeTest`: `routines_newRoutineButton_isDisplayedWithoutScrolling` replaced by `routines_newRoutine_isUnderStartAnEmptyWorkout` (scrolls to both texts and asserts them displayed). New `routines_screenShowsNoGentleRemindersCard`.
- No SmokeTest expected the reminders card on the routine screen (the reminder tests render `GentleRemindersCard` directly, which stays valid), so none needed retargeting to the editor.
- No JVM test changes; `routineReminders` tests untouched.

## Verification (real output, filtered)
- `assembleDebug`, `testDebugUnitTest`, `assembleDebugAndroidTest`: BUILD SUCCESSFUL.
- Unit tests: 1,060, 0 failures, 0 errors, 0 skipped.
- Instrumented on emulator-5554 (`adb install -r` + `am instrument`, no `connected*`): OK (98 tests, +1 new).
- Emulator, driven with adb (read-only navigation): Routine tab has no Back node and no "A few gentle reminders"; "Start an empty workout" then "+ New routine" then "Other routines (12)" in that order; tapping "+ New routine" opens the sheet (Generate with AI, Build my own). Screenshots of the Routine tab and of History -> Calendar (dark): workout days are green circles with dark numbers, today has the ring.

## Choices and consequences
- Inside another routine's day grid (opened from "Other routines") the app-bar arrow that returned to the overview is gone. That path is still covered by the existing "Back to routines" text action and the `BackHandler(enabled = viewingRoutineId != null)` (system Back).
- The `onBack` parameter of `RoutineSelectionScreen` is now unused; I kept the signature to avoid touching the nav host.

## Not verified
- Light-mode Calendar and the Routine tab in light mode were not looked at (the green token's contrast is covered by the ui-polish-2 unit test).
- The routine editor still showing the reminders card was not re-checked on the emulator; no editor code changed.
- The layout after the final spacing tweak (the two rows in one Column) was verified by the passing tests only, not by a new screenshot.

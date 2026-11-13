# routine-tweaks spec

Four small UI changes. **No schema change, no AI change, no new dependency.** CLAUDE.md applies in full.

## 1. Routines screen: no gentle reminders card
Remove `GentleRemindersCard` from the routine screen (`RoutineSelectionScreen.kt`). Keep it in the routine editor, keep `routineReminders`
and all its tests (the code stays; it is only not shown on this screen). Update the SmokeTest that expects the card on the routine screen,
if any, to target the editor instead (say which in the report).

## 2. Routines screen: no back arrow
The Routine tab root shows a back arrow in its header. A tab root has none (Today, History and Profile have none). Remove it from the
routine screen header; the system Back behaviour is unchanged (goes to Today, as now).

## 3. "New routine" under "Start an empty workout"
Revert the header "+ New routine" button from ui-polish-2. Put "+ New routine" directly under "Start an empty workout", in the same row
style (it opens the existing New routine sheet). The routine name then has the full header width (no more wrapping next to a button).
Keep the empty state unchanged. Update the ui-polish-2 SmokeTest ("+ New routine" displayed) to the new position (scrolling to it is fine).

## 4. Calendar sheet: green workout days
In `CalendarSheet.kt`, a workout day uses `Done` fill and `OnDone` text (the tokens from ui-polish-2) instead of Ink / OnInk. Today's ring
and the other days are unchanged.

## 5. Verification and report
`assembleDebug`, `testDebugUnitTest`, `assembleDebugAndroidTest`; instrumented via `adb install -r` + `am instrument` (NEVER a Gradle
`connected*` task). Report `docs/reports/routine-tweaks-report.md`. Do not commit.

## 6. Owner emulator checklist
1. Routine tab: no back arrow, no reminders card; "+ New routine" sits under "Start an empty workout" and opens the sheet.
2. Routine editor still shows the reminders card.
3. History -> Calendar: workout days are green circles (light and dark).

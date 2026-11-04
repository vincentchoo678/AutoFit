# Task: gestures follow-up (direct hold-and-drag reordering, Finish with zero ticked sets)

Two fixes to the work in `docs/reports/gestures-workout-report.md`. No Room change: do NOT bump the database version.

## Ground rules
- Follow CLAUDE.md. Smallest change that does the job; no unrelated refactors.
- Paths are LOGICAL package locations under `com.autofit`. Find existing files by name.
- Do NOT change model strings in ClaudeAiClient.kt. Do NOT read local.properties. No new dependency (if you think one is needed, STOP and ask).
- Overload/readiness logic untouched. Never weaken existing tests.
- Plain Material 3 (restyle comes later).

## Verify (report real output; do not claim success without running)
1. `.\gradlew.bat assembleDebug --console=plain` : show ONLY lines starting with `e:`, containing `FAILED`, or the final BUILD line.
2. `.\gradlew.bat testDebugUnitTest --console=plain` : same filter.
3. Do not commit. Write your report to `docs/reports/gestures-followup-report.md`; print a five-line summary. List what needs the emulator.

## Part A: reorder like a phone home screen (Workout screen AND routine editor)
Owner's requirement: hold an exercise, move it where you want, let go. No "Reorder" menu item, no separate reorder mode, no extra taps.

Workout screen:
- Remove the "Reorder" overflow item and the separate reorder-mode screen/state (including its Done button and its back handler). Keep **Add Exercises** and **Cancel Workout** as ordinary buttons at the end of the normal exercise list (Cancel Workout keeps its confirm dialog and behaves as Discard).
- **Long-press an exercise card header** (the name row) to pick it up. On pick-up:
  - give a short haptic tick (`HapticFeedbackType.LongPress`);
  - all exercise cards animate to a compact "collapsed" form (one row each: drag handle, name, "N sets"), so every row has equal height and the whole workout fits on screen; the held row lifts (elevation, slight scale) and follows the finger vertically;
  - the other rows slide out of the way as the held row crosses their midpoints (use `dragTargetIndex`; animate the displaced rows with an offset or `animateItem`).
- On release: the held row drops into the slot, the cards expand again in the new order, and the list scrolls so the moved exercise is visible. Call `onMoveExercise(from, to)` ONCE on release (not on every crossing), which reuses the existing reorder logic including the rest-timer remap.
- Cancel the drag cleanly if the gesture is cancelled, the screen loses focus, or a swap is in flight (reorder is blocked while swapping, as now).
- Long-press must not interfere with scrolling, with the text fields, or with the set-row swipe gestures: the long-press target is the exercise header only.
- Reuse and adapt `presentation/common/ReorderableList.kt` where it fits; delete code that becomes unused. The shared helpers `moveItem`, `dragTargetIndex`, `remapTimerExerciseIndex` stay and stay tested.
- Back handling gets simpler: back = the Discard dialog (as designed). Make sure no stale `BackHandler` for the removed mode remains.

Routine editor:
- Same interaction on the exercise cards: long-press the card header, the cards collapse to name rows, drag, release, expand. Remove the "Reorder" menu item and the editor's separate reorder mode/Done button. Swipe-to-delete with Undo stays (the swipe is on the card; the long-press is on the header, so they must not conflict; if they do, say so in the report).

## Part B: Finish with zero ticked sets
Today, tapping **Finish** with no ticked sets silently discards the session and leaves. Change it to ask first.
- Zero ticked sets -> dialog: title **"No sets logged"**, message **"You haven't ticked any sets, so there is nothing to save. Finishing will discard this workout."**, buttons **Discard workout** and **Keep training**. **Discard workout** runs the existing discard path (delete session, single pop, same as Cancel Workout). **Keep training** just closes the dialog.
- At least one ticked set and some unticked: unchanged ("N sets aren't ticked. Unticked sets are discarded." with Finish anyway / Keep training).
- All sets ticked: unchanged (finish immediately).
- The dialog must survive rotation/recomposition like the other dialogs (state flag in the ViewModel, same pattern as the existing Finish confirmation).

## Part C: tests (pure JVM)
- If you extract the Finish decision into a pure function (recommended), e.g. `finishOutcome(doneSets: Int, totalSets: Int)` returning `DiscardEmpty` / `ConfirmUnticked(count)` / `FinishNow`, test: 0 of 5, 0 of 0, 2 of 5, 5 of 5, and the boundary of 1 ticked.
- Existing drag/reorder helper tests must still pass unchanged.

## Emulator checklist (owner runs this; do not claim it passed)
1. Hold an exercise name: haptic tick, all cards collapse, the held one lifts. Drag past others: they shift. Release: cards expand in the new order. No menu or extra taps needed.
2. Normal scrolling and typing in kg/reps fields are unaffected; swiping a set row still deletes the set.
3. Reorder while a rest timer runs: the timer stays with its exercise. Ticked sets stay attached.
4. Finish with nothing ticked -> "No sets logged" dialog. Keep training: nothing changes. Discard workout: one pop to the routine screen, no bounce to Readiness.
5. Editor: hold a card header, drag, release; swipe a card to delete and Undo still works.
6. Back button on the workout opens "Discard workout?" only (no leftover reorder-mode behaviour).

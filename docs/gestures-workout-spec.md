# Task: workout gestures (swipe-delete, drag-reorder), per-set rest, Add Exercises, Cancel/Discard workout

Replaces buttons with gestures on the Workout screen and the routine editor, and adopts three features from the reference gym-log app.
Owner decisions (final):
1. **Swiping a SET deletes the set** (and its rest divider goes with it). **Rest time is removed separately, per set**, by swiping that set's rest divider. Removing rest never deletes the set.
2. A ticked set CAN be swiped: it is unlogged and later sets are renumbered.
3. Leaving a workout (back button, back gesture, top-bar back) asks **"Discard workout?"** and discard DELETES the session.
4. Bottom tab bar is NOT part of this task.

No Room schema change: do NOT bump the database version (renumbering is an UPDATE, not a schema change).

## Ground rules
- Follow CLAUDE.md. Smallest change that does the job; no unrelated refactors.
- Paths are LOGICAL package locations under `com.autofit`. Find existing files by name; match each file's own `package` line.
- Do NOT change model strings in ClaudeAiClient.kt. Do NOT read local.properties.
- Domain stays pure Kotlin. Tunable numbers go in `AutoFitConstants`.
- Overload and readiness logic must not change. Existing tests must pass unchanged (update only fakes/constructors that your change touches).
- Prefer NO new dependency (use Compose foundation `pointerInput`/`detectDragGesturesAfterLongPress`, Material 3 `SwipeToDismissBox`). If you believe a library is needed, STOP and ask instead.
- Plain Material 3 for now (restyle comes later).
- All DB writes go through the existing write Mutex in the workout ViewModel/repository, in tap order.

## Verify (report real output; do not claim success without running)
1. `.\gradlew.bat assembleDebug --console=plain` : show ONLY lines starting with `e:`, containing `FAILED`, or the final BUILD line.
2. `.\gradlew.bat testDebugUnitTest --console=plain` : same filter.
3. Do not commit. Write your report to `docs/reports/gestures-workout-report.md`; print a five-line summary. In the report list anything you could not verify without an emulator.

## Part A: pure helpers and constants
Create `domain/workout/WorkoutGestures.kt` (pure Kotlin) and tests for every function:
- `fun <T> moveItem(list: List<T>, from: Int, to: Int): List<T>` : out-of-range or `from == to` returns the list unchanged; never mutates the input.
- `fun dragTargetIndex(fromIndex: Int, dragOffsetPx: Float, itemHeightPx: Float, itemCount: Int): Int` : index the dragged item should occupy after moving `dragOffsetPx` vertically (round to nearest slot, clamp to 0..itemCount-1; `itemHeightPx <= 0` returns `fromIndex`).
- `fun remapTimerExerciseIndex(timerIndex: Int, from: Int, to: Int): Int` : where the rest timer's exercise index lands after `moveItem(from, to)` (the timer follows its exercise).
- `fun remapTimerSetNumber(timerSet: Int, deletedSet: Int): Int?` : null if `timerSet == deletedSet` (timer must be cancelled), `timerSet - 1` if greater, else unchanged.
- `fun formatPrevious(set: PreviousSet?): String` : null -> "-"; weight 0 -> "8 reps" ("1 rep" for 1); otherwise "40 kg x 8" (no trailing ".0": 42.5 stays 42.5).
- `fun adjustSetRestSeconds(current: Int, deltaSeconds: Int): Int` : if `current == 0` and delta > 0 -> `REST_STEP_SECONDS`; otherwise `adjustRestSeconds(...)`; a result is never below `REST_MIN_SECONDS` unless it is the explicit "no rest" value 0.
Add to `AutoFitConstants`: `const val REST_NONE_SECONDS = 0` (meaning "no rest after this set").

Add to `domain/routine/RoutineEditing.kt`: `moveExerciseTo(routine, dayIndex, fromIndex, toIndex)` using `moveItem` semantics (out-of-range = no-op). Keep the existing `moveExercise` and its tests.

## Part B: per-set rest and set deletion (Workout ViewModel/state)
- `SetRowUiState` gains `rowId: Long` (stable key from a ViewModel counter; used as the lazy-list key and swipe-state key, because `setNumber` changes on renumber) and `restSeconds: Int` (0 = no rest). Initial rows and added rows use the exercise's `restSeconds` as before. Exercise-level `restSeconds` stays as the default for new sets.
- **Rest dialog** (tap a divider): shows "Rest after set N: m:ss" with -15 s / +15 s (`adjustSetRestSeconds`), **No rest**, and **Apply to all sets** (copies this value to every not-done set of the exercise and sets the exercise default). Edits one set only unless Apply to all is used.
- **Timer**: ticking a set whose `restSeconds == 0` starts no timer and leaves any running timer untouched. Otherwise as today, using that row's `restSeconds`.
- `onRemoveRest(exerciseIndex, setNumber)`: sets that row's `restSeconds = 0`; if that row's timer is running, cancel it.
- `onDeleteSet(exerciseIndex, setNumber)`:
  - Refuse (UI snaps back) if the exercise has only one row.
  - If the row is done: call new repository method `deleteSetAndRenumber(workoutId, exerciseId, setNumber)` (below) so the saved rows stay consistent.
  - If not done: nothing to delete in the DB, but STILL renumber saved rows of later done sets (they shift down by one).
    So the repository call is always made; it is a no-op delete plus renumber when the set was never saved.
  - Update UI rows: remove the row, renumber later rows (`setNumber - 1`), keep their ticks, text and rest.
  - Fix the running rest timer with `remapTimerSetNumber`; cancel it if it belonged to the deleted row.
  - Replace the old "Remove last set" menu item behaviour: remove that menu item (swipe replaces it) and the `onRemoveLastSet` path.
- `WorkoutRepository` (+ impl) and DAO: `suspend fun deleteSetAndRenumber(workoutId: Long, exerciseId: Long, setNumber: Int)`, implemented as ONE `@Transaction`: delete the row, then `UPDATE exercise_performances SET setNumber = setNumber - 1 WHERE workoutLogId = :w AND exerciseId = :e AND setNumber > :n`.
  FIRST check the entity for a unique index covering (workoutLogId, exerciseId, setNumber). If one exists, a bulk UPDATE can violate it mid-statement depending on row order: then renumber in ascending order one row at a time inside the transaction. Report what you found.

## Part C: Workout screen gestures
- **Swipe a set row left** (`SwipeToDismissBox`, `EndToStart` only): red background with a delete icon; on dismiss call `onDeleteSet`. Row-only swipe is fine; when the row is removed, its divider is removed with it (use `Modifier.animateItem()` or equivalent on the combined row+divider item so they leave together). With a single row left, swipe is disabled.
- **Swipe a rest divider left**: grey "Remove rest" reveal, calls `onRemoveRest`, then the divider snaps back showing "No rest" (use `confirmValueChange` returning false so it never dismisses). Disabled when already 0. The divider needs a comfortable touch height (about 28 dp). Tap opens the rest dialog (also to turn rest back on).
- **No-rest divider** renders a thin line with "No rest" in secondary text.
- **Bodyweight exercises** (same test the ViewModel already uses for `allowBlankWeight`): kg column header reads **+kg**, Previous uses `formatPrevious` (reps only for 0 kg). Other exercises keep **kg**.
- **Reorder mode** (long-press on an exercise header, or the "Reorder" item in the exercise "⋯" menu as a non-gesture fallback):
  - The screen switches to a collapsed list: one row per exercise (drag handle icon, name, "N sets"), each of equal height.
  - Long-press a row and drag vertically; the dragged row follows the finger, others shift; on release call `moveItem` via the ViewModel (`onMoveExercise(from, to)`), which reorders the exercise list (ticked sets stay attached to their exercise, they are keyed by exercise id) and remaps the running timer with `remapTimerExerciseIndex`.
  - Use `dragTargetIndex` for the target slot. Implement the drag as one reusable composable (e.g. `presentation/common/ReorderableList.kt` taking items, a key, a row content lambda and `onMove(from, to)`), because the routine editor reuses it.
  - Bottom of reorder mode: **Add Exercises**, **Cancel Workout**, and **Done** (returns to the normal view). System back in reorder mode = Done.
- **Add Exercises** (reorder mode button AND a button at the end of the normal exercise list):
  - Opens the existing exercise picker (reuse the routine builder's picker; list filtered by the profile's available equipment, same "include other equipment" switch). Exercises already in this workout show as "Added" and are not selectable.
  - Each picked exercise is appended as a new `ActiveExerciseUiState` built like a swap result: defaults from `defaultRoutineExercise(master)` (sets, rep range, target RIR), overload prescription and Previous sets recomputed from that exercise's own history, `restSeconds` from its compound flag, first-time hint where it applies. Reuse the swap's rebuild function; do not duplicate it.
  - Added exercises exist only for this session; the saved routine is NOT changed.
- **Cancel Workout** (reorder mode button, with confirm "Discard this workout? All ticked sets will be deleted." Discard / Keep training) behaves exactly like Discard below.

## Part D: leave = Discard
- Top-bar back arrow and system back both open **"Discard workout?"** with **Discard** and **Keep training**. Message: "N ticked sets will be deleted." (omit the count line when zero).
- **Discard**: cancel timers, wait for pending writes (through the Mutex), then delete the whole session via `workoutLogDao.deleteById(workoutId)` (performances cascade; confirm the foreign key really has `ON DELETE CASCADE` in the schema; if it does not, delete performances explicitly in the same transaction). Add `suspend fun discardWorkout(workoutId: Long)` to `WorkoutRepository` (+ impl, and update fakes).
  After this the ViewModel ignores further input (a `discarded` flag) so a late tap cannot write rows for a deleted workout.
- The earlier Finish case "zero ticked sets -> just navigate away" now ALSO calls `discardWorkout` first, so no empty unfinished log is left behind.
- Navigation: after discard, pop back to the same destination the old Leave used. NAV GOTCHA: the Workout route bounces to Readiness when `pendingWorkout` is null, and an earlier bug came from clearing it too early. Do NOT clear `pendingWorkout` before the pop. Pop exactly once; if you clear `pendingWorkout` at all, do it only after the pop completes, and make sure no second navigation fires. If the existing start flow overwrites `pendingWorkout` on the next start, simply leave it set. State in the report what you chose and why.
- Finish keeps its current behaviour and dialog. The old "Leave" dialog is removed.

## Part E: routine editor (reuse the gestures)
- Remove the move up / move down buttons from exercise cards.
- **Swipe an exercise card left to delete it** (same `SwipeToDismissBox` style), with a Snackbar "Removed <name>" and **Undo** (restores at its old index; draft only, nothing is saved until Save).
- **Reorder**: long-press an exercise card header (or "Reorder" in the card menu) -> collapsed name list using the shared `ReorderableList`, with a Done button; applies `moveExerciseTo`.
- Sets are edited with the existing sets stepper (the editor has no per-set rows, so there is no set-level swipe there). Rep range and target RIR steppers stay.
- Validation, Save, dirty-check and Discard-changes dialog stay as they are.

## Part F: tests (pure JVM)
- `moveItem`: forward, backward, same index, out-of-range, input not mutated.
- `dragTargetIndex`: small offsets stay put; half-slot rounding; clamps at both ends; zero item height.
- `remapTimerExerciseIndex`: timer on the moved item follows it; items between shift by one in the right direction; unaffected indices unchanged.
- `remapTimerSetNumber`: deleted -> null; later -> minus one; earlier -> unchanged.
- `formatPrevious`: null, bodyweight 1 rep and many reps, 40 kg x 8, 42.5.
- `adjustSetRestSeconds`: 0 + 15 -> 15; 0 - 15 -> 0; 15 - 15 -> 15 (clamped to min); max clamp.
- `moveExerciseTo` in the editor model: normal, out-of-range no-op, immutability.
- Update fakes for `deleteSetAndRenumber` and `discardWorkout`. Do not delete or weaken existing tests.

## Known limitations (leave as is)
- Repository transactions (renumber, discard cascade) have no automated tests (no instrumented tests in the project); the report must say they need the emulator check below.
- Added exercises and per-set rest changes last for this session only.
- `getLastPerformanceForExercise` can still read sets from workouts killed by process death before this change (not from discarded ones).
- No undo for a deleted workout set (the user re-enters it); editor deletions do have Undo.
- No in-progress session restore after process death.

## Emulator checklist (owner runs this; do not claim it passed)
1. Tick sets 1-3, swipe set 2 away: old set 3 is now set 2 and stays ticked; finish; summary shows 2 sets.
2. Swipe a rest divider: shows "No rest", set stays; tick that set: no timer starts; tap divider, +15: rest returns.
3. Long-press an exercise, drag to the top; ticked sets stay with their exercise; a running timer still belongs to the right exercise.
4. Add Exercises: pick one, log it, finish; it appears in the summary; the saved routine is unchanged.
5. Back with 2 ticked sets -> Discard: lands where Leave used to; History/last-done and next workout's Previous column ignore that session.
6. Editor: swipe an exercise away, Undo, drag-reorder, Save, reopen.

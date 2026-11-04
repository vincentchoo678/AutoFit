# Gestures / workout report

## Changes
- **Part A** `domain/workout/WorkoutGestures.kt` (new): `moveItem`, `dragTargetIndex`, `remapTimerExerciseIndex`, `remapTimerSetNumber`, `formatPrevious`, `adjustSetRestSeconds`. `AutoFitConstants.REST_NONE_SECONDS = 0`. `RoutineEditing.kt`: `moveExerciseTo` (+ `insertExerciseAt` for editor Undo); `moveExercise` and its tests untouched.
- **Part B** `SetRowUiState` gains `rowId`, `restSeconds`. `WorkoutViewModel`: per-set rest (`onRemoveRest`, `onAdjustSetRest`, `onApplyRestToAll`), `onDeleteSet`, `onMoveExercise`, `addExercises` (reuses `buildStateFor`, the swap rebuild), no timer when the ticked row's rest is 0. `onRemoveLastSet` and `onSetRestSeconds` removed. Repository + DAO: `deleteSetAndRenumber` (one `@Transaction`), `discardWorkout`.
- **Part C** `WorkoutScreen`: swipe-to-delete set rows, swipe-to-remove-rest dividers ("No rest" shown, snaps back, 28 dp min height), `+kg` header and `formatPrevious` for bodyweight, reorder mode (long-press header or "Reorder" menu item) with Add Exercises / Cancel Workout / Done, Add Exercises button at the end of the list. New shared `presentation/common/ReorderableList.kt`.
- **Part D** Back arrow and system back open "Discard workout?" (Discard / Keep training, tick count). Discard deletes the session; Finish with zero ticked sets also discards first. Old "Leave" dialog removed. Factory/NavHost pass `masterExerciseRepository`, `profileRepository` (picker data).
- **Part E** Editor: up/down buttons removed; swipe-left delete with Snackbar "Removed <name>" + Undo; reorder via long-press/menu using `ReorderableList` with Done.
- **Part F** `WorkoutGesturesTest` (28), `RoutineReorderTest` (6). No existing test changed. No fake of `WorkoutRepository` exists in tests, so none to update.

## Findings requested by the spec
- **Unique index on (workoutLogId, exerciseId, setNumber)?** None. `exercise_performances` has only plain indices (workoutLogId; exerciseId; exerciseId+timestampMillis). The bulk `UPDATE ... SET setNumber = setNumber - 1` is therefore safe.
- **FK cascade?** Yes: `ForeignKey(WorkoutLogEntity, onDelete = CASCADE)` on `workoutLogId`, so `workoutLogDao.deleteById` removes performances. No explicit delete needed.
- No Room version bump; `app/schemas` unchanged.

## Choices beyond the spec
- `ExercisePerformanceDao` changed from `interface` to `abstract class` so `@Transaction deleteSetAndRenumber` can be a concrete method (delete + shift). `Database` accessor unchanged.
- **Navigation**: `pendingWorkout` is NOT cleared on discard. `WorkoutScreen` fires `onLeave` from a one-shot `LaunchedEffect(isDiscarded)` after the DB delete, and NavHost does a single `popBackStack()`. Clearing would hit the Workout route's null branch and bounce to Readiness; the next Start overwrites it.
- Discard sets a `discarded` flag first; queued writes re-check it inside the Mutex (it is FIFO), so a late write cannot hit a deleted workout (FK violation). Input handlers also return early.
- "Apply to all sets" also copies a value of 0 into the exercise default (new sets then have no rest; the Add Set button reads "no rest").
- Reorder is blocked while a swap is in flight (swaps update by index).
- Exercise cards in the Workout LazyColumn are index-keyed, not id-keyed: a swap can legitimately produce a duplicate exercise id and duplicate lazy keys crash.
- Row and divider share one `key(rowId)` inside a `Column(animateContentSize())`, so they leave together (no lazy `animateItem` inside a plain Column).
- Added exercises are deduped by exercise id; picker shows existing names as "Added".
- Editor Undo uses `insertExerciseAt`, which is a no-op if the day is full or the name was re-added.

## Verify (real, filtered output)
- `assembleDebug`: BUILD SUCCESSFUL (no `e:` lines)
- `testDebugUnitTest`: BUILD SUCCESSFUL (WorkoutGesturesTest 28/0 failures, RoutineReorderTest 6/0 failures)

## NOT verified (needs the emulator; I did not run the app)
- All six items of the spec's emulator checklist.
- `deleteSetAndRenumber` and `discardWorkout` transactions/cascade (no instrumented tests exist).
- Swipe feel and snap-back, `SwipeToDismissBox` stale-lambda handling, drag-reorder visuals and long-press-vs-scroll conflicts in both reorder lists.
- Back-press priority between the discard handler, reorder-mode handler and picker handler (relies on later-registered `BackHandler` winning).
- Single pop after discard (no bounce to Readiness).
- Rest timer remap after delete/reorder at runtime.

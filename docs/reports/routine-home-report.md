# Routine home report

## Changes
- `domain/routine/RoutineHome.kt` (new): `formatRelativeDay` (local calendar dates), `summarizeExercises`.
- `AutoFitConstants`: `ROUTINE_CARD_MAX_NAMES = 3`.
- `WorkoutLogDao`: `observeLastDoneByDay()` (GROUP BY routineDayName, MAX(completedAtMillis), completedAtMillis IS NOT NULL) + `LastDoneRow`.
- `WorkoutRepository` / `WorkoutRepositoryImpl`: `observeLastDoneByDay(): Flow<Map<String, Long>>`.
- `RoutineViewModel`: `lastDoneByDay` in state, observed in `init`; `WorkoutRepository` added to ctor/Factory; `AutoFitNavHost` passes it.
- `RoutineSelectionScreen`: header with folder icon, "Name (N)" and overflow menu (Edit routine, Regenerate with AI, Build new routine); 2-column `LazyVerticalGrid` of day cards; `ModalBottomSheet` preview with Start workout. Tabs and standalone Edit/Regenerate buttons removed.
- Tests: `RoutineHomeTest` (14 cases per spec Part D).
- No Room change; DB version and schemas untouched.

## Verify
- `assembleDebug`: BUILD SUCCESSFUL
- `testDebugUnitTest`: BUILD SUCCESSFUL (RoutineHomeTest ran; no failures)

## Choices beyond the spec
- Start: sheet calls `selectDay(index)` then the unchanged `prepareWorkout()`; readiness gating and navigation untouched.
- "Build new routine" shows a confirm dialog ("This will replace your current routine when you save.") then calls the existing `onBuildOwn` (editor `new` mode).
- Not-done cards show "Not done yet"; done cards "Last done: <relative>".
- Exercise rows in the sheet read "3 x 8-12 @ RIR 2.0".
- No test fake of `WorkoutRepository` existed, so none was updated.

## Limitations / not verified
- Renaming a day resets its "Last done" (exact-name match).
- UI not run on a device/emulator; layout and sheet behaviour are unverified visually.

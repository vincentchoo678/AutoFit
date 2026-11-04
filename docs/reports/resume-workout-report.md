# resume-workout report

Status: implemented, not committed, not run on a device or emulator.

## Verification (real output)
- `.\gradlew.bat assembleDebug --console=plain` -> `BUILD SUCCESSFUL`.
- `.\gradlew.bat testDebugUnitTest --console=plain` -> `BUILD SUCCESSFUL`.
- Tests, counted from `app/build/test-results/testDebugUnitTest/*.xml`: **346 run, 0 failures, 0 errors**. Before: 337. After: 346 (8 in `ResumeLogicTest`, 1 added to `TodayFormatTest`).
- One existing test file was touched: the fake `WorkoutRepository` in `AssessReadinessUseCaseTest` had to implement the three new repository members. Its assertions are unchanged.
- Schema unchanged (version 7). No new dependency. `ClaudeAiClient.kt` and `local.properties` untouched.
- **Spec test 1 (a progression read ignores a newer unfinished workout) is NOT covered on the JVM.** That rule lives in the Room SQL; a JVM fake would only test itself. It needs the emulator (checklist 2) or a future instrumented test.

## Plan answers
- **Unfinished workout:** a `workout_logs` row with `completedAtMillis IS NULL`.
- **Progression and "Previous" reads, audited:**
  - `getLastPerformanceForExercise` **leaked**: no completed filter. Its one live caller is `buildPerformanceLogForExercise`, which feeds every prescription.
  - `getRecentPerformancesForExercise` had the same leak, but nothing calls it.
  - `getPreviousSessionSets` (the "Previous" column and the bodyweight rep rules) already filters on completed workouts and excludes the current one.
  - History, the summary, "Last done", the readiness RIR signal and the AI path (`getRecentCompletedWorkouts`) already filter on completed workouts.
- **Session build before:** `WorkoutViewModel` ran an assessment, then `startWorkout`, then built a state per planned exercise.

## Section 2: callers changed
- `ExercisePerformanceDao.getLastPerformanceForExercise` and `getRecentPerformancesForExercise` now join `workout_logs` and require `completedAtMillis IS NOT NULL`, each with the comment "Completed workouts only: an unfinished or abandoned session must never drive progression."
- No caller relied on in-progress rows (the current session's own ticked sets live in the session state), so no caller needed changing.

## What was added
- **Constants:** `RESUME_MAX_AGE_HOURS = 12`.
- **Domain (`domain/workout/ResumeLogic.kt`):**
  - `UnfinishedWorkout`, `LoggedSetRecord`.
  - `classifyUnfinished`: Recent within 12 h, Stale after.
  - `ResolveUnfinishedWorkoutUseCase`: silently deletes an old workout with 0 sets.
  - `SaveUnfinishedWorkoutUseCase`: completes at the last logged set's time and saves one readiness row from a fresh assessment, as Finish does.
  - `planResume`: the plan in order, then logged exercises outside the plan in first-logged order.
  - `startDecision`: starting is blocked while a workout is unfinished, except resuming it.
- **Data:**
  - `WorkoutLogDao.getNewestUnfinished`.
  - `WorkoutRepository.getUnfinishedWorkout`, `getLoggedSets`, `completeWorkoutAt`.
  - `WorkoutRepositoryImpl` implements them.
- **Workout session:**
  - `WorkoutViewModel` takes a `resumeWorkoutId`. When set, it keeps the original workout row and `startedAtMillis` (so the clock continues) and rebuilds the exercises.
  - Planned exercises come back with every logged set ticked with its saved values and the remaining sets unticked with fresh prescriptions.
  - Logged exercises outside the plan are appended showing only their logged sets (marked "Added").
  - Rest timers start idle, and a fresh readiness assessment runs as at any start.
- **Today:**
  - A card above Readiness. Recent: "Workout in progress", "<day>, started 18:05, N sets logged", white **Resume** and white **Discard**. Stale: "Unfinished workout from <weekday>", **Save it** and **Discard**.
  - `TodayViewModel` runs the detection on every refresh (screen start and resume).
- **One at a time:** `AutoFitNavHost` routes all four start paths (Today start, Today quick, Routine start, Routine quick) through `requestStart`. A start while a workout is unfinished shows "You have a workout in progress" with Resume / Discard and start new / Cancel.
- **Wording helpers:** `inProgressSubtitle`, `staleTitle`, `setsLoggedText` (tested).

## Choices beyond the spec
- **Discard asks first** on the Today card ("Discard this workout? N sets logged will be deleted."), because it deletes logged sets. The conflict dialog's "Discard and start new" is a single, clearly labelled action.
- **Recent workouts with 0 sets** still show the card (resume is harmless); only OLD ones with 0 sets are removed silently, as specified.
- **Exactly 12 h** counts as resumable; the card switches to "Save it" after that.

## Limitations
- A swap made before the interruption is not remembered as a swap: the original planned exercise reappears unticked (it can be swiped away) and the swapped-in exercise appears as an extra exercise with its logged sets.
- Unticked sets and typed-but-unticked values are not saved (only ticked sets are), so they are not restored.
- If the saved routine or its day no longer exists (or a name no longer resolves), the session is rebuilt from the logged exercises only.

## Could not verify
The owner emulator checklist (section 7): killing the app mid-workout and resuming (same exercises, ticked sets, clock continuing), Discard leaving the next session's "Previous" untouched, the start-conflict prompt, the 13-hour "Save it / Discard" case, and no card after a normal Finish. Previews were not rendered.

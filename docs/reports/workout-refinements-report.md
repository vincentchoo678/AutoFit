# workout-refinements report

Spec: `docs/workout-refinements-spec.md`. Nothing committed. No schema change (still v8), no new dependencies, `ClaudeAiClient.kt` and `local.properties` untouched.

## Verify (real output)
`.\gradlew.bat assembleDebug testDebugUnitTest` -> `BUILD SUCCESSFUL`.
Unit tests (from the XML results): **444 tests, 0 failures, 0 errors, 0 skipped** (412 before this work). New: `WorkoutRefinementsTest` 19, `CompletionAnimationTest` 8, plus additions to `SettingsRepositoryTest` (now 6), `AssessReadinessUseCaseTest` (+2), `PrescriptionCalloutTest` (+1).

## Changes by part
1. **Collapsible warm-ups**
   - New `domain/workout/WarmupCollapse.kt`: `warmupHeaderVisible`, `warmupCaption`, `warmupsOpenAfterToggle`.
   - `ActiveExerciseUiState.warmupsOpen` (VM state, so it survives rotation and is never persisted).
   - `WorkoutViewModel.onToggleWarmupsOpen`, and `onToggleWarmup` folds the section when the last warm-up is ticked.
   - `WorkoutScreen`: `WarmupRows` has a tappable header (chevron, "Warm-up", "<ticked>/<total> done, not counted") and `AnimatedVisibility` (150 ms). No rows means no header. If the warm-up plan is recomputed, the section reopens.
2. **Rest times**
   - Constants: `DEFAULT_REST_COMPOUND_SEC` 120, `DEFAULT_REST_ISOLATION_SEC` 90, `REST_ADJUST_STEP_SEC` 5, `REST_SETTING_*` (step 15, 0:30-5:00), `REST_HOLD_DELAY_MS` 400, `REST_HOLD_REPEAT_MS` 125. The old `REST_COMPOUND_SECONDS`, `REST_ISOLATION_SECONDS` and `REST_STEP_SECONDS` are removed.
   - `AppSettings` gets both fields. `SettingsRepository` and `SharedPreferencesSettingsRepository` get setters that clamp to 0:30-5:00, and values read back are clamped too.
   - Settings screen: "Default rest, compound" and "Default rest, isolation" steppers.
   - `defaultRestSeconds(isCompound, settings)`, `addSetLabel`, `restDialogSlot` (Add / Reset / Hidden).
   - `adjustSetRestSeconds` is now a plain clamp to 0..600 (0 = No rest).
   - New `presentation/common/RepeatOnHold.kt` (`repeatOnHold`, `HoldButton`): press-and-hold repeat.
   - Rest dialog: -5 s / +5 s hold buttons, the "Add 2:00 rest" Primary / "Reset to 2:00" Secondary slot, and `onSetRest` in the VM. In-app timer buttons are -5 / +5 with hold repeat. The "No rest" divider opens the same dialog (it already did).
3. **Manual workout times**
   - New `domain/workout/WorkoutTimes.kt`: `WorkoutTimes`, `WorkoutTimesError` (with messages), `validateWorkoutTimes`, `shouldSaveReadiness`, `timesFromForm`. Limits are constants (6 h, 1 min, 30 days, 1 min skew).
   - `FinishWorkoutUseCase(workoutId, assessment, today, times, zone)`: a manual finish calls the new `WorkoutRepository.completeWorkoutBetween`. The readiness row is saved only if the start date is today.
   - `HistoryRepository.updateWorkoutTimes` (timestamps only).
   - New `presentation/workout/WorkoutTimesSheet.kt`: `FinishWorkoutSheet` (Automatic / Set manually, "18:05 - 19:12, 1 h 7 min", Material 3 `DatePicker` and `TimePicker` dialogs, messages in Fatigued, Finish disabled while invalid) and `EditWorkoutTimesSheet`.
   - Workout detail "..." menu has "Edit date and time". The VM re-validates before saving.
4. **Finish button, animation, wording**
   - Bottom of the list: Add exercises (Secondary), Finish workout (Primary), Cancel workout (Fatigued). The top-bar Finish stays. Both open the same sheet.
   - `readinessLine(level, hasData, isDeload)` gives "Red, deload". The VM keeps `readinessIsDeload` from the assessment.
   - New `presentation/summary/CompletionAnimation.kt`: ring (0-600 ms), check (600-850), shrink-up and fade plus staggered reveal (850-1500, 60 ms apart), 700 ms ease-out volume count-up, Ink "<n> new PR(s)" chip with a spring pop, one confirm haptic (CONFIRM on API 30+, else LONG_PRESS), tap to skip, `@Preview` of the final state. Timing values are named constants in that file.
   - `WorkoutSummaryScreen` and `WorkoutSummaryViewModel` (PR count via `detectPersonalRecords` on local history, and a `completionPlayed` flag). `AutoFitNavHost` passes `historyRepository`.
   - Reduced motion: an animator duration scale of 0 starts in the final state. The played flag is set when the animation starts, so rotation does not replay it.

## Tests updated for new constants (old values)
- `WorkoutHelpersTest` "default rest depends on compound flag": was `REST_COMPOUND_SECONDS` / `REST_ISOLATION_SECONDS` (180 / 90); now the new settings-based defaults (120 / 90).
- `WorkoutGesturesTest`: `noRestPlusTurnsOnAtOneStep` (was +15 -> 15; now +5 -> 5), `noRestMinusStaysZero` (-15 -> -5), and `minusClampsToMinimumNotZero` replaced by `minusDownToZeroMeansNoRest` (5 - 5 = 0), because the spec range for the dialog is now 0:00-10:00. Nothing was deleted without a replacement.
- Test fakes of `WorkoutRepository` (3 files) got the new `completeWorkoutBetween` method.

## Section 3.4 check (no code change needed)
- History order: the DAO queries order by `completedAtMillis`; month and day grouping uses `startedAt`. Both follow an edit. No change.
- "Last completed session" for readiness: `getRecentCompletedWorkoutsWithPerformances(1)` orders by `completedAtMillis DESC`, so a backdated workout does not become "last" unless it really ended later. No change.
- RIR signal age (7 days) uses the last session's `completedAtMillis`, so an old backdated workout simply ages out. No change.
- "Last done" / Up next: `MAX(completedAtMillis)` per day name. No change.
- Week counts and the calendar use `startedAt`. Resume detection only looks at unfinished workouts, which never have manual times. No change.

## Choices beyond the spec
- The Finish sheet now opens every time (it used to finish straight away when every set was ticked), because manual times have to be offered. With zero ticked sets the old "No sets logged" discard dialog is unchanged.
- Running-timer minimum is now 5 s (`REST_MIN_SECONDS = REST_ADJUST_STEP_SEC`); the per-set dialog goes down to 0 = "No rest".
- A manual workout cannot cross midnight (one date plus two times); the "end after start" message appears if tried.
- The date picker blocks future days; the full rule is still `validateWorkoutTimes`.
- Tap-to-skip jumps to the end, so the PR chip still plays its short pop after a skip. Only reduced motion and the replay case show it already settled.
- Existing in-session rest edits and "Apply to all sets" keep working as before; changing the Settings defaults affects the next workout's new rows.

## Could not verify
- Everything on the owner emulator checklist (section 7): the collapse animation, press-and-hold feel, the pickers, the ring/check drawing and its position, the haptic, the tap-to-skip, rotation on the summary, and the Animator duration scale off case. Compose previews compile but were not rendered.
- `ModalBottomSheet` plus pickers inside it (`rememberSaveable` picker state) was not run on a device.

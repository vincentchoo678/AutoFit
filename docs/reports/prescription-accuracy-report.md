# prescription-accuracy: implementation report

Not committed. Room v14 -> v15.

## Verify (real output)
- `.\gradlew.bat assembleDebug assembleDebugAndroidTest testDebugUnitTest`: BUILD SUCCESSFUL.
- Unit tests (after the follow-up below): 1377 run, 0 failures, 0 errors, 0 skipped (from `build/test-results`; 1373 before it). New: `PrescriptionAccuracyTest` 18,
  `CalibrationTest` 14; extended `BuildInitialRowsTest` (11 total), `EditedWorkoutMappersTest` (8 total).
- `app/schemas/.../15.json` was exported and contains both new columns.
- NOT run (by rule): instrumented tests. Written and compiled only: `MigrationTest.migrate14To15...` (plus the two version
  assertions bumped to 14 / 15), `DaoRulesTest.replaceWorkoutSets_keepsThePrescribedColumns_andANewSetHasNone`,
  `DaoRulesTest.getLastTwoSessionsSets_...`. The owner runs these on AutoFit_Fresh.
- Not verified on a device: the History card, the per-exercise line, the debug CSV share, and the owner checklist.

## Changes
**Part 1 (record)**
- `ExercisePerformanceEntity` + `prescribedWeightKg`, `prescribedReps` (nullable); `AppDatabase` v15 with `MIGRATION_14_15` (two `ALTER TABLE ADD COLUMN`).
- Carried through `LoggedSetRecord`, `EditedSet`, `LoggedSet` (also gained `targetRir`), `WorkoutRepository.logSet` (+2 params with defaults) and the mappers.
- `SetRowUiState.prescribedKg/prescribedReps` are stamped inside `buildInitialRows`, only when the use case recommended a weight or reps. A Previous-only prefill (first-time exercise) is null. Rep-based rows get null weight (`buildStateFor`).
- `onToggleSet` saves the stamped values, not what was typed, ghosted or set-adjusted. Set-adjust and ghost only touch `kgText`.
- Resume: ticked rows get their prescription back from the stored row; extra rows added by `overlayLogged` get null. A resumed session therefore does not lose it for ticked sets. Unticked sets are rebuilt from the same prescription.
- Edit mode: `load()` copies the columns into the rows, `editedSet` passes them on, so `replaceWorkoutSets` re-inserts them. Added sets have null.

**Part 2 (measure)**
- `domain/history/PrescriptionAccuracy.kt`: `SetOutcome`, `setOutcome`, `accuracySummary` (list and workouts overloads), `accuracySummaryForSessions`, `prescriptionAccuracyCsv`.
- Constants: `ACCURACY_MISS_RIR_GAP` (= overshoot gap 1.0), `ACCURACY_EASY_RIR_GAP` (= set-adjust 2.0), `ACCURACY_WINDOW_DAYS` 30, `ACCURACY_MIN_SETS` 20.
- History card above the month list (hidden under 20 scored sets); per-exercise line on the progress screen (shown from 1 scored set).
- Debug-only "Export prescription accuracy" in Settings; CSV is built on tap from local history, exercise ids only. Nothing in `data/ai/`.

**Part 3 (calibrate)**
- `domain/overload/Calibration.kt`: `Calibration {NORMAL, PUSH, EASE}`, `calibrationFor`.
- `PrescribeOverloadUseCase.invoke(calibration = NORMAL)`. Only plain weighted Green (not beginner, re-based, Yellow, Red). Runs after overshoot-hold, before long break, rounding and `greenNeverStalls`. PUSH adds 1.0 percent before the `OVERLOAD_PERCENT_MAX` clamp (new `greenBonusPercent` on `CalculateProgressiveOverloadUseCase`). EASE turns INCREASE_LOAD into MAINTAIN at the reference weight and reps. A result already held by overshoot-hold is not touched.
- New `WorkoutRepository.getRecentSessionOutcomes` (default empty), DAO `getLastTwoSessionsSets`. The Workout screen and the Demo preview (`PreviewExercise.calibration`) read the same input. Nothing enters an AI payload.

## Choices beyond / differing from the spec
- The spec's cap example ("2.5 + 1.0 = 3.5; with a 1.5 surplus it stops at the cap") is slightly off: 2.5 + 1.5 + 1.0 = 5.0, exactly `OVERLOAD_PERCENT_MAX`. Tests assert 4.0 -> 5.0 and a beginner tier clamped to 5.0.
- "Weight lower by one step is MISS" is implemented as any lower weight is a MISS (so `weightStepFor` is not needed in `setOutcome`); tested with a 1.25 kg drop.
- Calibration looks at the last two completed sessions of the exercise; a session with no prescription (imported, first time) counts as unscored, so fewer than two scored sessions gives NORMAL.
- EASE uses `CALIBRATION_EASE_MISS_SHARE` = 0.5 (new constant). PUSH sentence is appended to the Green sentence and is replaced if `greenNeverStalls` later converts the step into +1 rep.
- Existing tests: none asserted changed behaviour. Only the 4 `logSet` overrides in test fakes needed the two new parameters.

## Real data note
The 462 imported Strong workouts have no prescriptions, so the accuracy card stays hidden on Pixel_8 until 20 new scored sets. This is correct behaviour.

## Follow-up: WorkoutViewModelTest (tests only, no production change)
`WorkoutViewModelTest` is now 45 tests, all passing. Added:
- `prescription_tickLogsTheStampedValues_evenAfterTheUserTypedAnotherWeight`
- `prescription_setAdjustApply_doesNotChangeWhatALaterTickLogsAsPrescribed`
- `prescription_aGhostFilledFirstTimeRowLogsNoPrescription`
- `prescription_resumeKeepsTheStoredPrescriptionForATickedSet` (also untick then re-tick logs the stored value)

Total after: 1377 tests, 0 failures, 0 errors, 0 skipped. Not covered: a row added beyond the stored sets on resume
(its null prescription is set in `overlayLogged` but has no ViewModel test).

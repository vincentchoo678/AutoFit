# post-deload report

stacked on: master (f19dff1). Branch `spec/post-deload`. Autopilot evening run 23 Nov (OVERNIGHT rules). HIGH-RISK: reviewer on opus.

## Plan
- Files: `domain/overload/PostDeload.kt` (new: `isDeloadSession`, `SessionRef`, `selectReferenceSession`), `SetAdjustment.kt` (`prescribedReps`),
  `BodyweightOverload.kt` (`prescribeRebased` holds on a beginner Red hold; long-break treats it like Yellow), `WorkoutRepository` (+ default
  `getReferenceSessionSets`), `ExercisePerformanceDao` (read-only `getCompletedSessionsForExercise`), `WorkoutRepositoryImpl` (reference session,
  log), `WorkoutViewModel` (reference sets into the prescription; `prescribedReps` into set-adjust), `ScenarioPreview` (same reference).
- Order: failing tests -> domain -> data -> presentation -> androidTest -> Maestro -> regression -> review -> docs.
- Tests: `PostDeloadTest` (spec §3 #1-#12 + truth table + selection cases), `PostDeloadViewModelTest` (Workout screen), androidTest
  `PostDeloadFlowTest` (spec §4), `maestro/post-deload.yaml` (spec §5).
- Risks: the new read must leave every non-deload history byte-identical (it only switches when a deload was skipped); no Room schema
  change (a new @Query is not a schema change); no AI path touched.

## Changes
| File | Change |
|---|---|
| `domain/overload/PostDeload.kt` | new: 2.1 `isDeloadSession(row)`, 2.2 `selectReferenceSession(sessions, readinessOn)` |
| `domain/repository/WorkoutRepository.kt` | `getReferenceSessionSets` (default = `getPreviousSessionSets`) |
| `data/local/dao/ExercisePerformanceDao.kt` | `ExerciseSessionRow`, `getCompletedSessionsForExercise` (read only, newest first) |
| `data/repository/WorkoutRepositoryImpl.kt` | `referenceSessionAfterDeload`; `getReferenceSessionSets`; `buildPerformanceLogForExercise` uses the reference session's last set only when a deload was skipped |
| `domain/overload/BodyweightOverload.kt` | 2.5 re-based beginner Red hold (MAINTAIN, `BEGINNER_RED_HOLD`); long break treats it like Yellow |
| `domain/overload/BeginnerProgression.kt` | rationale text shared as `BEGINNER_RED_HOLD_TEXT` (no wording change) |
| `domain/overload/SetAdjustment.kt` | 2.6 `prescribedReps`: deload-day reps test `loggedReps < prescribedReps` |
| `presentation/workout/WorkoutViewModel.kt` | prescription reads `getReferenceSessionSets`; Previous column keeps `getPreviousSessionSets`; set-adjust gets `row.prescribedReps` |
| `domain/readiness/ScenarioPreview.kt` | Demo preview reads the same reference session |

## Gate output
(filled in below as each gate runs)

### Failing tests first (commit 2be8382)
`22 tests completed, 14 failed` (8 pass already: n6/n7 "today's behaviour", n10/n11/no-prescribed-reps set-adjust, selection fallbacks, deload
short-set VM test). Failures, all for the right reason:
```
isDeloadSession_truthTable | AssertionError (stub false)
select_skipsTheDeloadSession | expected setsA, was setsB
select_twoDeloadsInARow_bothSkipped | expected setsA, was setsB
n1_green_sameAsWithoutTheDeload_noRebase | expected INCREASE_LOAD 82.5 x 8, was the REBASED result
n2_yellow_sameAsWithoutTheDeload | expected INCREASE_REPS 80 x 9, was REBASED
n3_secondDeload_isComputedFromSessionA_notStacked | expected 65.0 but was 47.5
n4_beginnerGreen_progressesFromSessionA | expected BEGINNER_ADD_REP but was REBASED
n5_beginnerRedFromCheckInOnly_holds80 | expected MAINTAIN but was DELOAD
rule2_5_rebasedPath_beginnerRedHold_holdsInsteadOfCutting | expected MAINTAIN but was DELOAD
n8_longBreak_referenceA_breakMeasuredFromB | expected 72.5 but was 52.5
n12_bodyweight_repsRuleFromA | expected 16 but was 13
n9_deloadSetDoneAsPrescribed_noPrompt | expected null, was SetAdjustment(DOWN, 60.0, "That set was harder than planned.")
green_afterADeload_prescribesFromTheReferenceSession_previousColumnKeepsTheDeload | expected null rebasedRange, was 6..10
deloadDay_setDoneAsPrescribed_noHarderThanPlannedPrompt | expected null, was PendingSetAdjust(DOWN 60.0 "That set was harder...")
```

### Build + unit (after implementation)
`.\gradlew.bat assembleDebug testDebugUnitTest`: BUILD SUCCESSFUL; **unit total 1588, failures 0** (baseline 1566, +22).

### androidTest (fresh-test)
```
Running: am instrument -w -e class com.autofit.ui.PostDeloadFlowTest
com.autofit.ui.PostDeloadFlowTest:.
Time: 11.947
OK (1 test)
Log: docs\reports\test-runs\2026-11-23_2252-PostDeloadFlowTest.txt
PASS: 1 tests
```

## Auto-decided changes
- `app/src/test/java/com/autofit/domain/overload/BeginnerRedHoldTest.kt:116` `case13_topSetBelowRange_rebasesAsToday` -> `case13_topSetBelowRange_rebasesAndHolds`:
  old: equal to the no-hold result (REDUCE_LOAD 31.25 kg, RED_REDUCE); new: MAINTAIN 36.25 kg x 8, `BEGINNER_RED_HOLD`, `rebasedFrom` kept, and the
  no-hold result is still REDUCE_LOAD. Why: spec 2.5 replaces exactly this behaviour and spec §0 allows the change when it is listed here.

## Choices beyond the spec
1. The Workout "Previous" column keeps the real last session (the deload sets); only the prescription inputs (and the why-this-weight
   "last session" facts that explain it) read the reference session.
2. `buildPerformanceLogForExercise` and `getReferenceSessionSets` switch only when a deload was actually skipped; otherwise the old queries
   run, so non-deload histories are byte-identical.
3. A session's day = its FINISH date in the system time zone (review r1 #1: FinishWorkoutUseCase files the readiness row under the finish day).
4. Calibration (`getRecentSessionOutcomes`) still reads the last two sessions, a deload included (spec silent; a deload done as prescribed
   scores HIT, never PUSH on its own).
5. 2.5 keeps `rebasedFrom` (the weight is genuinely re-estimated, so that rare fallback card still says "Adjusted to the X-Y rep range"),
   gated on `simplified && holdOnRed`; the long-break rule treats the hold like Yellow, as for the existing beginner hold.
6. The Demo preview (Settings) uses the same reference session, so it keeps matching the Workout screen.

## KMP rules
`domain/` additions are pure Kotlin (java.time only); no android/Room imports. Data -> domain dependency only.

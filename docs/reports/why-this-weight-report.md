# why-this-weight report (22 Nov 2026)

Spec: `docs/why-this-weight-spec.md`. Branch `spec/why-this-weight`. Schema change: none. AI change: none. Nothing in `data/`, `data/ai/`, model strings or `local.properties`.

## Plan (Stage 1)
Files: `domain/model/PrescriptionReason.kt` (new), `domain/model/OverloadModels.kt`, `domain/overload/{CalculateProgressiveOverloadUseCase,BeginnerProgression,BodyweightOverload}.kt`,
`presentation/workout/{ReasonText.kt (new), PrescriptionCallout.kt, WorkoutViewModel.kt, WorkoutScreen.kt}`, docs.
Order: (1) domain model + every constructor call sets `reason` (compile error if a branch is missed; `rationale` untouched), (2) ReasonText + ReadinessCause, (3) ViewModel carries reason + cause, (4) screen: reason line, tap-to-expand "Based on", TalkBack, (5) docs.
Tests: JVM per-code tests that reuse existing tests' inputs and assert code + unchanged numbers; grid coverage test; `reasonText` table tests; simplified-wording test; androidTest `WhyThisWeightFlowTest`; Maestro `why-this-weight.yaml`.
Risks: existing tests that construct `OverloadRecommendation(...)` directly need the new argument (signature-only, pre-approved §8); `plainRationale` keeps working on `rationale` and is not touched.

### Branch map (every place a rationale is set -> code)
| Where | Branch | Code (+ facts) |
|---|---|---|
| Calculate.handleGreen | Green increase | GREEN_INCREASE (percent, rirSurplus) |
| Calculate.handleYellow | RIR met | YELLOW_ADD_REP |
| Calculate.handleYellow | RIR missed | YELLOW_HOLD |
| Calculate.handleRed | single | RED_REDUCE (percent) |
| Calculate.handleRed | streak >= 2 | DELOAD (percent, redStreak) |
| Prescribe.capYellowAtRangeTop | top of range | YELLOW_HOLD_TOP_OF_RANGE |
| Prescribe overshoot | harder than planned | OVERSHOOT_HOLD |
| Prescribe calibration EASE | targets missed | CALIBRATION_HOLD |
| Prescribe calibration PUSH | easy sets | GREEN_INCREASE + modifier CALIBRATION_PUSH |
| Prescribe.applyLongBreak hold | 14-27 d | LONG_BREAK_HOLD (days) |
| Prescribe.applyLongBreak reduce | 28+ d | LONG_BREAK_REDUCE (percent, days; keeps rebased fields) |
| Prescribe.prescribeRebased | Green/Yellow | REBASED (repMin, repMax, rebasedFromKg/Reps) |
| Prescribe.prescribeRebased | Red | RED_REDUCE / DELOAD with the rebased fields set |
| Prescribe.greenNeverStalls | add a rep | GREEN_REP_STEP |
| Prescribe.greenNeverStalls | top of range | GREEN_WEIGHT_STEP (repMin) |
| Prescribe bodyweight long break | 14+ d | BW_LONG_BREAK_HOLD (days) |
| Prescribe barbell snap | moved > threshold | modifier LOADABLE_SNAP |
| Beginner | Red hold | BEGINNER_RED_HOLD |
| Beginner | Yellow real signal | BEGINNER_YELLOW_HOLD |
| Beginner | all sets at repMax | BEGINNER_LOAD_UP (percent, repMax, repMin) |
| Beginner | hard, reps raised / not raised | BEGINNER_HOLD_HARD (targetReps when raised) |
| Beginner | all reached repMin | BEGINNER_ADD_REP (targetReps) |
| Beginner | at repMax, not all high | BEGINNER_HOLD_TOP_OF_RANGE (new, beyond the spec list) |
| Beginner | not every set reached repMin | BEGINNER_HOLD_MISSED (repMin) |
| Bodyweight | Green | BW_GREEN_REPS (targetReps) |
| Bodyweight | Yellow | BW_YELLOW |
| Bodyweight | Red / deload | BW_RED / BW_DELOAD (percent, redStreak) |
| Bodyweight | at ceiling | BW_TOP_OF_RANGE (repMax) |
| any, readiness from Demo | modifier DEMO (set by the presentation layer from `Assessment.isDemo`, because the use case never sees the Demo flag) |

Cardio and first-time keep their text (spec 2.1).

## Changes
- `domain/model/PrescriptionReason.kt` (new): 27 `ReasonCode`s, `ReasonModifier`, `PrescriptionReason`. `OverloadRecommendation.reason` has no default.
- Reason set at the same place every rationale is set: `CalculateProgressiveOverloadUseCase`, `BeginnerProgression`, `BodyweightOverload` (incl. `PrescribeOverloadUseCase`). No weight, rep or percent changed; `rationale` untouched.
- `presentation/workout/ReasonText.kt` (new): `reasonText`, `basedOnText`, `readinessCauseOf`, `LastSessionFacts`.
- `WorkoutViewModel` carries reason, last-session facts, cause and Demo flag; `WorkoutScreen` shows the reason, tap expands "Based on:" (rememberSaveable, click label "Show what this is based on", testTag `why_this_weight`); `buildPrescriptionCallout(reasonDetail)` replaces the rationale and the rounding note.
- Docs: CLAUDE.md section 4 line, user guide, DC 30, PROJECT_STATE.

## Gate output (real)
- `.\gradlew.bat testDebugUnitTest`: BUILD SUCCESSFUL; 1508 tests, 0 failures (new: ReasonCodeTest 31, ReasonTextTest 31).
- Failing-tests commit (75ad6f6): 30 of 31 ReasonCodeTest tests failed on the reason code (`expected:<BW_GREEN_REPS> but was:<GREEN_INCREASE>` and similar) with a temporary default on `reason`.
- androidTest `scripts\fresh-test.ps1 -Class com.autofit.ui.WhyThisWeightFlowTest`: `OK (1 test)`, log `docs/reports/test-runs/2026-11-22_2139-WhyThisWeightFlowTest.txt`.
- Maestro `maestro/why-this-weight.yaml`: PASS (157 commands). Regression suite: `maestro/beginner-red-hold.yaml` **FAIL** (see below). Screenshots: `docs/reports/screens/why-this-weight/red-reason.png`, `based-on-expanded.png`.
- Docs updated. `assembleDebug` was run by the fresh-test script (BUILD SUCCESSFUL).

## Review
spec-reviewer: FINDINGS. (1) must-fix: `app/src/main/assets/exercise_guides.json` (the owner's untracked file) was swept into a commit by my `git add -A app/src`; removed from the branch in a later commit, file still on disk, untracked. (2) should-fix: the beginner-red-hold flow's point taps are brittle: not fixed here, follow-up drafted. (3) queue row: set to `stopped`. Notes 4 and 5: no action.

## Pre-approved test edits
- `maestro/beginner-red-hold.yaml` (assertion near the end): `"You're not feeling your best today.*"` became `".*you're not feeling your best today.*"`. Spec 2.2 row BEGINNER_RED_HOLD: "Same weight and reps: you're not feeling your best today." (UI text the spec replaces).

## Could not verify / open
- **Maestro regression FAIL**: `beginner-red-hold.yaml` fails at "How did that feel?" because its point taps no longer hit the set rows (the reason line is two lines now). Recalibrating the coordinates did not fix it in two attempts and I reverted that edit. I did not rewrite the flow (flow change for the owner to approve). Draft: `docs/why-this-weight-followup-spec.md`. The Definition of done is NOT met.
- The emulator was left on an open Red workout from the failed run; Back, then Discard before the next run.

## Choices beyond the spec
- Extra code BEGINNER_HOLD_TOP_OF_RANGE (branch unreachable today; no driving test, covered by the all-codes text test).
- `reasonText` takes an extra `roundedToKg` parameter for the snap sentence; DEMO is added by the ViewModel from `Assessment.isDemo`, not as a `ReadinessCause`.
- A Red or long break on a re-based set keeps its Red/long-break code and carries the re-based facts.
- Demo values: the Based-on line ends "(Green, demo)".

## Write-up
Design-changes DC 30 added (docs/report/design-changes.md). KMP rules: domain has no Android imports.

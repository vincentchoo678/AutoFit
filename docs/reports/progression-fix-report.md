# progression-fix report

Status: **done and verified on the JVM.** The owner approved the two test updates and the doc updates (17 Nov). Only the emulator checklist and the commit remain.

## 1. Bugs reproduced in step 1 (tests written and run BEFORE any fix)
New `ProgressionFixTest`: 16 tests, 10 failed before the fix, 6 passed (rows the spec said were already right).

| Row (test) | Old output (before the fix) | Reproduced |
|---|---|---|
| A1 `a1_backOffSetLast_green...` 40x10, 40x10, 30x12, Green | INCREASE_LOAD 31.25 x 12 (from the 30 kg set) | yes |
| A2 `a2_fatigueDrop_green...` 40x10, 40x9, 40x7, Green | MAINTAIN 37.5 x 8 (re-based from "40 x 7") | yes, but not the spec's "41.25 x 7" |
| A3 `a3_fatigueDrop_yellow...` same sets, Yellow | MAINTAIN 37.5 x 8 (re-based) | yes, but not the spec's "40 x 8" |
| A7 `a7_lowestRir...` RIR 1.5 then 3.5 | used the last set's RIR 3.5, so a surplus bonus was added | yes |
| A8 `a8_simplifiedRed...` 40x10, 30x12, Red | REDUCE_LOAD 25.0 x 12, -15% (from 30 kg) | yes |
| B1 20x10 x3, Green | INCREASE_LOAD 20.0 x 10, "+2.5%" (no progress) | yes |
| B2 20x12 x3, Green | INCREASE_LOAD 20.0 x 12, "+2.5%" | yes |
| B4 10x10 x3, RETURNING | INCREASE_LOAD 10.0 x 10, "+5%" | yes |
| B7 Pull-Up +5 kg x 6, range 5-8 | INCREASE_LOAD 5.0 x 6, "+2.5%" | yes |
| `green_rationalesNameTheReason` | old wording | yes |
| A4, A5, A6, B3, B5, B6 | already as expected | no change needed (as the spec predicted) |

Spec numbers that differ from reality: A2 and A3 "today" values (the code re-bases the 7-rep last set into the range first).
The expected "after the fix" values in the spec all matched.

## 2. Files changed
- New `domain/overload/ReferenceSet.kt`: `referenceSet(previousSets, repMin, repMax): PreviousSet?` exactly per spec section 2
  (weight > 0 and reps >= 1; in-range sets win; heaviest kept weight; lower-median reps `(n-1)/2`; lowest non-null RIR).
- `domain/overload/BodyweightOverload.kt` (`PrescribeOverloadUseCase.compute`): reference applied; new private `greenNeverStalls`.
- `domain/model/OverloadModels.kt`: new `OverloadRecommendation.referenceKg: Float? = null`.
- `presentation/workout/WorkoutViewModel.kt` (one line): card "previous" weight = `recommendation.referenceKg ?: log.lastWeightKg`.
- New test `ProgressionFixTest` (27 tests: A1-A8, B1-B7, `referenceSet` unit tests, `referenceKg`, a `ScenarioPreview` test) and two
  `PrescriptionCalloutTest` cases (B1 and B2 titles).

## 3. The single place the reference set is applied
`PrescribeOverloadUseCase.compute`, weighted path, only when no beginner result was produced. It builds `base = log.copy(weight, reps, RIR)`
from the reference set and uses `base` for the re-base check, `capYellowAtRangeTop`, the weighted rule and the barbell snap. Workout,
the demo preview (`ScenarioPreview`) and the card all go through this one function, so they agree. `WorkoutRepositoryImpl` and
`getLastPerformanceForExercise` are unchanged (still used for first-time detection); no SQL change. Simplified-mode Red falls through to the
weighted path and gets the reference too (A8), which closes the open item in `rep-range-clamp-report.md` section 10.5.
Unknown RIR maps to the log's target RIR ("unknown = on target"), so no surplus bonus.

## 4. Rule B
After rounding and any barbell snap, only for Green + INCREASE_LOAD + not re-based + not a beginner result + final weight not above the
reference weight: reps < repMax -> INCREASE_REPS (weight held, reps + 1, 0%); reps >= repMax -> reference + 1.25 kg, reps = repMin, real percent.
Percent uses `actualPercentChange`, which rounds half away from zero, so B2 reports 6.3% (21.25 vs 20), not 6.25.

**Could the beginner load step stall?** No. `prescribeBeginner` already has `kg = if (raised > topKg) raised else topKg + step`
(`BeginnerProgression.kt:79`), so B5 (10 kg, simplified) already gave 11.25 kg before any change. No code change there.

## 5. Existing tests that needed discussion (updated with the owner's approval)
Two existing tests asserted the old behaviour. I stopped, listed them, and changed them only after the owner approved both proposals:
1. `BodyweightOverloadTest.bodyweightWithAddedLoad_usesTheWeightedPath` (Green, 5 kg x 10, range 6-20): used to expect the old stall
   (a result identical to the unchanged weighted rule: INCREASE_LOAD 5.0 x 10, "+2.5%"). Now asserts basis WEIGHT, INCREASE_REPS,
   5 kg x 11, 0% and the rule-B rationale "Fully recovered. The next weight step is too big a jump, so add one rep first."
2. `LoadableWeightTest.nonBarbell_isUnchanged_andKeeps1_25Rounding`: the log had RIR 3 while its previous sets were logged at RIR 2, so it
   expected the old surplus-bonus percent (+3.0%). The log RIR is now 2.0 to match its sets; it still compares against the unchanged
   weighted rule and now gives +2.5%. The "non-barbell keeps 1.25 rounding, no computed weight" intent is kept.
No test was deleted or weakened; only these two fixtures/expectations changed. No main code was touched in this step.

Three whole-object comparisons (`weightedExercise_isIdenticalToTheOldPath`, `RepRangeClampTest.g_...`, `RepRangeClampTest.notSimplified_...`)
needed no edit: `referenceKg` is set only when the reference weight differs from the last set's weight, so they pass unchanged.

## 6. Real test counts
`.\gradlew.bat testDebugUnitTest` (17 Nov, after the edits): `BUILD SUCCESSFUL`, 1235 tests, 0 failed, 0 skipped.
The 1235 includes the tests of the later specs that are also in the working tree (routine-editor-polish, set-weight-fill,
readiness-history); at the time of this spec alone the run was 1203 tests with the 2 failures above (now fixed).
Instrumented tests (115) were NOT run: the spec forbids `connected*` and installing on an emulator.

## 7. Docs and open items
- Done: `docs/training-principles.md` (new paragraphs after the re-base text: reference set; Green never prescribes "no progress")
  and `docs/PROJECT_STATE.md` section 5 (Overload line extended).
- Not done (owner-run): emulator checklist (spec section 5, second emulator) and marking P01, P10, P11 in `docs/bug-hunt-plan.md`.
- Nothing is committed (the working tree also holds the three later specs).

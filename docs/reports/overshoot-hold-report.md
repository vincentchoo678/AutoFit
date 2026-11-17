# overshoot-hold report

## Changes
- `AutoFitConstants.OVERSHOOT_HOLD_RIR_GAP = 1.0f` (KDoc: same gap as `SET_ADJUST_HARD_RIR_GAP`; conservative design default, not a cited value).
- `PrescribeOverloadUseCase.compute` (`BodyweightOverload.kt`): after the weighted rule and BEFORE the long-break rule, the barbell snap and
  `greenNeverStalls`: Green + INCREASE_LOAD + reference RIR known (`reference.rirAchieved != null`) and strictly more than 1.0 under target ->
  `MAINTAIN` at the reference weight and reps, percent 0, "Last time was harder than planned: same weight today." The long-break rule still runs
  after it and wins (14-27 days hold with its own sentence, 28+ days -10 % from the reference).
- Untouched, as specified: Yellow, Red, deload, re-based results, the beginner rule, the bodyweight reps path, demo mode.
  **The bodyweight reps path has no overshoot brake yet** (reps-only work is not held by this rule).
- Simplified mode: an effort tap stores an estimated RIR, so the rule could fire for a weighted result that reaches this code; the sentence
  contains no "RIR", so `plainRationale` needed no new mapping. (A beginner-rule result, which owns most simplified sessions, is untouched.)
- Docs: paragraph in `docs/training-principles.md`, Overload line in `docs/PROJECT_STATE.md`.

## Existing test changed (listed and approved by the owner before editing)
`RepRangeClampTest.g_lastSetInsideTheRange_isUnchanged_forEveryReadiness` asserted the full prescription equals the plain weighted rule for 100 kg
at 6/8/10 reps and every readiness level, with the log and sets at **RIR 0** (1.5 under target). That is exactly the case this spec changes (Green now
holds). Reason for the edit: the test is about "a last set inside the range does not trigger the re-base", not about RIR 0. The owner approved setting
**RIR 0.5** (exactly 1.0 under the 1.5 target): the overshoot hold is strict, so Green still increases and equals the plain rule, and 0.5 < target keeps
Yellow on its hold branch so the Yellow cap at the top of the range stays out of the comparison. (A first attempt with RIR 1.5 failed on the Yellow
10-rep cell because of that cap; it was replaced.) Reps 6/8/10, 100 kg, every readiness level and the equality assertion are unchanged. No test was deleted.

## Tests
New `OvershootHoldTest` (12) and one `PrescriptionCalloutTest` case (title "Same as last time: 87.5 kg", reason line = the new sentence). Spec cases 1-9:
1 Green MAINTAIN 87.5 x 6 (was INCREASE 90 x 6); 2 Yellow MAINTAIN 87.5 x 6; 3 Red REDUCE 75 x 6; 4 gap exactly 1.0 -> INCREASE 90 x 6; 5 blank RIR ->
INCREASE 90 x 6; 6 20 x 10 RIR 0 (8-12) -> MAINTAIN 20 x 10, not +1 rep; 7 30 days -> REDUCE 78.75 x 6; 8 barbell (see below); 9 easy set keeps the bonus.
Extra: 14-27 day long break keeps its own sentence, re-based result untouched, simplified-mode text has no "RIR" and Hard never raises load.

## Two spec details that did not match the code (tests adjusted, main code unchanged)
- **Case 8 plates:** with bar 20 and plates 20/10/5/2.5, 87.5 kg is NOT loadable (33.75 kg a side needs a 1.25 plate), so a MAINTAIN snaps to the
  nearest loadable weight, **85 kg**, not 87.5. The test asserts 87.5 with 1.25 plates added and 85 with the spec's plates. Worth a thought: a hold on
  a barbell can land 2.5 kg under the reference when the plate set cannot make it (existing `toLoadableBarbellWeight` behaviour, not changed here).
- **Case 9 percent:** the surplus bonus for 40 x 10 at RIR 4 (target 1.5) is 2.5 + 2.5 x 0.5 = **3.75 %**, not a capped 4.0; "unchanged" holds.

## Verify (real output)
`.\gradlew.bat assembleDebug testDebugUnitTest assembleDebugAndroidTest`: unit tests 1292 total, 0 failed (summed from the result XML files; includes the
earlier specs' tests in the working tree). androidTest sources compile, not run.

## Not verified
- Section 5 emulator checklist (second emulator): not run, no emulator touched. Nothing is committed.

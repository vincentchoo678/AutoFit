# post-deload (ch5 note)
- Defect found by the heuristic UI/UX review (ui-ux-review #7-#9, defect DEL-01) and confirmed in code: after a deload (65 x 4 after 80 x 8)
  the next session re-based from the deload sets (about 59 kg, "Adjusted to the 6-10 rep range"), a beginner saw "Red, holding weights
  today" over a 20 % cut, and a deload set done as prescribed raised "That set was harder than planned".
- Built: `isDeloadSession` (Red + deload streak on the session's finish day) and `selectReferenceSession` in `domain/`; the repository skips
  deload sessions when it picks the prescription's reference session (only then; every other history reads exactly as before). The
  "Previous" column still shows the real last session; the long-break rule still counts from it. The re-base path holds on a beginner Red
  hold; on a deload day the set-adjust reps test uses the prescribed reps.
- Tests: 1588 JVM unit tests pass (+22: PostDeloadTest 19 with the spec's 12 expected-number rows, PostDeloadViewModelTest 3); 14 of them
  failed before the fix. One existing behaviour assertion changed as the spec allows (BeginnerRedHoldTest.case13: cut -> hold).
  androidTest PostDeloadFlowTest 2/2 on AutoFit_Fresh (real Room: Green day after a deload; deload session across midnight).
- Maestro: `maestro/post-deload.yaml` passes (Demo Deload; set ticked as prescribed, no prompt; no "Adjusted to the").
- Review: spec-reviewer (opus) r1 found the readiness row is filed under the FINISH day, not the start day; fixed with a cross-midnight test.
- Screenshots: docs/reports/screens/post-deload/post-deload-workout-prescribed.png, post-deload-set1-ticked.png

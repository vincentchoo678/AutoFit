# Defects found and fixed

Defects found by testing and the bug hunt (`docs/bug-hunt-plan.md`), each with regression evidence: a test that failed on the code
before the fix and passes after it. Design changes are not listed here; they go in `docs/report/design-changes.md`.

| ID | Found (date, how) | Symptom | Cause | Fix commit | Regression test |
|----|-------------------|---------|-------|------------|-----------------|
| ROT-01 | 23 Nov 2026, maestro-smoke-suite journey 11 (smoke-rotation) on AutoFit_Fresh | Rotating during a workout returns to Today and drops typed, unticked values (the workout itself is kept, shown as "Workout in progress") | Open, not fixed. Activity recreation on rotation loses unsaved screen state; owner accepted for now (R01 allows "kept or clearly reset") | open: spec rotation-keeps-input | none yet (`maestro/smoke-rotation.yaml` asserts the current reset; flip it in the fix spec) |
| DEL-01 | 23 Nov 2026, heuristic UI/UX review (ui-ux-review #7-#9) on AutoFit_Fresh, confirmed in code | After a deload: the next session re-based from the deload sets (about 59 kg after 80 x 8, card "Adjusted to the 6-10 rep range"); a beginner saw "Red, holding weights today" over a 20 % cut; a deload set ticked as prescribed raised "That set was harder than planned" | The previous session was always the reference, so deload reps below the range looked like a miss (re-base, beginner fallthrough to the cutting re-base path); the set-adjust reps test used repMin on deload days | spec/post-deload (see branch log) | `PostDeloadTest` + `PostDeloadViewModelTest` (14 tests failed before the fix, commit 2be8382), androidTest `PostDeloadFlowTest` |

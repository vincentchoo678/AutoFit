# Defects found and fixed

Defects found by testing and the bug hunt (`docs/bug-hunt-plan.md`), each with regression evidence: a test that failed on the code
before the fix and passes after it. Design changes are not listed here; they go in `docs/report/design-changes.md`.

| ID | Found (date, how) | Symptom | Cause | Fix commit | Regression test |
|----|-------------------|---------|-------|------------|-----------------|
| ROT-01 | 23 Nov 2026, maestro-smoke-suite journey 11 (smoke-rotation) on AutoFit_Fresh | Rotating during a workout returns to Today and drops typed, unticked values (the workout itself is kept, shown as "Workout in progress") | Open, not fixed. Activity recreation on rotation loses unsaved screen state; owner accepted for now (R01 allows "kept or clearly reset") | open: spec rotation-keeps-input | none yet (`maestro/smoke-rotation.yaml` asserts the current reset; flip it in the fix spec) |

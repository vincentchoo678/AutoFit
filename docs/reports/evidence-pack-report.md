# evidence-pack report

stacked on: spec/roborazzi-screenshots

Spec: `docs/evidence-pack-spec.md`. Run by autopilot 23 Nov. Docs and measurement only; no production code change.

## Plan
1. Full instrumented suite on AutoFit_Fresh (`scripts\fresh-test.ps1`, functional) for current androidTest counts; perf tests with `-Perf`.
2. `scripts\perf-check.ps1` (AutoFit_Fresh), then `perf-results.md` with the 23 Nov numbers next to the 13 Nov ones.
3. `test-inventory.md` regenerated from the JUnit XML (JVM), the fresh-test log (androidTest) and `maestro/` (flows); grouped domain /
   data / presentation / screenshot tests / androidTest / Maestro; totals, date, commit.
4. `nfr-evidence.md`: every NFR points to its current proof; NFRs without evidence marked.
5. `docs/report/traceability.md`: Table E (FR -> spec -> tests -> Maestro) for every spec since 13 Nov.
6. `docs/report/ch5-notes/README.md`: index.

## Status: STOPPED (waiting for the owner), 23 Nov 16:05
Done and committed:
- Step 5 traceability Table E (23 specs; JVM counts from the 23 Nov full run; DC numbers checked against design-changes.md).
- Step 6 ch5-notes index.
- Step 4 NFR evidence: new "Current evidence per NFR" table at the top; NFR-05 marked "no device evidence"; NFR-01 and app
  performance marked "23 Nov re-run pending".
- JVM numbers ready for step 3: 141 classes, **1,566 tests, 0 failed, 0 skipped** (JUnit XML of the full `testDebugUnitTest
  --rerun-tasks` run, 23 Nov 15:53). Generator script prepared.

Blocked:
- Step 1: the full instrumented run (started 15:57) was **killed by Claude Code because the PC was low on memory** (second kill today).
  The autopilot may not restart a process killed for memory; the owner must allow it. The partial log already shows a real failure:
  `BeginnerRedHoldFlowTest.runDownBeginner_holdsLastWeight_withTheNewReason` looks for "You're not feeling your best today"
  (case-sensitive) but since why-this-weight the Workout callout says "Same weight and reps: you're not feeling your best today."
  (`ReasonText.kt:145`). Pre-existing on master, not caused by today's specs; the test assertion is stale (the fix is a one-line
  test text change, a CLAUDE.md §8 UI-text edit, owner to approve).
  Partial counts before the kill: DaoRulesTest 29, ImportRulesTest 11, MigrationTest 20, BeginnerRedHoldFlowTest 1 (failed),
  DoneAsPlannedFlowTest 2, PlateauFlowTest 3 (the run stopped after this).
- Step 2: perf-check not run (same device, waiting with step 1).
- Step 3: waits for the step 1 counts.

To resume (owner says "rerun fresh-test"): `scripts\fresh-test.ps1`, `scripts\fresh-test.ps1 -Perf`, `scripts\perf-check.ps1`, then
generate the inventory and finish steps 2-4.

## Re-run at the owner's request (23 Nov 16:18-16:23), still blocked
Run on spec/ui-ux-review (same app code plus the owner-approved `BeginnerRedHoldFlowTest` text fix, 36b0f62). Log
`docs/reports/test-runs/2026-11-23_1619-full.txt`:
```
com.autofit.data.local.DaoRulesTest:.............................   (29)
com.autofit.data.local.ImportRulesTest:...........                   (11)
com.autofit.data.local.MigrationTest:....................            (20)
com.autofit.ui.BeginnerRedHoldFlowTest:.                             (1, now passes)
com.autofit.ui.DoneAsPlannedFlowTest:..                              (2)
com.autofit.ui.PlateauFlowTest:...                                   (3)
com.autofit.ui.SmokeTest:......  then "Activity never becomes requested state [DESTROYED]" and
INSTRUMENTATION_ABORTED: System has crashed.
```
72 tests passed before the emulator's Android system crashed; SmokeTest (51 of 57 not reached), StartingWeightFlowTest,
TestTagsSmokeTest and WhyThisWeightFlowTest did not run. A per-class retry of TestTagsSmokeTest then failed 2/2 with "Unable to resolve
activity ... ComponentActivity" (both packages installed; the same compose rule passed minutes earlier): the emulator is degraded, not the
app. DEVICE RULE: owner cold-boots AutoFit_Fresh; then `fresh-test.ps1`, `-Perf`, `perf-check.ps1` and the inventory finish this spec.

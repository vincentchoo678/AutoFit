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

## Status history: STOPPED 23 Nov 16:05 (device runs killed for memory); finished 23 Nov 16:42 (see the last sections)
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

## Resumed and finished (owner 23 Nov 16:30: merge train done, AutoFit_Fresh cold-booted, "rebase and finish")
Rebased onto master 3082fac (conflicts only in `docs/spec-queue.md` / `docs/reports/queue-log.md`; master's side kept, it already held
the newer rows). Waited for the emulator load to drop below 4 after the cold boot (190 s). APKs reused with `-NoBuild` (host had about
1.6 GB free; the app code equals master: `git diff 3082fac HEAD -- app/` is empty).

### Gate output (real)
1. Full functional androidTest, `fresh-test.ps1 -NoBuild` (log `docs/reports/test-runs/2026-11-23_1635-full.txt`):
```
com.autofit.data.local.DaoRulesTest:.............................
com.autofit.data.local.ImportRulesTest:...........
com.autofit.data.local.MigrationTest:....................
com.autofit.ui.BeginnerRedHoldFlowTest:.
com.autofit.ui.DoneAsPlannedFlowTest:..
com.autofit.ui.PlateauFlowTest:...
com.autofit.ui.SmokeTest:.........................................................
com.autofit.ui.StartingWeightFlowTest:..
com.autofit.ui.TestTagsSmokeTest:..
com.autofit.ui.WhyThisWeightFlowTest:.
OK (128 tests)
PASS: 128 tests
```
2. Perf, `fresh-test.ps1 -Perf -NoBuild` (log `docs/reports/test-runs/2026-11-23_1638-perf.txt`): `OK (2 tests)`;
   `NFR-01 OVERALL median=1.418 ms p95=4.961 ms max=8.978 ms (budget 50 ms, 3000 runs)`; DB medians 4.89-82.83 ms (budget 100 ms).
3. `perf-check.ps1` (AutoFit_Fresh, 16:39, about 4 min, normal mode): cold start median 2,613 ms, PSS 125,650 KB, History jank 44.54 %,
   APK debug 22.95 MB / release 2.58 MB. Written to `perf-results.md` next to the 13 Nov run, marked **not like for like** (different
   emulator, just cold-booted, host memory low).
4. Spec §3: JVM totals = JUnit XML sum (141 classes, **1,566**; XML of the 23 Nov 15:53 `--rerun-tasks` run, same app code);
   instrumented totals = log `OK (128 tests)` = sum of the per-class marks (**128**). Both stated in `test-inventory.md`.

### Changes (whole spec)
- `docs/reports/test-inventory.md`: regenerated by script from the XML, the fresh-test log and `maestro/`; grouped domain / data /
  presentation / screenshot tests / androidTest / Maestro flows; totals, date, commit; every class has a one-line description.
- `docs/reports/perf-results.md`: 23 Nov run first, 13 Nov kept, comparison table with the caveat.
- `docs/reports/nfr-evidence.md`: "Current evidence per NFR" table (NFR-01 and performance now measured 23 Nov; NFR-05 still "no device
  evidence"); 23 Nov rows in the NFR-01 re-run table and the DB timing section.
- `docs/report/traceability.md`: Table E (23 specs since 13 Nov), unverified item 10 closed by the 128-test run.
- `docs/report/ch5-notes/README.md`: index of the ch5 notes.

### Could not verify
- Performance trend vs 13 Nov (different emulator and host state); re-run `perf-check.ps1` on a rested emulator before quoting a trend.
- NFR-05 on an API 26 device (no such device).

KMP rules: docs only, no code.

## Write-up
Draft row for the report (no design change): Ch 5 tables now cite 1,566 JVM + 128 instrumented tests, 15 Maestro flows, NFR-01 p95
4.961 ms (23 Nov) and the 23 Nov performance run with its caveat; Ch 3 appendix gets Table E.

## Review
spec-reviewer (sonnet): **CLEAN**, 3 nits, all fixed: (1) inventory header now says "app code as at ecde60c (= master), docs-only commits
since"; (2) the NFR-03 row says the 14:58 smoke run was 11/12 with `smoke-readiness-matrix` ERROR (known flaky); (3) the DB paragraph
says the test asserts the median. The reviewer re-summed all 141 JVM XML files (1,566) and the androidTest marks (128) and found every
figure matching its log.

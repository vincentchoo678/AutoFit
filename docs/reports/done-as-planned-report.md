# done-as-planned report

stacked on: spec/autopilot-housekeeping

Spec: `docs/done-as-planned-spec.md`, overridden by the owner's decision (option A, 22 Nov 23:40) in
`docs/done-as-planned-followup-spec.md`. Run by autopilot 23 Nov (overnight rules: AUTO-DECIDE, TIME BOX).

## Plan

Option A: the RIR prefill stays. A ticked row whose weight, reps AND RIR are untouched since `buildInitialRows` (and which
carries a prescription) saves `rirSource = PLANNED`; any edit saves LOGGED. Tracked with a `touched` flag, not text compare.

Files, in order:
1. `domain/model/Effort.kt`: `RirSource.PLANNED`. `data/mapper/RirSourceMappers.kt`: "PLANNED" both ways (TEXT column, no schema change).
2. `domain/history/PrescriptionAccuracy.kt`: `LoggedSet.outcome()` null for PLANNED (accuracy card, per-exercise line, CSV).
3. `domain/workout/SessionSummary.kt`: `sessionRirDelta` and the session effort figure skip PLANNED (readiness reads `effort.delta`).
4. `presentation/workout/SetRowUiState.kt`: `touched` + `savedAsPlanned`; `WorkoutRowOps.withField` sets `touched`.
5. `presentation/workout/WorkoutViewModel.kt`: tick picks PLANNED/LOGGED (non-simplified only); ghost and carry-forward mark
   the row touched; untick clears `savedAsPlanned`; resume restores both from the stored source.
6. `presentation/workout/EditWorkoutViewModel.kt`: an edited PLANNED row saves LOGGED; untouched keeps PLANNED.
7. `presentation/workout/WorkoutScreen.kt`: small "as planned" label under a ticked PLANNED row (live session only), TestTags id.
8. Tests: JVM (mapper, accuracy, session delta/effort, VM tick/edit/resume, a prescription input unchanged), androidTest
   `DoneAsPlannedFlowTest`, Maestro `maestro/done-as-planned.yaml`.
9. Docs: CLAUDE.md §4 line, PROJECT_STATE, design-changes DC 31, user-guide.

Not changed (owner decision): ReferenceSet, BodyweightOverload, HistoryRoutine keep reading PLANNED sets.
Auto-decided (see follow-up spec): calibration (`getRecentSessionOutcomes` -> `calibrationFor`) keeps scoring PLANNED sets,
because it is a prescription input and the decision says prescription outputs must not change.

Risks: the readiness consequence (a Consistent user without Health Connect or a check-in who only ticks untouched rows now has
no RIR signal, so readiness is Yellow "no data" instead of Green). This follows the owner's decision; flagged in the ship card.
Spec §3 row 2 and §5 step 2 ("edit weight, tick without RIR -> RIR error") assume a blank RIR field; under option A the RIR is
prefilled, so an edited row saves LOGGED with no label (the "must NOT show" rule). The checklist flow uses that reading.
Tiered smoke: diff touches domain/ and data/ -> full `regression.ps1 -Quick`.

## Stage 2: failing tests (before the build)
Scaffolding only (enum value, `toDb` branch, two row fields with no behaviour). `testDebugUnitTest --tests "*DoneAsPlanned*"`:
`19 tests completed, 9 failed`, each for the intended reason:
```
planned_isStoredAsItsOwnText_andReadBack :: expected:<PLANNED> but was:<null>
aPlannedSet_isNotScored :: expected null, but was:<HIT>
threePlannedAndOneTyped_accuracyScoresOnlyTheTypedSet :: expected:<1> but was:<4>
threePlannedAndOneTyped_sessionRirDeltaUsesOnlyTheTypedSet :: expected:<-1.0> but was:<-0.25>
anAllPlannedSession_hasNoRirSignal :: expected null, but was:<0.0>
row1_untouchedPrefilledRow_savesTheTargetRir_asPlanned :: expected:<PLANNED> but was:<LOGGED>
resume_keepsThePlannedLabel_andALoggedSetStaysLoggedWhenReticked :: AssertionError (savedAsPlanned false)
editMode_untouchedPlannedSet_staysPlanned_anEditedOneBecomesLogged :: expected:<LOGGED> but was:<PLANNED>
editMode_aWeightEdit_alsoBecomesLogged :: expected:<LOGGED> but was:<PLANNED>
```
The other 10 pin unchanged behaviour (edited weight/reps, typed RIR, no prescription, added set, blank RIR, beginner, prescription).

## Changes
- `domain/model/Effort.kt`: `RirSource.PLANNED`. `data/mapper/RirSourceMappers.kt`: "PLANNED" both ways (TEXT column, no schema change).
- `domain/history/PrescriptionAccuracy.kt`: `LoggedSet.outcome()` null for PLANNED; `setOutcome` unchanged (calibration path).
- `domain/workout/SessionSummary.kt`: `sessionRirDelta` and the effort figure skip PLANNED (volume and set counts keep them).
- `presentation/workout/SetRowUiState.kt`: `touched`, `savedAsPlanned`, `isUntouchedPrescription`.
- `presentation/workout/WorkoutRowOps.kt`: `withField` sets `touched` (typing, set-adjust apply, starting-weight use).
- `presentation/workout/WorkoutViewModel.kt`: tick saves PLANNED when non-simplified, no ghost and untouched prescription; carry-forward
  and ghost mark the row touched; untick clears the label; resume restores `touched`/`savedAsPlanned` from the stored source.
- `presentation/workout/EditWorkoutViewModel.kt`: an edited PLANNED set saves LOGGED; untouched keeps PLANNED.
- `presentation/workout/WorkoutScreen.kt`: "as planned" label under a ticked PLANNED row (live session, RIR shown); `TestTags.setPlanned`.
- Tests: `DoneAsPlannedDomainTest` (5), `DoneAsPlannedViewModelTest` (17), androidTest `DoneAsPlannedFlowTest` (2), `maestro/done-as-planned.yaml`.
- Docs: CLAUDE.md §4 line, PROJECT_STATE §5, design-changes DC 31, user guide paragraph.

## Gate output
Items 1-3 are the first verify pass (before review round 1); item 5 is the final re-run.
1. Build + unit: `assembleDebug testDebugUnitTest` green; unit total **1529** (baseline 1510, +19), 0 failures.
2. androidTest via fresh-test (AutoFit_Fresh):
```
com.autofit.ui.DoneAsPlannedFlowTest:.
Time: 5.256
OK (1 test)
PASS: 1 tests
```
3. Maestro (`maestro-tester`): `maestro/done-as-planned.yaml` PASS on first attempt (49 commands, "All flows executed successfully").
   Screens: `docs/reports/screens/done-as-planned/done-as-planned-set1-planned.png`, `-set2-edited.png`, `-set3-rir.png`.
   Note: on AutoFit_Fresh the second session was prescribed as a Red deload (the emulator's existing readiness streak, not this
   flow); the as-planned assertions do not depend on the weight.
4. Regression `regression.ps1 -Quick`, re-run 14:58-15:26 at the owner's request: **build PASS, unit PASS (1532), Maestro 11/12.**
```
- Unit tests: PASS (1532)
- Maestro: FAIL (1 of 12 flows; docs
eports	est-runs\maestro-2026-11-23_1458.xml)
REGRESSION: FAIL (maestro)
```
   The one failure is `smoke-readiness-matrix` (Readiness/Settings, screens this spec does not touch). FLAKE RULE: re-run once, failed
   again, so it is now a known failing flow. Diagnosis: `common/set-demo.yaml` sometimes misses its tap on `demo_<scenario>`. After the
   failure the stored scenario (`shared_prefs/autofit_demo.xml`) still held the previous value (off, then yellow on a diagnostic run that
   passed Green and Yellow and failed at Red). Run alone, set-demo works and Today shows "Fully recovered". This is flow flakiness, not
   readiness logic (demo signals replace every real signal). Demo reset to Off afterwards. Passed on master at 13:35.
   First attempt (killed): started 14:42; Claude Code killed it at ~14:55 because the PC was low on memory
   (1.3 GB of 16 GB free: emulator 2.2 GB, two Gradle/Kotlin daemons 2.9 GB, Android Studio 1.3 GB). The autopilot may not restart a
   process killed for memory, so it waits for the owner. Owner runs: `powershell -ExecutionPolicy Bypass -File scripts\regression.ps1 -Quick`.
5. Re-run after review round 1: unit **1532** (+22), 0 failures; fresh-test `DoneAsPlannedFlowTest` `OK (2 tests)` (14:57).

## Review
Round 1 (spec-reviewer, opus): STOP with 9 findings.
| # | Class | Finding | Handled |
|---|---|---|---|
| 1 | must-fix | Carry-forward marked bodyweight rows touched (blank weight carries 0), so set 2+ of push-ups saved LOGGED | Fixed: touched only when the carried weight differs from the plan; regression test fails without the fix |
| 2 | should-fix (STOP) | All-PLANNED session gives readiness no RIR signal (Yellow instead of Green) | AUTO-DECIDED option A, see below; owner to confirm |
| 3 | should-fix | "Prescription input unchanged" test used a fake, never the real reference-set/calibration path | Added real-Room androidTest `plannedSets_stillFeedCalibrationAndThePerformanceLog` |
| 4 | should-fix | Touched-paths (ghost, set-adjust, carry-forward) untested | Tests for set-adjust and carry-forward; ghost is defensive (a prescribed weighted row is never blank unless the user cleared it, which already sets touched) |
| 5 | note | Report sections missing | Added (this section, Auto-decided changes, Write-up) |
| 6 | note | Correction is untick or edit mode; edit mode shows no label | Accepted (user guide says so); follow-up |
| 7 | note | "Based on" callout shows a PLANNED RIR as "RIR 2" | Accepted; follow-up (word it "as planned") |
| 8 | note | Simplified-mode edit of a PLANNED weight turns it LOGGED | Accepted (decision: any edit -> LOGGED) |
| 9 | note | Flow comment said "agreed deviation" | Reworded |

Round 2 (same reviewer, on ef49a9d): **CLEAN** (code and tests). Its two report notes (stale counts, missing sections, regression
not finished) are handled in this report.

## Auto-decided changes
- Owner-approved saved-value change (decision 22 Nov, not auto-decided): an untouched non-beginner tick now saves `rirSource = PLANNED`
  instead of LOGGED (`WorkoutViewModel.onToggleSet`). No existing test asserted the old value, so no existing assertion changed.
- AUTO-DECIDED (Stage 1): calibration keeps scoring PLANNED sets (`WorkoutRepositoryImpl.getRecentSessionOutcomes` unchanged). Why: the
  decision says prescription outputs must not change. Pinned by the real-Room androidTest.
- AUTO-DECIDED (review round 1, option A), **CONFIRMED by the owner 23 Nov ~14:58 in chat ("Confirm option A")**: a session where every set is PLANNED has no RIR signal; without heart rate or a check-in the next
  readiness is Yellow "no data" instead of Green, so a non-beginner holds or adds a rep instead of adding load. Why: the owner's wording and
  spec §2 ("assumed RIR must not move readiness"), CLAUDE.md rule 6. Reverse (option B): fall back to PLANNED sets in `sessionRirDelta` and
  the effort figure when no other targeted set exists, and flip `anAllPlannedSession_hasNoRirSignal`. Details: follow-up spec, last section.
- No existing test was edited, removed or skipped.

## Choices beyond the spec
- The "as planned" label shows in the live session only (edit mode rows all start untouched, so it would mislabel).
- Spec §3 row 2 and §5 step 2 assumed a blank RIR field; under option A an edited row saves LOGGED with no label (tests and flow use this).

## Could not verify
- `smoke-readiness-matrix` is a known failing flow (flaky set-demo tap, see gate 4). Every other smoke flow passed, as did `maestro/done-as-planned.yaml`.

## Follow-ups
- Word the "Based on" line "as planned" when the reference set is PLANNED (review note 7).
- Optionally show "as planned" in edit mode from the stored source (review note 6).

KMP rules: domain changes are pure Kotlin (enum value, two filters); no android.*/java.time added in domain.

## Write-up
Design-changes DC 31 added in `docs/report/design-changes.md` (done as planned; includes the readiness consequence).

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
- Tests: `DoneAsPlannedDomainTest` (5), `DoneAsPlannedViewModelTest` (14), androidTest `DoneAsPlannedFlowTest`, `maestro/done-as-planned.yaml`.
- Docs: CLAUDE.md §4 line, PROJECT_STATE §5, design-changes DC 31, user guide paragraph.

## Gate output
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

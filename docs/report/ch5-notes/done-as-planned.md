# done-as-planned (ch5 note)
- Built: one-tap "done as planned" for non-beginners. Ticking a prescribed row with weight, reps and the prefilled target RIR untouched saves
  `RirSource.PLANNED` and shows "as planned"; any edit (row `touched` flag) saves LOGGED. No schema change (existing TEXT column).
- An assumed RIR is not evidence: prescription accuracy (card, per-exercise line, CSV), the session RIR delta and the effort figure skip PLANNED sets.
  Prescription inputs (reference set, bodyweight, calibration) still read them, so no weight or rep changed.
- Tests: 1532 JVM unit tests pass (+22: DoneAsPlannedDomainTest 5, DoneAsPlannedViewModelTest 17); androidTest DoneAsPlannedFlowTest 2/2 on
  AutoFit_Fresh (UI tick + real-Room prescription inputs).
- Maestro: `maestro/done-as-planned.yaml` passes (49 commands). Full smoke regression not re-run (killed for low memory; owner to rerun).
- Screenshots: docs/reports/screens/done-as-planned/done-as-planned-set1-planned.png, done-as-planned-set2-edited.png

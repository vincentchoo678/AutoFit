# Follow-up (DECIDED 22 Nov): done-as-planned (spec premise conflicts with the code)

Found 22 Nov overnight, Stage 1. Nothing was built.

## Conflict
`done-as-planned-spec.md` §1/§2 assume the RIR field is EMPTY on a prefilled row and that a tick shows the RIR error.
Code: `buildInitialRows` (`SetRowUiState.kt:57`) prefills `rirText = formatNumber(targetRir)`, and `WorkoutScreen.kt:1136`
shows it as a real value. So today a Consistent user ticking an untouched row already saves RIR = target with
`rirSource = LOGGED`, with no typing. That assumed RIR already counts as evidence in accuracy and readiness (the thing the spec
wants to stop). Only a user who clears the field gets the RIR error (existing test `classic_aBlankRirStillBlocksTheTick`).

## Decision needed from the owner
Pick one, then re-queue:
A. Keep the prefill. Treat "weight, reps AND RIR all untouched since the row was built" as `RirSource.PLANNED` (new enum value,
   no schema change). Typed or edited RIR stays LOGGED. This CHANGES a saved value for the common untouched-tick case
   (LOGGED -> PLANNED), so existing behaviour changes (CLAUDE.md §8: owner approval needed). Use a "touched" flag on the row,
   not a text comparison, so a user who types the same number as the target still counts as typed.
B. Stop prefilling RIR (blank field, grey target as hint), then implement the spec as written. Bigger UI change.

Exclusions in both: `setOutcome` / `LoggedSet.outcome()` return null for PLANNED; `sessionRirDelta` and the session effort figure
skip PLANNED. Other readers of `rirAchieved` (ReferenceSet, BodyweightOverload, HistoryRoutine) still see the assumed value;
say if those must skip it too (it would change prescription inputs).

## Decision (owner, 22 Nov 23:40): option A
- Keep the RIR prefill. Add `RirSource.PLANNED` (no schema change). A row whose weight, reps AND RIR are all untouched since
  `buildInitialRows` saves `rirSource = PLANNED`; any edit (even retyping the same number) saves LOGGED. Track this with a
  `touched` flag on the row state, not a text comparison. Owner approved the LOGGED -> PLANNED change (CLAUDE.md §8).
- Accuracy/readiness exclusions as listed above: `setOutcome` / `LoggedSet.outcome()` return null for PLANNED;
  `sessionRirDelta` and the session effort figure skip PLANNED.
- ReferenceSet, BodyweightOverload, HistoryRoutine: NO change; they keep reading PLANNED sets as today. Reason: weight and reps
  on an untouched tick are real, and the target RIR is the same prior the prescription already used, so skipping them would
  starve prescriptions for users who mostly tick untouched rows. Prescription outputs must not change in this spec
  (existing prescription tests stay green unmodified).
- Tests: untouched tick -> PLANNED; edited RIR -> LOGGED; retyped-same-value -> LOGGED; PLANNED excluded from outcome and
  sessionRirDelta; one test that a prescription input is unchanged with PLANNED sets present.

## Sub-question found 23 Nov (autopilot, Stage 1): calibration
`getRecentSessionOutcomes` scores the last two sessions with `setOutcome` and feeds `calibrationFor` (PUSH / EASE / NORMAL),
which changes the prescribed weight. The decision says both "setOutcome returns null for PLANNED" and "prescription outputs
must not change". Excluding PLANNED there would change calibration (for example 2 typed MISS + 2 PLANNED HIT becomes 100% MISS
-> EASE).
A. Keep calibration scoring PLANNED sets (only the accuracy card, the per-exercise line and the CSV exclude them).
B. Exclude PLANNED from calibration too (changes prescription inputs).
Decision: AUTO-DECIDED (autopilot, overnight rules) option A. It keeps the owner's "prescription outputs must not change" rule,
matches the reasoning given for ReferenceSet/BodyweightOverload, and is the smaller change; reversing it is one `filter` in
`WorkoutRepositoryImpl.getRecentSessionOutcomes`. The exclusion lives in `LoggedSet.outcome()`; `setOutcome` stays pure.

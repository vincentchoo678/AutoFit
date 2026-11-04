# loadable-weights report

Spec: `docs/loadable-weights-spec.md`. Not committed. No schema change, no new dependency, `ClaudeAiClient.kt` and `local.properties` untouched. `CalculateProgressiveOverloadUseCase` and its thresholds are unchanged and its tests pass unchanged.

## Verify (real output)
`.\gradlew.bat assembleDebug testDebugUnitTest` -> `BUILD SUCCESSFUL`. **466 tests, 0 failures, 0 errors** (444 before). New `LoadableWeightTest` has 22 tests. One failing run happened during development (3 of my own new tests, see "Edge cases"), fixed before the final run.

## Plan items answered
- Single entry point: `PrescribeOverloadUseCase` (in `domain/overload/BodyweightOverload.kt`). The weighted result is computed first, unchanged.
- Barbell detection: `Equipment.BARBELL in exercise.requiredEquipment` (as in smart-workout), in `WorkoutViewModel.buildStateFor`.
- Callout `percentChange`: `OverloadRecommendation.percentChange` -> `PrescriptionInfo.percentChange` in `WorkoutViewModel.resolvePrescription`. It now carries the actual change.
- Settings reach the workout through `WorkoutViewModel.settings` (read at session start); bar and plates are passed as `LoadableSettings`.

## Changes
- New `domain/overload/LoadableWeight.kt`: `LoadableSettings`, `loadableWeights` (plate sums, kept only if `platesPerSide` reports them exact, so the Plates sheet agrees), `toLoadableBarbellWeight` (the spec's rule, with the WHY comment), `actualPercentChange`.
- `PrescribeOverloadUseCase.invoke` takes an optional `loadable` (default null = unchanged behaviour). For a barbell WEIGHT result with a last weight, it snaps the weight, keeps action type, reps and rationale, stores the actual `percentChange` (one decimal) and the pre-rounding `computedWeightKg`.
- `OverloadRecommendation.computedWeightKg` (optional), `AutoFitConstants.LOADABLE_NOTE_THRESHOLD_KG = 0.5`.
- `PrescriptionInfo.computedWeightKg`, `PrescriptionCallout.Flagged.note`, `roundedNote()`: "Rounded to 82.5 kg so it can be loaded with your plates." when the difference is over 0.5 kg. `WorkoutScreen` shows it as a caption in the callout.
- `WorkoutViewModel` passes the settings for barbell exercises only. Warm-ups and the Plates sheet already follow the first set's weight, so they pick up the loadable weight with no change.

## Section 5 examples as implemented (all tested)
Default plates, bar 20: increase 84 -> 85; 81.25 -> 82.5; 80.5 -> 82.5; maintain 80 -> 80 and 81.25 -> 80; reduce 68 -> 67.5; deload 64 -> 65; reduce 79 -> 77.5; deload 18 with last 22.5 -> 20. Plates {20,10,5}: increase 61.5 from 60 -> 70. Non-barbell, bodyweight rep-based and first-time results are unchanged. 80 -> 82.5 gives +3.1; the entry point's result for non-barbell input is identical to `CalculateProgressiveOverloadUseCase`.

## Edge cases decided
- **Deload from 80 kg lands on 62.5, not 65 (differs from owner checklist item 1).** The algorithm's deload is 80 x 0.8 = 64 rounded down to 1.25 = **63.75**. That is exactly between loadable 62.5 and 65, and the spec's tie rule ("prefer the lighter") picks 62.5 (-21.9%). The spec's own example (computed 64 -> 65) is correct for 64 but the real computed value is 63.75. If 65 is wanted, the tie rule for REDUCE/DELOAD would have to prefer the heavier weight; I did not change the rule.
- Checklist item 1 also expects the callout "Down 18.8% from 80.0 kg" for a deload, but the existing DELOAD callout reads "Deload: <kg> kg, 70% volume" (documented design). I left the wording alone. A REDUCE_LOAD day shows "Down N% from ...", with N from the actual change.
- Percent rounding is half away from zero (-18.75 -> -18.8); `Math.round` would give -18.7.
- No last weight (<= 0): no rounding, percent 0.
- The note uses `formatKg`, so it reads "Rounded to 65.0 kg ..." (the app's usual one-decimal style).
- Loadable weights are generated as plate sums, then filtered by `platesPerSide`, so odd plate sets (e.g. {20, 15}) stay consistent with the Plates sheet.

## Could not verify
The owner emulator checklist (section 7), including the on-screen caption and callout text, the Settings plate change taking effect on the next workout, and the Plates sheet showing "exact" on the prescribed weight.

## Follow-up: snap from the unrounded target
- `PrescribeOverloadUseCase` now passes `toLoadableBarbellWeight` the raw target `lastWeight x (1 + percentChange / 100)`, using the percent the overload use case produced (taken before it is replaced by the actual change), instead of the 1.25-rounded recommended weight. `CalculateProgressiveOverloadUseCase` is unchanged. `computedWeightKg` (for the "Rounded to ..." note) is still the algorithm's displayed, 1.25-rounded weight.
- This resolves the edge case above: an 80 kg deload is raw 64, nearer to 65 than to 62.5, so it now prescribes **65 kg (-18.8%)**, matching the spec and owner checklist item 1. The earlier 62.5 result came from snapping 63.75, which sits exactly between two loadable weights.
- Tests: `barbellDeload_isRoundedAndKeepsActionAndRationale` now expects 65 and -18.8; new `rawValueExactlyBetweenTwoLoadableWeights_takesTheLighterOne` (63.75 -> 62.5 for deload and reduce, 83.75 -> 82.5 for an increase) keeps the lighter-on-tie rule.

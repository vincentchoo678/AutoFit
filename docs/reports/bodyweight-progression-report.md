# bodyweight-progression report

Status: implemented, not committed, not run on a device or emulator.

## Verification (real output)
- `.\gradlew.bat assembleDebug --console=plain` -> `BUILD SUCCESSFUL`.
- `.\gradlew.bat testDebugUnitTest --console=plain` -> `BUILD SUCCESSFUL`.
- Tests, counted from `app/build/test-results/testDebugUnitTest/*.xml`: **250 run, 0 failures, 0 errors**.
  - Before: 233. After: 250.
  - New: 13 in `BodyweightOverloadTest`, 4 added to `PrescriptionCalloutTest`.
  - No existing test was changed or removed. `CalculateProgressiveOverloadUseCase.kt` is unmodified (no entry in `git status`), and its tests pass unchanged.
- No schema change, no new dependency. `ClaudeAiClient.kt` and `local.properties` untouched.

## Existing pieces (the spec asked these named)
- **Overload engine:** `CalculateProgressiveOverloadUseCase` (domain/overload). It takes a `PerformanceLog` built from the single most recent logged set, plus the readiness level, and returns `OverloadRecommendation`.
- **Action types:** `OverloadActionType` INCREASE_LOAD, INCREASE_REPS, MAINTAIN, REDUCE_LOAD, DELOAD.
- **Bodyweight classification:** `exercise.equipmentType.equals("Bodyweight", ignoreCase = true)`. That is the check behind the "+kg" column and `allowBlankWeight`. I reused it in `WorkoutViewModel` and wrote no second rule.
- **Where the workout pre-fills kg and reps:** `buildInitialRows` (called from `WorkoutViewModel.buildStateFor`).

## Changes
- `AutoFitConstants.kt`: `BW_REP_STEP = 1`, `BW_BONUS_REP_RIR_SURPLUS = 2.0f`, `BW_RED_REP_FACTOR = 0.85f`, `BW_DELOAD_REP_FACTOR = 0.80f`, `BW_SUGGESTED_ADDED_LOAD_KG = 2.5f`.
- `OverloadModels.kt`: new enum `OverloadBasis { WEIGHT, REPS }`. `OverloadRecommendation` gains `basis = WEIGHT` and `topOfRange = false`.
  - A separate `basis` field means no existing exhaustive `when` needed changing.
  - Comment in the code explains why bodyweight uses reps (kg is 0, reps are the overload variable).
- `domain/overload/BodyweightOverload.kt` (new):
  - `prescribeBodyweightReps(previousSets, repMin, repMax, targetRir, readiness, consecutiveRedFlags)`. Pure Kotlin, returns null with no history.
  - `PrescribeOverloadUseCase`, the single entry point. A bodyweight exercise whose best last set (most reps) had 0 added kg goes to `prescribeBodyweightReps`; everything else goes to the unchanged weighted use case.
- `WorkoutViewModel.kt`:
  - Fetches last session's sets first, then calls `PrescribeOverloadUseCase`.
  - For rep-based results, pre-fills the reps of unticked sets with the target and leaves kg blank. The Previous column is unchanged.
- `PrescriptionCallout.kt`: `PrescriptionInfo` gains `basis`, `previousReps`, `recommendedReps`, `repMax` and `topOfRange`. Rep-based callout texts:
  - "Up 1 rep: aim for 13 reps" (or "Up 2 reps ...")
  - "Same as last time: 12 reps"
  - "Down to 10 reps (-15%)"
  - "Deload: 10 reps, 70% volume"
  - "Top of your rep range: add 2.5 kg or keep at 20 reps"
  - The second line is the recommendation's rationale text.

## Deviations and choices
- **`recommendedReps` is not nullable.** The spec suggested `recommendedReps: Int? = null` with null for weighted results. The field already exists as a non-null `Int` and the weighted path fills it, so changing it would alter that path. Rep-based vs weight-based is told apart by `basis`. For weighted results `basis == WEIGHT`, and test 7 asserts that instead of a null.
- **Deload volume (your decision).** The spec says to reuse the weighted deload's "70% volume (set-count) rule", but no set-count rule exists. The weighted deload only scales reps by 0.7 and never changes the number of sets. As you chose, the bodyweight deload sets reps = floor(lastReps x 0.80) (minimum 1) and leaves the set count unchanged. The callout says "70% volume" as the spec words it. The report flags this because the callout wording overstates what changes (reps, not sets).
- **Top of range.** Per the spec's wording, it applies on Green or Yellow whenever `lastReps >= repMax`, including a Yellow day where the RIR target was missed. Reps are capped at `repMax` and `topOfRange` is set.
- **Reds/streak.** `consecutiveRedFlags` comes from the existing performance log (the same readiness streak the weighted path gets). With no log it counts as 0.
- **Last session.** The rep-based rules use the previous completed session's sets (best set = most reps; achieved RIR = average across those sets). The weighted path still uses only the single last logged set, as before.
- **Float safety.** `floor(lastReps x factor + 1e-4)` so that 20 x 0.85f gives 17 and not 16.
- **Red/deload action types.** They reuse REDUCE_LOAD and DELOAD, with `basis = REPS` marking them as rep reductions, and `percentChange` set to -15 / -20 for the callout.
- **First time.** The first-time bodyweight callout text is unchanged ("Bodyweight: log reps, +kg optional"), since the spec says that behaviour is unchanged.

## Could not verify
The owner emulator checklist (section 8) has not been run: push-ups session then Green/Yellow/Red/deload/top-of-range prefill and callout, and a weighted exercise in the same workout behaving as before. Test 8 (weighted regression through the new entry point) covers all three readiness levels at the domain level only.

**Follow-up fix:** the bodyweight deload callout now reads "Deload: <n> reps (-20%)" (percentage from the recommendation) instead of "70% volume", since sets are not cut; `PrescriptionCalloutTest` updated, and a comment at the `prescribeBodyweightReps` deload branch explains reps are the load there. The domain deload rationale string still mentions 70% volume and was left unchanged on request.

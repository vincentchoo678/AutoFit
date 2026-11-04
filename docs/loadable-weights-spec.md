# Spec: loadable-weights (barbell prescriptions you can actually load)

Save as `docs/loadable-weights-spec.md`. Run with `/implement-spec docs/loadable-weights-spec.md`.
Report to `docs/reports/loadable-weights-report.md`. Run order: after workout-refinements is committed, before rest-notification.

## 0. Ground rules (repeat of CLAUDE.md, all apply)
- Follow `CLAUDE.md`. Do NOT change model strings in `ClaudeAiClient.kt`. Do NOT read `local.properties`.
- `domain/` pure Kotlin; numbers in `AutoFitConstants.kt`. All maths local. No schema change, no new dependencies.
- **`CalculateProgressiveOverloadUseCase` and its thresholds do not change**, and its existing tests must pass unchanged. The new step runs AFTER it, only for barbell exercises.
- Never weaken or delete existing tests.
- Plan first: show `PrescribeOverloadUseCase` (the single entry point), how barbell is detected (required equipment contains `BARBELL`, as in smart-workout), where the callout gets `percentChange`, and how the workout passes settings (bar weight, plates) today.

## 1. Problem
Working weights round to 1.25 kg (documented), so a barbell prescription like 63.75 kg needs 21.875 kg per side, which standard plates cannot make. The user must round by hand, and the progression shown is not what is lifted.

## 2. Rule (pure function `toLoadableBarbellWeight`)
Inputs: the overload result (action type, recommended weight), the last working weight, bar weight and available plates from `AppSettings`. Uses the existing `platesPerSide` to list loadable weights (bar + 2 × plate sums).
- **Increase** (INCREASE_LOAD): the nearest loadable weight to the recommendation; if that is not above the last weight, the next loadable weight above the last weight (so progression never stalls because the step is smaller than the smallest plate pair).
- **Maintain / Increase reps:** the last weight if it is loadable, otherwise the nearest loadable weight.
- **Reduce / Deload:** the nearest loadable weight; if that is not below the last weight, the next loadable weight below it (a reduction always reduces).
- Never below the bar. Ties: prefer the lighter weight.
- Not applied to: non-barbell exercises (dumbbells, machines, cables keep 1.25 kg), bodyweight rep-based results, first-time exercises (user-entered weight), and weights the user types during a session.
- Comment at the function: WHY (prescriptions must be physically loadable; the overload maths is unchanged and runs first).

## 3. Where it runs
In `PrescribeOverloadUseCase`, after the weighted path, for barbell exercises, using the session's settings. The recommendation keeps its action type and rationale; its `recommendedWeightKg` becomes the loadable weight, and the **actual** change is stored for display: `percentChange = (loadable - last) / last * 100`, rounded to one decimal.

## 4. UI
- The callout shows the actual change ("Up 3.1% from 80.0 kg" when 82.5 is prescribed). The rationale keeps the algorithm's intent; when the loadable weight differs from the computed one by more than `LOADABLE_NOTE_THRESHOLD_KG` (0.5), add a Caption line "Rounded to 82.5 kg so it can be loaded with your plates."
- Warm-ups already use loadable weights (smart-workout) and follow the new working weight.
- The Plates sheet opens on the prescribed (now loadable) weight and shows "exact".

## 5. Tests (JVM)
Default plates [25, 20, 15, 10, 5, 2.5, 1.25], bar 20 (loadable steps of 2.5 kg):
1. Increase: last 80, computed 84 -> 85; computed 81.25 -> 82.5 (nearest 82.5); computed 80.5 -> nearest is 80 (not above) -> 82.5.
2. Maintain: last 80 -> 80; last 81.25 (older, not loadable; 1.25 kg from both 80 and 82.5) -> 80 (tie goes to the lighter weight).
3. Reduce: last 80, computed 68 (-15%) -> 67.5; Deload last 80, computed 64 -> 65; computed 79 -> nearest 80 is not below -> 77.5.
4. Never below the bar: last 22.5, deload computed 18 -> 20.
5. Plates {20, 10, 5}, bar 20: loadable 20, 30, 40, ... ; increase from 60 computed 61.5 -> 70.
6. Non-barbell exercise unchanged (1.25 kg result kept); bodyweight rep-based unchanged; first-time unchanged.
7. `percentChange` reflects the loadable weight (80 -> 82.5 = +3.1).
8. Regression: `CalculateProgressiveOverloadUseCase` results identical to before for all existing test inputs.

## 6. Verification and report
Build + unit tests, real results, do not commit. Report: files, examples from section 5 as implemented, any edge case decided, test counts.

## 7. Owner emulator checklist
1. A deload day on Barbell Bench Press last done at 80 kg: prescribed 65 kg (not 63.75), callout "Down 18.8% from 80.0 kg" with the "Rounded to ..." caption.
2. A Green day: the barbell weight goes up by a loadable step; a dumbbell exercise in the same workout still uses 1.25 kg rounding.
3. Change Settings plates (remove 1.25 and 2.5) -> next workout's barbell prescriptions use 10 kg steps.
4. Plates sheet on the prescribed weight says it can be loaded exactly.

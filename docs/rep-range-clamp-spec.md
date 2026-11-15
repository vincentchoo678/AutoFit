# Spec: rep-range-clamp (weighted prescription stays inside the routine's rep range)

Save as `docs/rep-range-clamp-spec.md`. Run with `/implement-spec docs/rep-range-clamp-spec.md`.
Report to `docs/reports/rep-range-clamp-report.md`. Schema change: **no** (Room stays v13). Bug fix, allowed before the 21 Nov freeze.

## 0. Ground rules (CLAUDE.md applies in full)
- Smallest change that delivers this spec; no unrelated refactors. `domain/` stays pure Kotlin.
- No AI change: the AI never prescribes weights and this spec does not touch `data/ai/`.
- No new tunable numbers unless listed here; reuse `AutoFitConstants.E1RM_MAX_REPS` and `DEFAULT_WEIGHT_INCREMENT_KG`.
- Never weaken or delete existing tests. All 1,156 JVM + 115 instrumented tests must still pass.
- Never a Gradle `connected*` task. emulator-5554 holds real data: navigate/read only.
- Plan first: in the plan, name the exact function you change and list every caller of `PrescribeOverloadUseCase`
  (Workout screen ViewModel, `ScenarioPreview`, anything else) to confirm they all get the fix through the one entry point.

## 1. Problem
`CalculateProgressiveOverloadUseCase` copies `log.lastReps` (the single most recent completed set,
`ExercisePerformanceDao.getLastPerformanceForExercise`) into the prescription. Nothing checks it against the routine's
`repRangeLow..repRangeHigh`. Observed on 15 Nov: last bench set 110 kg x 1, routine "4 sets of 6-10 reps at RIR 1.5", Green ->
every set prefilled **112.5 kg x 1**. The Demo mode scenario preview shows the same wrong values (112.5 x 1 / 110 x 2 / 92.5 x 1 / 87.5 x 1).
Typical sources of an out-of-range last set: a heavy single, an imported Strong set, a back-off set, or a routine whose range changed.
`PrescribeOverloadUseCase` already knows `repMin` and `repMax` (it uses `repMax` for the Yellow cap, review M2), so the fix lives there.

## 2. Rule (new, in `PrescribeOverloadUseCase`, weighted path only)
Applies only when ALL hold: the weighted path is used (not the bodyweight-reps path, not a non-null beginner result),
`log.lastWeightKg > 0`, and `log.lastReps < repMin` or `log.lastReps > repMax`. Otherwise behaviour is **unchanged**.

1. **Re-base the last set into the range** (pure helper, e.g. `rebaseIntoRange(log, repMin, repMax, targetRir): PerformanceLog`):
   - `sourceReps = log.lastReps.coerceIn(1, AutoFitConstants.E1RM_MAX_REPS)`
   - `e1rm = estimatedOneRepMax(log.lastWeightKg, sourceReps)` (reuse `domain/history/HistoryMath.kt`; do not copy Epley).
     The source RIR is ignored on purpose: treating the out-of-range set as hard is the conservative choice.
   - `targetReps = log.lastReps.coerceIn(repMin, repMax)`
   - `rebasedKg = e1rm / (1 + (targetReps + targetRir) / 30)` (unrounded).
   - Return `log.copy(lastWeightKg = rebasedKg, lastReps = targetReps, lastRirAchieved = targetRir)`.
2. **Readiness on top of the re-based set:**
   - GREEN and YELLOW: **no further increase**. Result = `MAINTAIN`, weight = rebasedKg rounded to `DEFAULT_WEIGHT_INCREMENT_KG`,
     reps = targetReps. The estimate is already uncertain; adding +2.5 % or +1 rep on top would stack two guesses.
   - RED (single) and DELOAD: run the existing weighted rule on the re-based log, so the -15 % / -20 % and the deload rep cut
     work exactly as today, from the re-based weight.
3. **Rationale** (one sentence, plain English; `plainRationale` still strips RIR in simplified mode). Example for Green:
   "Last time was 110 kg x 1, outside the 6-10 rep range. Weight re-estimated for 6 reps at RIR 1.5."
   Red / deload: append the existing reduction sentence.
4. **Loadable barbell snap:** keep the existing snap, but its `baseKg` must be the **re-based** weight (not the original 110),
   so `percentChange` and the snap direction refer to the re-based set. Check the snap direction for `MAINTAIN` from an unloadable
   value and state in the report what it does (nearest or down); prefer down if it is a one-line change.
5. `computedWeightKg` keeps its meaning (the weight before snapping).

Not in scope: changing which set `getLastPerformanceForExercise` picks (top set vs last set), warm-up handling, the beginner rule
(it already floors reps at `repMin` on Yellow; report in one line whether its other branches can return reps outside the range, do not change them).

## 3. Expected numbers (corrected 15 Nov: a single's e1RM is the weight itself, as in `estimatedOneRepMax`) (unit tests, no loadable snap, increment 1.25)
| Case | Last set | Range, RIR | Readiness | Expected |
|---|---|---|---|---|
| A | 110 x 1 | 6-10, 1.5 | Green | MAINTAIN, **87.5 kg x 6** (e1RM of a single = 110 -> 88.0) |
| B | 110 x 1 | 6-10, 1.5 | Yellow | MAINTAIN, 87.5 x 6 |
| C | 110 x 1 | 6-10, 1.5 | Red (single) | REDUCE_LOAD, 75 x 6 |
| D | 110 x 1 | 6-10, 1.5 | Red, deload streak | DELOAD, 70 x 4 |
| E | 60 x 15 | 6-10, 2.0 | Green | MAINTAIN, 63.75 x 10 (e1RM 90 -> 64.29) |
| F | 40 x 25 | 8-12, 2.0 | Green | MAINTAIN, 41.25 x 12 (source reps capped at 15) |
| G | 100 x 8 | 6-10, 1.5 | Green | **unchanged** from the current output (regression) |
| H | 0 kg x 1 | 6-10 | Green | unchanged (rule skipped) |
| I | 110 x 1, simplified mode with a beginner result | | Green | unchanged (beginner result wins) |
Plus: one test with a barbell `LoadableSettings` for case A (assert a loadable weight within one plate step of 87.5 and reps 6),
and one `ScenarioPreview` test showing the bench row no longer has reps below the range.

## 4. Owner emulator checklist (emulator-5554, read/navigate only, debug build)
1. Settings -> Demo mode -> scenario preview: Barbell Bench Press shows about 87.5 kg x 6 (Green / Yellow), lower for Red and Deload;
   no "x 1" or "x 2". Write the four new values into `docs/demo-plan.md` section 3.
2. Demo Green -> start Upper A -> Bench shows 4 working sets at about 87.5 kg x 6, and the green card says the weight was re-estimated.
3. An exercise whose last set was inside its range (e.g. Pull-Up, Machine Row in the preview) shows the same values as before the fix.
4. Demo Off afterwards. Do not finish or save any demo workout.

## 5. Report must contain
Files changed, the callers found, the snap-direction answer, the beginner-rule answer, new test count, all tests passing.
Then update `docs/training-principles.md` (one short paragraph on re-basing) and `docs/report/design-changes.md` only if a
"bug fixes" section exists there.

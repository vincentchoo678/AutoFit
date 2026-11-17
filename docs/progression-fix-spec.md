# Spec: progression-fix (reference set and Green stall on light weights)
Run order: **1 of 9** (see `claude/spec-queue-2026-11-17.md`; commit the previous spec first).

Save as `docs/progression-fix-spec.md`. Run with `/implement-spec docs/progression-fix-spec.md`.
Report to `docs/reports/progression-fix-report.md`. Schema change: **no** (Room stays v13). No AI change. Bug fix before the 21 Nov freeze.

## 0. Ground rules (CLAUDE.md applies in full)
- Smallest change; `domain/` stays pure Kotlin; nothing in `data/ai/`; no new constants except those named here.
- Never weaken or delete existing tests (1,176 JVM + 115 instrumented must pass). If an existing test asserts the OLD behaviour
  described in section 1, STOP and list it before changing anything.
- Never a Gradle `connected*` task; install nothing on an emulator.
- These bugs were found by reading the code, not on a device. **Step 1 is to prove them**: write the failing tests of section 4 first
  (rows marked "today") and report which ones reproduce. If one does not reproduce, STOP that part and say why.
- Plan first: list every place that builds the `PerformanceLog` passed to `PrescribeOverloadUseCase` (expected:
  `WorkoutRepositoryImpl` around lines 155 and 202, `WorkoutViewModel`, `ScenarioPreview`) and every reader of
  `PrescriptionInfo.previousWeightKg`, so the fix lands in ONE place and the card stays consistent.

## 1. Problems
**A. The wrong set drives progression.** The log comes from `getLastPerformanceForExercise` = the single most recent set.
- Back-off set last: 40 x 10, 40 x 10, 30 x 12 -> next session is prescribed from 30 kg.
- Fatigue drop: 40 x 10, 40 x 9, 40 x 7 -> every set prefilled x 7.

**B. Green can prescribe no progress while saying "Up 2.5%".** `roundToIncrement` rounds to 1.25 kg, so for a CONSISTENT user
20 kg x 1.025 = 20.5 -> 20 kg. Below about 25 kg (BEGINNER tier: below 12.5 kg) a Green day returns the same weight and the same
reps, forever. Barbells are safe (`toLoadableBarbellWeight` "never stalls"); dumbbell, machine, cable and loaded bodyweight are not.

## 2. Rule A: reference set (pure, new `referenceSet(previousSets, repMin, repMax): PreviousSet?` in `domain/overload/`)
Input: the sets of the previous completed session for this exercise (what `getPreviousSessionSets` already returns).
1. Candidates = sets with `weightKg > 0` and `reps >= 1`. None -> null (caller keeps today's behaviour).
2. If any candidate has `reps` inside `repMin..repMax`: keep only those (a heavy single followed by in-range work must not win).
   Otherwise keep all (the rep-range re-base then handles it, unchanged).
3. Top weight = the heaviest of what is kept. Top sets = kept sets at that weight.
4. Reference reps = the **lower median** of the top sets' reps (sorted ascending, index `(n - 1) / 2`).
5. Reference RIR = the **lowest** non-null `rirAchieved` among the top sets; null if none (existing rule: unknown = on target).
Apply in `PrescribeOverloadUseCase.compute`, weighted path only (not the bodyweight-reps path, not when a beginner result is
returned): when `referenceSet` is non-null, use `log.copy(lastWeightKg, lastReps, lastRirAchieved)` from it before the re-base check
and the weighted rule. Simplified-mode Red (which falls through to the weighted path) gets the same reference; this also closes the
open item in `rep-range-clamp-report.md` section 10.5. The card's "previous" weight must be the reference weight.
`getLastPerformanceForExercise` stays (first-time detection, other callers); do not change SQL.

## 3. Rule B: Green never stalls (weighted path, after rounding and after any barbell snap)
Only when readiness is GREEN, the action is `INCREASE_LOAD`, the prescription was not re-based, and the final weight is
**not above** the reference weight:
- reference reps < `repMax` -> `INCREASE_REPS`: weight held, reps + 1, percent 0.
  Rationale: "Fully recovered. The next weight step is too big a jump, so add one rep first."
- reference reps >= `repMax` -> `INCREASE_LOAD`: reference weight + `DEFAULT_WEIGHT_INCREMENT_KG`, reps = `repMin`,
  `percentChange` = the real change. Rationale: "Fully recovered and at the top of the rep range: one weight step up, reps back to 8."
  (use the real `repMin`).
Simplified mode: check `prescribeBeginner`'s load step (`topKg * 1.05` rounded to 1.25). If it can return the same weight
(e.g. 10 kg), raise by one increment instead; keep its reps rule and wording. `plainRationale` must still hide RIR.
Yellow, Red, deload, re-based results and barbell results that already increased: unchanged.

## 4. Expected numbers (JVM tests in a new `ProgressionFixTest`; CONSISTENT, range 8-12, target RIR 1.5, RIR logged 1.5, no loadable settings unless said)
| Case | Previous session | Readiness | Today (prove first) | Expected after the fix |
|---|---|---|---|---|
| A1 | 40x10, 40x10, 30x12 | Green | from 30 kg | INCREASE_LOAD **41.25 x 10** |
| A2 | 40x10, 40x9, 40x7 | Green | 41.25 x 7 | INCREASE_LOAD 41.25 x 9 |
| A3 | 40x10, 40x9, 40x7 | Yellow | 40 x 8 | INCREASE_REPS 40 x 10 |
| A4 | 110x1, 90x6, 90x6 (bench, range 6-10) | Green | 92.5 x 6 (already right) | unchanged: INCREASE_LOAD 92.5 x 6 (guards rule 2: in-range sets win over the single) |
| A5 | 110x1 only (range 6-10) | Green | 87.5 x 6 | unchanged: MAINTAIN 87.5 x 6 (re-base) |
| A6 | 40x10 x 3 sets | Green / Yellow / Red / deload | | unchanged: 41.25x10 / 40x11 / 33.75x10 / 32.5x7 |
| A7 | 40x10 (RIR 3.5), 40x10 (RIR 1.5) | Green | | lowest RIR used: no surplus bonus, 41.25 x 10 |
| A8 | 40x10, 30x12, simplified mode | Red | from 30 kg | REDUCE_LOAD from 40: 33.75 x 10 |
| B1 | 20x10 x 3 | Green | 20 x 10, "Up 2.5%" | INCREASE_REPS **20 x 11** |
| B2 | 20x12 x 3 | Green | 20 x 12 | INCREASE_LOAD **21.25 x 8** |
| B3 | 25x10 x 3 | Green | | unchanged: 26.25 x 10 |
| B4 | 10x10 x 3, RETURNING (5 %) | Green | 10 x 10 | INCREASE_REPS 10 x 11 |
| B5 | 10 kg, all sets at the top of the range, simplified (NEW) | Green | 10 kg held? | 11.25 kg (reps per the beginner rule) |
| B6 | Barbell 20 kg bar, 40x10, plates 2.5 minimum pair | Green | | unchanged (snap already moves up) |
| B7 | Pull-Up +5 kg x 6, range 5-8 | Green | 5 kg x 6 | INCREASE_REPS +5 kg x 7 |
Plus: `referenceSet` unit tests (empty, all zero weight, single set, even count median, null RIRs), one `PrescriptionCallout` test for
B1 and B2 titles, and one `ScenarioPreview` test (A1 history: the Green cell is 41.25 x 10).

## 5. Owner emulator checklist (second emulator only; emulator-5554 is read-only)
1. Routine T1 from `docs/bug-hunt-plan.md`. Log curl 20 kg x 10 for 3 sets, finish. Demo Green, start again: **20 x 11**, card says add one rep.
2. Log curl 20 x 12 for 3 sets, finish. Demo Green: **21.25 x 8**.
3. Log 40 x 10, 40 x 10, then 30 x 12, finish. Demo Green: 41.25 x 10; the Previous column still shows the three real sets.
4. Demo preview table equals the Workout screen for all four scenarios. Demo Off.
5. Then mark P01, P10, P11 in `docs/bug-hunt-plan.md` with the new expected values and results.

## 6. Report must contain
Which bugs reproduced in step 1 (test names, old outputs); files changed; the single place the reference set is applied; whether the
beginner load step could stall; any existing test that needed discussion; real test counts. Update `docs/training-principles.md`
(reference set; Green on small weights) and `docs/PROJECT_STATE.md` section 5 (Overload line).

# Spec: overshoot-hold (a too-hard reference set never earns a load increase)

Run order: **4b** (after `set-adjust`, commit e02cb29; before `weight-steps`). Owner decision 17 Nov 23:34.
`/implement-spec docs/overshoot-hold-spec.md`. Report to `docs/reports/overshoot-hold-report.md`. Schema change: **no**. No AI change.

## 0. Ground rules (CLAUDE.md applies in full)
- Smallest change; `domain/` stays pure Kotlin; nothing in `data/ai/`; the threshold lives in `AutoFitConstants`.
- Never weaken or delete existing tests; if an existing test asserts behaviour this spec changes (a Green INCREASE_LOAD from a reference
  set more than 1.0 RIR under target), STOP and list it first.
- Never a Gradle `connected*` task; install nothing on an emulator. Never change model strings; never read `local.properties`.
- Plan first. Names below come from a code read on 17 Nov (commit e02cb29).

## 1. Why
`set-adjust-report.md` (next-session paragraph): bench 87.5 x 6 at RIR 0 (target 1.5), then 82.5 x 6 twice after Apply. The reference
set is the heaviest in-range set, 87.5 x 6 RIR 0, so a Green day prescribes INCREASE_LOAD 90 x 6: the set the app itself called "harder
than planned" drives an increase. Yellow already holds when target RIR was missed (`handleYellow`); Green has a surplus BONUS for easy
sets (`RIR_SURPLUS_BONUS_PER_UNIT`) but no matching brake for hard ones.

## 2. Rule
- New constant `OVERSHOOT_HOLD_RIR_GAP = 1.0f` (KDoc: same gap as `SET_ADJUST_HARD_RIR_GAP`, so the in-session prompt and the next
  session agree; a conservative design default, not a cited value).
- In `PrescribeOverloadUseCase.compute` (`BodyweightOverload.kt`), weighted path, the ONE place `base` (the reference set) is used:
  when readiness is **GREEN**, the result is INCREASE_LOAD, the reference RIR is KNOWN (the reference set's `rirAchieved != null`;
  unknown still means "on target") and `rirAchieved < targetRir - OVERSHOOT_HOLD_RIR_GAP` (strict: a gap of exactly 1.0 does not hold),
  return MAINTAIN at the reference weight and reps, percent 0, rationale "Last time was harder than planned: same weight today."
- Order: after the weighted rule, BEFORE `greenNeverStalls` (a hold must not be turned into +1 rep) and before the barbell snap (a
  MAINTAIN snaps to the reference weight as today). Long-break still runs after it and wins (14-27 days hold, 28+ days -10 % from the
  reference).
- Untouched: Yellow, Red, deload; re-based results (their RIR is set to target); the beginner rule; the bodyweight reps path (state in
  the report that reps-only work has no overshoot brake yet); demo mode (the rule uses logged history, not readiness inputs).
- Simplified mode: an effort tap stores an estimated RIR, so the rule can fire; the rationale has no "RIR" (check the existing plain
  wording helper and add this sentence if it maps rationales).

## 3. Expected numbers (JVM tests; bench, range 6-10, target RIR 1.5, CONSISTENT)
| Case | Last session | Readiness | Expected |
|---|---|---|---|
| 1 | 87.5 x 6 RIR 0, 82.5 x 6, 82.5 x 6 | Green | MAINTAIN 87.5 x 6 (was INCREASE 90 x 6) |
| 2 | same | Yellow | MAINTAIN 87.5 x 6 (unchanged) |
| 3 | same | Red | REDUCE 75 x 6 (unchanged) |
| 4 | 87.5 x 6 RIR 0.5 (gap exactly 1.0) | Green | INCREASE 90 x 6 (unchanged) |
| 5 | 87.5 x 6 RIR blank | Green | INCREASE 90 x 6 (unchanged) |
| 6 | 20 x 10 RIR 0, range 8-12 | Green | MAINTAIN 20 x 10 (not +1 rep) |
| 7 | case 1, 30 days ago | Green | REDUCE 78.75 x 6 (long-break from 87.5) |
| 8 | case 1, barbell bar 20, plates 20/10/5/2.5 | Green | MAINTAIN 87.5 (loadable) |
| 9 | 40 x 10 RIR 4 (easy) | Green | unchanged surplus bonus |
Plus: the card title for case 1 is the existing "Same as last time" wording, the reason line shows the new sentence.

## 4. Docs
One paragraph in `docs/training-principles.md` (beside the reference-set paragraph) and the Overload line in `docs/PROJECT_STATE.md`.

## 5. Owner emulator checklist (SECOND emulator, emulator-5556, demo cleared unless stated)
1. Bench (or any weighted lift): log 87.5 x 6 at RIR 0, accept the set-adjust "lower" prompt, log the rest at 82.5. Finish.
2. Demo Green, start the same day: card says "Same as last time", reason "Last time was harder than planned", 87.5 x 6 prefilled.
3. Clear the demo afterwards. Repeat with a set at RIR 0.5 instead of 0: the next Green day increases as before.

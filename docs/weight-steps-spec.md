# Spec: weight-steps (real weight steps for dumbbells, machines and cables)

Run order: **5 of 9** (see `claude/spec-queue-2026-11-17.md`; commit the previous spec first). `/implement-spec docs/weight-steps-spec.md`. Report to `docs/reports/weight-steps-report.md`.
Schema change: **no** (values live in the existing settings store, next to the bar and plates).

## 0. Ground rules (CLAUDE.md applies in full)
- Smallest change; `domain/` stays pure Kotlin; nothing in `data/ai/` except a privacy test where named; new numbers only in `AutoFitConstants`.
- Never weaken or delete existing tests; if an existing test asserts behaviour this spec changes, STOP and list it first.
- Never a Gradle `connected*` task; install nothing on an emulator. Never change model strings; never read `local.properties`.
- Plan first: name the real classes and functions you will touch (names here come from a code read on 17 Nov and may be off).
- This spec assumes `progression-fix`, `long-break` and `set-adjust` are committed. If one is missing, skip the lines that mention it and say so in the report.
- Report: files changed, real test counts, anything not verified, choices beyond the spec.

## 1. Why
Only barbells snap to loadable weights. Everything else rounds to 1.25 kg, so the app prescribes 41.25 kg dumbbells or 61.25 kg on a
5 kg machine stack: numbers the user cannot load.

## 2. What to build
- Settings (same section as "Bar and plates"): **Dumbbell step** (1.25 default, 0.5, 1, 2, 2.5 kg) and **Machine and cable step**
  (1.25 default, 2.5, 5 kg). Defaults keep today's behaviour exactly, so existing users and tests see no change.
- Pure `weightStepFor(exercise, settings): Float` in `domain/overload/`: barbell -> unchanged loadable path; dumbbell -> dumbbell
  step; machine or cable -> machine step; anything else (kettlebell, bands, loaded bodyweight) -> `DEFAULT_WEIGHT_INCREMENT_KG`.
  Decide from `MasterExercise.equipmentType` / `requiredEquipment`; list the real values found in the plan. Custom exercises follow the same rule.
- Every rounding in the weighted and beginner paths uses that step instead of the constant: Green increase, Red and deload cuts
  (round to nearest, never above the previous weight), rep-range re-base (down), long-break cut (down), set-adjust (down / up),
  and the Green stall guard ("one step" = this step). Pass the step through `PrescribeOverloadUseCase`; the Demo preview must pass it too.
- Do not change how a dumbbell weight is interpreted (per dumbbell or total): keep what the app does today and state it in the report.

### 2b. Barbell hold never rounds up (added 17 Nov from overshoot-hold-report.md)
`toLoadableBarbellWeight` (`LoadableWeight.kt`) maps MAINTAIN / INCREASE_REPS to `nearest(last)` when the last weight is not loadable with
the user's plates. With bar 20 and plates 20/10/5/2.5, a logged 88.75 kg "hold" becomes 90 kg: an increase labelled as a hold (it can
follow an overshoot-hold or a long-break hold). Change: when no loadable weight equals the last weight, take the largest loadable weight
NOT above it (88.75 -> 85, 87.5 -> 85 as today). Tests: 88.75 -> 85, 87.5 -> 85, 90 -> 90; INCREASE_LOAD and REDUCE_LOAD unchanged.
If an existing test asserts the up-snap, STOP and list it.

## 3. Expected numbers (CONSISTENT, range 8-12, RIR on target)
| Step | Previous | Readiness | Expected |
|---|---|---|---|
| dumbbell 2 | 3 x 40 x 10 | Green | 42 x 10 (41.0 rounds to 42) |
| dumbbell 2 | 3 x 20 x 10 | Green | stall guard: 20 x 11 |
| dumbbell 2 | 3 x 20 x 12 | Green | 22 x 8 |
| dumbbell 2 | 3 x 40 x 10 | Red / deload | 34 x 10 / 32 x 7 |
| machine 5 | 3 x 60 x 10 | Green | stall guard: 60 x 11 |
| machine 5 | 3 x 60 x 12 | Green | 65 x 8 |
| machine 5 | 3 x 60 x 10 | Red | 50 x 10 (51 rounds to 50) |
| defaults | any | any | identical to before this spec (regression test over the existing cases) |

## 4. Owner emulator checklist (second emulator)
1. Settings: both pickers show; defaults 1.25. Set dumbbell 2 kg, machine 5 kg.
2. Curl history 3 x 20 x 12, Demo Green -> 22 x 8. A machine exercise at 60 x 12 -> 65 x 8.
3. Bench (barbell) prescriptions are unchanged. Demo preview equals the Workout screen.

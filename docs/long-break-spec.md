# Spec: long-break (ease back in after time away from an exercise)

Run order: **3 of 9** (see `claude/spec-queue-2026-11-17.md`; commit the previous spec first). `/implement-spec docs/long-break-spec.md`. Report to `docs/reports/long-break-report.md`.
Schema change: **no** (a new read-only DAO query is allowed). No AI change.

## 0. Ground rules (CLAUDE.md applies in full)
- Smallest change; `domain/` stays pure Kotlin; nothing in `data/ai/`; all new numbers in `AutoFitConstants` (names given below).
- Never weaken or delete existing tests; if an existing test asserts behaviour this spec changes, STOP and list it first.
- Never a Gradle `connected*` task; install nothing on an emulator. Never change model strings; never read `local.properties`.
- Plan first: name the real classes and functions you will touch (the names below come from a code read on 17 Nov and may be off).

## 1. Why
After weeks away the app still prescribes last time's weight plus an increase. Today's only reaction is an insight on the Today
screen (`INSIGHT_GAP_DAYS`). Strength is roughly kept for two to three weeks and falls after that, so the first session back
should not go up, and after a month it should come down.

## 2. Rule (pure, in `domain/overload/`; applied inside `PrescribeOverloadUseCase`)
New optional parameter `daysSinceLast: Int? = null` = whole days between today and the previous COMPLETED session that contained
this exercise (device time zone). Null = rule off (first time, unknown).
Constants: `LAYOFF_HOLD_DAYS = 14`, `LAYOFF_REDUCE_DAYS = 28`, `LAYOFF_REDUCTION_PERCENT = -10.0f`.
| Days | Green / Yellow | Red / deload |
|---|---|---|
| under 14 | unchanged | unchanged |
| 14 to 27 | **hold**: `MAINTAIN` at the reference weight and reps (no load increase, no +1 rep). Rationale: "Back after N days: same as last time today." | unchanged |
| 28 or more | `REDUCE_LOAD` by 10 % from the reference (or re-based) weight, same reps. Rationale: "Back after N days: load reduced 10% to ease back in." | unchanged (the Red cut is already larger; never stack the two) |
- Order: reference set -> rep-range re-base -> readiness rule -> long-break rule -> rounding / barbell snap (reductions snap down).
- A re-based Green / Yellow result is already a hold: at 14-27 days keep it, at 28+ take 10 % off the re-based weight.
- Bodyweight reps path (no added kg): 14 days or more -> hold the last reps (`MAINTAIN`), never a reduction.
- Simplified mode (beginner rule): same table; wording without "RIR". Cardio: unchanged.
- The readiness level, the saved readiness row and the Red streak are **not** changed by this rule.
- **Demo mode:** while a Demo scenario is active, pass `daysSinceLast = null` in the Workout screen and the scenario preview, so
  the demo shows the readiness rules alone. Say so in the report and in `docs/PROJECT_STATE.md` section 7b.
- Data: get the date from the previous session of THAT exercise (the session `getPreviousSessionSets` already selects). Prefer
  returning it with those sets or one new DAO query; no schema change. Edit mode (`EditWorkoutViewModel`) is not affected.

## 3. Expected numbers (JVM tests; CONSISTENT, curl 3 x 40 kg x 10, range 8-12, RIR on target)
| Days | Green | Yellow | Red | Deload |
|---|---|---|---|---|
| 13 | 41.25 x 10 | 40 x 11 | 33.75 x 10 | 32.5 x 7 |
| 14 | MAINTAIN 40 x 10 | MAINTAIN 40 x 10 | 33.75 x 10 | 32.5 x 7 |
| 27 | MAINTAIN 40 x 10 | MAINTAIN 40 x 10 | 33.75 x 10 | 32.5 x 7 |
| 28 | REDUCE_LOAD 36.25 x 10 (36.0 rounds to 36.25; if the reduction path rounds down, 35 is acceptable: report which) | same | 33.75 x 10 | 32.5 x 7 |
| null | 41.25 x 10 | 40 x 11 | 33.75 x 10 | 32.5 x 7 |
Plus: bench 110 x 1 in 6-10 at 30 days Green -> 10 % off 88 = 79.2 -> report the rounded value; pull-up 3 x 6 no load at 20 days
Green -> MAINTAIN 6 reps; simplified wording test; demo scenario active -> rule skipped; callout titles ("Same as last time",
"Down 10% from 40 kg").

## 4. Owner emulator checklist (second emulator only)
1. Finish a T1 workout (curl 40 x 10). Move the emulator date forward 15 days: Demo Off, start T1 -> curl 40 x 10, card "Back after 15 days".
2. Date forward to 30 days after the workout -> about 36.25 x 10, "load reduced 10%".
3. Demo Green on -> 41.25 x 10 (rule skipped in demo). Demo Off. Restore the emulator clock (Settings -> automatic time).

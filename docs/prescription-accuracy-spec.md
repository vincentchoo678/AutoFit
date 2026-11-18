# Spec: prescription-accuracy (record what was prescribed, measure it, calibrate)

Run order: **7 of 9** (see `claude/spec-queue-2026-11-17.md`; commit the previous spec first). `/implement-spec docs/prescription-accuracy-spec.md`. Report to `docs/reports/prescription-accuracy-report.md`.
Schema change: **yes** (next Room version; two nullable columns; migration + `MigrationTest`; never destructive).

## 0. Ground rules (CLAUDE.md applies in full)
- Smallest change; `domain/` stays pure Kotlin; nothing in `data/ai/` except a privacy test where named; new numbers only in `AutoFitConstants`.
- Never weaken or delete existing tests; if an existing test asserts behaviour this spec changes, STOP and list it first.
- Never a Gradle `connected*` task; install nothing on an emulator. Never change model strings; never read `local.properties`.
- Plan first: name the real classes and functions you will touch (names here come from a code read on 17 Nov and may be off).
- This spec assumes `progression-fix`, `long-break` and `set-adjust` are committed. If one is missing, skip the lines that mention it and say so in the report.
- Report: files changed, real test counts, anything not verified, choices beyond the spec.

## 1. Why
The app never checks whether its own prescriptions were right. Storing the prescription next to the logged set gives (a) a
measured accuracy figure for the report and (b) a way for the maths to adapt to the user.

## 2. Part 1: record
- `exercise_performances`: nullable `prescribedWeightKg REAL`, `prescribedReps INTEGER`. Written when a working set is saved:
  the values the app prefilled for that set at the start of the workout (before any user edit and before any set-adjust change).
  Null for first-time exercises, bodyweight-reps sets without load keep weight null and store reps only, imported sets, cardio,
  warm-ups, sets added in edit mode. Editing a finished workout never changes these columns.

## 3. Part 2: measure (pure, `domain/history/` or `domain/overload/`)
`setOutcome(prescribedKg, prescribedReps, targetRir, loggedKg, loggedReps, loggedRir): SetOutcome?` (null when nothing was prescribed):
- **MISS**: logged weight below prescribed, OR reps below prescribed, OR RIR known and below `targetRir - 1.0`.
- **EASY**: not a miss, RIR known and at least `targetRir + 2.0`.
- **HIT**: everything else.
`accuracySummary(sets, days)`: counts and percentages over the last `ACCURACY_WINDOW_DAYS = 30`.
UI: one card on the progress / History overview: "Prescription accuracy (30 days): 82% on target, 11% too easy, 7% too hard",
hidden until at least `ACCURACY_MIN_SETS = 20` scored sets. Per-exercise line on the exercise progress screen.
Debug only: "Export prescription accuracy" CSV next to the existing AI usage export (date, exercise id, prescribed, logged, outcome;
no names of custom exercises), for the report's evaluation chapter.

## 4. Part 3: calibrate (pure `calibrationFor(lastTwoSessionsOutcomes): Calibration`, applied on GREEN only)
- **PUSH**: in each of the last 2 sessions of this exercise every scored set was EASY -> Green percent +
  `CALIBRATION_PUSH_BONUS_PERCENT = 1.0`, still capped by `OVERLOAD_PERCENT_MAX` and the tier cap.
  Rationale adds: "Recent sets were easy, so a slightly bigger step."
- **EASE**: in each of the last 2 sessions at least half the scored sets were MISS -> Green becomes `MAINTAIN` at the reference
  weight and reps. Rationale: "Recent targets were missed, so the weight is held today."
- **NORMAL** otherwise, and whenever fewer than 2 scored sessions exist. Yellow, Red, deload, re-based and long-break results are
  never changed. Order: after the readiness rule, before the long-break rule and rounding. The Demo preview uses the same input.
- Nothing from this feature enters an AI payload.

## 4b. Fit with specs committed since 17 Nov (added 18 Nov; all are in git log)
- **Room version:** check-in made it v14, so this is **v15** (`MIGRATION_14_15`); bump the two version assertions in androidTest
  `MigrationTest` (pre-approved, version numbers only) and add `migrate14To15`.
- **What "prescribed" means:** the kg/reps the app put in the row when the exercise was built (`buildInitialRows`), stored per row in
  memory at that moment. A grey ghost from `set-weight-fill` is NOT a prescription (the row's own prescribed kg stays as built; if the
  row was built blank, prescribed weight is null). A `set-adjust` Apply does not change it. Resume must keep it (it is rebuilt from the
  same prescription on resume; say in the report if a resumed session can lose it).
- **overshoot-hold (d071836):** runs first. If it already returned MAINTAIN, calibration does nothing (no PUSH on a hold; the EASE
  sentence is not added on top). EASE uses the same MAINTAIN shape and runs BEFORE `greenNeverStalls`, like overshoot-hold, so a hold
  is never turned into +1 rep. PUSH runs before rounding and before `greenNeverStalls`.
- **weight-steps (cc801f0):** MISS "weight lower by one step" uses the exercise's step (`weightStepFor`), not a fixed 1.25.
- **check-in:** no interaction (calibration is Green only; a Run down day is Red).
- **Real data:** the 462 imported Strong workouts have no prescriptions, so the card stays hidden on Pixel_8 until 20 new scored sets.
  State this in the report; it is correct behaviour.
- **Owner test order** (replaces "second emulator" below): build only. Owner runs the instrumented suite on AutoFit_Fresh with the
  find-by-name block, then the checklist there, then backs up Pixel_8's database and `install -r` there (see the queue doc).

## 5. Tests
Outcome table (each boundary: RIR gap exactly -1.0 is HIT, exactly +2.0 is EASY, weight lower by one step is MISS, unknown RIR);
summary maths and the 20-set threshold; calibration PUSH / EASE / NORMAL incl. the cap (CONSISTENT 2.5 + 1.0 = 3.5; with a 1.5
surplus bonus it stops at the cap); regression: with no prescribed data every existing prescription is unchanged; migration test;
DAO test that edit mode keeps the columns.

## 6. Owner emulator checklist (second emulator)
1. Log three workouts following the prescriptions; the accuracy card appears after 20 scored sets and the numbers match a hand count.
2. Two sessions with every curl set at RIR 4 -> next Green step is bigger and the card text says why.
3. Two sessions missing reps on bench -> next Green holds the weight.
4. Settings -> Debug -> Export prescription accuracy: the CSV opens and matches History.
5. `adb install -r` over the old build: data intact.

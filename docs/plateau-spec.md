# Spec: plateau (notice when an exercise has stopped progressing)

Run order: **8 of 9** (see `claude/spec-queue-2026-11-17.md`; commit the previous spec first). `/implement-spec docs/plateau-spec.md`. Report to `docs/reports/plateau-report.md`.
Schema change: **no** (the dismissal is kept in the settings store). No AI change (the existing swap is reused).

## 0. Ground rules (CLAUDE.md applies in full)
- Smallest change; `domain/` stays pure Kotlin; nothing in `data/ai/` except a privacy test where named; new numbers only in `AutoFitConstants`.
- Never weaken or delete existing tests; if an existing test asserts behaviour this spec changes, STOP and list it first.
- Never a Gradle `connected*` task; install nothing on an emulator. Never change model strings; never read `local.properties`.
- Plan first: name the real classes and functions you will touch (names here come from a code read on 17 Nov and may be off).
- This spec assumes `progression-fix`, `long-break` and `set-adjust` are committed. If one is missing, skip the lines that mention it and say so in the report.
- Report: files changed, real test counts, anything not verified, choices beyond the spec.

## 1. Why
The app reacts to fatigue but not to a lack of progress. An exercise can sit at the same estimated 1RM for weeks and nothing is said.

## 2. Domain (pure `detectPlateau(sessionScores: List<Double>): Plateau?`, oldest to newest)
- Score per completed session of the exercise = the best `setScore` of that session (existing `HistoryMath`: e1RM, or reps for
  unloaded bodyweight). Sessions without a score are skipped. Cardio never.
- Constants: `PLATEAU_SESSIONS = 4`, `PLATEAU_MIN_HISTORY = 6`, `PLATEAU_MIN_GAIN_PERCENT = 1.0f`.
- Plateau when there are at least 6 scored sessions and the best score of the last 4 is less than 1 % above the best score of
  all earlier sessions in the last `PLATEAU_LOOKBACK_DAYS = 120`. Returns the number of flat sessions and both scores.
- Not a plateau when the last session was more than `LAYOFF_HOLD_DAYS` ago (a break, not a stall) if that constant exists.

## 3. UI
- Workout screen: a neutral line under the prescription card: "No progress on this exercise in 4 sessions." with
  **Swap exercise** (opens the existing swap sheet) and **Not now**. "Not now" hides it for that exercise for
  `PLATEAU_SNOOZE_DAYS = 28` (settings store, keyed by exercise id).
- Today insights: at most one line, "Bench Press has stalled for 4 sessions" (use the existing insight list and its ordering rules).
- The prescription itself is not changed. Simplified mode: same wording (no RIR involved). Demo mode: unchanged behaviour.

## 3b. Fit with specs committed since 17 Nov (added 18 Nov; all are in git log, up to d7cf3bd)
- `LAYOFF_HOLD_DAYS` exists (long-break, 14 days): use it for the "break, not a stall" rule.
- Screen space: the area under the prescription card can already hold the set-adjust prompt. Show the plateau line only until the
  first working set of that exercise is ticked (it is a before-you-start decision); never show it together with a set-adjust prompt.
- No change to prescriptions, calibration (prescription-accuracy) or overshoot-hold: the plateau is a note only.
- Red/deload sessions are NOT excluded from the window (best-of-4 already tolerates one low session). State this limitation in the
  report with one example; do not add readiness joins.
- Real data (Pixel_8): imported sessions count. Report how many exercises would show the note on a history like the owner's if any
  are inside the 120-day window (probe test with synthetic dates is enough; never read the real database).
- Owner test: AutoFit_Fresh only (find it by name); no Room change, so no Pixel_8 backup step. Commit as usual.

## 4. Tests
Rising scores -> null; flat 4 after 2 rising -> plateau; a 1.0 % gain exactly -> not a plateau; 5 sessions only -> null; bodyweight
reps; gaps in scores; snooze logic (hidden for 28 days, back after); insight ordering test extended.

## 5. Owner emulator checklist (AutoFit_Fresh)
1. Log six bench sessions (move the clock a day each): two sessions rising to a weight, then four more at that same weight -> the line appears on the seventh start.
2. "Swap exercise" opens the swap sheet. "Not now" hides it; it stays hidden next session.
3. Today shows the stalled insight once.

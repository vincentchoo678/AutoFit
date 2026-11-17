# Spec: check-in (one tap before the workout as a readiness signal)

Run order: **6 of 9** (see `claude/spec-queue-2026-11-17.md`; commit the previous spec first). `/implement-spec docs/check-in-spec.md`. Report to `docs/reports/check-in-report.md`.
Schema change: **yes** (next Room version; one nullable column; migration + `MigrationTest`; never destructive).

## 0. Ground rules (CLAUDE.md applies in full)
- Smallest change; `domain/` stays pure Kotlin; nothing in `data/ai/` except a privacy test where named; new numbers only in `AutoFitConstants`.
- Never weaken or delete existing tests; if an existing test asserts behaviour this spec changes, STOP and list it first.
- Never a Gradle `connected*` task; install nothing on an emulator. Never change model strings; never read `local.properties`.
- Plan first: name the real classes and functions you will touch (names here come from a code read on 17 Nov and may be off).
- This spec assumes `progression-fix`, `long-break` and `set-adjust` are committed. If one is missing, skip the lines that mention it and say so in the report.
- Report: files changed, real test counts, anything not verified, choices beyond the spec.

## 1. Why
Without a wearable, readiness rests on how hard the LAST session felt, which can be days old. A one-tap answer on the day gives
every user a signal about today.

## 2. What to build
- Domain: `enum class CheckIn { FRESH, TIRED, RUN_DOWN }` shown as "Fresh" / "A bit tired" / "Run down". It maps to the same three
  scores the other signals use (Green / Yellow / Red) and joins the existing fusion in `EvaluateReadinessUseCase`
  (`maxOf`: worst signal wins). Null (skipped) = no signal, exactly today's behaviour.
- A check-in counts as real data (`hasData = true`), so a beginner without a wearable is no longer in the "no data" state.
  A Red caused by the check-in feeds the Red streak and deload like any other Red.
- Storage: nullable `checkIn TEXT` on `readiness_history` (one row per day already). Saved with the day's assessment; shown in
  the reasons ("You said: run down") and in the readiness-history list if that screen exists.
- UI: when the user starts a workout and has no check-in today, a small bottom sheet "How do you feel today?" with the three
  options and **Skip**. One tap, then the workout opens with prescriptions already computed from it. The Readiness screen shows
  today's answer and lets the user change it until today's workout is finished. Never asked twice a day; never asked when resuming.
- Demo mode: while a scenario is active, no sheet and the check-in is ignored. Edit mode: untouched.
- Privacy: the check-in is health data. It must never enter any AI payload (add it to the payload privacy test).
- Wording works in simplified mode as is (no "RIR").

## 3. Tests
Fusion table: check-in x {no other signal, RHR Green, RHR Red, effort Yellow} -> worst wins; skipped = old result for every existing
case (regression); streak: Run down twice in a row -> deload; migration test; payload test; ViewModel: sheet shows once per day,
not on resume, not in Demo mode.

## 4. Owner emulator checklist (second emulator)
1. Start a workout: the sheet appears. "Run down" -> weights are the Red values; Readiness shows the reason.
2. Discard, change the answer to "Fresh" on Readiness, start again -> normal Green values; no second sheet.
3. Next day (move the clock): the sheet appears again. Skip -> behaves as before this spec.
4. On emulator-5556 FIRST (with a few finished workouts on it): install over the previous build with `adb install -r`: existing data intact (migration).
5. emulator-5554 (real data) only after step 4 passes AND `MigrationTest` passes. Back up first (owner, PowerShell; the redirect runs on the
   device, so the file is not corrupted by PowerShell):
   `adb -s emulator-5554 shell "run-as com.autofit cat databases/autofit.db > /sdcard/Download/autofit-backup.db"`
   (repeat for `autofit.db-wal` and `autofit.db-shm` if they exist), then `adb -s emulator-5554 pull /sdcard/Download/autofit-backup.db docs/private/`.
   Then `adb -s emulator-5554 install -r` the debug APK and check History still shows 462+ workouts. Never uninstall or `pm clear`.

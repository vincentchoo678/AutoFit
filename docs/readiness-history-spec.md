# Spec: readiness-history (show the saved readiness results)

Run order: **2 of 9** (see `claude/spec-queue-2026-11-17.md`; commit the previous spec first). `/implement-spec docs/readiness-history-spec.md`.
Report to `docs/reports/readiness-history-report.md`. Schema change: **no**. Read-only feature: no maths changes.

## 0. Ground rules (CLAUDE.md applies in full)
- Smallest change; `domain/` stays pure Kotlin; nothing in `data/ai/`; all new numbers in `AutoFitConstants` (names given below).
- Never weaken or delete existing tests; if an existing test asserts behaviour this spec changes, STOP and list it first.
- Never a Gradle `connected*` task; install nothing on an emulator. Never change model strings; never read `local.properties`.
- Plan first: name the real classes and functions you will touch (the names below come from a code read on 17 Nov and may be off).

## 1. Why
`readiness_history` stores one row per training day and `ReadinessRepository.observeRecentHistory(limit)` exists, but no screen
reads it. The autoregulation is invisible outside Demo mode.

## 2. What to build
A "Recent readiness" section at the bottom of the Readiness screen (`presentation/readiness/`), fed by
`observeRecentHistory(AutoFitConstants.READINESS_HISTORY_ROWS)` (new constant, value `14`).
- Pure presenter (testable, in `ReadinessPresentation.kt` or next to it): `DailyReadinessRecord -> ReadinessHistoryRow(dateLabel,
  level, isDeload, reason, effect)`.
- `dateLabel`: "Today", "Yesterday", otherwise e.g. "Mon 3 Nov" (device locale, existing date helpers).
- `level`: the readiness colour token and the word Fresh / Moderate / Fatigued exactly as the screen already names them.
  `isDeload` = `consecutiveRedFlags >= CONSECUTIVE_RED_FLAGS_FOR_DELOAD` -> a small "Deload" tag.
- `reason`: reuse the existing reason builder (`reasonsFor` or its presentation equivalent) so wording matches "Based on";
  first reason only. Simplified mode: never the letters "RIR" (reuse `plainRationale` or the existing plain wording).
- `effect` (what the rule did that day, text built from the constants, not hard-coded numbers):
  Green "Loads went up" / Yellow "Loads held, one more rep where possible" / Red "Loads cut 15%" /
  Deload "Deload: loads cut 20%, fewer reps".
- Empty state: "Your readiness results will appear here after your first workout."
- Layout: one compact row per day (colour dot, date, level, tag; reason and effect on a second line). No chart. Works at font scale
  1.3 and in both themes; each row has one merged TalkBack description ("Mon 3 Nov, Fatigued, deload. ...").
- Demo mode: demo values are never saved, so they never appear here. Do not add them.

## 3. Tests
Presenter: one test per level, deload tag at streak 2, RHR missing (fallback row), simplified wording has no "RIR", date labels for
today / yesterday / older, empty list. One Compose UI smoke test only if the Readiness screen already has one to extend.

## 4. Owner emulator checklist (emulator-5554, navigate and read only)
1. Readiness -> scroll down: up to 14 rows, newest first, colours match the level, dates correct.
2. A day you know was Red shows "Loads cut 15%"; two Reds in a row show the Deload tag on the second.
3. Demo Green on, open Readiness, Demo Off: no new row appeared.
4. Second emulator, fresh install: the empty-state sentence shows.

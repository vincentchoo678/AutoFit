# Spec: auto-readiness (automatic fatigue assessment, no manual evaluate)

Save as `docs/auto-readiness-spec.md`. Run with `/implement-spec docs/auto-readiness-spec.md`.
Report to `docs/reports/auto-readiness-report.md`. Run order: BEFORE `navigation-history` (that spec and `dashboard-measurements` assume this flow).

## 0. Ground rules (repeat of CLAUDE.md, all apply)
- Follow `CLAUDE.md`. Do NOT change model strings in `ClaudeAiClient.kt`. Do NOT read `local.properties`.
- `domain/` pure Kotlin; new numbers in `AutoFitConstants.kt`. Readiness stays 100% LOCAL; nothing here touches the AI.
- **Thresholds and fusion do not change:** RHR <=3/<=7/>7 %, RIR delta >=0/>=-1/<-1, worst signal wins, Red -15 %, 2+ reds = deload. Reuse `classifyRirDelta`, `classifyRhrDeviation` and the existing fusion in `EvaluateReadinessUseCase`; do not copy them.
- Health Connect stays optional and lazy: automatic assessment only READS if permission is already granted; the permission is still requested only on a user tap. Any failure = no RHR signal, never a crash.
- No schema change expected (version 5). If storing an assessment needs a column that does not exist, STOP and ask.
- Existing tests: do not weaken or delete. Tests that only exercised the removed manual-input UI may be adapted ONLY if their domain assertion is kept; list each one in the report.
- Plan first: show (a) the current `EvaluateReadinessUseCase` signature and inputs, (b) the `readiness_history` columns, (c) where the summary's "session effort" is computed, (d) every place that saves a readiness evaluation today, (e) how the workout gets today's readiness.

## 1. The new flow (what the user experiences)
1. The user finishes a workout. Every set already carries achieved RIR and target RIR, so the session's **RIR delta** is known. Nothing to type.
2. Next time the app needs readiness (opening the app, starting a workout), it **assesses automatically**: today's resting HR vs the 7-day baseline (if Health Connect is granted) + the RIR delta of the last completed session.
3. The flag (Green/Yellow/Red) and the prescription appear straight away. The Readiness screen becomes a read-only "why" page.
4. When the workout is finished, the assessment that was used for it is saved. That saved history drives the red streak and deload.

## 2. Domain changes (pure, tested)
### 2.1 Session RIR delta: one formula
`sessionRirDelta(sets): Double?` = mean over sets that have BOTH achieved RIR and target RIR of (achieved - target). No such sets -> null. The workout summary's "session effort" must use this same function (replace any separate calculation; the summary text must not change).

### 2.2 Inputs gathered automatically
`AssessReadinessUseCase` (new orchestrator; the existing `EvaluateReadinessUseCase` stays the pure fusion it is):
- RHR signal: from the existing `getRhrSnapshot()` only when HC is available and granted; else absent.
- RIR signal: `sessionRirDelta` of the most recent completed workout, **only if it finished within `RIR_SIGNAL_MAX_AGE_DAYS` (7)**; older -> absent (an effort two weeks ago says little about today). Use the existing recent-workouts read path; do not add a new one.
- Fusion with optional signals: both -> worst wins (existing); one -> that one (RHR-only is new: allow it); **none -> YELLOW** with reason "Not enough data yet" (CLAUDE.md rule 6 still holds: no evidence never means Green).
- Returns an `Assessment(level, rhrDeviationPct?, baselineBpm?, rirDelta?, lastSessionDate?, consecutiveReds, isDeload, reasons)`. `consecutiveReds` = trailing Red count in saved history + (1 if this assessment is Red). `isDeload = consecutiveReds >= 2` (existing rule).

### 2.3 When assessments are saved (important for the streak)
- Assessing is free and can run many times; it is NOT saved when computed.
- It is saved **once per finished workout**, at finish, with the values that were used for that workout (one `readiness_history` row per workout). A discarded workout saves nothing.
- Therefore `consecutiveRedFlags` = consecutive red **sessions**. This keeps the documented rule ("counts consecutive evaluations, not days") true and makes it meaningful: rest days and app openings no longer add to the red streak. Comment this at the save point.
- Remove the save from the old Evaluate button path (the button is removed, section 3).

## 3. Presentation
### 3.1 Readiness screen -> read-only detail
- Keep: header, Health Connect connect card (lazy permission on tap, Skip for now), state card, stats row, prescription card, deload volume card, HC status line, debug test-data card.
- **Remove:** the Session RIR steppers, "Evaluate readiness" and "Re-evaluate". The screen assesses on open (and again after the HC permission result or a debug seed).
- Add a **"Based on"** section (`AppCard`, rows with a dot):
  - "Resting heart rate: +1.7% vs your 7-day average (60 bpm)" or "Resting heart rate: not connected" / "no reading today".
  - "Last session effort: RIR +0.5 vs target (Mon, Push A)" or "No session in the last 7 days".
  - If none: "Not enough data yet, so loads are held (Yellow). Finish a workout or connect Health Connect."
- Bottom: `PrimaryButton` "Choose today's workout" (existing destination), "Start deload session" when deload.
### 3.2 Workout
- On start, run `AssessReadinessUseCase` (fresh HC read) and use its level and streak for every prescription, exactly where today's readiness is used now. The readiness line shows the result ("Green, increase load"); no more "Not evaluated" text.
- Rotation / recomposition must not re-assess (ViewModel-owned, once per session start).
### 3.3 Finish / summary
- On finish, save the assessment (2.3) together with the workout (same flow, after the sets are saved).
- Summary caption under the stats: "This session's effort (RIR <+x.x> vs target) feeds your next readiness check." (keeps the existing effort wording logic).
### 3.4 Wherever a readiness entry point says "Evaluate" / "Check readiness"
Rename to "Readiness" / show the current automatic flag instead (e.g. the routine home or any banner). No screen may ask the user to evaluate.

## 4. Tests (JVM, fake repositories)
1. `sessionRirDelta`: mixed sets, sets missing target excluded, none -> null; the summary effort uses it (one test through the summary builder).
2. Both signals -> worst wins (Green RHR + Red RIR = Red).
3. RHR only (no recent workout) -> RHR classification.
4. RIR only (HC not granted) -> RIR classification; HC failure -> same as not granted.
5. Last workout 8 days old -> RIR absent.
6. No signals -> YELLOW, reason "not enough data".
7. Streak: saved [Red] + current Red -> consecutiveReds 2, isDeload; saved [Red, Green] + current Red -> 1.
8. Assessing does not save (fake repo save count 0); finishing a workout saves exactly one row; discarding saves none.
9. Opening Readiness three times on a red day does not create a deload (no saves).

## 5. Verification and report
Build + unit tests, real results, test counts before/after, do not commit. Report: the plan answers (a)-(e), files, removed UI, adapted tests (if any) and why, behaviour changes to document.

## 6. Owner emulator checklist (do not uninstall)
1. Open Readiness: no steppers, no Evaluate; flag shown at once with a "Based on" list.
2. Debug card Green/Yellow/Red -> the screen updates by itself.
3. Finish a workout with RIR below target (e.g. target 2, log 0) -> reopen Readiness: "Last session effort: RIR -2.0", Red.
4. Open and close Readiness several times on that Red day, then start a workout: NOT a deload (only one red session so far). Finish it; the next session is a deload.
5. Revoke HC permission -> RIR-only "Based on" line, no crash. Clear seeded data and wait 8+ days (or test with a fake in unit tests only) -> Yellow "Not enough data".
6. Discard a workout -> no change to the streak.

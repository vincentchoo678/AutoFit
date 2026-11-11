# Spec: beginner-effort (no RIR for beginners: rep-completion progression and a one-tap effort check)

Save as `docs/beginner-effort-spec.md`. Run with `/implement-spec docs/beginner-effort-spec.md`.
Report to `docs/reports/beginner-effort-report.md`. Run order: after profile-v2 (needs the four experience levels).
Owner decision (11 Nov): for beginners the app focuses on making training as easy as possible to adhere to, so it does not ask for RIR. See `docs/training-principles.md` 0a and CLAUDE.md section 4 (both updated).

## 0. Ground rules (repeat of CLAUDE.md, all apply)
- Follow `CLAUDE.md`. Do NOT change model strings in `ClaudeAiClient.kt`. Do NOT read `local.properties`.
- All maths LOCAL in `domain/`, numbers in `AutoFitConstants.kt`. No AI change in this spec.
- **The progression for RETURNING / CONSISTENT users must not change**: existing overload, bodyweight and readiness tests pass unchanged.
- **Schema change to the NEXT version** (one column, section 3). Explicit migration; add to `MigrationTest`.
- Never weaken or delete existing tests.
- Plan first: where RIR is shown and entered (workout rows, editor, routine preview, summary, history, readiness "Based on"), how `PrescribeOverloadUseCase` routes, and how `sessionRirDelta` treats null RIR.

## 1. Who counts as a beginner
`isSimplifiedMode(profile, settings)` = experience level in `SIMPLIFIED_LEVELS` (`NEW`, `SOME`) AND the Settings switch "Show RIR (advanced)" is off. RETURNING / CONSISTENT always see RIR. Any user can turn "Show RIR (advanced)" on (Settings > Workout, caption "Reps in reserve: how many more reps you could have done").

## 2. What a beginner sees
- Workout: no RIR column and no "at RIR n" in captions; the target line reads "3 sets of 10-12 reps". Rows: Set | Previous | kg | Reps | tick.
- After the LAST working set of an exercise is ticked, an inline one-tap row appears under it: "How did that feel?" **Easy** / **Good** / **Hard** (optional; it disappears after a tap or when the next exercise starts; can be changed until Finish).
- Editor, routine preview, history and summary: RIR hidden; the summary's effort caption becomes "You rated 4 of 6 exercises (mostly Good)" or is hidden when nothing was rated.
- Readiness "Based on": "Last session effort: mostly Good" instead of an RIR number.
- Plain wording everywhere (no "RIR" text in simplified mode; a test greps the simplified-mode strings).

## 3. How the effort tap is stored
- Tap -> estimated RIR written to every working set of that exercise in that session: Easy = `EFFORT_EASY_RIR` (3), Good = `EFFORT_GOOD_RIR` (2), Hard = `EFFORT_HARD_RIR` (0). No tap -> RIR null.
- New column `exercise_performances.rirSource TEXT` (nullable): `LOGGED` (typed RIR), `EFFORT_TAP`, `IMPORTED_RPE` (strong-import; update that mapper), null = unknown. Exhaustive mappers. Lets the report and the tests tell measured from estimated effort.
- Target RIR for beginner routines: kept internally (the routine still stores it, default `BEGINNER_TARGET_RIR` 2 when missing) so readiness and adherence keep working; just not shown.
- Readiness: `sessionRirDelta` uses estimated RIR like logged RIR (same thresholds); with no taps the RIR signal is simply absent (RHR-only, or Yellow "not enough data" as today).

## 4. Beginner progression: rep completion (pure `prescribeBeginner`)
Used for weighted exercises when `isSimplifiedMode` is true (bodyweight rep-based and cardio keep their own rules; loadable-weights still runs after it for barbells).
Inputs: last session's working sets for the exercise, rep range [low, high], readiness assessment (level + whether it came from real signals or "no data"), last effort tap.
| Situation | Next session |
|---|---|
| Red / deload | Existing reduction and deload rules (unchanged, safety first). |
| Yellow from a REAL signal (RHR or effort) | Hold weight and reps. |
| Green, or Yellow only because there is no data | **All** sets reached `high` reps and the effort was not Hard -> +`BEGINNER_LOAD_STEP_PCT` (5 %, the beginner rate), reps reset to `low`. All sets reached at least `low` -> same weight, target +1 rep (capped at `high`). Otherwise -> hold. |
| Effort Hard | Never increase load this time (hold, or +1 rep if all sets reached `low`). |
| No history | First-time behaviour (unchanged). |
Comment WHY at the function: beginners progress by completing reps, which needs no self-rating skill; the "no data" Yellow must not freeze progress forever for users without a wearable.

## 5. Tests (JVM)
- `isSimplifiedMode`: each level; the Settings override.
- `prescribeBeginner`: every row of the table, including Yellow-real vs Yellow-no-data, Hard blocking an increase, cap at `high`, Red/deload unchanged.
- Effort tap -> estimated RIR on all working sets of that exercise; changing the tap overwrites; no tap -> null; `rirSource` set.
- RETURNING/CONSISTENT regression: identical results to before.
- Simplified-mode strings contain no "RIR".
- Migration (instrumented) and the full chain.

## 6. Verification and report
Build, unit and instrumented tests, real counts, do not commit.

## 7. Owner emulator checklist (do NOT uninstall)
1. Profile NEW: workout has no RIR column; after the last set of an exercise the Easy/Good/Hard row appears.
2. Log all sets at the top of the range, tap Good, finish; next session (no Health Connect data) -> weight up 5 % (barbell: loadable), reps back to the bottom.
3. Miss reps on one set -> next session same weight, same or +1 rep; tap Hard -> no weight increase.
4. Switch to CONSISTENT: RIR column back, behaviour as before. Settings "Show RIR (advanced)" on a NEW profile -> RIR visible.

# auto-readiness report

Status: implemented, not committed, not run on a device or emulator.

## Verification (real output)
- `.\gradlew.bat assembleDebug --console=plain` -> `BUILD SUCCESSFUL`.
- `.\gradlew.bat testDebugUnitTest --console=plain` -> `BUILD SUCCESSFUL`.
- Tests, counted from `app/build/test-results/testDebugUnitTest/*.xml`: **268 run, 0 failures, 0 errors**.
  - Before: 250. After: 268.
  - New: 16 in `AssessReadinessUseCaseTest`, 2 in `ReadinessPresentationTest`.
- Schema unchanged (database version 5). No new dependency. `ClaudeAiClient.kt` and `local.properties` untouched.
- `EvaluateReadinessUseCase`, `classifyRirDelta`, `classifyRhrDeviation` and all thresholds are unchanged and not copied; `EvaluateReadinessUseCaseTest` passes unchanged.

## Plan answers (a)-(e)
- **(a) `EvaluateReadinessUseCase`:** `invoke(ReadinessInput(sevenDayRhrBaseline: List<Int>, todayRhr: Int?, targetRir: Float, actualRir: Float)) -> ReadinessAssessment(level, rhrDeviationPercent?, rirDelta, usedFallback, reasoning)`. RIR is mandatory there, so the new orchestrator reuses it by neutralising a missing signal instead of re-implementing the fusion: RHR-only passes RIR delta 0 (scores GREEN, so RHR decides); RIR-only passes an empty baseline (the evaluator's own RIR-only path).
- **(b) `readiness_history` columns:** `id`, `dateEpochDay` (unique index), `todayRhr?`, `sevenDayRhrBaselineAvg?`, `targetRir`, `actualRir`, `evaluatedFlag`, `usedFallback`, `consecutiveRedFlags`, `createdAtMillis`. No new column was needed.
- **(c) Summary effort:** `buildSessionSummary` in `domain/workout/SessionSummary.kt`.
- **(d) Places that saved an evaluation:** only `ReadinessViewModel.evaluateTodayReadiness` (removed). The only save now is `FinishWorkoutUseCase`.
- **(e) How the workout got today's readiness:** `WorkoutViewModel` init read `readinessRepository.getAssessmentForDate(today)`, and the streak came from `buildPerformanceLogForExercise`. Now one `AssessReadinessUseCase` call per session start.

## Changes
**Domain (pure, tested)**
- `AutoFitConstants.RIR_SIGNAL_MAX_AGE_DAYS = 7`.
- `sessionRirDelta(sets): Double?` in `SessionSummary.kt`. `buildSessionSummary` now takes its `delta` from it (mean of achieved minus target over sets that have both). Summary text logic is unchanged.
- `AssessReadinessUseCase` + `Assessment` (`domain/readiness/AssessReadinessUseCase.kt`):
  - RHR from `getRhrSnapshot()`, which already reads only when granted and returns empty on any failure. The use case adds a second try/catch.
  - RIR from the last completed session, only if finished within 7 days.
  - Fusion: both -> worst wins; one -> that one; none -> YELLOW with reason "Not enough data yet".
  - `consecutiveReds` = saved latest streak + 1 if this assessment is Red; `isDeload = consecutiveReds >= CONSECUTIVE_RED_FLAGS_FOR_DELOAD`.
  - It never saves.
- `FinishWorkoutUseCase` (`domain/workout/FinishWorkoutUseCase.kt`): completes the workout, then saves the assessment that was used (one row per finished workout). The streak-meaning comment is at this save point.

**Presentation**
- `ReadinessViewModel`: assesses on open, after a permission result or debug seed, on "skip Health Connect" toggle, and on screen resume. It no longer saves anything.
- `ReadinessScreen` is read-only:
  - kept: header, Health Connect connect card, state card, stats row, prescription card, deload card, Health Connect status line, debug card;
  - removed: the Session RIR steppers, "Evaluate readiness", "Re-evaluate";
  - added: a "Based on" card with dot rows and the not-enough-data message;
  - bottom button: "Choose today's workout" / "Start deload session".
- `WorkoutViewModel`:
  - assesses once at session start (ViewModel-owned, so rotation does not re-assess);
  - overrides each performance log's streak with `assessment.consecutiveReds`;
  - on Finish calls `FinishWorkoutUseCase`.
  - The workout readiness line shows "Green, increase load" etc.; with no data it reads "Yellow, not enough data yet, holding loads".
- `WorkoutSummaryScreen`: caption "This session's effort (RIR +x.x vs target) feeds your next readiness check."
- `AutoFitApplication` / `AutoFitNavHost`: new lazy `assessReadiness` and `finishWorkout`; factories updated.
- Pure text helpers `rhrBasedOnText`, `rirBasedOnText` in `ReadinessPresentation.kt`.

## Removed UI
Session RIR steppers (Target/Achieved), "Evaluate readiness", "Re-evaluate", the "Not evaluated yet" card, the "Based on your last workout" suggestion label, `ReadinessUiState` suggestion/evaluate fields, and the "Not evaluated" workout text.

## Adapted tests
- `PrescriptionCalloutTest.readinessLine_perFlagAndDefault`: only the no-data case changed, from "Not evaluated, holding loads (Yellow)" to "Yellow, not enough data yet, holding loads". The assertions for Green/Yellow/Red are unchanged. The domain assertion (default Yellow with no evidence) is kept.
- No other existing test was changed or removed.

## Choices beyond the spec
- **Same-day finishes.** `readiness_history` has a unique index on the date, so two workouts finished on the same day use one row (the later replaces the earlier). The streak still counts both, because the repository derives it from the latest row before replacing it. Fixing this would need a schema change, so I did not.
- **Stored values.** Assessments are stored with `targetRir = 0` and `actualRir = RIR delta`, so the delta round-trips. When there is no RIR signal both are 0, and when RHR is absent `usedFallback` is true. No new column.
- **Prescription streak.** The saved streak excludes today's assessment, so the Workout overrides each log's `consecutiveRedFlags` with `Assessment.consecutiveReds`. The weighted and bodyweight prescription code themselves are unchanged.
- **"Skip for now" in Workout.** The Readiness screen's RIR-only choice is screen-session state the Workout cannot see; the Workout reads Health Connect whenever permission is already granted.
- **Session source.** The RIR signal reads `getLastCompletedSessionSummary()` (the existing session-summary path), not `getRecentCompletedWorkouts`, which is the AI token-pruning path.
- **Re-assess on resume.** The Readiness screen re-assesses when it comes back to the foreground (cheap, saves nothing).
- **Unused leftovers.** `ReadinessRepository.getAssessmentForDate` and `roundToHalfRir` are no longer used by app code but were left in place (the latter has a test).

## Behaviour changes to document
- Readiness is no longer typed in; one finished workout = one saved readiness row, so the red streak counts red sessions, and rest days and app openings never add to it.
- RHR-only assessment is now allowed.
- With no signal, the flag is Yellow "Not enough data yet".
- A RIR signal older than 7 days is ignored.

## Could not verify
The owner emulator checklist (section 6) has not been run: no steppers or Evaluate on Readiness, debug-card updates, finishing a workout with RIR below target then reopening Readiness (Last session effort -2.0, Red), no deload from repeated opens, deload after a second red session, HC permission revoked, discard leaving the streak unchanged. The tests above cover those rules at the domain level with fake repositories only; the Workout ViewModel's wiring is not covered by a test.

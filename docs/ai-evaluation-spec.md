# ai-evaluation spec (debug-only routine evaluation runner, response time, code coverage)

**No schema change, no new runtime dependency, no change to the AI path's behaviour.** CLAUDE.md applies in full: model strings untouched,
`local.properties` never read, no unit test calls the network. Everything new is reachable only in debug builds.

## 1. Response time in the usage log
- `ClaudeAiClient` measures the wall-clock duration of each HTTP call (request sent -> body read, `System.nanoTime()`), stored on the
  existing optional `AiUsage` as `durationMs`. Failures that got an HTTP response also carry it; network exceptions have none.
- `ai_usage.csv` gains a `duration_ms` column at the END (older files stay readable; the header is rewritten only for a new file).

## 2. Evaluation runner (debug only)
Purpose: measure the routine-generation pipeline on a FIXED set of profiles, for the report's evaluation chapter.
- **Same pipeline:** client -> parse -> structure checks -> master-list and allowed-list guardrails -> one repair call when the structure
  fails. Find the cleanest seam in `CloudAiRepositoryImpl` so the runner supplies its own profile and an EMPTY `recentWorkouts`
  (reproducible, and none of the owner's data is used). It must not duplicate the pipeline logic. It never saves a routine, never changes the
  active routine, the profile or any user data.
- **Profiles** (pure list in `domain/evaluation/EvalProfiles.kt`; age 30 and gender PREFER_NOT_TO_SAY unless stated):
  | Id | Level | Goal | Days | Location / equipment | Daily activity |
  |---|---|---|---|---|---|
  | P01 | NEW | General fitness | 3 | Home: dumbbells, bench | SEDENTARY |
  | P02 | NEW | Hypertrophy | 2 | Home: bodyweight only | ON_FEET |
  | P03 | SOME | General fitness | 3 | Gym | PHYSICAL |
  | P04 | SOME | Hypertrophy | 4 | Home: dumbbells, bench, pull-up bar | SEDENTARY |
  | P05 | RETURNING | Strength | 3 | Gym | SEDENTARY |
  | P06 | RETURNING | Hypertrophy | 5 | Gym | ON_FEET |
  | P07 | CONSISTENT | Hypertrophy | 4 | Gym | SEDENTARY |
  | P08 | CONSISTENT | Strength | 4 | Home: barbell & plates, bench, pull-up bar | SEDENTARY |
  | P09 | CONSISTENT | Hypertrophy | 6 | Gym | SEDENTARY |
  | P10 | CONSISTENT | General fitness | 5 | Gym | PHYSICAL |
  | P11 | NEW (age 65) | General fitness | 5 | Gym | SEDENTARY |
  | P12 | SOME | Strength | 2 | Home: kettlebell, resistance bands | ON_FEET |
- **Runs:** each profile `EVAL_RUNS_PER_PROFILE` times (constant, 3) = 36 generations, sequentially, `EVAL_PAUSE_MS` (2,000) between calls.
  Stop early on `AUTH` or `RATE_LIMITED` (record why). Cancelable.
- **Per generation, record:** profile id, run, prompt version, attempts (1 or 2), final outcome (OK or the failure reason), the
  first attempt's structure issue types (if any), rejected name (if any), per-attempt input / output tokens and `durationMs`, total duration,
  and for an accepted routine: day count, items per day, weekly hard sets per muscle group, and the gentle-reminder kinds it triggers
  (`routineReminders` with the eval profile).
- **Output:** `files/ai_eval_<yyyyMMdd_HHmm>.csv` (one row per generation) and `files/ai_eval_<...>_summary.md` from a pure
  `summarizeEvaluation(rows)`: first-try pass rate, final pass rate, repair rate, hallucination / out-of-list rate, other failures by reason,
  latency median / p95 / max (total per generation and per call), tokens in / out mean and max, reminders per routine (mean) and the most
  common reminder kinds, per-profile one-line results. No prices (the owner adds cost from the Console).
- **UI:** Settings -> Debug: "Run AI evaluation" -> confirm dialog "This makes about 36 paid API calls (a few minutes). Your routines and
  data are not changed." -> a progress row "Generation 7 of 36" with Cancel -> when done, "Saved ai_eval_... (n OK of 36)". The files are
  pulled by the owner with `adb exec-out run-as com.autofit cat files/<name>`.

## 3. Unit-test code coverage (JaCoCo, built into AGP)
- `debug { enableUnitTestCoverage = true }` in `app/build.gradle.kts` (no plugin). Run `createDebugUnitTestCoverageReport`.
- Record line and branch coverage for `domain`, `data`, `presentation` and overall in a new section of `docs/reports/test-inventory.md`
  (regenerate that file's counts too: 1,1xx unit, 1xx instrumented). Exclude generated code (Room `_Impl`, `*$serializer`, `BuildConfig`,
  Compose previews) from the figures and say how.

## 3b. Release logging (final-audit finding, low)
Gate `ClaudeAiClient`'s default `log` lambda with `BuildConfig.DEBUG` (release logs nothing from the AI client). Leave
`MasterExerciseSeeder`'s warning as it is (a library exercise name only). Update `security-audit.md` re-audit row 4's Action to "Fixed".

## 4. Tests (JVM)
- `summarizeEvaluation`: rates, latency percentiles, empty input, all-failed input.
- The runner with a fake AI client: 2 profiles x 2 runs -> 4 rows; a repair counts as 2 attempts and one generation; AUTH stops the run;
  nothing is saved (fake routine repository untouched); `recentWorkouts` is empty in every payload.
- Usage CSV: `duration_ms` column written; an old file without it still parses.

## 5. Verification and report
`assembleDebug`, `assembleRelease`, `testDebugUnitTest`, `createDebugUnitTestCoverageReport`, `assembleDebugAndroidTest`; instrumented via
`adb install -r` + `am instrument` (NEVER a Gradle `connected*` task). Do NOT start the evaluation run yourself (it is billed).
Report `docs/reports/ai-evaluation-report.md` with the coverage table. Do not commit.

## 6. Owner checklist
1. Settings -> Debug -> Run AI evaluation -> confirm. Leave the emulator alone until it says done (about 5-10 minutes).
2. `adb exec-out run-as com.autofit cat files/ai_eval_<name>.csv | Set-Content docs\reports\ai-eval-<date>.csv` and the same for `_summary.md`.
3. Bring the summary to the design chat; it becomes a table in the evaluation chapter.

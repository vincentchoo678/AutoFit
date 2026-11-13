# ai-evaluation report

Spec: `docs/ai-evaluation-spec.md`. Implemented 13 Nov 2026. Not committed. The evaluation run itself was NOT started (it is billed);
the owner runs it from Settings > Debug.

No schema change, no new runtime dependency, no change to the normal AI path's behaviour. Model strings untouched, `local.properties`
never read, no unit test touches the network.

## Changes

### 1. Response time in the usage log
- `domain/model/AiOutcome.kt`: `AiUsage` gains `durationMs: Long? = null`.
- `data/ai/ClaudeAiClient.kt` (`callClaude`): `System.nanoTime()` before `execute()`, duration taken right after the body is read
  (request sent -> body read). Attached to every outcome that got an HTTP response: success, max_tokens, refusal, parse failure, empty
  body, and HTTP errors (new: those now carry `AiUsage(durationMs = ..)` with zero tokens). Network exceptions carry no usage, as before.
- `data/ai/AiUsageLog.kt`: `duration_ms` appended as the LAST column of `HEADER` and `line()`. The header is still written only for a new
  or empty file, so an old file keeps its 9-column header and gets 10-column lines appended. New `AiUsageLog.readRows(file)` reads rows by
  the file's own header, so an old file still parses (rows simply have no `duration_ms`).

### 2. Evaluation runner (debug only)
Seam (no duplicated pipeline logic):
- `RoutinePayloadBuilder.buildRoutineGenerationPayload(..., includeRecentWorkouts = true)`: `false` gives `recentWorkouts = []` and does not
  read the workout repository at all.
- `CloudAiRepositoryImpl`: the attempt loop moved into `runPipeline(payload, profile, callType)`, which also records a per-attempt trace.
  `generateRoutine(profile)` = normal payload -> `runPipeline(.., "routine").outcome` (same behaviour; all 14 existing repair tests pass
  unchanged). New `generateForEvaluation(profile)` = payload without history -> `runPipeline(.., "routine_eval")`. The class now also
  implements the domain interface `RoutineEvaluationSource`.
- Per your addition: evaluation calls are written to `ai_usage.csv` with call type **`routine_eval`** (`CALL_TYPE_EVAL`), normal
  generation stays `routine`, so evaluation never mixes into the nfr-evidence usage numbers. Tested in
  `RunAiEvaluationTest.evaluationCalls_areLoggedAsRoutineEval_andNormalCallsStayRoutine`.

Domain (pure Kotlin, `domain/evaluation/`):
- `EvalProfiles.kt`: the 12 fixed profiles exactly as the spec table (age 30, or 65 for P11; `PREFER_NOT_TO_SAY`; bodyweight only = HOME
  with no equipment).
- `EvalModels.kt`: `AttemptTrace`, `GenerationTrace`, `RoutineEvaluationSource`, `EvalProfile`, `EvalRow`, `EvalResult`,
  `EvaluationReportWriter`, `NameRejection`.
- `RunAiEvaluationUseCase.kt`: each profile `EVAL_RUNS_PER_PROFILE` (3) times, sequentially, `EVAL_PAUSE_MS` (2,000) between calls (not
  before the first), stops on AUTH / RATE_LIMITED and records it, cancellable through the coroutine. Per generation: profile id, run, prompt
  version, attempts, outcome, first attempt's structure issue types, rejected name, per-attempt tokens and `durationMs`, total duration, and
  for an accepted routine day count, items per day, weekly hard sets per group (`weeklySetsByGroup`) and reminder kinds (`routineReminders`
  with the eval profile). It only reads the exercise library.
- `EvalSummary.kt`: pure `summarizeEvaluation(rows)` and `toMarkdown(..)`: first-try / final pass rate, repair rate, hallucination and
  out-of-list rates, other failures by reason, latency median / p95 / max per generation and per call, tokens in / out mean and max,
  reminders per routine and the top 3 kinds, per-profile lines. No prices.
- `AutoFitConstants`: `EVAL_RUNS_PER_PROFILE = 3`, `EVAL_PAUSE_MS = 2_000L`.

Data: `data/evaluation/AiEvaluationWriter.kt` writes `files/ai_eval_<yyyyMMdd_HHmm>.csv` and `..._summary.md`.

Wiring and UI: `AutoFitApplication.aiEvaluation` / `aiEvaluationWriter` (null unless `BuildConfig.DEBUG`); `SettingsViewModel` gets both
(optional) plus `aiEval: StateFlow<AiEvalUi?>`, `startEvaluation()`, `cancelEvaluation()`; `SettingsScreen` Debug section: "Run AI
evaluation" -> confirm dialog "This makes about 36 paid API calls (a few minutes). Your routines and data are not changed." -> "Generation 7
of 36" with Cancel -> "Saved ai_eval_... (n OK of 36)". `AutoFitNavHost` passes the two debug dependencies.

### 3. Coverage
`app/build.gradle.kts`: `debug { enableUnitTestCoverage = true }` (no plugin). Figures are in a new section of
`docs/reports/test-inventory.md`, and that file's counts were regenerated (see below).

### 3b. Release logging
`ClaudeAiClient`'s default `log` is now `{ if (BuildConfig.DEBUG) Log.w(TAG, it) }`. `MasterExerciseSeeder` left as is.
`security-audit.md` re-audit row 4 Action set to "Fixed (...)".

### 4. Tests (JVM)
- New `domain/evaluation/SummarizeEvaluationTest` (6): rates, nearest-rank percentiles, call stats ignoring calls with no response,
  reminders, empty input, all-failed input.
- New `data/evaluation/RunAiEvaluationTest` (8), real `CloudAiRepositoryImpl` + fake `AiClient`: 2 profiles x 2 runs -> 4 rows (with
  3 pauses); a repair = 2 attempts and 1 row; AUTH stops the run; name rejections told apart; nothing saved (`FakeRoutines` empty), workout
  repository never read and every payload's `recentWorkouts` empty; `routine_eval` vs `routine` call types; the fixed profile list; CSV +
  summary written with the stamped name.
- `AiUsageLogTest` (3 -> 5): `duration_ms` written last; an old 9-column file keeps its header and still parses. The two existing
  line-format assertions gained the trailing empty `duration_ms` cell.
- `ClaudeAiClientTest` (18 -> 20): the two usage tests asserted the old behaviour (no duration). They now assert the same token values plus
  a duration; renamed `usage_isNull_whenTheResponseHasNone` -> `noUsageInTheResponse_stillCarriesTheDuration_withZeroTokens` (usage is no
  longer null because the duration is always there). Added: an HTTP error carries the duration; a network exception has no usage.
- `testing/Fakes.kt`: `FakeWorkoutRepo.recentReads` counter.

## Verify output (real, filtered)

| Step | Result |
|---|---|
| `.\gradlew.bat assembleDebug` (after part 1, part 2, and final) | exit 0 each time |
| `.\gradlew.bat assembleRelease assembleDebug assembleDebugAndroidTest` | `BUILD SUCCESSFUL in 2m 59s` |
| `.\gradlew.bat testDebugUnitTest` (first run) | `1137 tests completed, 2 failed` (`ClaudeAiClientTest` usage tests, old expectations; fixed as above) |
| `.\gradlew.bat testDebugUnitTest` (final) | `BUILD SUCCESSFUL`; result XML: **tests=1139 failures=0 errors=0 skipped=0** |
| `.\gradlew.bat createDebugUnitTestCoverageReport` | `BUILD SUCCESSFUL in 50s`, `app/build/reports/coverage/test/debug/report.xml` |
| `adb -s emulator-5554 install -r` app-debug.apk, app-debug-androidTest.apk | `Success`, `Success` |
| `adb -s emulator-5554 shell am instrument -w -r com.autofit.test/androidx.test.runner.AndroidJUnitRunner` | **`OK (116 tests)`** |

New / touched suites: `AiUsageLogTest` 5, `ClaudeAiClientTest` 20, `RunAiEvaluationTest` 8, `CloudAiRepositoryRepairTest` 14,
`SummarizeEvaluationTest` 6, all 0 failures.

### Coverage (JVM unit tests, generated code excluded)

| Layer | Lines | Line % | Branches | Branch % |
|---|---:|---:|---:|---:|
| `domain` | 2,433 / 2,501 | 97.3 % | 1,729 / 1,928 | 89.7 % |
| `data` | 1,189 / 1,867 | 63.7 % | 426 / 718 | 59.3 % |
| `presentation` | 2,170 / 9,713 | 22.3 % | 1,109 / 4,673 | 23.7 % |
| app root | 0 / 161 | 0.0 % | 0 / 22 | 0.0 % |
| **Overall** | **5,792 / 14,242** | **40.7 %** | **3,264 / 7,341** | **44.5 %** |

Raw report before exclusions: 5,809 / 17,101 lines, 3,273 / 7,825 branches. Exclusions: the 11 Room `*_Impl.kt` files left out; 62
`*Preview` functions (212 lines) subtracted; `BuildConfig`, `R` and `*$$serializer` are not in the report at all (0 matches), so nothing to
subtract. Computed by a PowerShell script over `report.xml` (kept in the session scratchpad, not the repo).

### Test inventory
Regenerated from the result XML and the `am instrument -r` output: **1,139 JVM (107 classes), 116 instrumented (7 classes), 1,255 total, 0
ignored, 0 failed**. 36 JVM classes and 2 instrumented classes that were missing got rows; 7 changed counts updated; a script check
confirmed every JVM row matches the XML and the table sums equal the totals.

### Release build
R8 mapping has no entry for `RunAiEvaluationUseCase`, `AiEvaluationWriter`, `EvalSummaryKt`, `EvalProfilesKt` or `AiEvaluationRow`
(removed). Dex strings: `ai_eval_` and `routine_eval` absent; the label `Run AI evaluation` is still present inside `SettingsContent`, behind
`aiEval != null`, which is always null in release (same "kept but unreachable" pattern as audit row 2b).

## Choices beyond the spec
- **`routine_eval` call type** for evaluation usage lines (your addition), with a test.
- **Name rejection split**: both name guardrails return `HALLUCINATED_EXERCISE`, so the trace records which one fired
  (`NOT_IN_MASTER_LIST` vs `OUTSIDE_ALLOWED_LIST`) to give separate hallucination and out-of-list rates. CSV column `name_rejection`.
- **HTTP-error rows in `ai_usage.csv`** now show `0` tokens plus a duration instead of empty token cells (the usage object exists to carry
  the duration). Network exceptions still log empty cells.
- **Cancel / leaving Settings**: the run lives in `viewModelScope`; cancelling (or leaving the screen, which clears the ViewModel) writes the
  rows so far with `stoppedReason = CANCELLED`. Cancelled before any generation: nothing is written. The in-flight HTTP call is interrupted
  by coroutine cancellation only at the next suspension point (the blocking OkHttp call itself finishes or times out first).
- **Percentiles** use nearest-rank (median of 4 values = the 2nd); stated in the summary file.
- **Confirm dialog** reads the planned count from the use case ("about 36") instead of a hard-coded number.
- **CSV cells** are RFC 4180 quoted when needed (an invented name could contain a comma); lists inside one cell are joined with `;`.
- **`nfr-evidence.md`**: the sentence listing the usage CSV columns now mentions `duration_ms` and that `routine_eval` lines are kept apart.
- **`test-inventory.md`** `MigrationTest` description updated to 1->13 (it said 1->10).

## Not verified
- The evaluation run itself (billed; by instruction). The UI flow (confirm dialog, progress row, Cancel, saved message) was not driven on
  the emulator: emulator-5554 holds your real data and is read-only for walkthroughs, and the only path past the dialog makes paid calls.
  Compose code compiles and the ViewModel logic is exercised indirectly through the use-case tests, but there is no ViewModel test for
  `startEvaluation` / `cancelEvaluation`.
- Real latency / token figures: only fakes were used.
- Instrumented tests ran on emulator-5554 (the only device connected; `install -r` keeps data, tests use in-memory or `migration-test`
  databases), not a clean AVD as the previous inventory did.

## Owner checklist (from the spec)
1. Settings -> Debug -> Run AI evaluation -> confirm. Leave the emulator (and the Settings screen) alone until it says done (5-10 minutes).
2. `adb exec-out run-as com.autofit cat files/ai_eval_<name>.csv | Set-Content docs\reports\ai-eval-<date>.csv`, same for `_summary.md`.
3. Bring the summary to the design chat for the evaluation chapter table.

# NFR evidence

Status of each number: **measured** (by a test or the debug log), **owner to fill** (needs the emulator), or **not measured**.

## Current evidence per NFR (23 Nov 2026, evidence-pack)

Each NFR points to what proves it today. JVM tests are from the 23 Nov full run (1,566 tests, 0 failures, `test-inventory.md`);
Maestro results from the 23 Nov 14:58 smoke run (`docs/reports/test-runs/maestro-2026-11-23_1458.xml`).

| NFR | Proof today | Last result | Status |
|---|---|---|---|
| NFR-01 maths < 50 ms | `app/src/androidTest/java/com/autofit/perf/MathsTimingTest.kt` (`fresh-test.ps1 -Perf`) | **23 Nov 16:38: overall median 1.418 / p95 4.961 / max 8.978 ms** (3,000 runs; log `docs/reports/test-runs/2026-11-23_1638-perf.txt`); 13 Nov p95 3.269 ms | measured (p95 about 10 % of the budget) |
| NFR-02 AI payload tokens | JVM `NfrTokenBudgetTest` (1), `RoutinePayloadAllowedListsTest` (7); real-call table below | 23 Nov JVM pass; real calls 12-13 Nov | measured (no AI change since 13 Nov) |
| App performance (cold start, memory, scroll, APK) | `scripts/perf-check.ps1` -> `perf-results.md` | 23 Nov 16:39: cold start median 2,613 ms, PSS 125,650 KB, History jank 44.5 %, release APK 2.58 MB | measured; **not like for like** with 13 Nov (just cold-booted AutoFit_Fresh, host 1.6 GB free; see `perf-results.md`) |
| NFR-03 offline | Maestro `smoke-swap-offline` (airplane mode, local candidates, no network/AI state); 13 Nov manual 9-step script below | `smoke-swap-offline` SUCCESS 23 Nov 14:58 (that run: 11/12, `smoke-readiness-matrix` ERROR, known flaky set-demo tap, fixed on spec/set-demo-fix) | measured (automated + manual) |
| NFR-04 biometric data stays local | JVM `RoutinePayloadAllowedListsTest` (7), `RoutinePayloadProfileTest` (4), `RoutinePayloadCustomExerciseTest` (2), `ClaudeAiClientTest` (20) | 23 Nov JVM pass | measured |
| NFR-05 Android 8.0+ | `minSdk = 26` in `app/build.gradle.kts`; `test-plan.md` C01-C03 | no API 26 device run | **no device evidence** (build setting only) |

## NFR-01: maths under 50 ms
- Test: `app/src/androidTest/java/com/autofit/perf/MathsTimingTest.kt` (one session start = assess readiness + prescribe 6 exercises with loadable barbell weights + plan warm-ups; 100 warm-up runs, 1,000 timed runs, `System.nanoTime()`). Asserts p95 < `NFR_MATHS_BUDGET_MS` (50).
- Result: **measured** 13 Nov 2026, debug build, Pixel 8 emulator (API 37), realistic history so every exercise takes the full overload path; one loop per readiness flag, 100 warm-up + 1,000 timed runs each. Re-run: `adb shell am instrument -w -e class com.autofit.perf.MathsTimingTest com.autofit.test/androidx.test.runner.AndroidJUnitRunner` (output and logcat tag `NFR01`).

| Flag | median (ms) | p95 (ms) | max (ms) |
|---|---|---|---|
| Green | 0.970 | 4.197 | 10.576 |
| Yellow | 0.730 | 2.979 | 7.099 |
| Red | 0.697 | 2.872 | 4.838 |
| **Overall (3,000 runs)** | **0.797** | **3.269** | **10.576** |

Budget 50 ms (p95). Worst p95 is about 8 % of the budget; even the single slowest run is about a fifth of it. A debug build on an emulator is slower than a release build on a phone, so these are upper bounds.

## NFR-02: AI payload tokens
Pruned history (measured, JVM test `NfrTokenBudgetTest`): two full workouts (6 exercises x 4 sets each) give a `recentWorkouts` section of 1,223 characters, about **305 tokens** (characters / 4), under `NFR_HISTORY_TOKEN_BUDGET` (350).

Real calls (rows 1-2: 12 Nov debug log; rows 3-4: `ai_usage.csv` exported 13 Nov from the debug build, prompt v3):

| Call type | Prompt | Input tokens | Output tokens | Notes |
|---|---|---|---|---|
| Routine, Home | v3 | about 7,750 | 1,300-2,300 | 12 Nov debug log |
| Routine, Gym | v3 | about 10,400 | 1,300-2,300 | 12 Nov debug log |
| Routine, Gym (3 runs, 13 Nov) | v3 | 10,397 each | 1,557 / 2,161 / 2,851 | all attempt 1 (no repair) |
| Swap (3 runs, 13 Nov, cache misses) | swap | 284 / 308 / 295 | 34 / 37 / 36 | no history sent |

Repair calls (second attempt after a structure failure): prompt v2 needed one in 3 of 5 generations; prompt v3 needed none in 9 (6 on 12 Nov, 3 on 13 Nov).

In short: a swap request is about 300 input tokens, under 3 % of a routine request, because it carries no history and only the locally chosen candidate names. The routine input is identical for the same profile (10,397), so the system prompt and payload are deterministic; output varies with the routine the model designs.

**Pruned history vs total request.** Token pruning controls only the history part (under 350 tokens). The request is far larger because it also carries the allowed-exercise-name list (every exercise the user's equipment allows, which is why Gym is bigger than Home) and the static system prompt with the training principles (about 2,500 tokens). Pruning does not shrink those two. The NFR-02 claim is therefore: history is bounded by design (last two workouts, one summary line per exercise), and the rest is a fixed cost per call.

**Prompt caching: not implemented** (no `cache_control`). The static system prompt (about 2,500 tokens) is above the 1,024-token minimum, but the cache lives 5 minutes and a user generates a routine rarely, so a cache write (1.25x price) would usually never be read. It would pay off only at scale, since every install shares one API key. Future work.

How tokens are logged: `usage` is parsed in `ClaudeAiClient` into `AiOutcome.usage`. Debug builds append one CSV line per call to `files/ai_usage.csv` (timestamp, call type, prompt version, attempt 1 or 2, input, output, cache read, cache write, outcome, and since 13 Nov `duration_ms` as the last column; no payload, no key). The debug AI evaluation runner logs its calls with call type `routine_eval`, so they never mix into the `routine` figures here. Release builds write nothing. Never shown to users.

## App performance (script `scripts/perf-check.ps1`, results in `perf-results.md`)
Debug build, Pixel 8 emulator (API 37), 13 Nov, with 462 imported workouts. Debug builds run without R8 and with Compose debug checks,
so these are upper bounds; the release build is measured again in `release-docs`.

| Metric | Debug result | Reference point |
|---|---|---|
| Cold start (10 runs) | median 1,303 ms (min 1,262, max 2,222; the first run includes process and JIT warm-up) | Android vitals treats a cold start of 5 s or more as excessive |
| Memory 5 s after start | 124 MB total PSS (Java heap 21 MB, native 12 MB) | |
| History scrolling (10 flings) | 23 % janky frames; frame time p50 28 ms, p90 48 ms, p99 97 ms | 60 Hz target is about 16.7 ms per frame |
| APK size | 22.6 MB (debug) | release with R8: see release-docs |

History scrolling is the weak point in the debug build. The list is already lazy (`LazyColumn`); release-docs adds item keys and content
types and re-measures the release build before drawing a conclusion.

## NFR-03: offline script (airplane mode)
**Result: all 9 steps passed** (owner, 13 Nov 2026, debug build, Pixel 8 emulator, airplane mode on).
| Done   | Step | Expected result |
|--------|---|---|
| [Done] | Turn on airplane mode, open the app | Opens normally, no error dialog |
| [Done] | Start a workout from the routine | Workout screen opens with targets from local history |
| [Done] | Log sets, finish the workout | Sets save, summary shows, workout appears in History |
| [Done] | Open Readiness | Shows a flag (Yellow with a "not enough data" reason if there is no data); Health Connect being off does not block |
| [Done] | Swap an exercise that was swapped before (cached) | Substitute appears from the cache, no network call |
| [Done] | Swap an exercise never swapped before | Local candidate list is shown; the AI suggestion fails with a friendly message, nothing breaks |
| [Done] | Open History | All past workouts load and open |
| [Done] | Edit the routine (add, remove, reorder an exercise) | Changes save |
| [Done] | Tap Generate routine | Friendly network error; the current routine is untouched |

## NFR-04: biometric data stays local
Existing JVM tests that prove no RHR, readiness rows, measurements or custom names enter an AI payload:
- `RoutinePayloadAllowedListsTest`: `neverCarriesHeartRateOrMeasurements_orFreeText`, `customExercises_areInNeitherList`, `strengthAndCardioAreSeparateLists`
- `RoutinePayloadProfileTest`: `payload_json_hasNoHeartRateMeasurementsOrBirthDate`, `payload_forAnExistingUserWhoHasNotAnswered_sendsNulls_andOmitsThemFromTheJson`
- `RoutinePayloadCustomExerciseTest`: `allowedList_excludesCustomExercises_evenWhenAvailable`, `recentWorkouts_doNotLeakCustomNames`
- `ClaudeAiClientTest`: `apiKey_neverAppearsInTheBody`
- The swap payload (`ExerciseSwapRequestPayload`) has no history field at all: profile metadata, current exercise and candidate names only.

Also changed for this NFR: the Room database and SharedPreferences are now excluded from Google cloud backup (see `security-audit.md`).

## NFR-05: Android 8.0+
`minSdk = 26` in `app/build.gradle.kts:28`. Android 8.0 is API 26.

## Final audit (13 Nov 2026): database, import and maths timings

All runs: debug build, Pixel 8 emulator `emulator-5554` (API 37), installed with `adb install -r` and run with
`adb shell am instrument -w ... com.autofit.test/androidx.test.runner.AndroidJUnitRunner` (never a Gradle `connected*` task).

### Database read paths with a large history (`QueryTimingTest`, instrumented)
In-memory Room database, synthetic data only: 500 completed workouts x 6 exercises x 4 sets = 12,000 set rows, plus 12 routines
(4 days x 6 exercises each) and 3 folders. Each path is timed through the same repository call the app uses, so Room's relation fetch and
our mapping are included. Median of 20 runs after 3 warm-ups. Budget: `NFR_QUERY_BUDGET_MS = 100` (`AutoFitConstants.kt`), asserted on the median.

| Read path (app call) | Run 1 median / max | Run 2 (full suite) median / max | Budget | Result |
|---|---|---|---|---|
| History list (`HistoryRepositoryImpl.observeCompletedWorkouts().first()`) | 54.80 / 116.54 ms | 44.17 / 72.25 ms | 100 ms | Pass |
| One exercise's progress (`observeExerciseHistory(id).first()`, what the chart uses) | 42.62 / 48.46 ms | 43.98 / 53.65 ms | 100 ms | Pass |
| `getCompletedSessionsSince(56 days)` (29 workouts in the window) | 7.78 / 13.40 ms | 6.37 / 12.63 ms | 100 ms | Pass |
| `getRecentCompletedWorkouts(2)` (the AI payload read) | 2.75 / 5.59 ms | 2.05 / 3.17 ms | 100 ms | Pass |
| Routines + folders (`observeRoutines().first()` + `observeFolders().first()`) | 10.62 / 16.82 ms | 10.10 / 12.52 ms | 100 ms | Pass |

23 Nov re-run (evidence-pack; AutoFit_Fresh about 10 minutes after a cold boot, host about 1.6 GB free; log
`docs/reports/test-runs/2026-11-23_1638-perf.txt`): History list 82.83 / 110.37 ms, progress 66.48 / 119.06 ms, sessions since 56 d
10.24 / 14.35 ms, recent 2 workouts 4.89 / 6.59 ms, routines + folders 19.45 / 34.09 ms (median / max). All medians pass the 100 ms
budget (the test asserts the median); History and progress have less headroom than on 13 Nov (same synthetic data, slower host), and their slowest single runs went over 100 ms (110 and 119 ms).

Observations: one History run reached 116 ms (max, not median), so it is the path with the least headroom. Progress costs about the same
as the whole History list because `observeExerciseHistory` maps every completed workout and then keeps one exercise
(`HistoryRepositoryImpl.kt:30-36`); its cost grows with total history, not with that exercise's history.

### Indices and query plans (printed by the same test with `PRAGMA index_list` and `EXPLAIN QUERY PLAN`)
| Table | Indices |
|---|---|
| `workout_logs` | `index_workout_logs_importBatchId` only |
| `exercise_performances` | `index_..._workoutLogId`, `index_..._exerciseId`, `index_..._exerciseId_timestampMillis` |
| `saved_routines` | none (primary key only) |
| `routine_folders` | none (primary key only) |

| Timed query (SQL) | Plan | Uses an index? |
|---|---|---|
| History list / progress: `workout_logs WHERE completedAtMillis IS NOT NULL ORDER BY completedAtMillis DESC` | `SCAN workout_logs` + `USE TEMP B-TREE FOR ORDER BY` | **No** |
| `getCompletedSince`: same + `AND completedAtMillis >= ?` | `SCAN workout_logs` + `USE TEMP B-TREE FOR ORDER BY` | **No** |
| `getRecentCompleted`: same + `LIMIT 2` | `SCAN workout_logs` + `USE TEMP B-TREE FOR ORDER BY` | **No** |
| Room `@Relation` sets fetch: `exercise_performances WHERE workoutLogId IN (...)` | `SEARCH ... USING INDEX index_exercise_performances_workoutLogId` | Yes |
| Names: `master_exercises ORDER BY name` / `WHERE id = ?` | `SCAN ... USING INDEX index_master_exercises_name` / `SEARCH ... USING INTEGER PRIMARY KEY` | Yes |
| Routines: `saved_routines ORDER BY isActive DESC, createdAtMillis DESC, id DESC` | `SCAN saved_routines` + temp B-tree | No (tiny table) |
| Folders: `routine_folders ORDER BY position, id` | `SCAN routine_folders` + temp B-tree | No (tiny table) |

Missing index (finding, not fixed; it would need a schema change): `workout_logs.completedAtMillis`. With 500 workouts the scan + sort is
still well inside budget, because the set rows (the large table) are fetched by index.

### Import speed (`ImportSpeedTest`, JVM, record only)
Synthetic 6,200-row Strong CSV (6 exercises x 4 sets per workout, 259 workouts). Pure `parseStrongCsv` + `buildImportPlan`, median of 10
runs after 3 warm-ups, desktop JVM (not the phone):

`IMPORT-SPEED rows=6200 workouts=259 parse median=63.6 ms, plan median=24.6 ms, total median=88.3 ms (max 172.8 ms, 10 runs, JVM)`

### NFR-01 re-run (`MathsTimingTest`)
| Run | GREEN p95 | YELLOW p95 | RED p95 | OVERALL median / p95 / max | Budget |
|---|---|---|---|---|---|
| Final audit, run 1 | 3.639 ms | 3.033 ms | 3.198 ms | 0.835 / 3.262 / 9.305 ms | 50 ms (p95) |
| Final audit, run 2 (full suite) | 3.255 ms | 2.787 ms | 2.828 ms | 0.756 / 2.968 / 7.119 ms | 50 ms (p95) |
| 23 Nov (evidence-pack, AutoFit_Fresh after a cold boot) | 5.307 ms | 4.623 ms | 4.946 ms | 1.418 / 4.961 / 8.978 ms | 50 ms (p95) |

Still about 15x under the budget.

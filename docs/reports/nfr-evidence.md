# NFR evidence

Status of each number: **measured** (by a test or the debug log), **owner to fill** (needs the emulator), or **not measured**.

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

How tokens are logged: `usage` is parsed in `ClaudeAiClient` into `AiOutcome.usage`. Debug builds append one CSV line per call to `files/ai_usage.csv` (timestamp, call type, prompt version, attempt 1 or 2, input, output, cache read, cache write, outcome; no payload, no key). Release builds write nothing. Never shown to users.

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

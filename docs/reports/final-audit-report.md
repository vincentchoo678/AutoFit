# final-audit report (efficiency and security check before the code freeze)

13 Nov 2026. Spec: `docs/final-audit-spec.md`. Report first, fix nothing except the StrictMode FIX. No schema, AI or dependency change. Not committed.

## Summary: findings by severity

**High: none.** **Medium: none.**

| Sev. | Finding | Evidence | Recommendation |
|---|---|---|---|
| Low | `workout_logs` has no index on `completedAtMillis`. History, progress, `getCompletedSince` and `getRecentCompleted` all do `SCAN workout_logs` + `USE TEMP B-TREE FOR ORDER BY` | `QueryTimingTest` query plans (`nfr-evidence.md`, "Indices and query plans") | Keep for the freeze (all paths are within budget at 500 workouts). After the freeze, think about `@Index("completedAtMillis")` with a migration. That is a schema change, so it is your call |
| Low | The exercise progress chart maps the whole completed history, then keeps one exercise (`HistoryRepositoryImpl.kt:30-36`). It costs about as much as the full History list (43 ms at 500 workouts) and grows with total history | `QueryTimingTest`: progress median 42.6 / 44.0 ms vs History 54.8 / 44.2 ms | Fine for the freeze. Future: a per-exercise DAO query (the `exerciseId, timestampMillis` index already exists) |
| Low | History list has the least headroom: one run's max was 116 ms (median 54.8 ms; budget is on the median) | `QueryTimingTest` run 1 | Accept. The median is half the budget. The index above would help |
| Low | Main-thread disk reads in our code: SharedPreferences opened on first use. In release builds too: settings (`MainActivity.kt:37` -> `AutoFitApplication.kt:128-130`) and the session-flex store when the Workout screen opens (`AutoFitNavHost.kt:773` -> `AutoFitApplication.kt:141-143`) | StrictMode walkthrough, violations #1-3 and #7 | Accept. The settings read is deliberate (it stops a light-theme flash on start). Possible future step: warm both stores on `Dispatchers.IO` in `Application.onCreate` |
| Low | Log calls that still run in release: `ClaudeAiClient` default `log` (`ClaudeAiClient.kt:74`, used at `:101`, `:159`, `:206`, `:215`) and `MasterExerciseSeeder.kt:15`. They print the API's error text, exception class + message, or a library exercise name. Never the key, request or health data | `security-audit.md` re-audit row 4 | Optional one-line change: gate the default `log` with `BuildConfig.DEBUG` (same observation as the first audit) |
| Low | The merged release manifest has 4 exported components, not 2: the app's 2 (same as the first audit) plus the library-owned `HealthDataSdkService` (Health Connect client) and `ProfileInstallReceiver` (guarded by `android.permission.DUMP`) | `aapt2 dump xmltree` of the release APK, re-audit row 1c | No change. Name both in the report as library components the first audit missed because it read only the source manifest |
| Info | Debug-only code that R8 keeps in release is unreachable: `DemoModeSectionKt`, `DemoBannerKt`, `LoadScenarioPreviewUseCase`, the strings "Demo mode" and "Demo mode: ". `DemoScenarioStore`, `DebugRhrSeeder`, `AiUsageLog`, `ShareAiUsage` and the StrictMode code are removed entirely | `mapping.txt`; gates at `AutoFitApplication.kt:84`, `SettingsScreen.kt:67/304`, `MainActivity.kt:66`, `DemoBanner.kt:23` | none |
| Info | Main-thread disk reads in debug-only code: `DemoScenarioStore` (`AutoFitApplication.kt:85-86`) and the `AiUsageLog` file (`AutoFitApplication.kt:186`, created when the Routine tab builds `RoutineViewModel`, `AutoFitNavHost.kt:575`) | StrictMode #4-6 | none (absent in release) |
| Info | API key present in `classes.dex` (`sk-ant-` prefix found; value not printed). No other secret patterns | re-audit rows 3a/3b | Accepted FYP trade-off; spend limit + rotate after demos |
| Info | Security checks pass: not debuggable, no FileProvider, no RHR write permission, backup exclusions in both rule files, HTTPS-only to `api.anthropic.com` with platform TLS defaults, Room bind parameters everywhere (no raw SQL), drag data = routine id with `flags = 0`, `getCompletedSessionsSince` only on the local pick screen, lint 0 errors / 0 Security warnings | `security-audit.md`, "Re-audit 13 Nov, release APK" | none |

## Changes made

| File | Change |
|---|---|
| `app/src/main/java/com/autofit/AutoFitApplication.kt` | FIX (spec 2.1): `onCreate` calls `enableStrictModeLogging()` only when `BuildConfig.DEBUG`. Thread policy: disk reads, disk writes, network. VM policy: leaked closeables, leaked SQLite objects, activity leaks. `penaltyLog()` only. Release dex has 0 references to `StrictMode$ThreadPolicy$Builder` (R8 removed it) |
| `app/src/main/java/com/autofit/domain/common/AutoFitConstants.kt` | `NFR_QUERY_BUDGET_MS = 100` |
| `app/src/androidTest/java/com/autofit/perf/QueryTimingTest.kt` (new) | 500 x 6 x 4 synthetic in-memory DB; five timed read paths (median of 20, asserted against the budget); data-size asserts so a fast time cannot come from an empty result; prints `PRAGMA index_list` and `EXPLAIN QUERY PLAN` |
| `app/src/test/java/com/autofit/domain/importing/ImportSpeedTest.kt` (new) | 6,200-row synthetic Strong CSV; times parse + plan; asserts only row and workout counts |
| `scripts/monkey-check.ps1` (new) | Refuses without `ANDROID_SERIAL` or when it is `emulator-5554`; warns when airplane mode is off; runs the spec's monkey command; saves `docs/reports/monkey-<seed>.txt`; prints CRASH / ANR / clean |
| `docs/reports/security-audit.md` | Appended "Re-audit 13 Nov, release APK" table |
| `docs/reports/nfr-evidence.md` | New "Final audit" section: DB timings, indices + plans, import speed, NFR-01 re-run |

## Verify output (real, filtered)

```
.\gradlew.bat assembleRelease                      BUILD SUCCESSFUL in 4m 25s   (audited APK, before the StrictMode edit)
.\gradlew.bat assembleDebug assembleDebugAndroidTest  BUILD SUCCESSFUL in 50s
.\gradlew.bat testDebugUnitTest lintDebug lintRelease BUILD SUCCESSFUL in 3m 42s
    unit tests 1121 failures 0 errors 0 skipped 0
    lintDebug:   0 errors, 104 warnings, 1 hint   (Security category: 0)
    lintRelease: 0 errors, 104 warnings, 1 hint   (Security category: 0)
.\gradlew.bat assembleRelease (final tree)          BUILD SUCCESSFUL in 2m 28s
    StrictMode refs in release dex: 0

adb install -r app-debug.apk / app-debug-androidTest.apk   Success / Success   (emulator-5554)
am instrument -e class ...QueryTimingTest  (after fixing my own expected count, see below)
    NFR-DB History list (observeCompleted)    median=54.80 ms max=116.54 ms (budget 100 ms, 20 runs)
    NFR-DB Exercise progress (observeExerciseHistory) median=42.62 ms max=48.46 ms
    NFR-DB getCompletedSessionsSince(56 d)    median=7.78 ms max=13.40 ms
    NFR-DB getRecentCompletedWorkouts(2)      median=2.75 ms max=5.59 ms
    NFR-DB Routines + folders                 median=10.62 ms max=16.82 ms
    OK (1 test)
am instrument (full suite)
    NFR-01 OVERALL median=0.756 ms p95=2.968 ms max=7.119 ms (budget 50 ms, 3000 runs)
    NFR-DB History 44.17 / progress 43.98 / since 6.37 / recent 2.05 / routines+folders 10.10 ms (medians)
    Time: 348.212
    OK (116 tests)
ImportSpeedTest
    IMPORT-SPEED rows=6200 workouts=259 parse median=63.6 ms, plan median=24.6 ms, total median=88.3 ms (max 172.8 ms, 10 runs, JVM)
```

The first `QueryTimingTest` run failed on my own data-size assert (`expected:<28> but was:<29>`). The workouts complete at `now - w*2 days`
for w = 0..28, so 29 fall inside 56 days. I fixed the expected value in the test. Timings were already under budget in that run.

## StrictMode walkthrough (spec 2.1)

Debug build installed with `adb install -r` on emulator-5554 (your data kept), `logcat -c`, cold start, then driven by `adb shell input tap`
with `uiautomator dump` to find each control. Read and navigate only, as you asked. The only write was starting a workout and discarding it.
No Delete / Remove / Generate / Regenerate / Import / Apply / "..." menu was tapped. Flows: Today -> Routine tab -> open the
"4-Day Upper/Lower Hypertrophy" routine -> Today -> Start workout (Upper A) -> Back -> Discard -> History tab -> a workout -> Smith Machine
Squat "Open progress" (chart) -> Profile -> Settings -> Routine -> "+ New routine" -> "From my history" (pick screen, nothing picked) -> back to Today.
Demo mode was already on (Green) on that emulator; I left it unchanged.

7 violations, all `DiskReadViolation` on the main thread. 0 disk-write, 0 network, 0 VM (leak) violations were logged.

| # | Our frame | Trigger | Class | In release? |
|---|---|---|---|---|
| 1, 2 | `AutoFitApplication.kt:130` (`getSharedPreferences`) <- `:128` <- `MainActivity.kt:37` | settings store on cold start | Real (our code, main thread) | Yes |
| 3 | `SharedPreferencesSettingsRepository.kt:93` (`read`) <- `:18` (init) <- `AutoFitApplication.kt:129` | same, first prefs load | Real | Yes |
| 4 | `AutoFitApplication.kt:86` <- `:83` <- `MainActivity.kt:66` | demo store | Real, debug-only | No |
| 5 | `DemoScenarioStore.kt:26` <- `:18` <- `AutoFitApplication.kt:85` | demo store prefs load | Real, debug-only | No |
| 6 | `AutoFitApplication.kt:186` (`filesDir`) <- `:185` <- `:217` <- `AutoFitNavHost.kt:575` | `AiUsageLog` when the Routine tab builds `RoutineViewModel` | Real, debug-only | No |
| 7 | `AutoFitApplication.kt:143` <- `:141` <- `AutoFitNavHost.kt:773` | session-flex store when the Workout screen opens | Real | Yes |

No violation was platform noise: every one has our frame as its cause. The logged `~duration` (79 to 1,779 ms) is StrictMode's
measure up to the next frame on a cold debug emulator, not the cost of the read itself. Not fixed, as the spec says.

## Choices beyond the spec

- Timed the **repository calls** the screens use (`observeCompletedWorkouts`, `observeExerciseHistory`, `getCompletedSessionsSince`,
  `getRecentCompletedWorkouts`, `observeRoutines` + `observeFolders`), not bare DAO calls, so Room's relation fetch and our mapping count too.
  The "one exercise's progress query" is `observeExerciseHistory`, because that is what the chart reads.
- Added data-size asserts to `QueryTimingTest`, so a fast time cannot come from an empty result.
- Also printed plans and indices for `routine_folders` and `master_exercises` (used by the timed paths).
- Searched for 3 extra secret patterns (`PRIVATE KEY`, `ghp_`, `xoxb-`); all 0.
- Used R8's `mapping.txt` as the evidence for removed classes, because class names in the release dex are obfuscated (a plain name search proves little).
- Ran `assembleRelease` again on the final tree to confirm the StrictMode code is stripped from release.
- `monkey-check.ps1` also warns (it does not refuse) when airplane mode is off, and takes an optional `-Seed`.
- Saved your "emulator-5554 is navigate/read only" rule as a memory for future sessions.

## Not verified

- **Monkey runs**: need the second emulator (owner checklist step 3). The script was not executed. Its refusal checks were not run either:
  running it with `ANDROID_SERIAL` unset would only test the refusal, but I did not run it at all to stay clear of emulator-5554.
- **perf-check re-run** (owner step 2): interactive (waits for Enter); not run.
- **StrictMode VM leak checks**: leaked closeables/SQLite objects are reported only when the object is garbage-collected, and I did not force a GC.
  0 reported in this walkthrough does not prove there are none. Activity leaks were not exercised either (no rotation, no repeated activity recreation).
- The release APK was inspected statically (manifest, resources, dex, mapping); it was not installed or run (that is the release smoke-test emulator's job).
- Import speed was measured on the desktop JVM, not on the phone.

# nfr-release report

Nothing is committed.

## Verify output (real)
- `assembleDebug`: BUILD SUCCESSFUL.
- `testDebugUnitTest`: 1,039 tests, 0 failures, 0 errors, 0 skipped (includes the new `NfrTokenBudgetTest`, `AiUsageLogTest` and two `usage` tests in `ClaudeAiClientTest`).
- `assembleDebugAndroidTest`: BUILD SUCCESSFUL.
- `lintDebug`: 2 errors, 100 warnings, 1 hint. Errors: `FlowOperatorInvokedInComposition` at `MainActivity.kt:38` (Correctness) and `ByteOrderMark` at `StrongCsvParser.kt:46` (Internationalization). No Security-category errors. Not fixed (the spec says the owner decides).
- Instrumented tests: **NOT RUN**. No emulator or device was connected (`adb devices` was empty), so `MathsTimingTest` has compiled but not executed.

## NFR-01 measured numbers
**Unmeasured.** The test is `app/src/androidTest/java/com/autofit/perf/MathsTimingTest.kt`. Its numbers go into the table in `nfr-evidence.md` once the owner runs it (command in that file). The evidence file has blanks for them; nothing was invented.

## NFR-02 measured
Pruned `recentWorkouts` for two full workouts (6 exercises x 4 sets): 1,223 characters, about 305 tokens, under the 350 budget (JVM test, measured). Real-call rows are the known 12 Nov numbers plus blanks for the owner.

## Token-logging design
- `AiUsage` (domain model, counts only) is an optional `usage` field on `AiOutcome.Success` and `Failure`; defaults keep every existing caller and test unchanged.
- `ClaudeAiClient` parses `usage.input_tokens`, `output_tokens`, `cache_read_input_tokens`, `cache_creation_input_tokens` from every successful HTTP response (also kept on max_tokens, refusal and parse failures, which still cost tokens). Missing fields count as 0; no `usage` gives null. Model strings untouched.
- `AiUsageLog` (data layer) appends CSV lines to `files/ai_usage.csv`: timestamp, call type, prompt version, attempt (1 or 2), four token counts, outcome. No payload, no key. `AutoFitApplication.aiUsageLog` is null unless `BuildConfig.DEBUG`, so release builds never write it. It is called per attempt from `CloudAiRepositoryImpl` (outcome is OK or the failure reason, so a repair shows as attempt 2) and from `ClaudeSwapAiService`.
- Settings has a Debug section with "Export AI usage", shown only when the log exists (debug). It shares the CSV through a `FileProvider` declared only in `app/src/debug/AndroidManifest.xml` (not exported) with `app/src/debug/res/xml/file_paths.xml`.

## Security audit
See `docs/reports/security-audit.md`. Summary: no secrets tracked, HTTPS only with timeouts, manifest components and permissions justified, AI controls mapped to tests, one fix (backup). Known, accepted: API key extractable from the APK (mitigations listed); Room unencrypted (SQLCipher is future work).

## Backup-rules change (the one behaviour change)
`data_extraction_rules.xml` (API 31+) and `backup_rules.xml` (API 26-30) now exclude the `database` and `sharedpref` domains from cloud backup. `<device-transfer>` includes both, so phone-to-phone moves still work. `allowBackup="true"` is kept.

## Perf script
`powershell -ExecutionPolicy Bypass -File scripts\perf-check.ps1` with the emulator running, the app installed and imported history present. It force-stops and starts `com.autofit/.MainActivity` 10 times, then reads meminfo, asks you to open History, does 10 swipes, reads gfxinfo and checks APK sizes. Writes `docs/reports/perf-results.md`. It never uninstalls, clears data or changes settings. Verified only that it parses (PowerShell parser, 0 errors); it has NOT been run.

## Choices beyond the spec
- Usage went on the existing `AiOutcome` as an optional field rather than a new wrapper type.
- Adherence review is not logged because that call does not exist in code yet.
- The FileProvider is in the debug source set only.
- `MathsTimingTest` stubs the repositories with `java.lang.reflect.Proxy` because the JVM `Fakes.kt` is not on the androidTest classpath. It measures the use cases and warm-up planner with an RHR snapshot present and no workout history, so the RIR path is not in the timing.
- The test cannot write `nfr-evidence.md` from the device; it prints the numbers to the instrumentation output and logcat (tag `NFR01`) instead.
- `NFR_MATHS_BUDGET_MS` and `NFR_HISTORY_TOKEN_BUDGET` were added to `AutoFitConstants.kt`.

## Could not verify
NFR-01 timing, the Export AI usage button on a device, the FileProvider share flow, the backup exclusion on a real backup/restore, and the perf script run.

## Files
Changed: `AutoFitApplication.kt`, `ClaudeAiClient.kt`, `ClaudeSwapAiService.kt`, `CloudAiRepositoryImpl.kt`, `AutoFitConstants.kt`, `AiOutcome.kt`, `SettingsScreen.kt`, `backup_rules.xml`, `data_extraction_rules.xml`, `app/src/debug/AndroidManifest.xml`, `ClaudeAiClientTest.kt`.
New: `AiUsageLog.kt`, `ShareAiUsage.kt`, `app/src/debug/res/xml/file_paths.xml`, `MathsTimingTest.kt`, `NfrTokenBudgetTest.kt`, `AiUsageLogTest.kt`, `scripts/perf-check.ps1`, `docs/reports/nfr-evidence.md`, `docs/reports/security-audit.md`, this report.


## Follow-up (13 Nov): maths timing realism, two lint errors

Changes (nothing else touched):
1. `MathsTimingTest`: stubs now return realistic data. Last session summary (1 day old, with RIR effort), a 7-day RHR baseline plus today's RHR, and 3 previous sets (weight, reps, RIR) per exercise, so all 6 exercises take the normal overload path (asserted non-null). One loop per flag, each asserted to produce its flag first: Green (RHR 56, RIR delta 0), Yellow (58, -0.5), Red (62, -1.5). 100 warm-up + 1,000 timed runs per flag; p95 < `NFR_MATHS_BUDGET_MS` asserted per flag and overall.
2. `MainActivity.kt`: theme flow wrapped in `remember(settings) { settings.observe().map { it.theme } }`.
3. `StrongCsvParser.kt`: `removePrefix` now uses the escaped BOM (backslash-u-F-E-F-F) instead of the literal invisible character (same behaviour).

Results:
- `assembleDebug`, `assembleDebugAndroidTest`: BUILD SUCCESSFUL.
- `testDebugUnitTest`: 1,039 tests, 0 failures, 0 errors, 0 skipped (existing BOM test passes).
- `lintDebug`: BUILD SUCCESSFUL, 0 errors (both previous errors gone), 100 warnings.
- Instrumented run on emulator-5554 (`adb install -r` + `am instrument`, no `connected*` task): OK (93 tests).

NFR-01 (budget 50 ms), debug build on the emulator:

| Flag | Median (ms) | p95 (ms) | Max (ms) |
|---|---|---|---|
| Green | 0.970 | 4.197 | 10.576 |
| Yellow | 0.730 | 2.979 | 7.099 |
| Red | 0.697 | 2.872 | 4.838 |
| Overall (3,000 runs) | 0.797 | 3.269 | 10.576 |

Worst p95 is about 8% of the budget. Not committed.

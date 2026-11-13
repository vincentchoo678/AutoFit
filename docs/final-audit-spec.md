# final-audit spec (efficiency and security check before the code freeze)

The first audit (nfr-release, 13 Nov morning) ran before demo-mode, history-routine, routine-folders (DB v13) and routine-drag. This one
re-checks the whole app and adds checks on the BUILT APKs. **Report first: fix nothing** except where a section says FIX. No schema change,
no AI change, no new runtime dependency. CLAUDE.md applies in full; never print the API key or any part of it.

## 1. Security, on the built release APK (`assembleRelease`, unsigned is fine)
Use the SDK's `apkanalyzer` (cmdline-tools) or `aapt2` if available; say which. Record command + result for each:
1. Merged release manifest: `android:debuggable` absent/false; no FileProvider; no `health.WRITE_RESTING_HEART_RATE`; the exported components
   are exactly the two from the first audit; `allowBackup` + the two backup-rule files reference the database/sharedpref exclusions.
2. Debug-only code really absent or unreachable in release: search the release dex for the demo-mode and debug classes / strings
   ("Demo mode", `DemoScenarioStore`, `DebugRhrSeeder`, `AiUsageLog`, "Export AI usage"). R8 may keep a class that is referenced but never
   created; then show the `BuildConfig.DEBUG` gate that keeps it unreachable (file:line). Anything reachable in release is a finding.
3. Strings: the release APK contains the API key by design (BuildConfig). Confirm ONLY by checking that a string with the prefix
   `sk-ant-` exists (print "present", never the value) and that no OTHER secret-looking strings exist (`AKIA`, `AIza`, `-----BEGIN`, `password=`).
4. Logging in release: list every log call that can still run when `BuildConfig.DEBUG` is false and what it can print.
5. Network: only `https://api.anthropic.com`; no cleartext; certificate handling is the platform default (no custom TrustManager or
   HostnameVerifier anywhere in the code).
6. New code since the first audit: demo override (debug-only wiring), `getCompletedSessionsSince` (must not be reachable from the AI
   payload path: show the call sites), payload change (custom names still filtered; show the test), folders and drag (drag data is the
   routine id only, `flags = 0`, so no data leaves the app).
7. `lintDebug` and `lintRelease`: errors (must be 0) and the count of Security-category warnings with each one listed.
8. SQL: confirm every DAO query uses Room bind parameters (no string-built SQL); list any `rawQuery` / `SupportSQLiteQuery` use.
Write the results as a dated **second table** appended to `docs/reports/security-audit.md` ("Re-audit 13 Nov, release APK").

## 2. Efficiency (measured, not guessed)
1. **StrictMode in debug builds (FIX, permanent, debug only):** in `AutoFitApplication`, when `BuildConfig.DEBUG`, enable a thread policy
   (disk reads, disk writes, network) and a VM policy (leaked closeables, leaked SQLite objects, activity leaks), `penaltyLog()` only (never
   `penaltyDeath`). Then drive the main flows on the emulator (open each tab, open a routine, start and discard a workout, open History and
   an exercise progress chart, open Settings, open the history pick screen) and list every StrictMode violation from logcat (tag
   `StrictMode`) with its stack frame in our code. Do not fix them; classify each as real (our code on the main thread) or platform noise.
2. **Database timings with a large data set (instrumented test, synthetic data only, never the owner's CSV):** build an in-memory database
   with 500 completed workouts x 6 exercises x 4 sets, then time (median of 20 runs): the History list query; one exercise's progress
   query; `getCompletedSessionsSince(56 days)`; `getRecentCompletedWorkouts(2)`; the routines + folders query. Record in a new section of
   `docs/reports/nfr-evidence.md`. Budget for each: 100 ms (constant `NFR_QUERY_BUDGET_MS`); assert it.
3. **Import speed:** time the pure parse + plan of a synthetic 6,200-row Strong CSV (JVM test), and record it. No budget assert, record only.
4. **Index check:** list the indices on `workout_logs`, `exercise_performances`, `saved_routines`; state whether each timed query uses one
   (`EXPLAIN QUERY PLAN` in the instrumented test, printed). Missing index = finding, not a fix.
5. Re-run `MathsTimingTest` (NFR-01) and record the numbers again.

## 3. Robustness (owner runs, see checklist): random UI stress test
Create `scripts/monkey-check.ps1`: refuses to run unless `ANDROID_SERIAL` is set and is NOT `emulator-5554` (the main emulator), then runs
`adb shell monkey -p com.autofit --throttle 150 --pct-syskeys 0 -s <seed> -v 5000`, saves the output to `docs/reports/monkey-<seed>.txt`,
and prints whether it found a crash or ANR. Script header: run it only on a throwaway emulator with airplane mode on (random taps can
delete data and could start billed AI calls).

## 4. Verification and report
`assembleDebug`, `assembleRelease`, `testDebugUnitTest`, `assembleDebugAndroidTest`, `lintDebug`, `lintRelease`; instrumented via
`adb install -r` + `am instrument` on emulator-5554 (NEVER a Gradle `connected*` task). Report `docs/reports/final-audit-report.md` with a
short summary at the top: findings by severity (high / medium / low / info) and a recommendation for each. Do not commit.

## 5. Owner checklist
1. Read the summary of `final-audit-report.md`; bring it to the design chat before fixing anything.
2. Re-run `scripts\perf-check.ps1` on the main emulator (History list keys are in now) and save it as `perf-results-debug-2.md`.
3. On the SECOND emulator (the release smoke-test one), airplane mode on, debug or release build installed with a profile set up:
   `$env:ANDROID_SERIAL="emulator-5556"` then `powershell -ExecutionPolicy Bypass -File scripts\monkey-check.ps1`. Run it with 2 seeds.

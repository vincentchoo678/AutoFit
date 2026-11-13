# Spec: nfr-release (NFR evidence, security audit, performance script)

Save as `docs/nfr-release-spec.md`. Run with `/implement-spec docs/nfr-release-spec.md`.
Report to `docs/reports/nfr-release-report.md`. Run order: NOW (before the supervisor meeting). The release build and README moved to `docs/release-docs-spec.md`. Rubric targets: A3 Reliability & performance (measured metrics), A6 Integration & deployment readiness.
NFRs from the Project I portfolio: NFR-01 maths < 50 ms; NFR-02 AI payload tokens; NFR-03 offline; NFR-04 biometric data stays local; NFR-05 Android 8.0+ (API 26).

## 0. Ground rules (repeat of CLAUDE.md, all apply)
- Follow `CLAUDE.md`. Do NOT change model strings in `ClaudeAiClient.kt`. Do NOT read `local.properties`. No test calls the real network.
- No behaviour changes to features (the only exception is the backup-rules fix in section 4.5). No schema change. Test-only dependencies allowed only if needed (state them); no runtime dependencies.
- Never commit a keystore, password or API key.
- Plan first: build types in `app/build.gradle.kts`, where AI responses are parsed (for `usage`), and which domain functions make up "readiness + overload".

## 1. NFR-01: maths timing (instrumented, on the emulator)
- A test that runs the full local pipeline for one session start (assess readiness with fake inputs, prescribe every exercise of a 6-exercise day incl. loadable weights and warm-ups) 1,000 times after 100 warm-up runs, and records median and p95 per run with `System.nanoTime()`.
- Assert p95 < `NFR_MATHS_BUDGET_MS` (50). Write the numbers to the test output and to `docs/reports/nfr-evidence.md`.

## 2. NFR-02: token usage
- Parse `usage.input_tokens`, `usage.output_tokens`, `usage.cache_read_input_tokens` and `usage.cache_creation_input_tokens` from every AI response (routine generation, swap, adherence review if it exists) into the AI outcome (data layer only; never shown to users).
- Debug builds only: append one line per call to a local file `files/ai_usage.csv` (timestamp, call type, prompt version, attempt number (1 or 2 = repair), input tokens, output tokens, cache read / write tokens, outcome; no payload content, no key), and a Settings (debug) button "Export AI usage" that shares it.
- JVM test: estimate the size of the pruned `recentWorkouts` part of the routine payload for two full workouts (characters / 4 as the documented approximation) and assert it is under `NFR_HISTORY_TOKEN_BUDGET` (350). This is the measurable part of NFR-02 that token pruning controls.
- In `docs/reports/nfr-evidence.md`: a table per call type with the measured tokens from at least 3 real calls (owner runs them, see section 6), and a paragraph explaining the difference between the pruned history (under 350) and the total request (allowed-name list + principles prompt), for the NFR-02 discussion with the supervisor.
  Known real numbers from the debug log (12 Nov, prompt v3): routine input about 7,750 tokens (Home) and 10,400 (Gym), output 1,300-2,300; repair calls: prompt v2 3 of 5 generations, v3 0 of 6. Put these in the table too.
- Prompt caching: NOT implemented (no `cache_control`). Add a short paragraph to the evidence file: the static system prompt (about 2,500 tokens) is above the 1,024-token minimum, but the cache lives 5 minutes and a user generates rarely, so a cache write (1.25x) would usually never be read; it would pay off only at scale, since every install shares one API key. Listed as future work.

## 3. NFR-03 / NFR-04 evidence
- NFR-03: a written offline test script in `docs/reports/nfr-evidence.md` (airplane mode: start, log, finish a workout; readiness; cached swap; local swap list; history; routine editing) with an expected result per step, for the owner to run and tick.
- NFR-04: list the existing tests that prove no RHR, readiness rows, measurements or custom names enter any AI payload (from the test inventory).
- NFR-05: confirm `minSdk = 26` (Android 8.0 is API 26) and state it in the evidence file.

## 4. Security audit (report first; fix only what is listed as a fix)
Write the findings to `docs/reports/security-audit.md` as a table: area, check, result, evidence (file:line or command output), action.
1. **Secrets:** `git ls-files` contains no `local.properties`, `*.jks`, `*.keystore` or anything under `docs/private/`; no `sk-ant` string in tracked files
   (search the working tree with `git grep`; do NOT print any match, only the file name). State plainly that the API key is extractable from the
   APK (BuildConfig) and list the mitigations: Console spend limit, key rotation, future backend proxy.
2. **Logging:** list every `Log.*` call and the injectable `log` lambdas; confirm none can print the key, headers, request bodies, the user's
   free text or health values, and that the AI diagnostics are `BuildConfig.DEBUG`-only.
3. **Network:** HTTPS only (no cleartext: `usesCleartextTraffic` absent or false, no network-security-config allowing cleartext); the only host is
   `api.anthropic.com`; timeouts set.
4. **Manifest:** every activity / alias / service / receiver with its `exported` value and why; every permission with its justification
   (debug-only Health Connect write permission stays in `src/debug`).
5. **Backup (FIX):** today `allowBackup="true"` with the template rules, so the Room database (readiness rows, body measurements) can go to
   Google cloud backup, which contradicts NFR-04 ("biometric data stays on the device"). Change `data_extraction_rules.xml` (API 31+) and
   `backup_rules.xml` (API 26-30) to EXCLUDE the `database` domain and the SharedPreferences files from `<cloud-backup>` / full backup, and keep
   `<device-transfer>` allowed (direct phone-to-phone move, no cloud). Keep `allowBackup="true"`.
6. **Data at rest:** Room is not encrypted (relies on Android file-based encryption and the app sandbox). Document; SQLCipher is future work.
7. **Android Lint:** run `.\gradlew.bat lintDebug`; list every Security-category and Correctness error (not warnings) with file:line. Fix nothing
   except what this section names; the owner decides the rest.
8. **AI-specific:** list the controls already in place with the test names that prove them (fail-closed name guardrail, structure checks,
   schema-enforced output, no free text in payloads, custom names excluded, pruned history). This is the "prompt-injection / hallucination"
   evidence for the report.

## 5. App performance script (owner runs it; no app code change)
Create `scripts/perf-check.ps1` (PowerShell, uses `adb` from PATH or `$env:LOCALAPPDATA\Android\Sdk\platform-tools`). It must not uninstall,
clear data or change settings. It writes `docs/reports/perf-results.md` with the device model, API level, date and:
1. **Cold start:** 10 runs of `adb shell am force-stop com.autofit` then `adb shell am start -W -n <launcher activity>`; parse `TotalTime`;
   report min / median / max. (Look up the launcher activity or alias in the manifest.)
2. **Memory:** after the last start and a 5 s wait, `adb shell dumpsys meminfo com.autofit`; report TOTAL PSS and Java / Native heap.
3. **Scrolling smoothness (History with the imported data):** `adb shell dumpsys gfxinfo com.autofit reset`, then the script prints "Open
   History and press Enter", performs 10 `adb shell input swipe` flings, then `dumpsys gfxinfo com.autofit` and reports total frames, janky
   frames and %, and the 50th / 90th / 99th percentile frame times.
4. **APK size** of the debug APK (and the release APK if it exists).
Document in the script header that debug builds are slower than release (so these are upper bounds).

## 6. Owner steps
1. Run the instrumented tests; copy the NFR-01 numbers into the evidence file if the test did not.
2. On the emulator (debug build): generate 3 routines and do 3 AI swaps; export AI usage; paste the numbers into `nfr-evidence.md`.
3. Run the offline script and tick each step.
4. Run `powershell -ExecutionPolicy Bypass -File scripts\perf-check.ps1` with the emulator running and the imported history present.
5. Read `docs/reports/security-audit.md` and bring any Lint security error or open decision to the design chat.

## 7. Verification and report
`assembleDebug`, `testDebugUnitTest`, `assembleDebugAndroidTest`, `lintDebug`; instrumented tests via `adb install -r` + `adb shell am instrument -w com.autofit.test/androidx.test.runner.AndroidJUnitRunner`
(NEVER a Gradle `connected*` task). Real counts, do not commit. Report: files, measured NFR-01 numbers, the token-logging design, the security
audit summary (link `security-audit.md`), the backup-rules change, and how to run the perf script.

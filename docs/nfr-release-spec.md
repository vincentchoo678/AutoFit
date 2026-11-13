# Spec: nfr-release (NFR evidence, release build, deployment documentation)

Save as `docs/nfr-release-spec.md`. Run with `/implement-spec docs/nfr-release-spec.md`.
Report to `docs/reports/nfr-release-report.md`. Run order: after the feature specs (last before the report). Rubric targets: A3 Reliability & performance (measured metrics), A6 Integration & deployment readiness.
NFRs from the Project I portfolio: NFR-01 maths < 50 ms; NFR-02 AI payload tokens; NFR-03 offline; NFR-04 biometric data stays local; NFR-05 Android 8.0+ (API 26).

## 0. Ground rules (repeat of CLAUDE.md, all apply)
- Follow `CLAUDE.md`. Do NOT change model strings in `ClaudeAiClient.kt`. Do NOT read `local.properties`. No test calls the real network.
- No behaviour changes to features. No schema change. Test-only dependencies allowed only if needed (state them); no runtime dependencies.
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

## 4. Release build (A6)
- `release` build type: R8/minify and resource shrinking ON, with keep rules for kotlinx.serialization DTOs, Room entities and anything reflective (verify the release APK runs: generate a routine with a fake key? No: the owner runs a real release build in section 6).
- Signing: read `storeFile`, `storePassword`, `keyAlias`, `keyPassword` from `local.properties` or environment variables if present; otherwise the release build is unsigned and the README explains how to sign. Add `*.jks` and `*.keystore` to `.gitignore`.
- `versionCode` / `versionName` = `1.0.0` for the submission build.
- `assembleRelease` must succeed (unsigned if no signing config).

## 5. Documentation (A6)
- `README.md` at the project root: what AutoFit is (3 lines), features, architecture overview (layers, hybrid boundary), requirements (Android Studio version, JDK 17, Android 8.0+/API 26, Health Connect), setup (`CLAUDE_API_KEY` in `local.properties`, never committed; spending limit advice), build and test commands (unit, instrumented), how to install the APK, how to use the debug test-data card for demos, known limitations (link PROJECT_STATE section 7), and a "Use of generative AI" section describing the workflow honestly (design specs and reviews in Claude chat, implementation by Claude Code, owner review and testing, the Claude API inside the app).
- `docs/user-guide.md`: a short end-user guide (first launch, readiness, starting a workout, swaps, history, routines, settings) with placeholders for screenshots.

## 6. Owner steps
1. Run the instrumented tests; copy the NFR-01 numbers into the evidence file if the test did not.
2. On the emulator (debug build): generate 3 routines and do 3 AI swaps; export AI usage; paste the numbers into `nfr-evidence.md`.
3. Build `assembleRelease`, sign it (README steps), install it on a SECOND emulator (a new AVD; never on the main Pixel 8 AVD, whose debug install and data must stay), and run a smoke test (profile, readiness, workout, swap, history). Note any crash (R8 keep rules) and bring it to the design chat.
4. Run the offline script and tick each step.

## 7. Verification and report
Build (debug and release), unit and instrumented tests, real counts, do not commit. Report: files, measured NFR-01 numbers, keep rules added, release build result, test counts.

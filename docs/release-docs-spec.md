# Spec: release-docs (release build, README, user guide)

Run with `/implement-spec docs/release-docs-spec.md` after nfr-release, BEFORE the 21 Nov code freeze (an R8 crash must be found in time).
Report to `docs/reports/release-docs-report.md`. **No schema change.** CLAUDE.md applies in full; never commit a keystore, password or key.
The current `release` block has `optimization { enable = false }`; turn it on with the keep rules below.

## 1. Release build (A6)
- `release` build type: R8/minify and resource shrinking ON, with keep rules for kotlinx.serialization DTOs, Room entities and anything reflective (verify the release APK runs: generate a routine with a fake key? No: the owner runs a real release build in section 6).
- Signing: read `storeFile`, `storePassword`, `keyAlias`, `keyPassword` from `local.properties` or environment variables if present; otherwise the release build is unsigned and the README explains how to sign. Add `*.jks` and `*.keystore` to `.gitignore`.
- `versionCode` / `versionName` = `1.0.0` for the submission build.
- `assembleRelease` must succeed (unsigned if no signing config).

## 2. Documentation (A6)
- `README.md` at the project root: what AutoFit is (3 lines), features, architecture overview (layers, hybrid boundary), requirements (Android Studio version, JDK 17, Android 8.0+/API 26, Health Connect), setup (`CLAUDE_API_KEY` in `local.properties`, never committed; spending limit advice), build and test commands (unit, instrumented), how to install the APK, how to use the debug test-data card for demos, known limitations (link PROJECT_STATE section 7), and a "Use of generative AI" section describing the workflow honestly (design specs and reviews in Claude chat, implementation by Claude Code, owner review and testing, the Claude API inside the app).
- `docs/user-guide.md`: a short end-user guide (first launch, readiness, starting a workout, swaps, history, routines, settings) with placeholders for screenshots.


## 2b. History list (small, measured problem)
Debug perf run (13 Nov): History scrolling had 23 % janky frames with 462 imported workouts. In `HistoryScreen.kt` the `LazyColumn` uses
`itemsIndexed(items)` with no keys. Give every item a stable `key` (month header: `"m-<yyyy-MM>"`, workout: `"w-<id>"`) and a
`contentType` ("month" / "workout"). Nothing else (no visual change, no ViewModel change). The release re-measure (owner checklist) shows
whether more is needed.

## 3. Verification and report
`assembleDebug`, `assembleRelease`, `testDebugUnitTest`, `assembleDebugAndroidTest`; instrumented tests via `adb install -r` + `am instrument`
(NEVER a Gradle `connected*` task). Do not install the release APK on the main emulator (same package, different signature). Report keep rules
added, APK sizes (debug vs release), test counts. Do not commit.

## 4. Owner emulator checklist
1. Build `assembleRelease`, sign it (README steps), install it on a SECOND emulator (a new AVD; never on the main Pixel 8 AVD, whose debug install and data must stay), and run a smoke test (profile, readiness, workout, swap, history). Note any crash (R8 keep rules) and bring it to the design chat.
2. Re-run `scripts/perf-check.ps1` against the release install on that second emulator and add the release numbers to `perf-results.md`.
3. Read README.md once as if you were the examiner: setup steps work from a clean clone.

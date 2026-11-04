# Spec: quality-tests (Room migration tests, ViewModel tests)

Save as `docs/quality-tests-spec.md`. Run with `/implement-spec docs/quality-tests-spec.md`.
Report to `docs/reports/quality-tests-report.md`. Run order: 5 of 5 (last, so the tests cover the final schema).

## 0. Ground rules (repeat of CLAUDE.md, all apply)
- Follow `CLAUDE.md`. **Test code only**: no production behaviour changes. If a test reveals a bug, STOP, report it, and do not fix it in this run (it gets its own small fix after review).
- Allowed new dependencies, TEST-ONLY (`testImplementation` / `androidTestImplementation`): `androidx.room:room-testing` (same version as Room), `androidx.test.ext:junit`, `androidx.test:runner`, `kotlinx-coroutines-test` (matching the coroutines version), only if not already present. Verify each version is the one matching the existing library versions (Room 2.8.5 etc.) and list them.
- Never weaken or delete existing tests.
- Plan first: which schema JSONs exist in `app/schemas/` (versions), where migrations are defined, which ViewModels take only domain interfaces (testable with fakes) and which need refactoring to be testable (do NOT refactor production code; skip those and list them).

## 1. Room migration tests (instrumented, `app/src/androidTest/`)
- `MigrationTestHelper` with the exported schemas.
- For each migration with an exported "from" schema (at least 4->5, 5->6, 6->7, 7->8; earlier ones if their schemas exist): create the old DB, insert realistic rows with raw SQL (a profile, a saved routine JSON, a completed workout with sets, a readiness row, measurements where they exist), run the migration with validation, then assert the data survived and the new columns have the expected defaults/back-fills (e.g. 6->7: `source = 'UNKNOWN'`, `routineId` back-filled to the active routine; 7->8: `isCustom = 0`).
- One test runs the whole chain from the oldest exported version to the latest and opens the real database class with all migrations (catches a missing registration).
- Owner runs these with `.\gradlew.bat connectedDebugAndroidTest --console=plain` on the running emulator; Claude Code runs them too if an emulator/device is connected, otherwise says so.

## 2. ViewModel tests (JVM, `app/src/test/`)
Use `kotlinx-coroutines-test` (`StandardTestDispatcher`, `Dispatchers.setMain`) and the existing fakes. Cover, where the ViewModel is constructible with fakes:
- **WorkoutViewModel:** assesses readiness exactly once per session start (also across a simulated recomposition: calling the state again does not re-assess); Finish saves exactly one readiness row and only working sets (no warm-ups); Discard saves none; resume rebuilds ticked sets from logged sets; swap confirm never caches a manual pick.
- **RoutineViewModel:** Generate saves a NEW routine (old one kept); "Keep current" leaves the active one; a generation failure exposes the friendly message and saves nothing; auto-start runs once.
- **ReadinessViewModel:** opening assesses and saves nothing.
- **TodayViewModel:** unfinished-workout card states (recent / stale / none).

## 3. Verification and report
- `.\gradlew.bat assembleDebug --console=plain`, `.\gradlew.bat testDebugUnitTest --console=plain`, and `connectedDebugAndroidTest` if a device is connected.
- Report: dependencies added (exact versions), migrations covered, ViewModels covered and the ones skipped (why), JVM and instrumented test counts, any bug found (not fixed). Do not commit.

## 4. Owner steps
1. Start the emulator, run `.\gradlew.bat connectedDebugAndroidTest --console=plain`, note the result (number of instrumented tests, pass/fail).
2. Use the counts in the report's testing chapter: unit tests (JVM), ViewModel tests, migration tests (instrumented), plus the manual emulator checklists.

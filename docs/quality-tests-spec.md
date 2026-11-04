# Spec: quality-tests (database tests, ViewModel tests, test inventory)

Save as `docs/quality-tests-spec.md` (replaces the earlier version). Run with `/implement-spec docs/quality-tests-spec.md`.
Report to `docs/reports/quality-tests-report.md`. Run order: last, after every feature is committed (schema v8).

## 0. Ground rules (repeat of CLAUDE.md, all apply)
- Follow `CLAUDE.md`. **Test code only.** No production behaviour changes. If a test reveals a bug, STOP adding tests for that area, mark the test `@Ignore("BUG: <one line>")` with a clear message, list it in the report, and do NOT fix production code in this run (each bug gets its own small fix after review).
- The only production change allowed: making a class constructible in tests WITHOUT changing behaviour (e.g. a constructor parameter with the current value as default, such as an injectable dispatcher or clock). List every such change in the report. If more than that is needed, skip that ViewModel and say why.
- Allowed new dependencies, TEST-ONLY (`testImplementation` / `androidTestImplementation`), only if not already present: `androidx.room:room-testing` (same version as Room, 2.8.5), `androidx.test.ext:junit`, `androidx.test:runner`, `androidx.test:core`, `kotlinx-coroutines-test` (same version as the coroutines already used), and, for section 4 only, `androidx.compose.ui:ui-test-junit4` + `debugImplementation androidx.compose.ui:ui-test-manifest` from the existing Compose BOM. Check each version on Maven Central and against the libraries in use; list them.
- Never weaken or delete existing tests. Do not touch `ClaudeAiClient.kt` or `local.properties`; no test may call the real network.
- Plan first: exported schema versions in `app/schemas/`, where migrations and the database class live, the ViewModels and their constructor dependencies (which are domain ports with existing fakes, which need Android types), and any `Dispatchers.Main` / `System.currentTimeMillis()` / `LocalDate.now()` use that blocks deterministic tests.

## 1. Room migration tests (instrumented, `app/src/androidTest/`)
`MigrationTestHelper` with the exported schemas. For each migration whose "from" schema JSON exists, create the old database, insert realistic rows with raw SQL, migrate with validation, and assert:
- **4 -> 5:** sets keep their values; `targetRir` is null for old rows.
- **5 -> 6:** `body_measurements` exists with the index; nothing else changed.
- **6 -> 7:** the active routine is kept and still active; `source = 'UNKNOWN'` on old routines; `workout_logs.routineId` back-filled with the routine active at migration; with NO active routine it stays null.
- **7 -> 8:** `isCustom = 0` on every existing exercise; history rows untouched.
- Earlier steps (1 -> 2 ... 3 -> 4) if their schemas exist, including 3 -> 4 clearing the old profile row (documented).
- **Full chain:** from the oldest exported version to 8, then open the real database class with ALL registered migrations (catches a migration that exists but is not registered).

## 2. DAO / SQL rule tests (instrumented, in-memory Room)
These rules live in SQL and are currently only checked by hand:
1. **Progression reads use completed workouts only:** `getLastPerformanceForExercise` / `getRecentPerformancesForExercise` ignore an unfinished workout that is newer than the last completed one.
2. **"Previous" sets** exclude the current session and unfinished ones.
3. **`setActive`** leaves exactly one active routine (transaction), also when called twice quickly.
4. **Seed sync** never updates or deletes `isCustom = 1` rows; a seed name colliding with a custom one is skipped.
5. **Deleting a routine** leaves its workouts (`routineId` stays, no foreign key cascade); deleting a workout cascades its sets.
6. **Custom exercise delete guard:** the delete path refuses an exercise with logged sets (the `RESTRICT` foreign key and the app check agree).
7. **Readiness rows:** one row per date (unique index); two finishes on the same day keep one row and the streak value the repository computes.
8. **History order and "Last done":** ordered by `completedAtMillis`; a manually backdated workout sorts into its real position and does not become "last".
9. **Unfinished detection:** `getNewestUnfinished` returns the newest row with `completedAtMillis IS NULL`.

## 3. ViewModel tests (JVM, `app/src/test/`)
`kotlinx-coroutines-test` (`StandardTestDispatcher`, `Dispatchers.setMain`), existing fakes, a fixed clock/date where the class allows it. Cover what is constructible:
- **WorkoutViewModel**
  - Readiness is assessed exactly once per session start (state re-collection / simulated rotation does not re-assess).
  - Finish (automatic times) saves exactly one readiness row and only working sets (warm-ups never reach the repository).
  - Finish with manual times on an earlier day saves NO readiness row; same day saves one; invalid times do not finish.
  - Discard saves nothing and deletes the session.
  - Resume rebuilds ticked sets from logged sets; extra logged exercises are appended.
  - Barbell prescription is snapped to a loadable weight with the session's plates; a dumbbell exercise keeps 1.25 kg rounding; a bodyweight exercise pre-fills reps.
  - Swap: a manual pick is never cached; swapping away from a custom exercise makes no AI call.
  - Rest: +5 / -5 change the end time; a change published by the notification holder (+15 s, Skip) is adopted; the natural end does not double-vibrate when the background alert will fire (use the existing pure decision function through the ViewModel).
  - Warm-ups: collapse toggles, auto-collapse after the last tick, never counted in the progress value.
- **RoutineViewModel:** Generate saves a NEW routine (old one kept); "Keep current" leaves the active one; a failure exposes the friendly message and saves nothing; auto-start runs once.
- **ReadinessViewModel:** opening assesses and saves nothing; re-opening on a red day does not change the stored streak.
- **TodayViewModel:** unfinished-workout card (none / recent / stale / stale with 0 sets auto-discarded); Up next follows the ACTIVE routine.
- **WorkoutSummaryViewModel:** PR count; the completion animation "played" flag is set once and survives a recreated ViewModel with the same saved state.
- **SettingsViewModel (or equivalent):** the last plate cannot be removed; rest defaults clamp to 0:30-5:00; theme choice round-trips.
- **Library / custom exercise ViewModel:** create validation (name rules), delete blocked when used.
Skipped ViewModels: list them with the reason.

## 4. Compose UI smoke tests (instrumented, optional; do them only if sections 1-3 are done)
With `createComposeRule` and fake state (no real database or network), 4 tests: Readiness shows the flag headline and a "Based on" row; the Workout screen shows "Finish workout" at the bottom and tapping it opens the Finish sheet; the warm-up header collapses its rows; the Summary in reduced-motion mode shows the final volume immediately.

## 5. Test inventory for the report
Write `docs/reports/test-inventory.md`: a table of every test class grouped by area (overload, bodyweight, readiness, swap/AI guardrails, token pruning, history/PRs, routines, resume, warm-ups/plates/loadable weights, settings, formatters/presentation text, mappers, migrations, DAO rules, ViewModels, UI smoke), with the number of tests in each and one line on what it proves. Mark JVM vs instrumented. End with the totals. Generate the counts from the test result XML, not by hand.

## 6. Verification and report
- `.\gradlew.bat assembleDebug --console=plain`
- `.\gradlew.bat testDebugUnitTest --console=plain`
- `.\gradlew.bat connectedDebugAndroidTest --console=plain` if an emulator or device is connected; otherwise say so (the owner runs it).
- Report: dependencies added (exact versions), testability changes to production code (if any), migrations and SQL rules covered, ViewModels covered and skipped, bugs found (ignored tests), JVM and instrumented counts. Do not commit.

## 7. Owner steps
1. Start the emulator (leave the app installed), run `.\gradlew.bat connectedDebugAndroidTest --console=plain`, note the result.
2. If any test is marked `@Ignore("BUG: ...")`, bring the report to the design chat before committing.
3. Use `docs/reports/test-inventory.md` for the report's testing chapter, together with the manual emulator checklists from each spec.

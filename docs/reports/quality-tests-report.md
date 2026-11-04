# quality-tests report

Spec: `docs/quality-tests-spec.md`. Test code only; not committed. `ClaudeAiClient.kt` and `local.properties` untouched; no test calls the network.

## Verify (real results)
- `.\gradlew.bat assembleDebug` -> BUILD SUCCESSFUL.
- `.\gradlew.bat testDebugUnitTest` -> BUILD SUCCESSFUL: **524 JVM tests, 0 failed, 2 ignored** (was 485 before this run).
- `.\gradlew.bat connectedDebugAndroidTest` (emulator `Pixel_8(AVD) - 17` was connected) -> BUILD SUCCESSFUL: **31 instrumented tests, 0 failed, 1 ignored** (10 migration, 16 DAO/SQL, 4 UI smoke, 1 template).
- Totals and the per-class table: `docs/reports/test-inventory.md` (generated from the result XML).

## Dependencies added (all test-only)
| Dependency | Version | Why |
|---|---|---|
| `androidx.room:room-testing` (androidTest) | 2.8.5 (= Room in use) | `MigrationTestHelper` |
| `androidx.test:runner` (androidTest) | 1.7.0 | instrumentation runner |
| `androidx.test:core` (androidTest) | 1.7.0 | test context |
| `org.jetbrains.kotlinx:kotlinx-coroutines-test` (test and androidTest) | 1.10.2 (= coroutines in use) | `Dispatchers.setMain`, virtual time |
Versions checked against Google Maven / Maven Central (runner and core 1.7.0 are the latest stable; the latest "release" tag there is an alpha, which I did not use).
Already present and kept: `androidx.test.ext:junit` 1.2.1, `ui-test-junit4` (Compose BOM), `ui-test-manifest` (debug).
**One version bump of an existing test dependency:** `androidx.test.espresso:espresso-core` 3.6.1 -> **3.7.0**. On this API 37 emulator, Compose UI tests crashed with `NoSuchMethodException: android.hardware.input.InputManager.getInstance` (the older Espresso uses a removed hidden API); 3.7.0 fixed it.
Build config: `app/build.gradle.kts` also adds `app/schemas` to the `androidTest` assets so `MigrationTestHelper` can read the exported schema JSON.

## Production code changes (testability only, no behaviour change)
1. `AppDatabase.MIGRATIONS` (a public `Array<Migration>` in the companion) lists the seven migrations, and `buildDatabase` now calls `addMigrations(*MIGRATIONS)` with exactly that list. The migration tests use the same array, so a migration that exists but is not registered breaks the full-chain test.
Nothing else was needed: ViewModels were already constructible from domain ports (the rest notifier and `viewModelScope` dispatcher are injectable).

## Migrations covered (instrumented, real exported schemas, validated against the target schema)
1->2, 2->3, 3->4 (profile row cleared, `requiredEquipment` default, ids kept), 4->5 (values kept, `targetRir` NULL), 5->6 (`body_measurements` + index, nothing else changed), 6->7 (active routine kept and still active, `source = UNKNOWN`, `routineId` back-filled; no active routine -> stays NULL), 7->8 (`isCustom = 0`, history untouched), the registration/contiguity check, and the full chain 1 -> 8 followed by opening the real `AppDatabase` with the production list and reading through its DAOs.

## SQL rules covered (instrumented, in-memory Room)
All nine: completed-only progression reads; "previous" sets exclude the current and unfinished sessions; `setActive` leaves one active (also for two racing calls); seed sync never updates/deletes custom rows and skips a name clash (and is idempotent, updates library rows in place); deleting a routine keeps its workouts, deleting a workout cascades its sets; custom delete guard (the RESTRICT foreign key throws and `CustomExerciseManager` returns Blocked; an unused one deletes); one readiness row per date, same-day Red twice keeps one row and the streak counts on (documented behaviour); history ordered by completion and a backdated workout is not "last done"; `getNewestUnfinished`.

## ViewModels
Covered: `WorkoutViewModel` (18 tests: readiness assessed once, finish automatic = one readiness row and only working sets, manual earlier day = none, manual today = one, invalid times do not finish, discard, resume + appended exercises, barbell snapped / dumbbell unchanged / bodyweight pre-fill, swap manual pick never cached, no AI call from a custom exercise, rest +/-5, +15s and Skip adopted from the shared holder, no double vibration in the background, defaults from settings, warm-up collapse / auto-collapse / never counted), `RoutineViewModel` (3), `ReadinessViewModel` (1), `TodayViewModel` (6: none / recent / stale / stale with 0 sets auto-discarded, Up next follows the active routine only), `WorkoutSummaryViewModel` (3), `SettingsViewModel` (3: last plate, rest clamp, theme), `LibraryViewModel` + `CustomExerciseManager` (2: name rules, delete blocked when used).
Skipped, with reasons:
- **"Auto-start runs once"** (RoutineViewModel item): it lives in `AutoFitNavHost` (a back-stack saved-state flag in the composable), not in the ViewModel, so it is not unit-testable without the navigation graph; left to the emulator checklist.
- Other ViewModels (History, Measurements, ExerciseProgress, ExerciseDetail, ProfileSetup) were not in the spec's list.

## Compose UI smoke tests (section 4, done)
Readiness shows the "Fatigued" headline and a "Based on" row; Workout shows "Finish workout" at the bottom and tapping it opens the Finish sheet (hosted with a local state, since the real sheet is shown by `WorkoutScreen`/ViewModel); the warm-up header collapses and re-opens its rows; the Summary in reduced-motion mode (clock starting at its end) shows the final volume. The last one is ignored, see the bug below.

## Bugs found (tests marked `@Ignore("BUG: ...")`; production code NOT fixed, per the spec)
1. **Completion animation final state shows 99.7% of the volume.** The count-up runs 850-1550 ms but the animation clock ends at 1500 ms (`COMPLETION_END_MS`), so in the final state (after the animation, after a tap-to-skip, and in reduced-motion mode) `countUpProgress` is 0.93 and a 2,340 kg session reads **2,334**. Reproduced by `SmokeTest.summary_inReducedMotionMode_showsTheFinalVolumeImmediately` (instrumented) and `CompletionTimelineTest.countUp_isCompleteAtTheEndOfTheClock` (JVM). Small fix: make the count-up finish by the end of the clock (for example shorten it to 650 ms or end the clock at 1550 ms) and have the final state use the exact total.
2. **The "completion animation played" flag is not saved state.** It is a plain field on `WorkoutSummaryViewModel`, so a ViewModel recreated after process death replays the animation. `ViewModelsTest.summary_completionAnimationFlag_survivesARecreatedViewModel` is ignored. Small fix: keep the flag in `SavedStateHandle`.
Both come from the earlier workout-refinements run. Bring this report to the design chat before committing (owner step 2).

## Other notes
- Test helpers: `app/src/test/java/com/autofit/testing/Fakes.kt` (shared fakes, a `MainDispatcherRule` with an eager test dispatcher, an in-memory `SharedPreferences`).
- Existing tests were not changed, weakened or deleted.
- Instrumented tests ran only on this one emulator (Pixel_8, API 37). They have not been run on a physical device or other API levels.

## Follow-up: the two bugs are fixed
1. **Completion animation final value.** `COUNT_UP_MS` is now `COMPLETION_END_MS - CHECK_END_MS` (650 ms: the count-up fills the 850-1500 ms settle phase and is complete when the clock ends). `CountUpVolume` also shows the exact total whenever there is no clock or the clock has finished (end of animation, tap-to-skip, reduced motion, replay), so the final state never shows an interpolated value.
2. **Played flag survives process death.** `WorkoutSummaryViewModel` takes a `SavedStateHandle` (default `SavedStateHandle()` so plain construction still works) and keeps `completionPlayed` in it; the factory builds it from the `CreationExtras`.
3. Removed `@Ignore` from `SmokeTest.summary_inReducedMotionMode_showsTheFinalVolumeImmediately`, `CompletionTimelineTest.countUp_isCompleteAtTheEndOfTheClock` and `ViewModelsTest.summary_completionAnimationFlag_survivesARecreatedViewModel`. Assertions are unchanged; the only edit to the last one is its setup, which now creates one `SavedStateHandle` and passes it to both ViewModel instances (the "same saved state"). `COUNT_UP_MS` was 700 before, so `CompletionAnimationTest` is unaffected.
Results after the fix: `assembleDebug` OK; `testDebugUnitTest` 524 tests, 0 failed, 0 ignored; `connectedDebugAndroidTest` (Pixel_8 AVD) 31 tests, 0 failed, 0 ignored. Not committed. `docs/reports/test-inventory.md` regenerated from the result XML.

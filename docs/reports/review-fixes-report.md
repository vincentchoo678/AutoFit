# review-fixes report

| | |
|---|---|
| Date | 13 November 2026 |
| Spec | `docs/review-fixes-spec.md` |
| Source review | `docs/reports/code-review-fable.md` (commit `2fe0b18`) |
| Committed | No |
| Schema / dependencies / model strings | Unchanged / none added / untouched (`git diff` shows the two `MODEL_*` lines only as context) |
| `local.properties`, `docs/private/` | Not opened |

Paths are relative to `app/src/main/java/com/autofit/` unless they start with `app/` or `docs/`.

## 1. Finding -> change -> test

| Finding | Change | Test |
|---|---|---|
| **H1** free-text day name in the AI payload | `data/ai/dto/RoutineGenerationDtos.kt`: `CompressedWorkoutDto` now carries `exercises` only (`day` and `date` removed; the list stays newest first). `data/ai/RoutinePayloadBuilder.kt` no longer reads `routineDayName` / `completedAt`. `data/repository/ImportRepositoryImpl.kt` comment corrected (imported workouts reach the payload as exercise summaries only). The prompt text never named `day` or `date`, so **`ROUTINE_PROMPT_VERSION` stays 3; the payload is "payload v2"**. | New `RoutinePayloadHistoryTest.dayNamesAndDates_neverAppearInTheSerializedPayload` (custom day name and a Strong-style import name are absent from the full serialized payload; no `"day"` / `"date"` key; no date string). `NfrTokenBudgetTest` passes (the history is smaller). `RoutinePromptReportTest` fixture updated to the new DTO. |
| **M2** Yellow +1 rep could pass `repRangeHigh` | `domain/overload/BodyweightOverload.kt` `PrescribeOverloadUseCase.compute`: new `capYellowAtRangeTop`. When the weighted rule gives Yellow `INCREASE_REPS` and `lastReps + 1 > repMax` it becomes `MAINTAIN`, same weight, same reps, rationale "Moderate fatigue: weight and reps held at the top of the range." Applied before the barbell snap. The beginner and bodyweight paths already capped and are unchanged. | New `ReviewFixesOverloadTest`: `yellow_rirMet_atTheTopOfTheRange_holdsRepsAndWeight`, `yellow_rirMet_oneBelowTheTop_stillAddsOneRep`, `yellow_atTheTop_withBarbellSnap_keepsTheLoadableWeight`, `green_isNotAffectedByTheYellowCap` (missing test 3). |
| **M3** beginner barbell snap started from the wrong weight | Same `compute`: when `prescribeBeginner` produced the result, the snap base is the top working weight of `previousSets` (the beginner rule's own base). The weighted path still uses `log.lastWeightKg`. `percentChange` is computed against the same base. | `ReviewFixesOverloadTest`: `beginner_barbell_lighterLastSet_isPrescribedAbove60` (60, 60, 50 kg at the top of 8-12 -> above 60), `beginner_dumbbellTwin_goesTheSameDirection`, `beginner_barbell_hold_staysAtTheTopWeight_notTheBackOffSet` (missing test 4). |
| **M4** "Save it" filed today's readiness against an old workout | `domain/workout/ResumeLogic.kt` `SaveUnfinishedWorkoutUseCase`: new `zone` parameter (default system zone). If the workout's last set (or its start, when no set time exists) is not on `today`, it only completes the workout: no assessment, no readiness row. Otherwise the code runs as before, and demo mode still saves nothing. | `ResumeLogicTest`: new `saveIt_workoutFromTwoDaysAgo_completesButSavesNoReadinessRow`, new `saveIt_workoutWhoseLastSetIsToday_savesOneRowAsBefore`; `DemoModeTest.saveUnfinished_withActiveScenario_savesNoReadinessRow` still passes. |
| **M5** finish not idempotent | `presentation/workout/WorkoutViewModel.kt`: `finishing` flag, set before the finish coroutine launches. `onConfirmFinish` and `completeWorkout` return straight away if `finishing` or `isCompleted` is set. | `WorkoutViewModelTest.finish_calledTwice_finishesOnce_savesOneRow_andARedDayCountsAsStreakOne` (missing test 5). It holds the first finish inside `completeWorkout`, taps again while it is in flight and once more after it completes, then checks one completion, one readiness save and streak 1 on a Red day. I confirmed the test **fails without the fix**: I put the original ViewModel back temporarily and got "19 tests completed, 1 failed", then restored the fix. |
| **M1** adherence revision documented as built | `CLAUDE.md` section 1 (c), rule 1's adherence sentence, rule 8, and `docs/training-principles.md` (lines 10, 29, 113) are now marked **planned, not built (pending supervisor approval)**. The design text is kept. `domain/repository/CloudAiRepository.kt` comment now describes the two operations that exist. | Docs only. |
| **I4** permission wording | CLAUDE.md rule 5: "from the readiness screen or the Today card, on user tap". | Docs only. |
| **I1** indirect influence | CLAUDE.md section 1: new sentence. The AI's structure (rep range, target RIR, sets) bounds the local maths indirectly and is range-checked locally. | Docs only. |
| **I2** date in payload | Dropped together with H1. CLAUDE.md rule 1 now lists name, top weight, rep range, average RIR and set count (no day, no date). | Covered by the H1 test. |
| **L1** `valueOf` on stored enums | `data/local/converter/AutoFitTypeConverters.kt`: exhaustive `when` both ways for `ReadinessFlagDb` (an unknown value becomes `YELLOW`, matching rule 6) and `SwapSource` (an unknown value becomes `CLOUD_AI`). The stored strings are unchanged. | New `AutoFitTypeConvertersTest` (round trip, unchanged stored strings, unknown -> default). |
| **L3** cancellation swallowed | `domain/readiness/AssessReadinessUseCase.kt`: each of the three broad catches now rethrows `CancellationException` first. | Existing `AssessReadinessUseCaseTest` still passes. |
| **L6** locale-dependent formatting | `Locale.US` added in `CalculateProgressiveOverloadUseCase.kt` (3), `BodyweightOverload.kt` (2), `EvaluateReadinessUseCase.kt` (4), `data/mapper/ReadinessMappers.kt` (2) and `domain/workout/WorkoutHelpers.kt` `formatClock` (2; the review did not list it, but it is a `String.format` in `domain/`). | Existing rationale and clock tests still pass. |
| **L7** bodyweight deload text | "volume at 70%" removed. The text is now "Deload: reps -20%." The now-unused `roundToInt` import is removed. | `BodyweightOverloadTest.deload_usesRepFactor_andTheWeightedVolumeRule` asserted the old wording ("70%"). I updated the assertion to the new behaviour (contains "reps -20%", no "volume") rather than deleting it. |
| **L8** AI casing kept | `RoutineValidationResult` gains `canonicalNames` (lower-cased name -> master row name), filled by `ValidateGeneratedRoutineUseCase`. `CloudAiRepositoryImpl` renames each item to its canonical name only after every check has passed. | New `CloudAiRepositoryRepairTest.aValidatedName_isStoredWithTheLibraryCasing`. |
| **L10** (part) | `AutoFitConstants`: `AI_HISTORY_WORKOUTS = 2`, `AI_CONNECT/WRITE/READ/CALL_TIMEOUT_SECONDS` (15/30/90/120), `AI_MAX_TOKENS_SWAP = 4096`, `AI_MAX_TOKENS_ROUTINE = 8192`. `ClaudeAiClient` reads them. `RoutinePayloadBuilder` no longer has the widenable `recentWorkoutLimit` parameter (no caller passed it). | `RoutinePayloadHistoryTest.twoWorkoutLimitIsUnchanged` and the AI client tests pass. |
| **L11** comments | `ClaudeAiClient` header (the old "PREREQUISITES ... your FYP" text) and the model-tiering comment rewritten as short WHY comments. `AutoFitConstants`: bodyweight range comment corrected to 8-14 / 12-18; the "Training principles" header moved above the constants it describes and set to v0.5. `ReadinessHistoryEntity` and `ExerciseSwapCacheEntity` (it pointed at the unused `incrementTimesUsed`; now `incrementTimesUsedForPair`) and `CloudAiRepository` comments tidied. | n/a |
| **L14** (part) | `ExampleUnitTest` and `ExampleInstrumentedTest` deleted. | n/a |

## 2. Verify output (real, filtered)

| Command | Result |
|---|---|
| After each part: `.\gradlew.bat assembleDebug testDebugUnitTest` (filtered to the touched packages for parts 1–3 and 5, full suite for part 4) | quiet, exit 0 each time |
| `.\gradlew.bat assembleDebug assembleRelease testDebugUnitTest assembleDebugAndroidTest --rerun-tasks` (first full run) | `BodyweightOverloadTest > deload_usesRepFactor_andTheWeightedVolumeRule FAILED`, `1156 tests completed, 1 failed`, `BUILD FAILED in 5m 36s`: the L7 wording assertion, fixed as described above |
| `.\gradlew.bat assembleDebug assembleRelease testDebugUnitTest assembleDebugAndroidTest` (after the fix) | `> Task :app:assembleDebug`, `> Task :app:assembleDebugAndroidTest`, `> Task :app:assembleRelease`, `> Task :app:testDebugUnitTest`, **`BUILD SUCCESSFUL in 17s`** |
| Unit-test result files (`app/build/test-results/testDebugUnitTest`) | 108 suites, **1156 tests, 0 failures, 0 errors, 0 skipped** (review baseline: 1139; +17 new tests, -1 template test) |
| Compiler warnings | Only the existing `rememberSwipeToDismissBoxState` deprecation warnings in screens I did not touch. None in changed files. |
| `adb devices` | **empty: no emulator or device attached.** The instrumented run was not done (see section 4). |

## 3. Choices beyond the spec

- **M2, `topOfRange` not set.** That flag is documented as REPS-basis only and drives the bodyweight "add load" callout,
  so setting it on a weighted result would show the wrong title. The held prescription uses the existing MAINTAIN
  callout.
- **M2, reps already above the range** (e.g. a log of 12 on a 6-10 exercise, possible after a routine change): Yellow
  holds at the logged reps instead of cutting them back to the range top. The spec says "same reps", and a cut belongs
  to Red.
- **M4, no assessment for a non-today save.** The assessment is only needed for the row, so the Health Connect read is
  skipped as well.
- **M4/M5 test fixtures.** `ResumeLogicTest.saveIt_completesAtTheLastSetAndSavesOneReadinessRow` and
  `DemoModeTest.saveUnfinished_*` used a `today` that did not match the workout's day. Under the new rule that
  correctly means "no row", so the fixtures now pass the workout's own day and an explicit UTC zone. The assertions
  are unchanged.
- **L1 default for `ReadinessFlagDb`**: `YELLOW`, so a corrupt row can never read as Green (rule 6).
- **L6** also covers `formatClock` in `domain/workout/WorkoutHelpers.kt`, the one other `String.format` in `domain/`.
  `EvalSummary` already uses `Locale.ROOT` and was left alone.
- **L8 vs rule 3** ("never auto-correct one entry"): only names that already matched exactly one master row (case-insensitively) are rewritten,
  and only their casing changes. Unknown names still reject the whole routine.
- `CLAUDE.md` section 1 (c) is marked inline, and the design text is kept word for word.

## 4. Not verified

- **Instrumented tests**: no device was attached (`adb devices` printed an empty list), and I did not start the owner's
  emulator. The androidTest APK builds. To run them:
  ```
  .\gradlew.bat assembleDebug assembleDebugAndroidTest
  adb -s emulator-5554 install -r app\build\outputs\apk\debug\app-debug.apk
  adb -s emulator-5554 install -r app\build\outputs\apk\androidTest\debug\app-debug-androidTest.apk
  adb -s emulator-5554 shell am instrument -w com.autofit.test/androidx.test.runner.AndroidJUnitRunner
  ```
  The one androidTest change is the deletion of `ExampleInstrumentedTest`. No Room schema or DAO changed.
- **Live API**: not called. The input-token drop from H1 is expected to be small (two day names and two dates per
  generation).
- **Owner emulator checklist** (spec section 9) is still for the owner: (1) generate with logcat open, (2) demo Yellow at the
  top of the range keeps reps at the top, (3) a quick double tap on Finish gives one workout and an unchanged streak.

## 5. Future work (post-freeze, untouched)

L2 (presentation imports `HealthConnectManager` / `DebugRhrSeeder`), L4 (non-atomic multi-step writes), L5 (`runBlocking`
in `MainActivity`), L9 (Cancel does not cancel the HTTP call), L12 (dead DAO/repository methods), L13 (long files,
duplicated prescription inputs in `ScenarioPreview`). Remaining parts of L10 (`RoutineStructure.kt:51`,
`WorkoutHelpers` bounds, `SessionSummary` clamp, the `"Bodyweight"` literal) and L14 (fake streak rule, timing tests
outside any gate). Missing test 2 (rule 7 at ViewModel level). I5 small items.

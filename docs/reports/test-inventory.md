# Test inventory

Generated from the test results, not by hand: JVM counts from the result XML in `app/build/test-results/testDebugUnitTest`,
instrumented counts from `adb shell am instrument -w -r com.autofit.test/androidx.test.runner.AndroidJUnitRunner` (unique test names per class;
never a Gradle `connected*` task). The one-line descriptions are written by hand; the numbers are not. Regenerated 13 Nov 2026 (ai-evaluation spec).

## Overload

| Class | Kind | Tests | Ignored | What it proves |
|---|---|---:|---:|---|
| `CalculateProgressiveOverloadUseCaseTest` | JVM | 10 | 0 | the weighted progression maths: green 2.5-5%, yellow hold, red -15%, deload -20%/70% volume |

## Bodyweight progression

| Class | Kind | Tests | Ignored | What it proves |
|---|---|---:|---:|---|
| `BodyweightOverloadTest` | JVM | 13 | 0 | rep-based progression for bodyweight lifts and the single entry point routing |

## Readiness

| Class | Kind | Tests | Ignored | What it proves |
|---|---|---:|---:|---|
| `DebugRhrSeederPlanTest` | JVM | 5 | 0 | the debug RHR seeding plan |
| `AssessReadinessUseCaseTest` | JVM | 21 | 0 | automatic assessment, no-data = Yellow, streaks, one readiness row per finished workout |
| `EvaluateReadinessUseCaseTest` | JVM | 10 | 0 | worst-signal-wins fusion of RHR deviation and RIR delta |
| `ClassifyRhrDeviationTest` | JVM | 5 | 0 | RHR deviation thresholds |
| `ReadinessPresentationTest` | JVM | 7 | 0 | readiness wording and headlines |

## Swap / AI guardrails

| Class | Kind | Tests | Ignored | What it proves |
|---|---|---:|---:|---|
| `SwapAiParsingTest` | JVM | 9 | 0 | schema-enforced parsing of the swap response |
| `SuggestExerciseSwapUseCaseTest` | JVM | 10 | 0 | cache-first swaps, validation before caching, fail-closed fallbacks |
| `SwapCandidateSelectorTest` | JVM | 11 | 0 | local swap candidate ranking and equipment filtering |
| `SwapCustomExerciseTest` | JVM | 5 | 0 | custom exercises never reach the AI |
| `AiErrorMessagesTest` | JVM | 2 | 0 | friendly messages per failure reason |

## Routine generation pipeline / prompt

| Class | Kind | Tests | Ignored | What it proves |
|---|---|---:|---:|---|
| `ClaudeAiClientTest` | JVM | 20 | 0 | the request sent (schema as structured output, prompt, headers) and how answers are read: usage, response time on every HTTP response, none on a network exception, schema-too-complex fallback |
| `CloudAiRepositoryRepairTest` | JVM | 14 | 0 | parse, structure checks, name guardrails; exactly one automatic repair for a structure failure, names never retried |
| `RoutineStructureTest` | JVM | 22 | 0 | one test per hard rule [H] at the boundary and just beyond it |
| `RoutineRemindersTest` | JVM | 15 | 0 | soft-target gentle reminders trigger only past their thresholds |
| `SoftTargetsConsistencyTest` | JVM | 1 | 0 | every soft rep range the prompt suggests passes the hard rep rules |
| `RoutinePromptTest` | JVM | 14 | 0 | prompt version, section order, structure-only role, rep-range text |
| `RoutineSchemaTest` | JVM | 8 | 0 | the response schema: name enum from the allowed lists, plain-string fallback, no empty enum |
| `RoutinePromptReportTest` | JVM | 1 | 0 | writes the real prompt, payload, schema and sizes for the prompt report (not a behaviour test) |
| `GenerationProgressTest` | JVM | 7 | 0 | the generation progress bar curve |

## AI evaluation and usage log (debug only)

| Class | Kind | Tests | Ignored | What it proves |
|---|---|---:|---:|---|
| `RunAiEvaluationTest` | JVM | 8 | 0 | the evaluation runner over the real pipeline with a fake client: 2 x 2 = 4 rows, a repair is 2 attempts in 1 row, AUTH stops, nothing saved, no history read or sent, calls logged as `routine_eval`, CSV + summary files |
| `SummarizeEvaluationTest` | JVM | 6 | 0 | pass / repair / name-rejection rates, nearest-rank latency percentiles, token and reminder stats, empty and all-failed input |
| `AiUsageLogTest` | JVM | 5 | 0 | counts and labels only, `duration_ms` as the last column, an old file without it still parses |

## Token pruning

| Class | Kind | Tests | Ignored | What it proves |
|---|---|---:|---:|---|
| `RoutinePayloadCustomExerciseTest` | JVM | 2 | 0 | only profile metadata + last two workouts (and no custom exercises) go to the cloud |
| `RoutinePayloadAllowedListsTest` | JVM | 7 | 0 | separate strength / cardio allowed lists; custom exercises in neither |
| `RoutinePayloadHistoryTest` | JVM | 4 | 0 | workouts without RIR (imported, untapped) reach the payload with no avgRir; two-workout limit unchanged |
| `RoutinePayloadProfileTest` | JVM | 3 | 0 | age, gender, daily activity and experience only; no heart rate, measurements or birth date |
| `NfrTokenBudgetTest` | JVM | 1 | 0 | NFR-02: the pruned recentWorkouts section for two full workouts stays under the token budget |

## History / PRs / dashboard

| Class | Kind | Tests | Ignored | What it proves |
|---|---|---:|---:|---|
| `DashboardTest` | JVM | 12 | 0 | week progress, streaks, up-next day, insights |
| `HistoryMathTest` | JVM | 17 | 0 | volume, best set, PR detection, weekly counts |
| `MeasurementsTest` | JVM | 9 | 0 | measurement parsing and trend |
| `SessionSummaryTest` | JVM | 12 | 0 | per-workout summary, effort (RIR delta) and volume |
| `ProgressMathTest` | JVM | 6 | 0 | exercise progress series and PR flags |
| `ProgressRangeTest` | JVM | 14 | 0 | progress date ranges: presets, All, custom bounds |
| `ChartAxisTest` | JVM | 25 | 0 | chart axis ticks per range |
| `ExerciseProgressViewModelTest` | JVM | 11 | 0 | exercise progress screen: est. 1RM, range scoping of chart and stats |
| `HistoryRoutineTest` | JVM | 25 | 0 | build a routine from history: order, merges, set and rep clamps |
| `EditWorkoutViewModelTest` | JVM | 26 | 0 | editing a finished workout: state from logged sets, save replaces once, nothing else written |
| `EditedWorkoutMappersTest` | JVM | 7 | 0 | edited sets renumbered, timestamps in screen order, values and sources kept |

## Routines and exercise library

| Class | Kind | Tests | Ignored | What it proves |
|---|---|---:|---:|---|
| `MasterExerciseSeedDataTest` | JVM | 17 | 0 | the seed list is valid, unique and tagged |
| `MasterExerciseSeederCustomTest` | JVM | 2 | 0 | seed sync never touches custom rows |
| `CustomExerciseTest` | JVM | 11 | 0 | custom exercise name rules, usage and delete guard |
| `EquipmentAvailabilityTest` | JVM | 6 | 0 | required-equipment availability |
| `RoutineEditingTest` | JVM | 29 | 0 | routine builder edit rules and limits |
| `RoutineHomeTest` | JVM | 14 | 0 | routine home list rules |
| `RoutineLibraryTest` | JVM | 12 | 0 | new routine = new row, activation rules, last done per routine |
| `RoutineReorderTest` | JVM | 6 | 0 | reordering days and exercises |
| `LibraryFilterTest` | JVM | 5 | 0 | exercise library filtering |
| `RoutineHomePresentationTest` | JVM | 5 | 0 | routine home text |
| `RoutineFoldersTest` | JVM | 23 | 0 | folder name rules, move, collapse and delete behaviour |
| `RoutineDropViewModelTest` | JVM | 8 | 0 | dropping a routine on a folder / My routines: move, no-ops, Undo |

## Beginner mode and profile

| Class | Kind | Tests | Ignored | What it proves |
|---|---|---:|---:|---|
| `BeginnerProgressionTest` | JVM | 28 | 0 | rep-completion progression for NEW / SOME, the Show RIR override |
| `BeginnerEffortSummaryTest` | JVM | 7 | 0 | untapped sets are no signal (never RIR 0); estimated RIR uses the same thresholds |
| `BeginnerEffortMappersTest` | JVM | 3 | 0 | null RIR stays null through the mappers and the AI payload path |
| `WorkoutEffortViewModelTest` | JVM | 16 | 0 | simplified mode in the workout: Easy / Good / Hard tap, no RIR typed |
| `EffortWordingTest` | JVM | 5 | 0 | simplified-mode text never mentions RIR |
| `RirSourceMappersTest` | JVM | 2 | 0 | exhaustive RIR source mappers |
| `ProfileV2Test` | JVM | 12 | 0 | four experience levels onto two progression tiers, old numbers kept |
| `ProfileV2MappersTest` | JVM | 6 | 0 | experience, gender, daily activity mappers both ways, legacy text |
| `ProfileViewModelTest` | JVM | 8 | 0 | profile save blocked without age / daily activity, age validation |
| `TodayProfileQuestionTest` | JVM | 6 | 0 | the one-time new-question card for pre-v2 profiles |
| `DemoModeTest` | JVM | 13 | 0 | demo scenarios run through the real maths, never reach history, absent in release |

## Resume / finish

| Class | Kind | Tests | Ignored | What it proves |
|---|---|---:|---:|---|
| `FinishOutcomeTest` | JVM | 6 | 0 | what Finish does for empty / partly ticked sessions |
| `ResumeLogicTest` | JVM | 8 | 0 | unfinished-workout classification and resume planning |
| `WorkoutRefinementsTest` | JVM | 19 | 0 | rest defaults, 5 s steps, warm-up collapse, manual workout time validation, readiness-day rule |

## Warm-ups / plates / loadable weights

| Class | Kind | Tests | Ignored | What it proves |
|---|---|---:|---:|---|
| `LoadableWeightTest` | JVM | 23 | 0 | barbell weights snapped to plates, direction kept, notes |
| `WarmupsAndPlatesTest` | JVM | 24 | 0 | warm-up planning with loadable weights and plate maths |
| `BuildInitialRowsTest` | JVM | 8 | 0 | initial set rows from prescription and previous sets |
| `WarmupCountsAndPlateTextTest` | JVM | 5 | 0 | warm-ups never counted; plate wording |

## Rest / gestures / helpers

| Class | Kind | Tests | Ignored | What it proves |
|---|---|---:|---:|---|
| `RestNotificationLogicTest` | JVM | 10 | 0 | notification text, +15s/Skip on the shared timer, alert decision |
| `WorkoutGesturesTest` | JVM | 28 | 0 | drag, swipe and rest-stepper helpers |
| `WorkoutHelpersTest` | JVM | 19 | 0 | set input parsing, rest helpers, clock text |

## Completion animation / theme

| Class | Kind | Tests | Ignored | What it proves |
|---|---|---:|---:|---|
| `CompletionAnimationTest` | JVM | 8 | 0 | animation timeline, count-up, reduced-motion decision, PR chip text |
| `CompletionTimelineTest` | JVM | 2 | 0 | final state of the completion animation |
| `ThemeTest` | JVM | 7 | 0 | theme choice resolution, palette differences, dark contrast |

## Settings

| Class | Kind | Tests | Ignored | What it proves |
|---|---|---:|---:|---|
| `SettingsRepositoryTest` | JVM | 10 | 0 | settings defaults, round trips, clamping, corrupt values |

## Formatters / presentation text

| Class | Kind | Tests | Ignored | What it proves |
|---|---|---:|---:|---|
| `FormattersTest` | JVM | 8 | 0 | number and volume formatting |
| `HistoryFormatTest` | JVM | 4 | 0 | history date and duration text |
| `TodayFormatTest` | JVM | 7 | 0 | Today screen text |
| `PrescriptionCalloutTest` | JVM | 16 | 0 | prescription callouts and readiness line wording |

## Mappers

| Class | Kind | Tests | Ignored | What it proves |
|---|---|---:|---:|---|
| `HistoryMappersTest` | JVM | 3 | 0 | workout entity to history model |
| `MasterExerciseMappersTest` | JVM | 5 | 0 | exercise entity <-> domain (exhaustive mappers) |
| `ProfileMappersTest` | JVM | 9 | 0 | profile entity <-> domain |

## Migrations (instrumented)

| Class | Kind | Tests | Ignored | What it proves |
|---|---|---:|---:|---|
| `MigrationTest` | Instrumented | 18 | 0 | every Room migration 1->13 (8->9 rebuilds exercise_performances with nullable RIR; 9->10 import columns; 10->11 profile v2; 11->12 RIR source; 12->13 folders) on the real exported schemas with rows, registration is contiguous, plus the full chain on the real database class |

## DAO / SQL rules (instrumented)

| Class | Kind | Tests | Ignored | What it proves |
|---|---|---:|---:|---|
| `DaoRulesTest` | Instrumented | 27 | 0 | the SQL rules: completed-only reads, previous sets, setActive, seed sync, cascades, readiness rows, history order, unfinished detection |

## ViewModels

| Class | Kind | Tests | Ignored | What it proves |
|---|---|---:|---:|---|
| `ViewModelsTest` | JVM | 18 | 0 | Routine, Readiness, Today, Summary, Settings and Library ViewModels |
| `WorkoutViewModelTest` | JVM | 18 | 0 | readiness once, finish/discard, manual times, resume, loadable prescriptions, swap, rest, warm-ups |

## UI smoke (instrumented)

| Class | Kind | Tests | Ignored | What it proves |
|---|---|---:|---:|---|
| `SmokeTest` | Instrumented | 57 | 0 | Readiness headline, Finish button and sheet, warm-up collapse, summary in reduced motion, and the later screens' smoke checks |

## Performance (instrumented)

| Class | Kind | Tests | Ignored | What it proves |
|---|---|---:|---:|---|
| `MathsTimingTest` | Instrumented | 1 | 0 | readiness + overload + warm-ups for one session: p95 under the budget, per readiness flag |
| `QueryTimingTest` | Instrumented | 1 | 0 | database read paths on 12,000 synthetic set rows (in-memory) stay under the query budget |

## Other

| Class | Kind | Tests | Ignored | What it proves |
|---|---|---:|---:|---|
| `ExampleInstrumentedTest` | Instrumented | 1 | 0 | app context / package name |
| `ExampleUnitTest` | JVM | 1 | 0 | template test |

## Cardio

| Class | Kind | Tests | Ignored | What it proves |
|---|---|---:|---:|---|
| `CardioOverloadTest` | JVM | 16 | 0 | local cardio progression: +10% capped, hold on hard or below target, Red/deload, distance never matters |
| `CardioRoutineTest` | JVM | 11 | 0 | cardio routine rules [H]: 5-60 min, one cardio item a day, strength every day, add/undo caps |
| `SavedRoutineJsonTest` | JVM | 6 | 0 | old routine JSON still loads as strength, cardio items round-trip, the AI schema stays strict |
| `CardioExclusionTest` | JVM | 10 | 0 | cardio never reaches volume, PRs, e1RM, best improver, RIR delta or set counts; cardio-week and history text |
| `CardioInputTest` | JVM | 6 | 0 | parsing of the cardio card (minutes, optional km, effort) |
| `CardioSwapTest` | JVM | 4 | 0 | cardio swaps are local-only: no cache read, no AI call |
| `CardioMappersTest` | JVM | 8 | 0 | exhaustive mappers for effort, tracking type, equipment tokens and the pool tick |
| `RoutinePayloadCardioTest` | JVM | 2 | 0 | the routine-generation payload offers no cardio exercise and no cardio token |
| `CardioTodayFormatTest` | JVM | 2 | 0 | Today cardio-week wording |
| `CardioWorkoutViewModelTest` | JVM | 10 | 0 | cardio card in the workout: one tick, no rest/warm-ups, progression, resume, local swap, finish |

## Workout flex

| Class | Kind | Tests | Ignored | What it proves |
|---|---|---:|---:|---|
| `SessionFlexTest` | JVM | 28 | 0 | template diff (removed, added, swapped, mixed, reorder and set edits = no change, cardio), applying an update (swap keeps the slot numbers, added defaults, other days untouched), validation blocking, and when the summary card is hidden |
| `WorkoutFlexViewModelTest` | JVM | 19 | 0 | remove during a workout: immediate with Undo and expiry, confirm when sets are ticked, totals and rest timer, last exercise, the stored exercise list and Resume, local only |
| `WorkoutSummaryFlexTest` | JVM | 14 | 0 | the summary card: Update saves exactly once in the same routine, Keep and leaving save nothing, blocked reason, quick workout / deleted / edited routine show no card |

## Strong import

| Class | Kind | Tests | Ignored | What it proves |
|---|---|---:|---:|---|
| `StrongCsvParserTest` | JVM | 13 | 0 | RFC 4180 parsing: BOM, quoted names with commas / apostrophes / emoji, durations, decimal reps, empty RPE, invalid rows counted |
| `StrongImportPlanTest` | JVM | 18 | 0 | grouping by date, renumbering, warm-ups and drop sets, F and RPE to RIR, lb conversion, cardio rows, duplicates, all-or-nothing workouts |
| `StrongNamesTest` | JVM | 16 | 0 | name matching: exact, bracket rule, alias table (every target exists), Assisted never merged, inference for custom exercises |
| `ImportViewModelTest` | JVM | 21 | 0 | preview counts, review gating, import in batches, re-import adds nothing, remove one batch only, custom exercises created first and cleaned up |
| `ImportFormatTest` | JVM | 8 | 0 | preview, skipped and result wording |
| `ImportedWorkoutMappersTest` | JVM | 6 | 0 | imported rows: flagged, PRs, no effort evidence, progression treats unknown RIR as on target, AI summary leaves them out |
| `ImportSpeedTest` | JVM | 1 | 0 | parse + plan of a 6,200-row synthetic Strong export is recorded (correctness asserted, no time budget) |
| `ImportRulesTest` | Instrumented | 11 | 0 | imported workouts on real Room: completed and tagged, no readiness rows, feed last performance, duplicates, remove one batch (cascade), one transaction per batch |

## Totals

| | Tests | Ignored | Failed |
|---|---:|---:|---:|
| JVM (`testDebugUnitTest`) | 1,139 | 0 | 0 |
| Instrumented (`adb install -r` + `am instrument` on emulator-5554) | 116 | 0 | 0 |
| **All** | **1,255** | **0** | **0** |

No test is currently ignored. (The two bugs found by the quality-tests run were fixed; see the note in the quality-tests report.)
JVM: 107 classes. Instrumented: 7 classes (`am instrument` printed `OK (116 tests)`).

## Unit-test code coverage (JaCoCo)

JaCoCo is built into the Android Gradle Plugin: `debug { enableUnitTestCoverage = true }` in `app/build.gradle.kts` (no plugin), then
`.\gradlew.bat createDebugUnitTestCoverageReport` (report: `app/build/reports/coverage/test/debug/`). JVM unit tests only; the
instrumented tests are not included in these figures.

| Layer | Lines covered | Line coverage | Branches covered | Branch coverage |
|---|---:|---:|---:|---:|
| `domain` | 2,433 / 2,501 | 97.3 % | 1,729 / 1,928 | 89.7 % |
| `data` | 1,189 / 1,867 | 63.7 % | 426 / 718 | 59.3 % |
| `presentation` | 2,170 / 9,713 | 22.3 % | 1,109 / 4,673 | 23.7 % |
| app root (`AutoFitApplication`, `MainActivity`) | 0 / 161 | 0.0 % | 0 / 22 | 0.0 % |
| **Overall** | **5,792 / 14,242** | **40.7 %** | **3,264 / 7,341** | **44.5 %** |

How generated code is excluded (13 Nov 2026 run; raw report before exclusions: 5,809 / 17,101 lines, 3,273 / 7,825 branches):
- Room `_Impl`: the 11 generated `*_Impl.kt` source files (the database and the DAOs) are left out entirely.
- Compose previews: the 62 `*Preview` functions (212 lines) are subtracted from their files' totals.
- `BuildConfig`, `R` and kotlinx `*$$serializer` classes: not present in the report at all (0 matches in `report.xml`), so nothing to subtract.
- Lines are taken from JaCoCo's per-source-file counters (each source line counted once; per-class line counters count a line shared by a
  class and its lambdas twice). Branches are taken from per-class counters, whose sums equal the per-file sums.

The figures match the architecture: the domain layer (all the maths, guardrails and validators) is pure Kotlin and tested on the JVM; most
`presentation` lines are Compose UI, which the JVM tests do not render (ViewModels are covered; screens are checked by the instrumented
`SmokeTest`); in `data`, the Room DAOs and Health Connect need a device and are covered by the instrumented tests instead.

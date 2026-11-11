# Test inventory

Generated from the test result XML (`app/build/test-results/testDebugUnitTest` and `app/build/outputs/androidTest-results/connected`), not by hand. The one-line descriptions are written by hand; the numbers are not.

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
| `AssessReadinessUseCaseTest` | JVM | 18 | 0 | automatic assessment, no-data = Yellow, streaks, one readiness row per finished workout |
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

## Token pruning

| Class | Kind | Tests | Ignored | What it proves |
|---|---|---:|---:|---|
| `RoutinePayloadCustomExerciseTest` | JVM | 2 | 0 | only profile metadata + last two workouts (and no custom exercises) go to the cloud |

## History / PRs / dashboard

| Class | Kind | Tests | Ignored | What it proves |
|---|---|---:|---:|---|
| `DashboardTest` | JVM | 12 | 0 | week progress, streaks, up-next day, insights |
| `HistoryMathTest` | JVM | 15 | 0 | volume, best set, PR detection, weekly counts |
| `MeasurementsTest` | JVM | 9 | 0 | measurement parsing and trend |
| `SessionSummaryTest` | JVM | 12 | 0 | per-workout summary, effort (RIR delta) and volume |
| `ProgressMathTest` | JVM | 6 | 0 | exercise progress series and PR flags |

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
| `WorkoutHelpersTest` | JVM | 17 | 0 | set input parsing, rest helpers, clock text |

## Completion animation / theme

| Class | Kind | Tests | Ignored | What it proves |
|---|---|---:|---:|---|
| `CompletionAnimationTest` | JVM | 8 | 0 | animation timeline, count-up, reduced-motion decision, PR chip text |
| `CompletionTimelineTest` | JVM | 2 | 0 | final state of the completion animation |
| `ThemeTest` | JVM | 6 | 0 | theme choice resolution, palette differences, dark contrast |

## Settings

| Class | Kind | Tests | Ignored | What it proves |
|---|---|---:|---:|---|
| `SettingsRepositoryTest` | JVM | 9 | 0 | settings defaults, round trips, clamping, corrupt values |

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
| `MigrationTest` | Instrumented | 12 | 0 | every Room migration 1->10 (8->9 rebuilds exercise_performances with nullable RIR; 9->10 adds the import columns) on the real exported schemas with rows, plus the full chain on the real database class |

## DAO / SQL rules (instrumented)

| Class | Kind | Tests | Ignored | What it proves |
|---|---|---:|---:|---|
| `DaoRulesTest` | Instrumented | 16 | 0 | the SQL rules: completed-only reads, previous sets, setActive, seed sync, cascades, readiness rows, history order, unfinished detection |

## ViewModels

| Class | Kind | Tests | Ignored | What it proves |
|---|---|---:|---:|---|
| `ViewModelsTest` | JVM | 18 | 0 | Routine, Readiness, Today, Summary, Settings and Library ViewModels |
| `WorkoutViewModelTest` | JVM | 18 | 0 | readiness once, finish/discard, manual times, resume, loadable prescriptions, swap, rest, warm-ups |

## UI smoke (instrumented)

| Class | Kind | Tests | Ignored | What it proves |
|---|---|---:|---:|---|
| `SmokeTest` | Instrumented | 10 | 0 | Readiness headline, Finish button and sheet, warm-up collapse, summary in reduced motion |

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
| `StrongNamesTest` | JVM | 15 | 0 | name matching: exact, bracket rule, alias table (every target exists), Assisted never merged, inference for custom exercises |
| `ImportViewModelTest` | JVM | 17 | 0 | preview counts, review gating, import in batches, re-import adds nothing, remove one batch only, custom exercises created first and cleaned up |
| `ImportFormatTest` | JVM | 8 | 0 | preview, skipped and result wording |
| `ImportedWorkoutMappersTest` | JVM | 6 | 0 | imported rows: flagged, PRs, no effort evidence, progression treats unknown RIR as on target, AI summary leaves them out |
| `ImportRulesTest` | Instrumented | 10 | 0 | imported workouts on real Room: completed and tagged, no readiness rows, feed last performance, duplicates, remove one batch (cascade), one transaction per batch |

## Totals

| | Tests | Ignored | Failed |
|---|---:|---:|---:|
| JVM (`testDebugUnitTest`) | 743 | 0 | 0 |
| Instrumented (`am instrument` on a clean Medium_Phone AVD) | 49 | 0 | 0 |
| **All** | **792** | **0** | **0** |

No test is currently ignored. (The two bugs found by the quality-tests run were fixed; see the note in the quality-tests report.)

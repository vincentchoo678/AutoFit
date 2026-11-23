# Test inventory

Regenerated 23 Nov 2026 (evidence-pack spec); app code as at `ecde60c` (= master 3082fac; docs-only commits since). Numbers come from run output, never typed by hand: JVM from the
JUnit XML in `app/build/test-results/testDebugUnitTest` (full `testDebugUnitTest --rerun-tasks`, 23 Nov 15:53); instrumented from
`scripts\fresh-test.ps1` on AutoFit_Fresh (functional suite, perf excluded; one character per test in the `am instrument` output;
never a Gradle `connected*` task); Maestro results from the smoke regression XML. The one-line descriptions are written by hand.

## Totals

| Level | Classes / flows | Tests | Source |
|---|---:|---:|---|
| JVM domain | 65 | 901 | JUnit XML |
| JVM data | 29 | 199 | JUnit XML |
| JVM presentation | 40 | 432 | JUnit XML |
| JVM screenshots | 7 | 34 | JUnit XML |
| **JVM total** | **141** | **1566** | JUnit XML (sum of `tests=`) |
| Instrumented (androidTest, functional) | 10 | 128 | fresh-test log, `OK (128 tests)` |
| Maestro flows | 15 | 15 | `maestro/*.yaml` |

## JVM: domain (pure Kotlin)

| Class | File | Tests | Failed | What it proves |
|---|---|---:|---:|---|
| `SoftTargetsConsistencyTest` | `app/src/test/java/com/autofit/domain/common/SoftTargetsConsistencyTest.kt` | 1 | 0 | every soft rep range the prompt suggests passes the hard rep rules |
| `DashboardTest` | `app/src/test/java/com/autofit/domain/dashboard/DashboardTest.kt` | 12 | 0 | week progress, streaks, up-next day, insights |
| `SummarizeEvaluationTest` | `app/src/test/java/com/autofit/domain/evaluation/SummarizeEvaluationTest.kt` | 6 | 0 | pass / repair / name-rejection rates, nearest-rank latency percentiles, token and reminder stats, empty and all-failed input |
| `CustomExerciseTest` | `app/src/test/java/com/autofit/domain/exercise/CustomExerciseTest.kt` | 11 | 0 | custom exercise name rules, usage and delete guard |
| `CardioExclusionTest` | `app/src/test/java/com/autofit/domain/history/CardioExclusionTest.kt` | 10 | 0 | cardio never reaches volume, PRs, e1RM, best improver, RIR delta or set counts; cardio-week and history text |
| `ChartAxisTest` | `app/src/test/java/com/autofit/domain/history/ChartAxisTest.kt` | 25 | 0 | chart axis ticks per range |
| `HistoryMathTest` | `app/src/test/java/com/autofit/domain/history/HistoryMathTest.kt` | 17 | 0 | volume, best set, PR detection, weekly counts |
| `PlateauTest` | `app/src/test/java/com/autofit/domain/history/PlateauTest.kt` | 18 | 0 | plateau detection: four flat sessions after progress (under 1% e1RM gain) is a plateau, any good session is not |
| `PrescriptionAccuracyTest` | `app/src/test/java/com/autofit/domain/history/PrescriptionAccuracyTest.kt` | 18 | 0 | prescription accuracy outcome table (HIT / EASY / MISS), the 30-day window and the summary card |
| `ProgressRangeTest` | `app/src/test/java/com/autofit/domain/history/ProgressRangeTest.kt` | 14 | 0 | progress date ranges: presets, All, custom bounds |
| `ImportSpeedTest` | `app/src/test/java/com/autofit/domain/importing/ImportSpeedTest.kt` | 1 | 0 | parse + plan of a 6,200-row synthetic Strong export is recorded (correctness asserted, no time budget) |
| `StrongCsvParserTest` | `app/src/test/java/com/autofit/domain/importing/StrongCsvParserTest.kt` | 13 | 0 | RFC 4180 parsing: BOM, quoted names with commas / apostrophes / emoji, durations, decimal reps, empty RPE, invalid rows counted |
| `StrongImportPlanTest` | `app/src/test/java/com/autofit/domain/importing/StrongImportPlanTest.kt` | 18 | 0 | grouping by date, renumbering, warm-ups and drop sets, F and RPE to RIR, lb conversion, cardio rows, duplicates, all-or-nothing workouts |
| `StrongNamesTest` | `app/src/test/java/com/autofit/domain/importing/StrongNamesTest.kt` | 16 | 0 | name matching: exact, bracket rule, alias table (every target exists), Assisted never merged, inference for custom exercises |
| `MeasurementsTest` | `app/src/test/java/com/autofit/domain/measurements/MeasurementsTest.kt` | 9 | 0 | measurement parsing and trend |
| `EquipmentAvailabilityTest` | `app/src/test/java/com/autofit/domain/model/EquipmentAvailabilityTest.kt` | 6 | 0 | required-equipment availability |
| `ProfileV2Test` | `app/src/test/java/com/autofit/domain/model/ProfileV2Test.kt` | 12 | 0 | four experience levels onto two progression tiers, old numbers kept |
| `BeginnerProgressionTest` | `app/src/test/java/com/autofit/domain/overload/BeginnerProgressionTest.kt` | 30 | 0 | rep-completion progression for NEW / SOME, the Show RIR override |
| `BeginnerRedHoldTest` | `app/src/test/java/com/autofit/domain/overload/BeginnerRedHoldTest.kt` | 14 | 0 | a simplified beginner's Red with no Red heart rate holds weight and reps (deload included) |
| `BodyweightOverloadTest` | `app/src/test/java/com/autofit/domain/overload/BodyweightOverloadTest.kt` | 13 | 0 | rep-based progression for bodyweight lifts and the single entry point routing |
| `CalculateProgressiveOverloadUseCaseTest` | `app/src/test/java/com/autofit/domain/overload/CalculateProgressiveOverloadUseCaseTest.kt` | 10 | 0 | the weighted progression maths: green 2.5-5%, yellow hold, red -15%, deload -20%/70% volume |
| `CalibrationTest` | `app/src/test/java/com/autofit/domain/overload/CalibrationTest.kt` | 14 | 0 | calibration from the last two sessions: all EASY pushes, mostly MISS eases, otherwise normal |
| `CardioOverloadTest` | `app/src/test/java/com/autofit/domain/overload/CardioOverloadTest.kt` | 16 | 0 | local cardio progression: +10% capped, hold on hard or below target, Red/deload, distance never matters |
| `LoadableWeightTest` | `app/src/test/java/com/autofit/domain/overload/LoadableWeightTest.kt` | 27 | 0 | barbell weights snapped to plates, direction kept, notes |
| `LongBreakTest` | `app/src/test/java/com/autofit/domain/overload/LongBreakTest.kt` | 14 | 0 | easing back in after days away from an exercise |
| `OvershootHoldTest` | `app/src/test/java/com/autofit/domain/overload/OvershootHoldTest.kt` | 12 | 0 | a too-hard reference set never earns a load increase |
| `ProgressionFixTest` | `app/src/test/java/com/autofit/domain/overload/ProgressionFixTest.kt` | 25 | 0 | the reference set (not the last logged set) drives progression; Green never returns "no progress" on a light load |
| `ReasonCodeTest` | `app/src/test/java/com/autofit/domain/overload/ReasonCodeTest.kt` | 31 | 0 | one test per prescription ReasonCode (why-this-weight) |
| `RepRangeClampTest` | `app/src/test/java/com/autofit/domain/overload/RepRangeClampTest.kt` | 15 | 0 | reps outside the routine range are re-based into the range before the weighted rule runs |
| `ReviewFixesOverloadTest` | `app/src/test/java/com/autofit/domain/overload/ReviewFixesOverloadTest.kt` | 7 | 0 | overload cases added after the independent review (M2, M3) |
| `SetAdjustmentTest` | `app/src/test/java/com/autofit/domain/overload/SetAdjustmentTest.kt` | 16 | 0 | in-session set-adjust suggestions (cases 1-11) and guards |
| `StartingWeightTest` | `app/src/test/java/com/autofit/domain/overload/StartingWeightTest.kt` | 13 | 0 | first-time starting weight from related lifts, rounded down to the user step / loadable barbell weight |
| `WeightStepForTest` | `app/src/test/java/com/autofit/domain/overload/WeightStepForTest.kt` | 7 | 0 | weight step per equipment type (barbell, dumbbell, machine, cable, others) |
| `WeightStepsTest` | `app/src/test/java/com/autofit/domain/overload/WeightStepsTest.kt` | 11 | 0 | progression uses the user weight steps |
| `AssessReadinessUseCaseTest` | `app/src/test/java/com/autofit/domain/readiness/AssessReadinessUseCaseTest.kt` | 21 | 0 | automatic assessment, no-data = Yellow, streaks, one readiness row per finished workout |
| `CanEditCheckInTodayTest` | `app/src/test/java/com/autofit/domain/readiness/CanEditCheckInTodayTest.kt` | 1 | 0 | when the check-in answer may still be changed (all eight combinations) |
| `CheckInAssessTest` | `app/src/test/java/com/autofit/domain/readiness/CheckInAssessTest.kt` | 5 | 0 | the morning check-in in readiness: fresh Green, run down Red, twice run down deload, ignored in Demo |
| `DemoModeTest` | `app/src/test/java/com/autofit/domain/readiness/DemoModeTest.kt` | 14 | 0 | demo scenarios run through the real maths, never reach history, absent in release |
| `EvaluateReadinessUseCaseTest` | `app/src/test/java/com/autofit/domain/readiness/EvaluateReadinessUseCaseTest.kt` | 12 | 0 | worst-signal-wins fusion of RHR deviation and RIR delta |
| `CardioRoutineTest` | `app/src/test/java/com/autofit/domain/routine/CardioRoutineTest.kt` | 11 | 0 | cardio routine rules [H]: 5-60 min, one cardio item a day, strength every day, add/undo caps |
| `HistoryRoutineTest` | `app/src/test/java/com/autofit/domain/routine/HistoryRoutineTest.kt` | 25 | 0 | build a routine from history: order, merges, set and rep clamps |
| `RoutineEditingTest` | `app/src/test/java/com/autofit/domain/routine/RoutineEditingTest.kt` | 29 | 0 | routine builder edit rules and limits |
| `RoutineFoldersTest` | `app/src/test/java/com/autofit/domain/routine/RoutineFoldersTest.kt` | 23 | 0 | folder name rules, move, collapse and delete behaviour |
| `RoutineHomeTest` | `app/src/test/java/com/autofit/domain/routine/RoutineHomeTest.kt` | 14 | 0 | routine home list rules |
| `RoutineLibraryTest` | `app/src/test/java/com/autofit/domain/routine/RoutineLibraryTest.kt` | 12 | 0 | new routine = new row, activation rules, last done per routine |
| `RoutineRemindersTest` | `app/src/test/java/com/autofit/domain/routine/RoutineRemindersTest.kt` | 15 | 0 | soft-target gentle reminders trigger only past their thresholds |
| `RoutineReorderTest` | `app/src/test/java/com/autofit/domain/routine/RoutineReorderTest.kt` | 6 | 0 | reordering days and exercises |
| `RoutineStructureTest` | `app/src/test/java/com/autofit/domain/routine/RoutineStructureTest.kt` | 22 | 0 | one test per hard rule [H] at the boundary and just beyond it |
| `CardioSwapTest` | `app/src/test/java/com/autofit/domain/swap/CardioSwapTest.kt` | 4 | 0 | cardio swaps are local-only: no cache read, no AI call |
| `SuggestExerciseSwapUseCaseTest` | `app/src/test/java/com/autofit/domain/swap/SuggestExerciseSwapUseCaseTest.kt` | 10 | 0 | cache-first swaps, validation before caching, fail-closed fallbacks |
| `SwapCandidateSelectorTest` | `app/src/test/java/com/autofit/domain/swap/SwapCandidateSelectorTest.kt` | 11 | 0 | local swap candidate ranking and equipment filtering |
| `SwapCustomExerciseTest` | `app/src/test/java/com/autofit/domain/swap/SwapCustomExerciseTest.kt` | 5 | 0 | custom exercises never reach the AI |
| `BeginnerEffortSummaryTest` | `app/src/test/java/com/autofit/domain/workout/BeginnerEffortSummaryTest.kt` | 7 | 0 | untapped sets are no signal (never RIR 0); estimated RIR uses the same thresholds |
| `CardioInputTest` | `app/src/test/java/com/autofit/domain/workout/CardioInputTest.kt` | 6 | 0 | parsing of the cardio card (minutes, optional km, effort) |
| `ClassifyRhrDeviationTest` | `app/src/test/java/com/autofit/domain/workout/ClassifyRhrDeviationTest.kt` | 5 | 0 | RHR deviation thresholds |
| `DoneAsPlannedDomainTest` | `app/src/test/java/com/autofit/domain/workout/DoneAsPlannedDomainTest.kt` | 5 | 0 | PLANNED (assumed) RIR is stored, skipped by accuracy, session RIR delta and the effort figure |
| `FinishOutcomeTest` | `app/src/test/java/com/autofit/domain/workout/FinishOutcomeTest.kt` | 6 | 0 | what Finish does for empty / partly ticked sessions |
| `RestNotificationLogicTest` | `app/src/test/java/com/autofit/domain/workout/RestNotificationLogicTest.kt` | 10 | 0 | notification text, +15s/Skip on the shared timer, alert decision |
| `ResumeLogicTest` | `app/src/test/java/com/autofit/domain/workout/ResumeLogicTest.kt` | 10 | 0 | unfinished-workout classification and resume planning |
| `SessionFlexTest` | `app/src/test/java/com/autofit/domain/workout/SessionFlexTest.kt` | 28 | 0 | template diff (removed, added, swapped, mixed, reorder and set edits = no change, cardio), applying an update (swap keeps the slot numbers, added defaults, other days untouched), validation blocking, and when the summary card is hidden |
| `SessionSummaryTest` | `app/src/test/java/com/autofit/domain/workout/SessionSummaryTest.kt` | 12 | 0 | per-workout summary, effort (RIR delta) and volume |
| `WarmupsAndPlatesTest` | `app/src/test/java/com/autofit/domain/workout/WarmupsAndPlatesTest.kt` | 24 | 0 | warm-up planning with loadable weights and plate maths |
| `WorkoutGesturesTest` | `app/src/test/java/com/autofit/domain/workout/WorkoutGesturesTest.kt` | 28 | 0 | drag, swipe and rest-stepper helpers |
| `WorkoutHelpersTest` | `app/src/test/java/com/autofit/domain/workout/WorkoutHelpersTest.kt` | 19 | 0 | set input parsing, rest helpers, clock text |
| `WorkoutRefinementsTest` | `app/src/test/java/com/autofit/domain/workout/WorkoutRefinementsTest.kt` | 19 | 0 | rest defaults, 5 s steps, warm-up collapse, manual workout time validation, readiness-day rule |

## JVM: data (mappers, AI payloads and parsers, Room converters)

| Class | File | Tests | Failed | What it proves |
|---|---|---:|---:|---|
| `AiUsageLogTest` | `app/src/test/java/com/autofit/data/ai/AiUsageLogTest.kt` | 5 | 0 | counts and labels only, `duration_ms` as the last column, an old file without it still parses |
| `ClaudeAiClientTest` | `app/src/test/java/com/autofit/data/ai/ClaudeAiClientTest.kt` | 20 | 0 | the request sent (schema as structured output, prompt, headers) and how answers are read: usage, response time on every HTTP response, none on a network exception, schema-too-complex fallback |
| `NfrTokenBudgetTest` | `app/src/test/java/com/autofit/data/ai/NfrTokenBudgetTest.kt` | 1 | 0 | NFR-02: the pruned recentWorkouts section for two full workouts stays under the token budget |
| `RoutinePayloadAllowedListsTest` | `app/src/test/java/com/autofit/data/ai/RoutinePayloadAllowedListsTest.kt` | 7 | 0 | separate strength / cardio allowed lists; custom exercises in neither |
| `RoutinePayloadCardioTest` | `app/src/test/java/com/autofit/data/ai/RoutinePayloadCardioTest.kt` | 2 | 0 | the routine-generation payload offers no cardio exercise and no cardio token |
| `RoutinePayloadCustomExerciseTest` | `app/src/test/java/com/autofit/data/ai/RoutinePayloadCustomExerciseTest.kt` | 2 | 0 | only profile metadata + last two workouts (and no custom exercises) go to the cloud |
| `RoutinePayloadHistoryTest` | `app/src/test/java/com/autofit/data/ai/RoutinePayloadHistoryTest.kt` | 5 | 0 | workouts without RIR (imported, untapped) reach the payload with no avgRir; two-workout limit unchanged |
| `RoutinePayloadProfileTest` | `app/src/test/java/com/autofit/data/ai/RoutinePayloadProfileTest.kt` | 4 | 0 | age, gender, daily activity and experience only; no heart rate, measurements or birth date |
| `SwapAiParsingTest` | `app/src/test/java/com/autofit/data/ai/SwapAiParsingTest.kt` | 9 | 0 | schema-enforced parsing of the swap response |
| `RoutinePromptReportTest` | `app/src/test/java/com/autofit/data/ai/prompt/RoutinePromptReportTest.kt` | 1 | 0 | writes the real prompt, payload, schema and sizes for the prompt report (not a behaviour test) |
| `RoutinePromptTest` | `app/src/test/java/com/autofit/data/ai/prompt/RoutinePromptTest.kt` | 14 | 0 | prompt version, section order, structure-only role, rep-range text |
| `RoutineSchemaTest` | `app/src/test/java/com/autofit/data/ai/prompt/RoutineSchemaTest.kt` | 8 | 0 | the response schema: name enum from the allowed lists, plain-string fallback, no empty enum |
| `RunAiEvaluationTest` | `app/src/test/java/com/autofit/data/evaluation/RunAiEvaluationTest.kt` | 8 | 0 | the evaluation runner over the real pipeline with a fake client: 2 x 2 = 4 rows, a repair is 2 attempts in 1 row, AUTH stops, nothing saved, no history read or sent, calls logged as `routine_eval`, CSV + summary files |
| `DebugRhrSeederPlanTest` | `app/src/test/java/com/autofit/data/healthconnect/DebugRhrSeederPlanTest.kt` | 5 | 0 | the debug RHR seeding plan |
| `MasterExerciseSeedDataTest` | `app/src/test/java/com/autofit/data/local/MasterExerciseSeedDataTest.kt` | 17 | 0 | the seed list is valid, unique and tagged |
| `MasterExerciseSeederCustomTest` | `app/src/test/java/com/autofit/data/local/MasterExerciseSeederCustomTest.kt` | 2 | 0 | seed sync never touches custom rows |
| `AutoFitTypeConvertersTest` | `app/src/test/java/com/autofit/data/local/converter/AutoFitTypeConvertersTest.kt` | 6 | 0 | stored enum strings read with exhaustive `when`; an unknown value degrades instead of throwing |
| `BeginnerEffortMappersTest` | `app/src/test/java/com/autofit/data/mapper/BeginnerEffortMappersTest.kt` | 3 | 0 | null RIR stays null through the mappers and the AI payload path |
| `CardioMappersTest` | `app/src/test/java/com/autofit/data/mapper/CardioMappersTest.kt` | 8 | 0 | exhaustive mappers for effort, tracking type, equipment tokens and the pool tick |
| `EditedWorkoutMappersTest` | `app/src/test/java/com/autofit/data/mapper/EditedWorkoutMappersTest.kt` | 8 | 0 | edited sets renumbered, timestamps in screen order, values and sources kept |
| `HistoryMappersTest` | `app/src/test/java/com/autofit/data/mapper/HistoryMappersTest.kt` | 3 | 0 | workout entity to history model |
| `ImportedWorkoutMappersTest` | `app/src/test/java/com/autofit/data/mapper/ImportedWorkoutMappersTest.kt` | 6 | 0 | imported rows: flagged, PRs, no effort evidence, progression treats unknown RIR as on target, AI summary leaves them out |
| `MasterExerciseMappersTest` | `app/src/test/java/com/autofit/data/mapper/MasterExerciseMappersTest.kt` | 5 | 0 | exercise entity <-> domain (exhaustive mappers) |
| `ProfileMappersTest` | `app/src/test/java/com/autofit/data/mapper/ProfileMappersTest.kt` | 9 | 0 | profile entity <-> domain |
| `ProfileV2MappersTest` | `app/src/test/java/com/autofit/data/mapper/ProfileV2MappersTest.kt` | 6 | 0 | experience, gender, daily activity mappers both ways, legacy text |
| `RirSourceMappersTest` | `app/src/test/java/com/autofit/data/mapper/RirSourceMappersTest.kt` | 2 | 0 | exhaustive RIR source mappers |
| `SavedRoutineJsonTest` | `app/src/test/java/com/autofit/data/mapper/SavedRoutineJsonTest.kt` | 6 | 0 | old routine JSON still loads as strength, cardio items round-trip, the AI schema stays strict |
| `CloudAiRepositoryRepairTest` | `app/src/test/java/com/autofit/data/repository/CloudAiRepositoryRepairTest.kt` | 15 | 0 | parse, structure checks, name guardrails; exactly one automatic repair for a structure failure, names never retried |
| `SettingsRepositoryTest` | `app/src/test/java/com/autofit/data/settings/SettingsRepositoryTest.kt` | 12 | 0 | settings defaults, round trips, clamping, corrupt values |

## JVM: presentation (ViewModels with fakes, wording, formatting)

| Class | File | Tests | Failed | What it proves |
|---|---|---:|---:|---|
| `ViewModelsTest` | `app/src/test/java/com/autofit/presentation/ViewModelsTest.kt` | 18 | 0 | Routine, Readiness, Today, Summary, Settings and Library ViewModels |
| `AiErrorMessagesTest` | `app/src/test/java/com/autofit/presentation/common/AiErrorMessagesTest.kt` | 2 | 0 | friendly messages per failure reason |
| `EffortWordingTest` | `app/src/test/java/com/autofit/presentation/common/EffortWordingTest.kt` | 5 | 0 | simplified-mode text never mentions RIR |
| `TestTagsTest` | `app/src/test/java/com/autofit/presentation/common/TestTagsTest.kt` | 2 | 0 | test tag strings: indexed tags use the documented names; constants unique and lower_snake_case |
| `FormattersTest` | `app/src/test/java/com/autofit/presentation/common/format/FormattersTest.kt` | 8 | 0 | number and volume formatting |
| `ExerciseProgressViewModelTest` | `app/src/test/java/com/autofit/presentation/history/ExerciseProgressViewModelTest.kt` | 11 | 0 | exercise progress screen: est. 1RM, range scoping of chart and stats |
| `HistoryFormatTest` | `app/src/test/java/com/autofit/presentation/history/HistoryFormatTest.kt` | 4 | 0 | history date and duration text |
| `ProgressMathTest` | `app/src/test/java/com/autofit/presentation/history/ProgressMathTest.kt` | 6 | 0 | exercise progress series and PR flags |
| `ImportFormatTest` | `app/src/test/java/com/autofit/presentation/importing/ImportFormatTest.kt` | 8 | 0 | preview, skipped and result wording |
| `ImportViewModelTest` | `app/src/test/java/com/autofit/presentation/importing/ImportViewModelTest.kt` | 21 | 0 | preview counts, review gating, import in batches, re-import adds nothing, remove one batch only, custom exercises created first and cleaned up |
| `LibraryFilterTest` | `app/src/test/java/com/autofit/presentation/library/LibraryFilterTest.kt` | 5 | 0 | exercise library filtering |
| `ProfileViewModelTest` | `app/src/test/java/com/autofit/presentation/profile/ProfileViewModelTest.kt` | 8 | 0 | profile save blocked without age / daily activity, age validation |
| `ReadinessEmptyTextTest` | `app/src/test/java/com/autofit/presentation/readiness/ReadinessEmptyTextTest.kt` | 3 | 0 | which sentence an empty "Recent readiness" list shows |
| `ReadinessHistoryHoldTest` | `app/src/test/java/com/autofit/presentation/readiness/ReadinessHistoryPresenterTest.kt` | 3 | 0 | history rows word a self-report-only Red as held, in simplified mode only |
| `ReadinessHistoryPresenterTest` | `app/src/test/java/com/autofit/presentation/readiness/ReadinessHistoryPresenterTest.kt` | 10 | 0 | saved readiness days to display rows |
| `ReadinessPresentationTest` | `app/src/test/java/com/autofit/presentation/readiness/ReadinessPresentationTest.kt` | 7 | 0 | readiness wording and headlines |
| `GenerationProgressTest` | `app/src/test/java/com/autofit/presentation/routine/GenerationProgressTest.kt` | 7 | 0 | the generation progress bar curve |
| `RoutineDropViewModelTest` | `app/src/test/java/com/autofit/presentation/routine/RoutineDropViewModelTest.kt` | 8 | 0 | dropping a routine on a folder / My routines: move, no-ops, Undo |
| `RoutineEditorPolishTest` | `app/src/test/java/com/autofit/presentation/routine/RoutineEditorPolishTest.kt` | 10 | 0 | routine editor titles, reminders, picker rules, detail line, day move |
| `RoutineHomePresentationTest` | `app/src/test/java/com/autofit/presentation/routine/RoutineHomePresentationTest.kt` | 5 | 0 | routine home text |
| `CompletionAnimationTest` | `app/src/test/java/com/autofit/presentation/summary/CompletionAnimationTest.kt` | 8 | 0 | animation timeline, count-up, reduced-motion decision, PR chip text |
| `CompletionTimelineTest` | `app/src/test/java/com/autofit/presentation/summary/CompletionTimelineTest.kt` | 2 | 0 | final state of the completion animation |
| `ThemeTest` | `app/src/test/java/com/autofit/presentation/theme/ThemeTest.kt` | 7 | 0 | theme choice resolution, palette differences, dark contrast |
| `CardioTodayFormatTest` | `app/src/test/java/com/autofit/presentation/today/CardioTodayFormatTest.kt` | 2 | 0 | Today cardio-week wording |
| `TodayCheckInTest` | `app/src/test/java/com/autofit/presentation/today/TodayCheckInTest.kt` | 5 | 0 | the check-in chips on the Today readiness card |
| `TodayDeloadInsightTest` | `app/src/test/java/com/autofit/presentation/today/TodayDeloadInsightTest.kt` | 2 | 0 | a beginner held Red never shows the "next session is a deload" insight |
| `TodayFormatTest` | `app/src/test/java/com/autofit/presentation/today/TodayFormatTest.kt` | 7 | 0 | Today screen text |
| `TodayProfileQuestionTest` | `app/src/test/java/com/autofit/presentation/today/TodayProfileQuestionTest.kt` | 6 | 0 | the one-time new-question card for pre-v2 profiles |
| `BuildInitialRowsTest` | `app/src/test/java/com/autofit/presentation/workout/BuildInitialRowsTest.kt` | 11 | 0 | initial set rows from prescription and previous sets |
| `CardioWorkoutViewModelTest` | `app/src/test/java/com/autofit/presentation/workout/CardioWorkoutViewModelTest.kt` | 10 | 0 | cardio card in the workout: one tick, no rest/warm-ups, progression, resume, local swap, finish |
| `DoneAsPlannedViewModelTest` | `app/src/test/java/com/autofit/presentation/workout/DoneAsPlannedViewModelTest.kt` | 17 | 0 | untouched tick saves PLANNED, any edit LOGGED; resume, edit mode, beginners and prescription unchanged |
| `EditWorkoutViewModelTest` | `app/src/test/java/com/autofit/presentation/workout/EditWorkoutViewModelTest.kt` | 26 | 0 | editing a finished workout: state from logged sets, save replaces once, nothing else written |
| `GhostWeightTest` | `app/src/test/java/com/autofit/presentation/workout/GhostWeightTest.kt` | 8 | 0 | the grey weight shown in later rows |
| `PrescriptionCalloutTest` | `app/src/test/java/com/autofit/presentation/workout/PrescriptionCalloutTest.kt` | 25 | 0 | prescription callouts and readiness line wording |
| `ReasonTextTest` | `app/src/test/java/com/autofit/presentation/workout/ReasonTextTest.kt` | 31 | 0 | prescription reason sentences, grid coverage and the simplified wording rule |
| `WarmupCountsAndPlateTextTest` | `app/src/test/java/com/autofit/presentation/workout/WarmupCountsAndPlateTextTest.kt` | 5 | 0 | warm-ups never counted; plate wording |
| `WorkoutEffortViewModelTest` | `app/src/test/java/com/autofit/presentation/workout/WorkoutEffortViewModelTest.kt` | 16 | 0 | simplified mode in the workout: Easy / Good / Hard tap, no RIR typed |
| `WorkoutFlexViewModelTest` | `app/src/test/java/com/autofit/presentation/workout/WorkoutFlexViewModelTest.kt` | 19 | 0 | remove during a workout: immediate with Undo and expiry, confirm when sets are ticked, totals and rest timer, last exercise, the stored exercise list and Resume, local only |
| `WorkoutSummaryFlexTest` | `app/src/test/java/com/autofit/presentation/workout/WorkoutSummaryFlexTest.kt` | 14 | 0 | the summary card: Update saves exactly once in the same routine, Keep and leaving save nothing, blocked reason, quick workout / deleted / edited routine show no card |
| `WorkoutViewModelTest` | `app/src/test/java/com/autofit/presentation/workout/WorkoutViewModelTest.kt` | 60 | 0 | readiness once, finish/discard, manual times, resume, loadable prescriptions, swap, rest, warm-ups |

## JVM: screenshot tests (Roborazzi, light and dark)

| Class | File | Tests | Failed | What it proves |
|---|---|---:|---:|---|
| `HistoryScreenshotTest` | `app/src/test/java/com/autofit/screenshots/HistoryScreenshotTest.kt` | 6 | 0 | screenshots: workout summary, History list, Progress chart (light/dark) |
| `ProfileScreenshotTest` | `app/src/test/java/com/autofit/screenshots/ProfileScreenshotTest.kt` | 2 | 0 | screenshot: "How the AI is used" (light/dark) |
| `ReadinessScreenshotTest` | `app/src/test/java/com/autofit/screenshots/ReadinessScreenshotTest.kt` | 6 | 0 | screenshots: Readiness Green, Red from check-in, beginner hold (light/dark) |
| `RoutineEditorScreenshotTest` | `app/src/test/java/com/autofit/screenshots/RoutineEditorScreenshotTest.kt` | 2 | 0 | screenshot: Routine editor with a two-day draft (light/dark) |
| `SettingsScreenshotTest` | `app/src/test/java/com/autofit/screenshots/SettingsScreenshotTest.kt` | 2 | 0 | screenshot: Settings (light/dark) |
| `TodayScreenshotTest` | `app/src/test/java/com/autofit/screenshots/TodayScreenshotTest.kt` | 10 | 0 | screenshots: Today Green / Yellow / Red / deload / no data (light/dark) |
| `WorkoutScreenshotTest` | `app/src/test/java/com/autofit/screenshots/WorkoutScreenshotTest.kt` | 6 | 0 | screenshots: Workout card with reason line, expanded "Based on", beginner (light/dark) |

## Instrumented (androidTest, AutoFit_Fresh)

| Class | File | Tests | Failed | What it proves |
|---|---|---:|---:|---|
| `DaoRulesTest` | `app/src/androidTest/java/com/autofit/data/local/DaoRulesTest.kt` | 29 | 0 | the SQL rules: completed-only reads, previous sets, setActive, seed sync, cascades, readiness rows, history order, unfinished detection |
| `ImportRulesTest` | `app/src/androidTest/java/com/autofit/data/local/ImportRulesTest.kt` | 11 | 0 | imported workouts on real Room: completed and tagged, no readiness rows, feed last performance, duplicates, remove one batch (cascade), one transaction per batch |
| `MigrationTest` | `app/src/androidTest/java/com/autofit/data/local/MigrationTest.kt` | 20 | 0 | every Room migration 1->13 (8->9 rebuilds exercise_performances with nullable RIR; 9->10 import columns; 10->11 profile v2; 11->12 RIR source; 12->13 folders) on the real exported schemas with rows, registration is contiguous, plus the full chain on the real database class |
| `BeginnerRedHoldFlowTest` | `app/src/androidTest/java/com/autofit/ui/BeginnerRedHoldFlowTest.kt` | 1 | 0 | end to end: a run-down beginner keeps the last weight with the "not feeling your best today" reason |
| `DoneAsPlannedFlowTest` | `app/src/androidTest/java/com/autofit/ui/DoneAsPlannedFlowTest.kt` | 2 | 0 | end to end: untouched tick saved PLANNED with the label, an edited row LOGGED; real-Room prescription inputs still read PLANNED |
| `PlateauFlowTest` | `app/src/androidTest/java/com/autofit/ui/PlateauFlowTest.kt` | 3 | 0 | end to end: six flat Bench sessions show the plateau note; snooze hides it |
| `SmokeTest` | `app/src/androidTest/java/com/autofit/ui/SmokeTest.kt` | 57 | 0 | Readiness headline, Finish button and sheet, warm-up collapse, summary in reduced motion, and the later screens' smoke checks |
| `StartingWeightFlowTest` | `app/src/androidTest/java/com/autofit/ui/StartingWeightFlowTest.kt` | 2 | 0 | end to end: a never-logged lift gets a starting-weight suggestion from a related lift; Use fills the rows |
| `TestTagsSmokeTest` | `app/src/androidTest/java/com/autofit/ui/TestTagsSmokeTest.kt` | 2 | 0 | the stable test tags exist on the Workout and Today screens (fake state) |
| `WhyThisWeightFlowTest` | `app/src/androidTest/java/com/autofit/ui/WhyThisWeightFlowTest.kt` | 1 | 0 | end to end: Demo Red shows "Lighter today" with the Demo prefix; tapping expands "Based on" |

Perf tests (`com.autofit.perf`, NFR-01 timing) run separately with `fresh-test.ps1 -Perf`; see `nfr-evidence.md`.

## Maestro flows (`maestro/`)

Last results: `docs/reports/test-runs/maestro-2026-11-23_1458.xml` (smoke run); spec flows: their spec reports.

| Flow | Tags | Last result |
|---|---|---|
| `beginner-red-hold` | spec, beginner-red-hold | see spec report |
| `done-as-planned` | spec, done-as-planned | see spec report |
| `smoke-beginner-no-jargon` | smoke, beginner | SUCCESS |
| `smoke-checkin` | smoke, checkin | SUCCESS |
| `smoke-history` | smoke, history | SUCCESS |
| `smoke-plates` | smoke, plates | SUCCESS |
| `smoke-progress` | smoke, progress | SUCCESS |
| `smoke-readiness-matrix` | smoke, readiness | ERROR |
| `smoke-rotation` | smoke, workout | SUCCESS |
| `smoke-routine-editor` | smoke, routine | SUCCESS |
| `smoke-settings` | smoke, settings | SUCCESS |
| `smoke-swap-offline` | smoke, swap | SUCCESS |
| `smoke-today` | smoke, today | SUCCESS |
| `smoke-workout-log-finish` | smoke, workout | SUCCESS |
| `why-this-weight` | spec, why-this-weight | see spec report |

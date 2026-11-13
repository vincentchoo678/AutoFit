# AutoFit diagrams (drawn from the code)

Written 13 Nov 2026 against commit `a3e651a`. Each diagram is Mermaid and lists the classes and files it was drawn from. Paths are
relative to `app/src/main/java/com/autofit/` unless they start with `app/`. Syntax check: see the last section.

## 1. Layered architecture

```mermaid
flowchart TB
    subgraph PRES["presentation/ : Compose screens + ViewModels (StateFlow)"]
        direction LR
        P1["today / readiness<br/>TodayViewModel, ReadinessViewModel"]
        P2["routine<br/>RoutineViewModel, RoutineEditorViewModel"]
        P3["workout<br/>WorkoutViewModel, WorkoutSummaryViewModel,<br/>EditWorkoutViewModel, RestTimerService"]
        P4["history / importing / profile / settings<br/>HistoryViewModel, ImportViewModel, ProfileViewModel"]
    end

    subgraph DOM["domain/ : pure Kotlin, no Android, Room or network imports"]
        direction LR
        D1["readiness<br/>AssessReadinessUseCase<br/>EvaluateReadinessUseCase"]
        D2["overload<br/>PrescribeOverloadUseCase<br/>CalculateProgressiveOverloadUseCase<br/>prescribeBeginner, prescribeBodyweightReps,<br/>prescribeCardio, toLoadableBarbellWeight"]
        D3["routine + validation<br/>validateRoutineStructure<br/>ValidateGeneratedRoutineUseCase<br/>routineReminders, RoutineLibrary"]
        D4["swap<br/>selectSwapCandidates<br/>SuggestExerciseSwapUseCase"]
        D5["ports (interfaces)<br/>WorkoutRepository, ReadinessRepository,<br/>RoutineRepository, ProfileRepository,<br/>MasterExerciseRepository, CloudAiRepository,<br/>RhrDataSource, SwapAiService, SwapCacheRepository"]
        D6["common<br/>AutoFitConstants"]
    end

    subgraph DATA["data/ : implementations"]
        direction LR
        R1["repository<br/>WorkoutRepositoryImpl, ReadinessRepositoryImpl,<br/>RoutineRepositoryImpl, ProfileRepositoryImpl,<br/>MasterExerciseRepositoryImpl, SwapCacheRepositoryImpl,<br/>HistoryRepositoryImpl, ImportRepositoryImpl"]
        R2["local<br/>AppDatabase v13, DAOs, entities,<br/>mappers, MasterExerciseSeeder"]
        R3["healthconnect<br/>HealthConnectManager"]
        R4["ai<br/>CloudAiRepositoryImpl, RoutinePayloadBuilder,<br/>ClaudeAiClient, ClaudeSwapAiService,<br/>RoutinePrompt, RoutineSchema, DTOs"]
        R5["settings<br/>SharedPreferencesSettingsRepository"]
    end

    DI["AutoFitApplication<br/>manual DI root: builds every repository<br/>and use case with by lazy"]

    ROOM[("Room / SQLite<br/>on the phone")]
    HC[("Health Connect<br/>on the phone, optional")]
    API(["Claude API<br/>api.anthropic.com, HTTPS"])

    PRES -->|"calls use cases and ports"| DOM
    DATA -->|"implements ports"| DOM
    DI -.->|"wires"| PRES
    DI -.->|"wires"| DOM
    DI -.->|"wires"| DATA
    R1 --> R2
    R2 --> ROOM
    R3 -->|"read resting heart rate"| HC
    R4 -->|"routine generation and swap only"| API
    R4 --> R1
```

Drawn from: `AutoFitApplication.kt:43-237` (every `by lazy` provider: database `:54`, `rhrDataSource` `:58`, repositories `:67-175`,
`aiClient` `:182`, `suggestExerciseSwap` `:205`, `cloudAiRepositoryImpl` `:212`); the port interfaces in `domain/repository/*.kt`,
`domain/swap/SwapModels.kt:37,48`; `data/repository/*.kt`; `data/local/AppDatabase.kt:52`;
`data/healthconnect/HealthConnectManager.kt:35`; `data/ai/ClaudeAiClient.kt:45`. Dependency direction (data and presentation depend
on domain, never the reverse) is confirmed in `docs/reports/code-review-fable.md` section 6 item 2. One known exception: two screens
import `HealthConnectManager` directly for the permission contract (same review, finding L2).

## 2. Hybrid boundary: what stays on the phone and what is sent

```mermaid
flowchart LR
    subgraph PHONE["ON THE PHONE (works offline)"]
        direction TB
        L1["All arithmetic<br/>readiness flag, RHR deviation, RIR delta,<br/>red streak, load and rep prescription, deload"]
        L2["Stays local, never sent<br/>resting heart rate and baseline<br/>readiness_history rows<br/>body measurements<br/>per-set rows, dates, day names<br/>custom exercise names, any free text<br/>workouts older than the last two"]
        L3["RoutinePayloadBuilder<br/>last 2 completed workouts,<br/>one summary per exercise"]
        L4["selectSwapCandidates + capForAi<br/>same muscle group, user's equipment,<br/>not in the workout, max 20, no custom"]
        L5["ExerciseSwapCacheDao<br/>checked BEFORE any network call"]
        L6["Guardrails<br/>DTO parse, structure rules,<br/>master list, allowed list"]
        L7[("Room")]
    end

    subgraph CLOUD["CLOUD AI (Claude API)"]
        direction TB
        C1["Job a: routine generation"]
        C2["Job b: swap suggestion"]
    end

    L3 -->|"profile: experienceLevel, experienceDescription, goal,<br/>daysPerWeek, trainingLocation, equipmentAccess,<br/>age, gender, dailyActivity<br/>recentWorkouts (max 2): per exercise name, topWeightKg,<br/>repsRange, avgRir, setCount<br/>allowedExercises, allowedCardio<br/>+ repair note on a second attempt"| C1
    C1 -->|"routineName<br/>days: dayName + items<br/>item: kind, exerciseName, sets, repRangeLow,<br/>repRangeHigh, targetRir, minutes, effort<br/>(no weight field exists)"| L6
    L5 -->|"cache miss only"| L4
    L4 -->|"originalExerciseName, muscleGroup,<br/>candidateNames"| C2
    C2 -->|"exercise (one name), reason"| L6
    L6 -->|"only a fully valid answer is saved"| L7
    L7 --> L1
    L7 --> L3
    L7 --> L5
```

Drawn from: request DTOs `data/ai/dto/RoutineGenerationDtos.kt:7-54` (`ProfileMetadataDto`, `CompressedExerciseDto`,
`CompressedWorkoutDto`, `RoutineGenerationRequestPayload`) and `data/ai/dto/ExerciseSwapDtos.kt:7-11`
(`ExerciseSwapRequestPayload`); response DTOs `RoutineGenerationDtos.kt:62-86` and `ExerciseSwapDtos.kt:13-17`; the builder
`data/ai/RoutinePayloadBuilder.kt:39-99` (two-workout read `:45`, custom names removed `:52,57,85`, day name and date not sent `:98`);
`domain/swap/SwapCandidateSelector.kt:17-41`; cache-first order `domain/swap/SuggestExerciseSwapUseCase.kt:32-38`; swap prompt
`data/ai/SwapPrompt.kt:13-22`. `age`, `gender`, `dailyActivity` and `avgRir` are left out of the JSON when null. The top weight is
context for exercise choice only; the response has no weight field, so the AI cannot prescribe a load.

## 3. Readiness and overload decision flow

```mermaid
flowchart TD
    S0(["Session start"]) --> DEMO{"Debug demo scenario on?"}
    DEMO -->|"yes"| DEMOV["Sample RHR and RIR delta<br/>go through the same evaluator"]
    DEMO -->|"no"| SIG["Gather signals"]
    SIG --> RHR["RHR: today vs 7-day baseline<br/>Health Connect, optional;<br/>missing, not granted or failed = no signal"]
    SIG --> RIR["RIR delta of the last completed session<br/>mean of achieved minus target;<br/>older than 7 days = no signal"]
    RHR --> HAS{"Which signals exist?"}
    RIR --> HAS
    DEMOV --> FUSE
    HAS -->|"neither"| YDEF["YELLOW by default<br/>'Not enough data yet'<br/>hasRealSignal = false"]
    HAS -->|"one or both"| FUSE["Score each signal 0, 1 or 2<br/>RHR deviation: up to 3 % = 0, up to 7 % = 1, above = 2<br/>RIR delta: 0 or more = 0, -1 or more = 1, below = 2<br/>fused score = the WORSE of the two"]
    FUSE --> FLAG{"Flag"}
    FLAG -->|"0"| G["GREEN"]
    FLAG -->|"1"| Y["YELLOW"]
    FLAG -->|"2"| R["RED<br/>streak = saved red streak + 1"]
    YDEF --> Y

    G --> KIND
    Y --> KIND
    R --> KIND
    KIND{"Exercise kind?"}
    KIND -->|"cardio"| CARD["prescribeCardio<br/>minutes and effort only,<br/>outside all strength maths"]
    KIND -->|"no history"| FIRST["No computed weight:<br/>the user enters a starting weight"]
    KIND -->|"bodyweight, no added load"| BW["Reps are the load<br/>Green +1 rep, +2 if RIR surplus is 2 or more<br/>Yellow +1 if target met, else hold<br/>Red reps x0.85, deload reps x0.80<br/>never above the top of the range"]
    KIND -->|"weighted"| SIMP{"Beginner mode<br/>(NEW / SOME, RIR hidden)<br/>and flag not RED?"}

    SIMP -->|"yes"| BEG["prescribeBeginner"]
    BEG --> B1{"Yellow from a real signal?"}
    B1 -->|"yes"| BH["Hold weight and reps"]
    B1 -->|"no: Green, or Yellow with no data"| B2{"All sets at the top of the range<br/>and last effort not Hard?"}
    B2 -->|"yes"| BUP["+5 % load, reps back to the bottom"]
    B2 -->|"no"| BREP["+1 rep, capped at the top,<br/>or hold if a set missed the bottom"]

    SIMP -->|"no"| W{"Flag"}
    W -->|"GREEN"| WG["Load up 2.5 % to 5 %<br/>beginner tier: 5.0 %<br/>intermediate tier: 2.5 % + 0.5 % per RIR surplus,<br/>surplus capped at 3, so 4.0 % at most<br/>reps unchanged"]
    W -->|"YELLOW"| WY{"RIR target met last session?"}
    WY -->|"yes"| WYC{"Last reps + 1 within the rep range?"}
    WYC -->|"yes"| WY1["Same weight, +1 rep"]
    WYC -->|"no"| WY2["Hold weight and reps<br/>(Yellow cap at the range top)"]
    WY -->|"no"| WY2
    W -->|"RED"| WR{"Consecutive red sessions 2 or more?"}
    WR -->|"no"| WR1["Load -15 %, reps unchanged"]
    WR -->|"yes"| WR2["DELOAD: load -20 %, reps x0.7"]

    WG --> RND
    WY1 --> RND
    WY2 --> RND
    WR1 --> RND
    WR2 --> RND
    BH --> RND
    BUP --> RND
    BREP --> RND
    RND["Round to 1.25 kg;<br/>barbell: snap to a loadable weight<br/>for the user's bar and plates"] --> OUT(["Prescription: weight and reps.<br/>Sets are never changed."])
    BW --> OUT
    CARD --> OUT
    FIRST --> OUT

    OUT --> FIN["Workout finished today"]
    FIN --> SAVE["Save ONE readiness_history row<br/>with the assessment that was used.<br/>Not saved: discard, backdated finish, demo mode"]
```

Drawn from: `domain/readiness/AssessReadinessUseCase.kt:74-140` (demo override `:75`, RIR age limit `:99`, fusion cases `:106-111`,
Yellow default `:113`, streak `:122`, deload flag `:136`); `domain/readiness/EvaluateReadinessUseCase.kt:27-64` (fallback `:32`,
percent deviation `:46`, worst signal `:49`); thresholds `domain/workout/SessionSummary.kt:66-78` and
`domain/common/AutoFitConstants.kt:15-32`; routing `domain/overload/BodyweightOverload.kt:129-168` (`PrescribeOverloadUseCase.compute`:
bodyweight branch `:141`, beginner branch `:149-151`, Yellow cap `:152` and `:174-186`, loadable snap `:156-162`);
`domain/overload/CalculateProgressiveOverloadUseCase.kt:41-120` (Green `:41`, Yellow `:70`, Red `:91`, rounding `:122`);
`domain/overload/BeginnerProgression.kt:33-82`; `domain/overload/BodyweightOverload.kt:22-78`; `domain/overload/CardioOverload.kt:36`;
`domain/overload/LoadableWeight.kt:44`; first-time rule `presentation/workout/WorkoutViewModel.kt:587`; saving
`domain/workout/FinishWorkoutUseCase.kt:18-41`; constants `AutoFitConstants.kt:35-38,55-64,74-77,159`.

## 4. AI generation pipeline with every guardrail and failure path

```mermaid
flowchart TD
    T(["User taps Generate<br/>RoutineViewModel.generateRoutine"]) --> PB["RoutinePayloadBuilder<br/>profile + last 2 workouts compressed<br/>+ allowedExercises + allowedCardio<br/>custom names removed"]
    PB --> A1["Attempt 1 of 2<br/>ClaudeAiClient.generateRoutine<br/>system prompt v3, JSON schema with name enum,<br/>thinking disabled, max_tokens 8192"]
    A1 --> NET{"HTTP result"}
    NET -->|"IOException"| F1["FAIL: NETWORK or TIMEOUT<br/>no retry"]
    NET -->|"400 'Schema is too complex'"| ENUM["Retry ONCE without the name enum<br/>(name guardrails still apply)"]
    ENUM --> NET
    NET -->|"429"| F2["FAIL: RATE_LIMITED"]
    NET -->|"401 / 403"| F3["FAIL: AUTH"]
    NET -->|"5xx"| F4["FAIL: SERVER"]
    NET -->|"200"| STOP{"stop_reason"}
    STOP -->|"max_tokens"| F5["FAIL: INVALID_RESPONSE<br/>(cut off)"]
    STOP -->|"refusal"| F6["FAIL: INVALID_RESPONSE<br/>(never parsed)"]
    STOP -->|"other"| PARSE{"Text block decodes into<br/>AiRoutineResponseDto?"}
    PARSE -->|"no"| F7["FAIL: INVALID_RESPONSE<br/>(malformed JSON, never partly accepted)"]
    PARSE -->|"yes"| MAP{"Every kind and effort known?<br/>toDomainOrNull"}
    MAP -->|"no"| F7
    MAP -->|"yes"| STRUCT{"Hard structure rules pass?<br/>validateRoutineStructure:<br/>day count, 3-8 items, sets 1-5, reps 3-30,<br/>width 2-6, RIR 0-4 step 0.5, cardio limits, names"}
    STRUCT -->|"no, attempt 1"| REPAIR["ONE repair call:<br/>same request + note listing the broken rules"]
    REPAIR --> A1
    STRUCT -->|"no, attempt 2"| F8["FAIL: INVALID_ROUTINE_STRUCTURE"]
    STRUCT -->|"yes"| MASTER{"Every name in master_exercises?<br/>case-insensitive"}
    MASTER -->|"no"| F9["FAIL: HALLUCINATED_EXERCISE<br/>whole routine rejected, never retried,<br/>never corrected"]
    MASTER -->|"yes"| ALLOW{"Every name in the allowed list<br/>for the user's equipment?<br/>strength vs cardio lists"}
    ALLOW -->|"no"| F9
    ALLOW -->|"yes"| CANON["Use the library's spelling of each name"]
    CANON --> OK["AiOutcome.Success"]
    OK --> SAVE["RoutineLibrary.saveNew<br/>a NEW saved_routines row;<br/>the old routine is untouched"]
    SAVE --> SOFT["Soft targets: gentle reminders only<br/>(editor), never a rejection"]

    F1 --> MSG
    F2 --> MSG
    F3 --> MSG
    F4 --> MSG
    F5 --> MSG
    F6 --> MSG
    F7 --> MSG
    F8 --> MSG
    F9 --> MSG
    MSG(["Friendly message per reason.<br/>NOTHING is saved."])
```

Drawn from: `presentation/routine/RoutineViewModel.kt:232-262` (the only save, `:243`); `data/repository/CloudAiRepositoryImpl.kt:44-78`
(repair loop `:67-76`), `:85-167` (network failure `:100-103`, unknown kind or effort `:105-107`, structure `:110-118`, master list
`:121-132`, allowed list `:136-154`, canonical names `:159-166`); `data/ai/ClaudeAiClient.kt:66-89` (schema-too-complex retry `:83-87`),
`:103-211` (thinking off `:122`, HTTP error `:143-154`, `max_tokens` `:165-171`, refusal `:173-176`, no text block `:178-183`,
parse failure `:187-191`, exceptions `:197-210`); `data/ai/AiErrorMapping.kt:11-20`; `data/ai/prompt/RoutineSchema.kt:25`;
`data/ai/prompt/RoutinePrompt.kt:12,29,35`; `domain/routine/RoutineStructure.kt:16-40` and `domain/routine/RoutineEditing.kt:154`;
`domain/validation/ValidateGeneratedRoutineUseCase.kt:18-37`; `data/local/dao/MasterExerciseDao.kt:33,37`;
`domain/routine/RoutineLibrary.kt:37`; `domain/common/AutoFitConstants.kt:289,302`. The seven paths match
`docs/reports/code-review-fable.md` section 3.1 (success, malformed JSON, refusal, `max_tokens`, bad name, structure failure,
network or HTTP error); `UNKNOWN` covers any other exception (`ClaudeAiClient.kt:207-210`).

## 5. Room v13 entity-relationship diagram

Solid lines are real foreign keys. Dotted lines are links kept on purpose **without** a foreign key.

```mermaid
erDiagram
    workout_logs ||--o{ exercise_performances : "workoutLogId FK, ON DELETE CASCADE"
    master_exercises ||--o{ exercise_performances : "exerciseId FK, ON DELETE RESTRICT"
    master_exercises ||--o{ exercise_swap_cache : "originalExerciseId FK, CASCADE"
    master_exercises ||--o{ exercise_swap_cache : "substituteExerciseId FK, CASCADE"
    saved_routines |o..o{ workout_logs : "routineId, NO foreign key"
    routine_folders |o..o{ saved_routines : "folderId, NO foreign key"
    master_exercises }o..o{ saved_routines : "exercise NAMES inside routineJson, NO foreign key"

    workout_logs {
        INTEGER id PK "autoincrement"
        TEXT routineDayName
        INTEGER startedAtMillis
        INTEGER completedAtMillis "null while unfinished"
        TEXT notes "nullable"
        INTEGER routineId "nullable, no FK"
        TEXT importSource "nullable"
        TEXT importBatchId "nullable, indexed"
    }
    exercise_performances {
        INTEGER id PK "autoincrement; one row per set, one row per cardio log"
        INTEGER workoutLogId FK
        INTEGER exerciseId FK
        INTEGER setNumber
        REAL weightKg
        INTEGER reps
        REAL rirAchieved "nullable"
        INTEGER timestampMillis
        REAL targetRir "nullable"
        INTEGER durationSec "nullable, cardio"
        INTEGER distanceMeters "nullable, cardio"
        TEXT effort "nullable, cardio"
        TEXT rirSource "nullable: LOGGED, EFFORT_TAP, IMPORTED_RPE"
    }
    master_exercises {
        INTEGER id PK "autoincrement"
        TEXT name UK "unique index"
        TEXT primaryMuscleGroup
        TEXT equipmentType
        INTEGER isCompound
        TEXT requiredEquipment
        INTEGER isCustom
        TEXT trackingType
    }
    exercise_swap_cache {
        INTEGER id PK "autoincrement"
        INTEGER originalExerciseId FK "unique with substituteExerciseId"
        INTEGER substituteExerciseId FK
        TEXT source
        INTEGER timesUsed
        INTEGER cachedAtMillis
    }
    readiness_history {
        INTEGER id PK "autoincrement"
        INTEGER dateEpochDay UK "one row per day"
        INTEGER todayRhr "nullable"
        REAL sevenDayRhrBaselineAvg "nullable"
        REAL targetRir
        REAL actualRir
        TEXT evaluatedFlag
        INTEGER usedFallback
        INTEGER consecutiveRedFlags
        INTEGER createdAtMillis
    }
    saved_routines {
        INTEGER id PK "autoincrement"
        TEXT routineName
        TEXT routineJson "days and items as JSON"
        INTEGER isActive
        INTEGER createdAtMillis
        TEXT source
        INTEGER folderId "nullable, no FK"
    }
    routine_folders {
        INTEGER id PK "autoincrement"
        TEXT name
        INTEGER position
        INTEGER collapsed
        INTEGER createdAtMillis
    }
    user_profile {
        INTEGER id PK "single row, not autoincrement"
        TEXT experienceLevel
        TEXT primaryGoal
        INTEGER daysPerWeek
        TEXT equipmentAccess
        TEXT trainingLocation
        INTEGER hasPool
        TEXT dailyActivity "nullable"
        INTEGER age "nullable"
        TEXT gender "nullable"
    }
    body_measurements {
        INTEGER id PK "autoincrement"
        TEXT type "indexed with measuredAt"
        REAL value
        INTEGER measuredAt
    }
```

Drawn from: the exported schema `app/schemas/com.autofit.data.local.AppDatabase/13.json` (tables, columns, primary keys, indices and
foreign keys were read from it by script); `data/local/AppDatabase.kt:52` (version 13), `:72-229` (migrations 1 -> 2 to 12 -> 13),
`:249` (`MIGRATIONS`); entities in `data/local/entity/*.kt`.

The deliberate "no foreign key" links, and the test that pins each behaviour:

| Link | Why there is no foreign key | Test |
|---|---|---|
| `workout_logs.routineId` -> `saved_routines.id` | Deleting a routine must keep its workout history. Imported and quick workouts have `routineId = null` | `DaoRulesTest.deletingARoutine_leavesItsWorkouts` |
| `saved_routines.folderId` -> `routine_folders.id` | Deleting a folder un-files its routines and never deletes them (`docs/PROJECT_STATE.md` section 4: "no FK") | `DaoRulesTest.deletingAFolder_unfilesItsRoutines_deletesOnlyTheFolder_andKeepsHistoryAndOtherFolders` |
| `saved_routines.routineJson` -> `master_exercises.name` | A routine is stored as JSON and refers to exercises by name; names are validated before saving, and the library is synced by name with ids preserved | `SavedRoutineJsonTest`, `DaoRulesTest.seedSync_updatesLibraryRowsInPlace_keepingTheirId` |

`readiness_history`, `user_profile` and `body_measurements` have no relationships: readiness is keyed by date (one row per day), the
profile is a single row, and measurements are independent. `exercise_performances.exerciseId` uses RESTRICT, so an exercise with
logged sets cannot be deleted (`DaoRulesTest.customExerciseWithLoggedSets_cannotBeDeleted_byTheAppCheckOrTheDatabase`).

## Syntax check

**The diagrams were not parsed by Mermaid itself.** The Mermaid command-line tool is not installed on this machine, and installing
the `mermaid` package to parse them was blocked in the session that wrote this file. What was done instead:

- Each block was read against the Mermaid grammar by hand: every label is in double quotes, line breaks are `<br/>`, no node id is a
  reserved word (`end`, `graph`, `class`, `style`), and the ER diagram uses only `PK` / `FK` / `UK` keys and quoted comments.
- A small local script checked the structure of all five blocks: balanced quotes and brackets on every line, `subgraph` / `end`
  pairs, every node id used in an edge has a label, node shapes are one of `["..."]`, `(["..."])`, `[("...")]`, `{"..."}`, and every
  ER attribute and relationship line matches the expected pattern. Result: 5 blocks, no issue found (diagrams 1 to 4 are
  `flowchart` with 22, 11, 37 and 26 nodes or subgraphs; diagram 5 is `erDiagram` with 9 entities).

That is a structural check, not a render. Before using the diagrams in the report, paste each block into https://mermaid.live or
open this file in a Markdown preview that renders Mermaid (GitHub does), and fix any block that fails to draw.

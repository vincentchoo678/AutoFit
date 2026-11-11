# Current routine-generation prompt and contract

Read-only audit of what AutoFit sends to and expects back from the Claude API for **routine generation**. No code was changed. Paths are relative to `app/src/main/java/com/autofit/`.

## 1. Where things are built

| Piece | File | Function / symbol |
|---|---|---|
| System prompt | `data/ai/ClaudeAiClient.kt:198` | `ROUTINE_GENERATION_SYSTEM_PROMPT` (private val in `companion object`) |
| User message | `data/ai/ClaudeAiClient.kt:70` | `generateRoutine()`: `json.encodeToString(RoutineGenerationRequestPayload.serializer(), payload)` |
| Payload assembly | `data/ai/RoutinePayloadBuilder.kt:37` | `RoutinePayloadBuilder.buildRoutineGenerationPayload(profile, recentWorkoutLimit = 2)` |
| Profile mapping | `data/ai/RoutinePayloadBuilder.kt:62` | `UserProfile.toDto()` |
| Workout compression | `data/ai/RoutinePayloadBuilder.kt:70` | `CompletedWorkoutSummary.toCompressedDto(customNames)` |
| Request/response DTOs | `data/ai/dto/RoutineGenerationDtos.kt` | see section 5 |
| HTTP body | `data/ai/ClaudeAiClient.kt:91` | `callClaude()` |
| Orchestration and post-validation | `data/repository/CloudAiRepositoryImpl.kt:19` | `generateRoutine(profile)` |
| Caller | `presentation/routine/RoutineViewModel.kt:122` | `generateRoutine(profile, activate)` |
| Wiring | `AutoFitApplication.kt:144` and `:170` | `ClaudeAiClient()` and `CloudAiRepositoryImpl(...)` |

The user message is **not** a text template. It is the minified JSON serialisation of `RoutineGenerationRequestPayload`, sent as the single `user` message `content` string.

## 2. System prompt (verbatim)

Raw string with `trimIndent()`. The blank lines are real.

```text
You are AutoFit's routine generation engine. Respond with ONLY valid JSON matching this exact schema — no markdown code fences, no prose, no explanation:

{"routineName": string, "days": [{"dayName": string, "exercises": [{"exerciseName": string, "sets": int, "repRangeLow": int, "repRangeHigh": int, "targetRir": float}]}]}

Rules:
- The request includes "allowedExercises". Every exerciseName you output MUST be copied exactly, character for character, from that list. Never output a name that is not in it, and never rename, pluralise or add equipment words to a name. If you cannot fill a slot from the list, use fewer exercises rather than inventing one.
- Use the provided profile metadata and recent workout summary to inform exercise selection, volume, and progression — do not ignore them.
- Output raw JSON only. Any text outside the JSON object will cause a parsing failure.
```

## 3. User message template (verbatim shape)

Single line of JSON, no pretty-printing (`Json { ignoreUnknownKeys = true }`, default encoder). Placeholders are in `<angle brackets>`.

```json
{"profile":{"experienceLevel":"<BEGINNER|INTERMEDIATE>","goal":"<HYPERTROPHY|STRENGTH|GENERAL_FITNESS>","daysPerWeek":<int>,"equipmentAccess":[<"EQUIPMENT_TOKEN", ...>]},"recentWorkouts":[{"day":"<routineDayName>","date":"<ISO yyyy-MM-dd>","exercises":[{"name":"<exercise name>","topWeightKg":<float>,"repsRange":"<minReps>-<maxReps>","avgRir":<float>,"setCount":<int>}]}],"allowedExercises":["<name>", ...]}
```

How each placeholder is filled:

- `experienceLevel`, `goal`: the enum `.name` (domain enums `ExperienceLevel`, `TrainingGoal`).
- `equipmentAccess`: `profile.availableEquipment` sorted by enum ordinal, mapped with `Equipment.toDbToken()`.
  - Gym = all 8 tokens: `DUMBBELLS, BARBELL, BENCH, PULL_UP_BAR, RESISTANCE_BANDS, KETTLEBELL, CABLE_STATION, MACHINES`.
  - Home = the ticked home equipment only.
  - Training location itself (GYM/HOME) is **not** sent. It is implied by the tokens.
- `recentWorkouts`: from `WorkoutRepository.getRecentCompletedWorkouts(limit = 2)`, newest first (`ORDER BY completedAtMillis DESC LIMIT :limit`).
  - Per exercise: `topWeightKg` = max weight, `repsRange` = `min-max` reps, `avgRir` = mean RIR as a Float, `setCount` = number of sets.
  - Custom (user-created) exercises are filtered out so their names never leak.
  - An empty list is sent for a user with no history.
- `allowedExercises`: all `master_exercises` where `isCustom = false` **and** every required equipment is owned (`isAvailableWith`). The DAO order is `ORDER BY name ASC`.

## 4. Worked example

**Inputs**

- Profile: `BEGINNER`, `HYPERTROPHY`, 4 days/week, `HOME`, home equipment = {Dumbbells, Bench}.
- Two fake completed workouts:
  - Push A, 2026-11-03: Dumbbell Bench Press 3 sets at 20 kg, reps 8–10, RIR 2/2/2. Dumbbell Shoulder Press 3 sets at 12.5 kg, reps 8–10, RIR 2/2/1.
  - Pull A, 2026-11-01: Dumbbell Row 3 sets at 22.5 kg, reps 9–12, RIR 2/3/2.5 (mean 2.5). Dumbbell Curl 2 sets at 10 kg, reps 10–12, RIR 1/1.

> **Method note.** I did not run the builder: this was a read-only task and a throwaway test would add a file to `src/test`. The JSON below was produced by a script that applies the builder's exact rules to the real seed list in `data/local/entity/MasterExerciseEntity.kt`. The rules are the equipment filter, `isCustom` exclusion, ordinal-sorted tokens, field names and the `min-max` rule. The allowed list is sorted by raw byte order to mimic SQLite's `ORDER BY name ASC`. The allowed count (**90**) comes from the seed file and assumes no custom exercises exist. If you need byte-exact proof, say so and I'll run it as a temporary JVM test and delete it afterwards. The `avgRir` value `1.6666666` is how a Kotlin `Float` of 5/3 serialises.

**Filled user message (exact string sent, 2,339 characters)**

```json
{"profile":{"experienceLevel":"BEGINNER","goal":"HYPERTROPHY","daysPerWeek":4,"equipmentAccess":["DUMBBELLS","BENCH"]},"recentWorkouts":[{"day":"Push A","date":"2026-11-03","exercises":[{"name":"Dumbbell Bench Press","topWeightKg":20.0,"repsRange":"8-10","avgRir":2.0,"setCount":3},{"name":"Dumbbell Shoulder Press","topWeightKg":12.5,"repsRange":"8-10","avgRir":1.6666666,"setCount":3}]},{"day":"Pull A","date":"2026-11-01","exercises":[{"name":"Dumbbell Row","topWeightKg":22.5,"repsRange":"9-12","avgRir":2.5,"setCount":3},{"name":"Dumbbell Curl","topWeightKg":10.0,"repsRange":"10-12","avgRir":1.0,"setCount":2}]}],"allowedExercises":["Archer Push-Up","Arnold Press","Bear Crawl","Bench Dip","Bicycle Crunch","Bird Dog","Bodyweight Squat","Bodyweight Triceps Extension","Bulgarian Split Squat","Chest-Supported Dumbbell Row","Concentration Curl","Cossack Squat","Curtsy Lunge","Dead Bug","Decline Dumbbell Press","Decline Push-Up","Decline Sit-Up","Diamond Push-Up","Donkey Kick","Doorframe Row","Dumbbell Bench Press","Dumbbell Bulgarian Split Squat","Dumbbell Calf Raise","Dumbbell Curl","Dumbbell Deadlift","Dumbbell Floor Press","Dumbbell Fly","Dumbbell Front Raise","Dumbbell Glute Bridge","Dumbbell Hip Thrust","Dumbbell Pullover","Dumbbell Push Press","Dumbbell Romanian Deadlift","Dumbbell Row","Dumbbell Russian Twist","Dumbbell Shoulder Press","Dumbbell Shrug","Dumbbell Side Bend","Dumbbell Skull Crusher","Dumbbell Squeeze Press","Dumbbell Step-Up","Dumbbell Sumo Squat","Dumbbell Triceps Kickback","Dumbbell Upright Row","Dumbbell Wrist Curl","Flutter Kick","Frog Pump","Glute Bridge","Goblet Squat","Hammer Curl","Hamstring Walkout","Hollow Hold","Incline Dumbbell Curl","Incline Dumbbell Press","Incline Push-Up","Inverted Row (Table)","Isometric Towel Curl","Jump Squat","Lateral Lunge","Lateral Raise","Lying Leg Raise","Mountain Climber","Overhead Triceps Extension","Pike Push-Up","Plank","Plank Up-Down","Prone Y Raise","Pseudo Planche Push-Up","Push-Up","Push-Up Plus","Rear Delt Fly","Renegade Row","Reverse Crunch","Reverse Lunge","Reverse Snow Angel","Russian Twist","Shoulder Tap","Side Plank","Single-Leg Calf Raise","Single-Leg Glute Bridge","Single-Leg Romanian Deadlift","Standing Calf Raise","Superman","Towel Row","V-Up","Walking Lunge","Wall Handstand Push-Up","Wall Sit","Wide Push-Up","Zottman Curl"]}
```

Pretty-printed profile and workouts, for reading only (the real message is minified):

```json
{
  "profile": { "experienceLevel": "BEGINNER", "goal": "HYPERTROPHY", "daysPerWeek": 4, "equipmentAccess": ["DUMBBELLS", "BENCH"] },
  "recentWorkouts": [
    { "day": "Push A", "date": "2026-11-03", "exercises": [
      { "name": "Dumbbell Bench Press",    "topWeightKg": 20.0, "repsRange": "8-10",  "avgRir": 2.0,       "setCount": 3 },
      { "name": "Dumbbell Shoulder Press", "topWeightKg": 12.5, "repsRange": "8-10",  "avgRir": 1.6666666, "setCount": 3 } ] },
    { "day": "Pull A", "date": "2026-11-01", "exercises": [
      { "name": "Dumbbell Row",            "topWeightKg": 22.5, "repsRange": "9-12",  "avgRir": 2.5,       "setCount": 3 },
      { "name": "Dumbbell Curl",           "topWeightKg": 10.0, "repsRange": "10-12", "avgRir": 1.0,       "setCount": 2 } ] }
  ],
  "allowedExercises": [ "...90 names, listed in full in the exact string above..." ]
}
```

## 5. Response DTOs and JSON shape

Request DTOs (`data/ai/dto/RoutineGenerationDtos.kt`, all `@Serializable`):

| DTO | Fields |
|---|---|
| `RoutineGenerationRequestPayload` | `profile: ProfileMetadataDto`, `recentWorkouts: List<CompressedWorkoutDto>`, `allowedExercises: List<String>` |
| `ProfileMetadataDto` | `experienceLevel: String`, `goal: String`, `daysPerWeek: Int`, `equipmentAccess: List<String>` |
| `CompressedWorkoutDto` | `day: String`, `date: String`, `exercises: List<CompressedExerciseDto>` |
| `CompressedExerciseDto` | `name: String`, `topWeightKg: Float`, `repsRange: String`, `avgRir: Float`, `setCount: Int` |

Response DTOs (none has default values, so every field is required):

| DTO | Fields |
|---|---|
| `AiRoutineResponseDto` | `routineName: String`, `days: List<AiRoutineDayDto>` |
| `AiRoutineDayDto` | `dayName: String`, `exercises: List<AiRoutineExerciseDto>` |
| `AiRoutineExerciseDto` | `exerciseName: String`, `sets: Int`, `repRangeLow: Int`, `repRangeHigh: Int`, `targetRir: Float` |

The only JSON shape described in the prompt is the one-line schema in section 2. There is no example output, no field constraints (ranges, counts) and no mention of `daysPerWeek` semantics.

Mapped to domain by `AiRoutineResponseDto.toDomain()` in `data/mapper/RoutineMappers.kt:23`.

## 6. Request settings

| Setting | Value |
|---|---|
| Endpoint | `POST https://api.anthropic.com/v1/messages` |
| Model constant | `MODEL_ROUTINE_GENERATION` (`ClaudeAiClient.kt:195`). Value not changed or restated here. |
| `max_tokens` | `4096` (`MAX_TOKENS`, shared with the swap call) |
| `temperature`, `top_p`, `top_k`, `stop_sequences`, tools, prefill | **None sent.** API defaults apply. |
| Body | `{"model", "max_tokens", "system", "messages":[{"role":"user","content":<payload JSON string>}]}` |
| Headers | `x-api-key` (`BuildConfig.CLAUDE_API_KEY`), `anthropic-version: 2023-06-01`, `content-type: application/json` |
| Connect timeout | 15 s |
| Write timeout | 30 s |
| Read timeout | 90 s |
| Call timeout | 120 s |
| Retries | None in the client. The user re-triggers by tapping Generate again. The ViewModel blocks double taps while `isLoading`. |

## 7. Validation of the response, in order

Inside `ClaudeAiClient.callClaude` (`data/ai/ClaudeAiClient.kt:91`):

1. **Transport errors.** `IOException` maps through `mapAiException`: unknown host, connect or no-route → `NETWORK`; socket or interrupted timeout → `TIMEOUT`; anything else → `UNKNOWN`. Any other exception → `UNKNOWN`.
2. **HTTP status.** Non-2xx maps through `mapHttpStatus`: 429 → `RATE_LIMITED`; 401/403 → `AUTH`; 500–599 → `SERVER`; other → `UNKNOWN`.
3. **Body present.** A null body → `INVALID_RESPONSE`.
4. **Truncation.** `stop_reason == "max_tokens"` → `INVALID_RESPONSE` ("reply was cut off").
5. **Text block.** The first `content` block with `type == "text"` must exist, otherwise → `INVALID_RESPONSE`.
6. **Fence stripping.** Trim, then remove a leading ` ```json ` or ` ``` ` and a trailing ` ``` `. This is lenient formatting cleanup only.
7. **Schema parse.** `json.decodeFromString(AiRoutineResponseDto)` with `ignoreUnknownKeys = true`.
   - Missing or mistyped fields throw `SerializationException` → `INVALID_RESPONSE` ("Malformed JSON…"). Nothing is partially accepted.
   - Extra unknown keys are tolerated.

Then in `CloudAiRepositoryImpl.generateRoutine` (`data/repository/CloudAiRepositoryImpl.kt:19`):

8. **Failure passthrough.** Any `AiOutcome.Failure` from steps 1–7 is returned as-is.
9. **DTO to domain** via `toDomain()`.
10. **Master-list guardrail** (`ValidateGeneratedRoutineUseCase` → `ValidateExerciseNameUseCase` → `MasterExerciseRepository.findByName`, case-insensitive `COLLATE NOCASE`).
    - Fail-closed: if any exercise name in any day is unknown, the whole routine is rejected as `HALLUCINATED_EXERCISE` with `rejectedName` = the first offender.
11. **Equipment guardrail.** Each exercise name, lowercased, must be in `payload.allowedExercises` lowercased.
    - Real exercises outside the allowed list (wrong equipment, or a custom exercise) reject the whole routine as `HALLUCINATED_EXERCISE`.
    - Nothing is dropped or swapped.
12. **Success.** `AiOutcome.Success(routine)` goes to `RoutineViewModel`, which saves it as a new row via `library.saveNew(..., RoutineSource.AI, activate)`. I did not audit `saveNew`.

## 8. Gaps worth knowing about (observations only, nothing changed)

- **No structural validation of the numbers.** Nothing checks:
  - `sets > 0`;
  - `repRangeLow <= repRangeHigh`;
  - that `targetRir` is within a sane range;
  - that the day count equals `daysPerWeek`;
  - that day names are unique or non-blank;
  - that an exercise is not repeated within a day.

  Schema-valid but nonsensical output (for example 0 sets, or 6 days when 4 were requested) passes steps 7–11.
- **Empty days or exercises are accepted.** An empty `days` list, or a day with no exercises, passes the guardrails vacuously. The prompt even invites "fewer exercises".
- **The prompt never states the day count.** It only says to use the profile metadata. `daysPerWeek` is a bare number in the user JSON.
- **Beginner/intermediate and goal guidance is left entirely to the model.** The prompt gives no volume or rep-range rules.
- **Training location is not sent.** Only the equipment tokens are.
- **`temperature` is unset**, so the API default applies and generations are non-deterministic.
- **The fence-stripping in step 6 is a safety net** for a prompt that already says "no fences".
- **Pruning is enforced as specified.** At most 2 workouts, compressed per exercise, with no per-set data, no weights beyond the top weight, and no custom names. The profile carries no PII.

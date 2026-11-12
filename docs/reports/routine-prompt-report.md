# routine-prompt report

Spec: `docs/routine-prompt-spec.md`. Not committed. No schema change, no new dependency, model strings and `local.properties` untouched, no test calls the network.

## What changed
- **Prompt (`data/ai/prompt/RoutinePrompt.kt`)**: `ROUTINE_PROMPT_VERSION = 2`; pure `buildRoutineSystemPrompt()` with the 8 sections of the spec in order (role, adherence first, experience levels, daily activity, days and split, routine design, output rules, example) and `buildRoutineUserMessage(payload, repairNote)`. Every number in the text is interpolated from `AutoFitConstants`. The old inline `ROUTINE_GENERATION_SYSTEM_PROMPT` is gone.
- **Constants (`AutoFitConstants.kt`)**: one constant per principle number: hard limits (items per day 3-8, sets 1-5, reps 3-30, width 2-6, RIR 0-4 step 0.5, name 40, `MAX_GENERATION_ATTEMPTS = 2`), soft targets (exercises and sets per day, weekly volume table, rep ranges, RIR guidance, cardio amounts, PHYSICAL x0.8, reminder thresholds). The editor's `BUILDER_*` limits now point at the same hard constants, so the editor and the AI checks cannot disagree.
- **Payload**: `profile` gains `experienceDescription` and `trainingLocation` (GYM / HOME); `age`, `gender`, `dailyActivity` (null is omitted) were already there; `allowedExercises` (strength) and the new `allowedCardio` are separate, equipment-filtered and never contain custom exercises. `recentWorkouts` is unchanged (last two completed, compressed, strength only).
- **Structured outputs**: `data/ai/prompt/RoutineSchema.kt` builds the schema; `ClaudeAiClient` sends it as `output_config.format` (`type: "json_schema"`), no beta header. Every field of the exercise item is required (`kind`, `exerciseName`, `sets`, `repRangeLow`, `repRangeHigh`, `targetRir`, `minutes`, `effort`) with `additionalProperties: false` everywhere, no unsupported keywords, no optional or union parameters. `exerciseName` is an enum of the allowed strength + cardio names. If the API answers HTTP 400 "Schema is too complex", the client retries ONCE with a plain-string name, logs it (no key, no headers) and counts it (`ClaudeAiClient.schemaFallbacks`). `stop_reason` `refusal` and `max_tokens` give `INVALID_RESPONSE`. The swap call shares `callClaude` but sends no `output_config` and is otherwise unchanged.
- **Response DTOs and mapper**: `kind`, `minutes`, `effort` added (all required); `toDomainOrNull()` converts the 0 / NONE convention back (a cardio item becomes sets 1, reps 0, RIR 0 with its minutes and effort, as everywhere else in the app). An unknown kind, or a cardio effort of NONE, is `INVALID_RESPONSE`.
- **Structure checks**: new pure `validateRoutineStructure(routine, expectedDays)` and `ValidateRoutineStructureUseCase` (`domain/routine/RoutineStructure.kt`), built on the existing `validateRoutine`, with three new issues (`WrongDayCount`, `TooFewExercises` / `TooManyExercises`, `RepRangeWidth`). `AiFailureReason.INVALID_ROUTINE_STRUCTURE` with the message "The AI's routine didn't meet AutoFit's training rules, so it wasn't saved. Try again."
- **Generation flow (`CloudAiRepositoryImpl`)**: parse, structure checks, master-list guardrail, allowed lists (a strength item must be in `allowedExercises`, a cardio item in `allowedCardio`), success. A structure failure triggers ONE repair call with a note such as "Day count was 6, must be 4." (2 attempts in total); a second failure returns `INVALID_ROUTINE_STRUCTURE`. Hallucinated or out-of-equipment names are never retried (fail-closed, as before), nor are network errors or unreadable answers.
- **Editor**: Save runs the same checks with `expectedDays = null` (any number of days).
- **Reminders**: pure `routineReminders(routine, profile, infoByName)` (weekly sets per group with the PHYSICAL adjustment, sets per day, exercises per day for the level, compound before isolation, pulling at least pushing with Back vs Chest + Shoulders as the proxy, cardio amount for the goal) and a `GentleRemindersCard` ("A few gentle reminders", collapsed by default, at most 3 lines, nothing when every target is met) on the routine screen and in the editor. It never blocks anything.

## Verification (real output)
- `.\gradlew.bat assembleDebug testDebugUnitTest`: BUILD SUCCESSFUL. Unit tests summed from `build/test-results` (cleared first): **1026 tests, 0 failures, 0 skipped** (934 before, +92).
- **Instrumented tests: NOT verified for this spec.** The test APK built (`assembleDebugAndroidTest` succeeded) and was installed with `adb install -r`, but the first `am instrument` run ended with `INSTRUMENTATION_ABORTED: System has crashed.` and afterwards the emulator's `adb shell` stopped answering (a second run hung until my timeout). I did not restart or wipe the emulator. I could not tell which test (if any) was running when it aborted. No database or migration code was touched, and the only instrumented additions are two `SmokeTest` cases for the reminders card, which were compiled but not run. Please re-run `adb shell am instrument -w com.autofit.test/androidx.test.runner.AndroidJUnitRunner` once the emulator is healthy.

New unit tests (+92): `RoutinePromptTest` (constant-driven numbers, experience descriptions, the "never weights" role line, the example warning, section order, the example itself parses and passes every hard rule, user message fields, repair note), `RoutineSchemaTest` (enum equals the allowed lists, all fields required, `additionalProperties: false`, no unsupported keywords, no unions, output config shape), `RoutineStructureTest` (one test per hard rule at the boundary, repair note, editor limits are the hard limits), `CloudAiRepositoryRepairTest` (6 days then 4 days is success in 2 calls and the note says "Day count was 6, must be 4."; both wrong gives `INVALID_ROUTINE_STRUCTURE` in 2 calls; a hallucinated name, a real exercise the user cannot do, and a strength / cardio list mix-up are rejected in 1 call; unknown kind and effort NONE for cardio are `INVALID_RESPONSE`; network failures are not retried), `ClaudeAiClientTest` (a fake interceptor: request shape, no beta header, system prompt, the 400 "too complex" fallback sends a second request without the enum and counts it, twice is still only one retry, other 400s are not retried, `refusal` and `max_tokens`, malformed JSON, the swap request has no `output_config`, the model strings are unchanged), `RoutinePayloadAllowedListsTest`, `RoutineRemindersTest` (every soft rule triggers, none when all are met, ranges, PHYSICAL), `RoutinePromptReportTest` (writes the artifacts below to `app/build/prompt-report/`).

Existing tests changed: only `RoutineEditingTest` (the editor's RIR limit is now 0 to 4 as the spec says: 4 is the valid boundary, 4.5 is invalid; was 5). All other existing tests, including the payload pruning and cardio tests, pass unchanged.

## Choices beyond the spec
- **Cardio is in the AI path again.** The cardio-spec's report said cardio never goes to the cloud AI; the principles (6b, owner decision 7) and this spec put it in, and cardio-spec has run, so I followed the newer spec. The AI still prescribes no weights: only minutes and effort.
- The new rules live in `validateRoutineStructure` (wrapping `validateRoutine`) instead of inside `validateRoutine`, so existing tests that build tiny routines are unaffected; both the AI path and the editor Save call the new one.
- The editor now enforces min 3 and max 8 items per day, sets 1-5, reps 3-30, width 2-6 and RIR 0-4 on Save, and its steppers clamp to the same numbers. Custom routines saved earlier with 1-2 exercises on a day need a third exercise before they can be saved again.
- `routineReminders` takes a third argument (`infoByName`) because the muscle group and the compound flag are not on a routine; items missing from it are skipped.
- `equipmentAccess` is unchanged (cardio machines stay out of it); `allowedCardio` already carries what the user can actually do.
- `max_tokens` stays 4096 for both calls.
- `ClaudeAiClient` takes an injectable `log` function (the default is Android's `Log`), so tests run on the plain JVM.

## Not verified
- **The live API:** nothing here calls the network. The request shape follows the structured-outputs documentation page (read only in part), but I did not verify against the real API that `output_config` is accepted with the existing `anthropic-version: 2023-06-01` header (the page's own examples use a newer version string), that the 12-name enum compiles, or what real answers look like. Whether the model follows the new prompt (owner checklist 1 to 4) is untested.
- The looks of the reminders card and the editor, and everything on the emulator checklist.
- Instrumented tests (see above).

## Sizes (approximate tokens = characters / 4)
See the next section for the real numbers; the old and new system prompt, a whole example user message, and the pruned `recentWorkouts` part on its own (NFR-02) are listed there. Every generated routine would be recorded with prompt version 2 (`ROUTINE_PROMPT_VERSION`); it is not stored in the database.

## Size figures (from `RoutinePromptReportTest`)

```text
ROUTINE_PROMPT_VERSION=2
old_system_prompt_chars=885 approx_tokens=222
new_system_prompt_chars=9992 approx_tokens=2498
new_system_prompt_lines=75
example_user_message_chars=1701 approx_tokens=426
pruned_recentWorkouts_chars=1181 approx_tokens=296 (2 workouts x 6 exercises)
schema_chars=979
```

## Full system prompt, version 2

```text
## 1. ROLE
You design the STRUCTURE of a weekly training routine: the split, the day names, which exercises, their order, the sets per exercise, the rep range and the target RIR (reps in reserve). You NEVER prescribe weights: AutoFit computes every load, progression, readiness check and deload on the phone, inside the rep range and target RIR you set.
The user message lists recent workouts. Use them ONLY for continuity of exercise choice (what the user has trained recently and can perform), never to set loads or to progress volume.

## 2. ADHERENCE FIRST
Start with the minimum effective routine the user can realistically follow, and let consistency earn more later. A routine the user completes beats a "better" routine they skip. Lean to the lower end of every range below for less experienced users.

## 3. EXPERIENCE LEVELS
The profile gives experienceLevel and experienceDescription:
- NEW (New to training): I have never trained regularly or been to a gym.
- SOME (Some experience): I've played sports or tried the gym, but never consistently.
- RETURNING (Returning): I trained consistently before, but not recently.
- CONSISTENT (Consistent): I've trained regularly for 6+ months and want better tracking and progression.
What they mean for the routine:
- NEW: 3-5 exercises per day, 2 sets per exercise, weekly volume at the LOWER bound of the volume table, only stable, machine, dumbbell or bodyweight variations, no technical barbell lifts.
- SOME: beginner column of the tables below. RETURNING: beginner column, the upper end is allowed. CONSISTENT: intermediate column.
- NEW and SOME users with 5-6 days: keep every day short (the low end of exercises and sets per day).
- Beginners are never shown RIR. Still output a sensible targetRir for them (2 is the default) and do not mention RIR in names or day design for these levels.
Age and gender are context only. Make no medical claims. For age 60 or older prefer stable variations (machines, dumbbells) and the lower volume bound.

## 4. DAILY ACTIVITY
The profile may give dailyActivity. If it is missing or null, treat it as SEDENTARY.
- SEDENTARY (mostly sitting): normal volume. Add extra upper-back and glute work: at least as many pulling sets as pushing sets, and at least one glute or hip-extension exercise per lower day. Easy cardio is welcome.
- ON_FEET (on their feet most of the day): normal volume, but stay in the lower half of the Legs range; calves and long walking cardio are lower priority.
- PHYSICAL (physically demanding work): part of the recovery budget is used at work. Keep total weekly volume at the lower end (about 20 % less, upper bounds x 0.8), compounds at RIR 2-3 (not lower), at most one heavy hip-hinge exercise per day type per week, cardio easy and short (or none).

## 5. DAYS AND SPLIT
The number of days MUST equal daysPerWeek exactly. Day names must be unique and not blank.
| Days | Split | Day names |
| 2 | Full body A / B | "Full Body A", "Full Body B" |
| 3 | Full body A / B / C | "Full Body A", "Full Body B", "Full Body C" |
| 4 | Upper / Lower x 2 | "Upper A", "Lower A", "Upper B", "Lower B" |
| 5 | Upper / Lower + Push / Pull / Legs | "Upper", "Lower", "Push", "Pull", "Legs" |
| 6 | Push / Pull / Legs x 2 | "Push A", "Pull A", "Legs A", "Push B", "Pull B", "Legs B" |
Train each major muscle group at least 2 times a week when daysPerWeek is 3 or more. A and B days use different exercise variations where the allowed list permits (for example a horizontal press on A and an incline or vertical press on B).

## 6. ROUTINE DESIGN
Day composition:
- Each day has 3-8 items (a cardio item counts as an item) and no exercise appears twice in the same day.
- Aim for 4-6 exercises per day for beginners and 5-7 for intermediates, and at most 16 hard sets per day for beginners and 20 for intermediates.
- Order: multi-joint compound lifts first, then single-joint isolation, core last, cardio after the strength work.
- Over the week cover horizontal push, horizontal pull, vertical push, vertical pull (when available), squat or lunge, hip hinge and core. Weekly pulling sets must be at least the pushing sets.
Sets: 1-5 sets per exercise. Beginners 2-3, intermediates 3-4; main compound lifts may get one more set than isolation work.
Weekly hard sets per muscle group (Chest, Back, Shoulders, Arms, Legs, Core), by goal (beginner / intermediate):
- hypertrophy: 8-12 (Legs 10-16, Arms 6-12) / 12-18 (Legs 14-22, Arms 8-16)
- strength: 6-10, most of it on the main lifts / 8-14
- general fitness: 6-10 / 8-12
Rep ranges and target RIR:
- Always 3 <= repRangeLow <= repRangeHigh <= 30, and the width (repRangeHigh - repRangeLow) between 2 and 6, so the on-phone progression (add a rep, then add load) has room.
- targetRir is between 0 and 4 in steps of 0.5.
- hypertrophy: compounds 6-10 or 8-12; isolation 10-15 or 12-20. RIR: compounds 2-3 (beginner) / 1-2 (intermediate); isolation 1-2 / 0-2.
- strength: main lifts 3-6, other compounds 5-8, isolation 8-12. RIR: main lifts 2-3 / 1-2; others 2 / 1-2.
- general fitness: compounds 8-12, isolation 10-15. RIR 2-3 (beginner) / 2 (intermediate).
- Bodyweight exercises most people can do for many reps (push-ups, squats, lunges): 8-15 or 12-20; hard variations (pull-ups, pike push-ups, archer push-ups): 5-10 or 6-12.
Exercise selection:
- Beginners: prefer stable, easy-to-learn variations (dumbbell, machine, goblet squat, push-up progressions) over technical barbell lifts, and at most 1 technical barbell lift per day.
- Strength goal: build days around the main lifts the equipment allows (squat, bench, deadlift or hinge, overhead press, row or pull-up variants).
- Continuity: if an exercise in recentWorkouts is in allowedExercises and fits the new split, prefer keeping it.
- Home or bodyweight-only users: use unilateral and harder variations to reach enough effort, and add a vertical-pull substitute (towel row, doorframe row) when there is no pull-up bar.
- Do not put two near-identical exercises on the same day (for example two flat dumbbell presses).
- Core: 1-2 core exercises on 2 days a week in the first routine, no separate core day.
Cardio (only from allowedCardio; the profile's equipment and location decide what is offered):
- A cardio item has minutes and an effort (EASY, MODERATE or HARD) instead of sets, reps and RIR. 5-60 minutes per item, at most 1 cardio item per day, and every day must contain strength work (no cardio-only days).
- Minimum effective amount: general fitness 2 items a week (MODERATE, 20 minutes); hypertrophy 1 item (EASY, 10-15 minutes, after lifting); strength 0-1 item (EASY, 10-15 minutes, never right before heavy lower-body work).
- HARD effort at most 1 time a week, never on the day before a lower-body day; PHYSICAL daily activity: EASY only.

## 7. OUTPUT RULES
- Strength items: exerciseName MUST be copied exactly from allowedExercises. Cardio items: exerciseName MUST be copied exactly from allowedCardio. Never invent, rename or pluralise a name. If a slot cannot be filled from the lists, use fewer exercises.
- routineName: short and descriptive (for example "4-Day Upper/Lower (Home Dumbbells)"), at most 40 characters.
- The reply is a JSON object that the API checks against a schema. Every exercise item has ALL of these fields: kind ("STRENGTH" or "CARDIO"), exerciseName, sets, repRangeLow, repRangeHigh, targetRir, minutes, effort.
- Convention: a strength item sends minutes 0 and effort "NONE". A cardio item sends sets 0, repRangeLow 0, repRangeHigh 0 and targetRir 0, with its minutes and effort ("EASY", "MODERATE" or "HARD").

## 8. EXAMPLE
Example only: never copy its names unless they are in your allowed lists. It is for a CONSISTENT user with a STRENGTH goal, 3 days a week and a full gym:
{"routineName":"3-Day Full Body Strength","days":[{"dayName":"Full Body A","exercises":[{"kind":"STRENGTH","exerciseName":"Barbell Back Squat","sets":4,"repRangeLow":3,"repRangeHigh":6,"targetRir":2.0,"minutes":0,"effort":"NONE"},{"kind":"STRENGTH","exerciseName":"Barbell Bench Press","sets":4,"repRangeLow":3,"repRangeHigh":6,"targetRir":2.0,"minutes":0,"effort":"NONE"},{"kind":"STRENGTH","exerciseName":"Barbell Row","sets":3,"repRangeLow":5,"repRangeHigh":8,"targetRir":2.0,"minutes":0,"effort":"NONE"},{"kind":"STRENGTH","exerciseName":"Dumbbell Curl","sets":2,"repRangeLow":8,"repRangeHigh":12,"targetRir":1.5,"minutes":0,"effort":"NONE"},{"kind":"STRENGTH","exerciseName":"Plank","sets":2,"repRangeLow":8,"repRangeHigh":12,"targetRir":2.0,"minutes":0,"effort":"NONE"}]},{"dayName":"Full Body B","exercises":[{"kind":"STRENGTH","exerciseName":"Barbell Deadlift","sets":3,"repRangeLow":3,"repRangeHigh":6,"targetRir":2.0,"minutes":0,"effort":"NONE"},{"kind":"STRENGTH","exerciseName":"Overhead Press","sets":4,"repRangeLow":3,"repRangeHigh":6,"targetRir":2.0,"minutes":0,"effort":"NONE"},{"kind":"STRENGTH","exerciseName":"Pull-Up","sets":3,"repRangeLow":5,"repRangeHigh":8,"targetRir":2.0,"minutes":0,"effort":"NONE"},{"kind":"STRENGTH","exerciseName":"Leg Press","sets":3,"repRangeLow":5,"repRangeHigh":8,"targetRir":2.0,"minutes":0,"effort":"NONE"},{"kind":"STRENGTH","exerciseName":"Triceps Pushdown","sets":2,"repRangeLow":8,"repRangeHigh":12,"targetRir":1.5,"minutes":0,"effort":"NONE"}]},{"dayName":"Full Body C","exercises":[{"kind":"STRENGTH","exerciseName":"Front Squat","sets":3,"repRangeLow":5,"repRangeHigh":8,"targetRir":2.0,"minutes":0,"effort":"NONE"},{"kind":"STRENGTH","exerciseName":"Incline Dumbbell Press","sets":3,"repRangeLow":5,"repRangeHigh":8,"targetRir":2.0,"minutes":0,"effort":"NONE"},{"kind":"STRENGTH","exerciseName":"Seated Cable Row","sets":3,"repRangeLow":8,"repRangeHigh":12,"targetRir":2.0,"minutes":0,"effort":"NONE"},{"kind":"STRENGTH","exerciseName":"Cable Crunch","sets":2,"repRangeLow":8,"repRangeHigh":12,"targetRir":2.0,"minutes":0,"effort":"NONE"},{"kind":"CARDIO","exerciseName":"Stationary Bike","sets":0,"repRangeLow":0,"repRangeHigh":0,"targetRir":0.0,"minutes":10,"effort":"EASY"}]}]}
```

## Example payload (user message JSON, SOME / general fitness / 3 days / home / ON_FEET)

```json
{
    "profile": {
        "experienceLevel": "SOME",
        "experienceDescription": "I've played sports or tried the gym, but never consistently.",
        "goal": "GENERAL_FITNESS",
        "daysPerWeek": 3,
        "trainingLocation": "HOME",
        "equipmentAccess": [
            "DUMBBELLS",
            "BENCH"
        ],
        "age": 28,
        "gender": "FEMALE",
        "dailyActivity": "ON_FEET"
    },
    "recentWorkouts": [
        {
            "day": "Full Body A",
            "date": "2026-11-03",
            "exercises": [
                {
                    "name": "Barbell Back Squat",
                    "topWeightKg": 100.0,
                    "repsRange": "5-8",
                    "avgRir": 2.0,
                    "setCount": 4
                },
                {
                    "name": "Barbell Bench Press",
                    "topWeightKg": 80.0,
                    "repsRange": "5-8",
                    "avgRir": 2.0,
                    "setCount": 4
                },
                {
                    "name": "Barbell Row",
                    "topWeightKg": 70.0,
                    "repsRange": "6-10",
                    "avgRir": 2.0,
                    "setCount": 3
                },
                {
                    "name": "Overhead Press",
                    "topWeightKg": 50.0,
                    "repsRange": "6-10",
                    "avgRir": 2.0,
                    "setCount": 3
                },
                {
                    "name": "Dumbbell Curl",
                    "topWeightKg": 14.0,
                    "repsRange": "8-12",
                    "avgRir": 1.5,
                    "setCount": 3
                },
                {
                    "name": "Plank",
                    "topWeightKg": 0.0,
                    "repsRange": "8-12",
                    "avgRir": 2.0,
                    "setCount": 2
                }
            ]
        },
        {
            "day": "Full Body B",
            "date": "2026-11-06",
            "exercises": [
                {
                    "name": "Barbell Back Squat",
                    "topWeightKg": 100.0,
                    "repsRange": "5-8",
                    "avgRir": 2.0,
                    "setCount": 4
                },
                {
                    "name": "Barbell Bench Press",
                    "topWeightKg": 80.0,
                    "repsRange": "5-8",
                    "avgRir": 2.0,
                    "setCount": 4
                },
                {
                    "name": "Barbell Row",
                    "topWeightKg": 70.0,
                    "repsRange": "6-10",
                    "avgRir": 2.0,
                    "setCount": 3
                },
                {
                    "name": "Overhead Press",
                    "topWeightKg": 50.0,
                    "repsRange": "6-10",
                    "avgRir": 2.0,
                    "setCount": 3
                },
                {
                    "name": "Dumbbell Curl",
                    "topWeightKg": 14.0,
                    "repsRange": "8-12",
                    "avgRir": 1.5,
                    "setCount": 3
                },
                {
                    "name": "Plank",
                    "topWeightKg": 0.0,
                    "repsRange": "8-12",
                    "avgRir": 2.0,
                    "setCount": 2
                }
            ]
        }
    ],
    "allowedExercises": [
        "Barbell Back Squat",
        "Barbell Bench Press",
        "Barbell Row",
        "Overhead Press",
        "Dumbbell Curl",
        "Plank",
        "Push-Up",
        "Pull-Up",
        "Leg Press",
        "Dumbbell Lunge"
    ],
    "allowedCardio": [
        "Brisk Walk",
        "Stationary Bike"
    ]
}
```

## Schema sent as `output_config.format.schema` (with the name enum)

```json
{
    "type": "object",
    "additionalProperties": false,
    "required": [
        "routineName",
        "days"
    ],
    "properties": {
        "routineName": {
            "type": "string"
        },
        "days": {
            "type": "array",
            "items": {
                "type": "object",
                "additionalProperties": false,
                "required": [
                    "dayName",
                    "exercises"
                ],
                "properties": {
                    "dayName": {
                        "type": "string"
                    },
                    "exercises": {
                        "type": "array",
                        "items": {
                            "type": "object",
                            "additionalProperties": false,
                            "required": [
                                "kind",
                                "exerciseName",
                                "sets",
                                "repRangeLow",
                                "repRangeHigh",
                                "targetRir",
                                "minutes",
                                "effort"
                            ],
                            "properties": {
                                "kind": {
                                    "type": "string",
                                    "enum": [
                                        "STRENGTH",
                                        "CARDIO"
                                    ]
                                },
                                "exerciseName": {
                                    "type": "string",
                                    "enum": [
                                        "Barbell Back Squat",
                                        "Barbell Bench Press",
                                        "Barbell Row",
                                        "Overhead Press",
                                        "Dumbbell Curl",
                                        "Plank",
                                        "Push-Up",
                                        "Pull-Up",
                                        "Leg Press",
                                        "Dumbbell Lunge",
                                        "Brisk Walk",
                                        "Stationary Bike"
                                    ]
                                },
                                "sets": {
                                    "type": "integer"
                                },
                                "repRangeLow": {
                                    "type": "integer"
                                },
                                "repRangeHigh": {
                                    "type": "integer"
                                },
                                "targetRir": {
                                    "type": "number"
                                },
                                "minutes": {
                                    "type": "integer"
                                },
                                "effort": {
                                    "type": "string",
                                    "enum": [
                                        "NONE",
                                        "EASY",
                                        "MODERATE",
                                        "HARD"
                                    ]
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
```

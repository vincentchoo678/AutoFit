# Task: gym/home equipment model, tagged exercise library, back navigation

Problem: the profile equipment choice is a single-choice preset ("Dumbbells only" also included bodyweight
exercises, which surprised users). New model: the user picks Gym or Home. Gym = everything. Home = the user ticks
the equipment they own (multi-select); bodyweight exercises are always available. Every exercise declares the
equipment it REQUIRES, and the AI is only offered exercises whose requirements the user fully has.

## Ground rules
- Follow CLAUDE.md. Smallest change that does the job; no unrelated refactors.
- Paths are LOGICAL package locations under `com.autofit`. Find existing files by name; match each file's own `package` line.
- Earlier work stays: saved routine layer, profile layer, ClaudeAiClient (timeouts, MAX_TOKENS, stop_reason check).
  Do NOT revert them. Do NOT change model strings in ClaudeAiClient.kt. Do NOT read local.properties.
- No destructive migration. Explicit migrations only. Exercise IDs MUST be preserved (workout history references them):
  never delete/replace existing master_exercises rows; update them by name.
- Domain stays pure Kotlin. Data enums/strings convert with exhaustive `when` or safe lookups, never `valueOf(name)`.

## Verify (report real output; do not claim success without running)
1. `.\gradlew.bat assembleDebug --console=plain` : show ONLY lines starting with `e:`, containing `FAILED`, or the final BUILD line.
2. `.\gradlew.bat testDebugUnitTest --console=plain` : same filter.
3. Open the exported `app/schemas/.../4.json`. Confirm each migration's resulting columns match it exactly
   (names, types, NOT NULL, defaults, primary keys). Where an entity declares a default, `@ColumnInfo(defaultValue = ...)`
   must match the SQL default literal (an empty-string default is the SQL literal `''`). Adjust migrations/annotations to match 4.json.
4. Do not commit. List every file you created or changed.
If Room reports a schema/migration mismatch, stop and show the exact message.

## Part A: domain

### domain/model/Equipment.kt
```kotlin
package com.autofit.domain.model

/** Things an exercise can require. An exercise with an empty requirement set is bodyweight-only. */
enum class Equipment(val label: String) {
    DUMBBELLS("Dumbbells"),
    BARBELL("Barbell & plates"),
    BENCH("Bench"),
    PULL_UP_BAR("Pull-up bar"),
    RESISTANCE_BANDS("Resistance bands"),
    KETTLEBELL("Kettlebell"),
    CABLE_STATION("Cable station"),
    MACHINES("Machines");

    companion object {
        /** What a user can tick when training at home. Cable stations and machines are gym-only. */
        val HOME_OPTIONS: List<Equipment> = listOf(
            DUMBBELLS, BARBELL, BENCH, PULL_UP_BAR, RESISTANCE_BANDS, KETTLEBELL
        )
    }
}

enum class TrainingLocation { GYM, HOME }
```

### domain/model/UserProfile.kt
Replace `equipmentAccess: List<String>` with:
```kotlin
data class UserProfile(
    val experienceLevel: ExperienceLevel,
    val primaryGoal: TrainingGoal,
    val daysPerWeek: Int,
    val trainingLocation: TrainingLocation,
    /** Only used when trainingLocation == HOME. Kept when the user toggles back to GYM so a toggle doesn't lose their ticks. */
    val homeEquipment: Set<Equipment>
) {
    val availableEquipment: Set<Equipment>
        get() = if (trainingLocation == TrainingLocation.GYM) Equipment.entries.toSet() else homeEquipment
}
```
Delete `EquipmentPreset` and its test (superseded). Fix every usage the compiler reports.

### domain/model/MasterExercise.kt
Add `val requiredEquipment: Set<Equipment>` (empty = bodyweight). Keep `equipmentType` (a display label).
Add in the same file or a domain file:
```kotlin
fun MasterExercise.isAvailableWith(owned: Set<Equipment>): Boolean = requiredEquipment.all { it in owned }
```

## Part B: data

### Master exercises
- `MasterExerciseEntity`: add `requiredEquipment: String` = comma-separated Equipment enum names, empty string = bodyweight
  (with a matching `@ColumnInfo(defaultValue = ...)` for the migration default).
- Mapper entity <-> domain: join/split on commas; unknown tokens are ignored when reading (never crash).
- `MIGRATION_3_4` part 1: `ALTER TABLE master_exercises ADD COLUMN requiredEquipment TEXT NOT NULL DEFAULT ''`.
- DAO: add
```kotlin
@Query(
    """UPDATE master_exercises
       SET primaryMuscleGroup = :muscle, equipmentType = :type, requiredEquipment = :required, isCompound = :compound
       WHERE name = :name COLLATE NOCASE"""
)
suspend fun updateByName(name: String, muscle: String, type: String, required: String, compound: Boolean)
```
- Seed sync (idempotent, ID-preserving): a function (e.g. `MasterExerciseSeeder.sync(dao)`) that (1) `insertAll(seedExercises)`
  (existing IGNORE behaviour adds only new names) then (2) calls `updateByName` for every seed row so existing rows get their
  requiredEquipment. Call it from the existing first-create callback AND once at every app start from
  `AutoFitApplication.onCreate` on `applicationScope`. Without the start-up call, upgraded installs would keep requiredEquipment = '' for the original 27.
- Replace `MasterExerciseSeedData.seedExercises` with the library table at the bottom (keep the original 27 names EXACTLY).

### User profile
- `UserProfileEntity`: add `trainingLocation: String` (`@ColumnInfo(defaultValue = "GYM")` style, matching the migration); the existing column
  `equipmentAccess` now stores `homeEquipment` as comma-separated Equipment names. Keep the SQL column name `equipmentAccess`
  via `@ColumnInfo(name = "equipmentAccess") val homeEquipment: String` (SQLite on API 26 cannot rename columns).
- `MIGRATION_3_4` part 2: `ALTER TABLE user_profile ADD COLUMN trainingLocation TEXT NOT NULL DEFAULT 'GYM'` then `DELETE FROM user_profile`
  (old rows hold the previous preset format; clearing them sends the user back through the new setup screen, which is intended).
- `ProfileMappers`: exhaustive `when` for TrainingLocation to/from string (unknown stored text -> GYM); Equipment tokens parsed safely.
- AppDatabase: version 4, `.addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)`.

## Part C: AI constraint
- `RoutinePayloadBuilder`: `allowedExercises` = master exercises where `isAvailableWith(profile.availableEquipment)`, names only.
  The profile DTO's `equipmentAccess` field now carries `profile.availableEquipment` enum names (keep the field name).
- Fail-closed equipment check in `CloudAiRepositoryImpl.generateRoutine`, AFTER the existing master-list validation:
  every exercise name in the routine must appear (case-insensitive) in `payload.allowedExercises`. If any does not,
  return `AiOutcome.Failure(AiFailureReason.HALLUCINATED_EXERCISE, "Generated routine used exercises outside your available equipment: ...")`.
  Reject the whole routine; never drop or fix one entry.

## Part D: profile screen
Replace the equipment section. Keep the existing Experience, Goal and Days sections.
- "Where do you train?" two-option choice: **Gym** / **Home**.
- If Gym: show the text "Full gym: every exercise is available."
- If Home: show the text "Bodyweight exercises are always included. What else do you have?" and a checkbox list of
  `Equipment.HOME_OPTIONS` (use each `label`). Also show the tip: "A pull-up bar or resistance bands unlock more back and biceps exercises."
- Defaults for a new user: Gym; home equipment empty.
- Update ProfileViewModel (state, pre-fill from the saved profile, building `UserProfile`) and the stale-routine comparison
  (it compares whole `UserProfile` values, so a change of location or ticked equipment must trigger the dialog; Set equality is fine).

## Part E: back navigation
Add a top app bar with a back arrow to: Routine selection, Profile (edit mode only; first-run setup has no back), and Workout.
- Routine selection and Profile: back pops the back stack.
- Workout: back shows an AlertDialog "Leave workout? Sets you've logged are kept, but you won't be able to resume this session."
  with "Leave" / "Stay". Also intercept the system back gesture with the same dialog.
- Use plain Material 3 `TopAppBar` (`@OptIn(ExperimentalMaterial3Api::class)` where required). Do not restyle anything else.

## Part F: tests (pure JVM)
- `isAvailableWith`: bodyweight exercise available with an empty set; Dumbbell Bench Press needs both DUMBBELLS and BENCH;
  Pull-Up needs PULL_UP_BAR; GYM `availableEquipment` contains every Equipment value; HOME returns exactly `homeEquipment`.
- Mapper round trips (profile with GYM and HOME + several equipment, master exercise with 0/1/2 requirements) and unknown tokens ignored.
- Seed data integrity: names unique (case-insensitive), no blank fields, every muscle group is one of Chest, Back, Legs, Shoulders, Arms, Core,
  and with an EMPTY equipment set at least 3 exercises are available for each of Legs and Core, at least 1 for each of Chest and Shoulders.
Do not delete or weaken existing tests (update the profile tests for the new shape; remove only EquipmentPresetTest).

## Library table (84 exercises: the first 27 already exist, keep names exactly)
Columns: name | muscle | display type | requires | compound? ("-" = bodyweight, no requirement)

Existing:
Barbell Bench Press | Chest | Barbell | BARBELL, BENCH | yes
Dumbbell Bench Press | Chest | Dumbbell | DUMBBELLS, BENCH | yes
Incline Dumbbell Press | Chest | Dumbbell | DUMBBELLS, BENCH | yes
Push-Up | Chest | Bodyweight | - | yes
Cable Fly | Chest | Cable | CABLE_STATION | no
Barbell Row | Back | Barbell | BARBELL | yes
Lat Pulldown | Back | Cable | CABLE_STATION | yes
Pull-Up | Back | Bodyweight | PULL_UP_BAR | yes
Seated Cable Row | Back | Cable | CABLE_STATION | yes
Deadlift | Back | Barbell | BARBELL | yes
Barbell Squat | Legs | Barbell | BARBELL | yes
Leg Press | Legs | Machine | MACHINES | yes
Romanian Deadlift | Legs | Barbell | BARBELL | yes
Walking Lunge | Legs | Dumbbell | DUMBBELLS | yes
Leg Extension | Legs | Machine | MACHINES | no
Leg Curl | Legs | Machine | MACHINES | no
Overhead Press | Shoulders | Barbell | BARBELL | yes
Dumbbell Shoulder Press | Shoulders | Dumbbell | DUMBBELLS | yes
Lateral Raise | Shoulders | Dumbbell | DUMBBELLS | no
Face Pull | Shoulders | Cable | CABLE_STATION | no
Barbell Curl | Arms | Barbell | BARBELL | no
Dumbbell Curl | Arms | Dumbbell | DUMBBELLS | no
Triceps Pushdown | Arms | Cable | CABLE_STATION | no
Close-Grip Bench Press | Arms | Barbell | BARBELL, BENCH | yes
Plank | Core | Bodyweight | - | no
Hanging Leg Raise | Core | Bodyweight | PULL_UP_BAR | no
Cable Crunch | Core | Cable | CABLE_STATION | no

New, bodyweight:
Bodyweight Squat | Legs | Bodyweight | - | yes
Reverse Lunge | Legs | Bodyweight | - | yes
Bulgarian Split Squat | Legs | Bodyweight | - | yes
Glute Bridge | Legs | Bodyweight | - | yes
Single-Leg Glute Bridge | Legs | Bodyweight | - | no
Standing Calf Raise | Legs | Bodyweight | - | no
Pike Push-Up | Shoulders | Bodyweight | - | yes
Diamond Push-Up | Arms | Bodyweight | - | yes
Decline Push-Up | Chest | Bodyweight | - | yes
Superman | Back | Bodyweight | - | no
Dead Bug | Core | Bodyweight | - | no
Bicycle Crunch | Core | Bodyweight | - | no
Mountain Climber | Core | Bodyweight | - | no
Side Plank | Core | Bodyweight | - | no
Lying Leg Raise | Core | Bodyweight | - | no
Bench Dip | Arms | Bodyweight | BENCH | yes

New, dumbbells:
Dumbbell Row | Back | Dumbbell | DUMBBELLS | yes
Goblet Squat | Legs | Dumbbell | DUMBBELLS | yes
Dumbbell Romanian Deadlift | Legs | Dumbbell | DUMBBELLS | yes
Dumbbell Floor Press | Chest | Dumbbell | DUMBBELLS | yes
Dumbbell Fly | Chest | Dumbbell | DUMBBELLS, BENCH | no
Hammer Curl | Arms | Dumbbell | DUMBBELLS | no
Overhead Triceps Extension | Arms | Dumbbell | DUMBBELLS | no
Rear Delt Fly | Shoulders | Dumbbell | DUMBBELLS | no
Dumbbell Shrug | Shoulders | Dumbbell | DUMBBELLS | no
Arnold Press | Shoulders | Dumbbell | DUMBBELLS | yes
Dumbbell Calf Raise | Legs | Dumbbell | DUMBBELLS | no
Dumbbell Bulgarian Split Squat | Legs | Dumbbell | DUMBBELLS, BENCH | yes
Dumbbell Step-Up | Legs | Dumbbell | DUMBBELLS, BENCH | yes
Dumbbell Hip Thrust | Legs | Dumbbell | DUMBBELLS, BENCH | yes
Incline Dumbbell Curl | Arms | Dumbbell | DUMBBELLS, BENCH | no
Dumbbell Skull Crusher | Arms | Dumbbell | DUMBBELLS, BENCH | no

New, pull-up bar:
Chin-Up | Back | Bodyweight | PULL_UP_BAR | yes
Hanging Knee Raise | Core | Bodyweight | PULL_UP_BAR | no

New, barbell:
Incline Barbell Bench Press | Chest | Barbell | BARBELL, BENCH | yes
Front Squat | Legs | Barbell | BARBELL | yes
Barbell Hip Thrust | Legs | Barbell | BARBELL, BENCH | yes
Lying Barbell Triceps Extension | Arms | Barbell | BARBELL, BENCH | no

New, bands:
Band Pull-Apart | Shoulders | Band | RESISTANCE_BANDS | no
Band Row | Back | Band | RESISTANCE_BANDS | yes
Band Chest Press | Chest | Band | RESISTANCE_BANDS | yes
Band Biceps Curl | Arms | Band | RESISTANCE_BANDS | no
Band Triceps Pushdown | Arms | Band | RESISTANCE_BANDS | no

New, kettlebell:
Kettlebell Swing | Legs | Kettlebell | KETTLEBELL | yes
Kettlebell Goblet Squat | Legs | Kettlebell | KETTLEBELL | yes
Kettlebell Overhead Press | Shoulders | Kettlebell | KETTLEBELL | yes

New, machines:
Machine Chest Press | Chest | Machine | MACHINES | yes
Pec Deck | Chest | Machine | MACHINES | no
Machine Shoulder Press | Shoulders | Machine | MACHINES | yes
Machine Row | Back | Machine | MACHINES | yes
Hack Squat | Legs | Machine | MACHINES | yes
Seated Calf Raise | Legs | Machine | MACHINES | no

New, cable:
Cable Lateral Raise | Shoulders | Cable | CABLE_STATION | no
Cable Curl | Arms | Cable | CABLE_STATION | no
Overhead Cable Triceps Extension | Arms | Cable | CABLE_STATION | no
Straight-Arm Pulldown | Back | Cable | CABLE_STATION | no
Cable Pull-Through | Legs | Cable | CABLE_STATION | yes

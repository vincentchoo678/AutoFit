# Task: workout screen redesign (set rows with tick/untick, rest timer, duration, previous column)

Replace the current "Log Set N" per-exercise form with a row-per-set table. Reference layout (a typical gym-log app):
header with workout name, date and a running duration clock; per exercise a table with columns
**Set | Previous | kg | Reps | RIR | tick**; a rest-time divider under every set row; a "+ Add Set (m:ss)" button; a Finish
button at the top. Use plain Material 3 for now (a visual restyle comes later); match the reference's STRUCTURE and behaviour.

## Ground rules
- Follow CLAUDE.md. Smallest change that does the job; no unrelated refactors.
- Paths are LOGICAL package locations under `com.autofit`. Find existing files by name; match each file's own `package` line.
- Earlier work stays (saved routine, profile, equipment model, back navigation, swap logic). Do NOT change model strings in ClaudeAiClient.kt. Do NOT read local.properties.
- No destructive migration. Explicit migration only. Domain stays pure Kotlin (no android.* imports).
- RIR stays a first-class column: AutoFit's readiness logic depends on it.
- The overload and readiness logic itself (CalculateProgressiveOverloadUseCase, EvaluateReadinessUseCase) must NOT change.

## Verify (report real output; do not claim success without running)
1. `.\gradlew.bat assembleDebug --console=plain` : show ONLY lines starting with `e:`, containing `FAILED`, or the final BUILD line.
2. `.\gradlew.bat testDebugUnitTest --console=plain` : same filter.
3. Open the exported `app/schemas/.../5.json` and confirm MIGRATION_4_5 matches it exactly (names, types, nullability, defaults).
4. Do not commit. List every file you created or changed.
If Room reports a schema/migration mismatch, stop and show the exact message.

## Part A: data and domain

### exercise_performances.targetRir
- `ExercisePerformanceEntity`: add `val targetRir: Float? = null` (nullable; old rows stay null).
- `MIGRATION_4_5`: `ALTER TABLE exercise_performances ADD COLUMN targetRir REAL`. AppDatabase version 5; add to `.addMigrations(...)`.

### ExercisePerformanceDao: add
```kotlin
@Query("DELETE FROM exercise_performances WHERE workoutLogId = :workoutLogId AND exerciseId = :exerciseId AND setNumber = :setNumber")
suspend fun deleteSet(workoutLogId: Long, exerciseId: Long, setNumber: Int)

/** Sets of the most recent COMPLETED workout (other than the current one) that contained this exercise. */
@Query(
    """
    SELECT p.* FROM exercise_performances p
    WHERE p.exerciseId = :exerciseId
      AND p.workoutLogId = (
          SELECT q.workoutLogId FROM exercise_performances q
          JOIN workout_logs w ON w.id = q.workoutLogId
          WHERE q.exerciseId = :exerciseId
            AND q.workoutLogId != :excludeWorkoutId
            AND w.completedAtMillis IS NOT NULL
          ORDER BY w.completedAtMillis DESC
          LIMIT 1
      )
    ORDER BY p.setNumber ASC
    """
)
suspend fun getPreviousSessionSets(exerciseId: Long, excludeWorkoutId: Long): List<ExercisePerformanceEntity>
```

### domain/model/PreviousSet.kt
```kotlin
package com.autofit.domain.model

data class PreviousSet(val setNumber: Int, val weightKg: Float, val reps: Int, val rirAchieved: Float)
```

### WorkoutRepository (interface + impl)
- `logSet(...)` gains `targetRir: Float` and becomes IDEMPOTENT: delete any existing row for the same (workoutId, exerciseId, setNumber) first, then insert (so a double tap can never create duplicates). Store `targetRir`.
- Add `suspend fun unlogSet(workoutId: Long, exerciseId: Long, setNumber: Int)` (calls `deleteSet`).
- Add `suspend fun getPreviousSessionSets(exerciseId: Long, excludeWorkoutId: Long): List<PreviousSet>` (maps entities, never leaks them).
- Update existing callers/mappers/tests that construct the entity.

### AutoFitConstants: add
```kotlin
// ---- Workout screen: rest timer ----
const val REST_COMPOUND_SECONDS = 180
const val REST_ISOLATION_SECONDS = 90
const val REST_STEP_SECONDS = 15
const val REST_MIN_SECONDS = 15
const val REST_MAX_SECONDS = 600
```

### domain/workout/WorkoutHelpers.kt (pure Kotlin, all unit-tested)
```kotlin
package com.autofit.domain.workout

import com.autofit.domain.common.AutoFitConstants

enum class SetField { WEIGHT, REPS, RIR }

sealed interface SetInputResult {
    data class Valid(val weightKg: Float, val reps: Int, val rir: Float) : SetInputResult
    data class Invalid(val field: SetField) : SetInputResult
}

/**
 * Validates the three text fields of one set row. Accepts a comma as the decimal separator.
 * Bodyweight exercises may leave kg blank (logged as 0). Limits: kg 0..1000, reps 1..100, RIR 0..10.
 */
fun parseSetInput(kgText: String, repsText: String, rirText: String, allowBlankWeight: Boolean): SetInputResult {
    val kgRaw = kgText.trim().replace(',', '.')
    val weight = when {
        kgRaw.isEmpty() -> if (allowBlankWeight) 0f else return SetInputResult.Invalid(SetField.WEIGHT)
        else -> kgRaw.toFloatOrNull()?.takeIf { it in 0f..1000f && (it > 0f || allowBlankWeight) }
            ?: return SetInputResult.Invalid(SetField.WEIGHT)
    }
    val reps = repsText.trim().toIntOrNull()?.takeIf { it in 1..100 }
        ?: return SetInputResult.Invalid(SetField.REPS)
    val rir = rirText.trim().replace(',', '.').toFloatOrNull()?.takeIf { it in 0f..10f }
        ?: return SetInputResult.Invalid(SetField.RIR)
    return SetInputResult.Valid(weight, reps, rir)
}

fun defaultRestSeconds(isCompound: Boolean): Int =
    if (isCompound) AutoFitConstants.REST_COMPOUND_SECONDS else AutoFitConstants.REST_ISOLATION_SECONDS

fun adjustRestSeconds(current: Int, deltaSeconds: Int): Int =
    (current + deltaSeconds).coerceIn(AutoFitConstants.REST_MIN_SECONDS, AutoFitConstants.REST_MAX_SECONDS)

/** 59 -> "0:59", 65 -> "1:05", 3600 -> "1:00:00". Negative input is treated as 0. */
fun formatClock(totalSeconds: Long): String {
    val s = totalSeconds.coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}
```
Also add a pure function that builds an exercise's initial rows (so it can be tested without Android):
`buildInitialRows(targetSets, recommendedWeightKg: Float?, recommendedReps: Int?, repRangeLow: Int, targetRir: Float, previous: List<PreviousSet>)`
returning rows with text fields pre-filled: kg = recommended weight if present, else the previous session's weight for that set number,
else blank; reps = recommended reps if present, else previous reps for that set number, else `repRangeLow`; RIR = `targetRir`.
Format floats without a trailing ".0" (e.g. 40, 42.5). Keep it with the row UI-state type (define that type in the presentation layer, or keep the function in presentation if it needs it).

## Part B: WorkoutViewModel and state
Reshape (keep swap logic, readiness lookup, Factory):
```kotlin
data class SetRowUiState(
    val setNumber: Int,
    val kgText: String,
    val repsText: String,
    val rirText: String,
    val isDone: Boolean = false,
    val previous: PreviousSet? = null,
    val errorField: SetField? = null
)
```
`ActiveExerciseUiState`: replace `loggedSets` with `rows: List<SetRowUiState>`; add `recommendedReps: Int?` and `restSeconds: Int` (initialised with `defaultRestSeconds(exercise.isCompound)`). Keep recommendedWeightKg, isFirstTimeExercise, overloadRationale, isSwapping, swapError.
`WorkoutUiState`: add `startedAtMillis: Long` and `restTimer: RestTimerState?` where
`RestTimerState(exerciseIndex: Int, setNumber: Int, endsAtMillis: Long, totalSeconds: Int)`.

Behaviour:
1. **Init**: record `startedAtMillis` (current time just before `startWorkout`). For each planned exercise load the previous-session sets via the new repository method (exclude the new workout id) and build initial rows. Keep the overload prescription logic as is, but also keep `recommendation.recommendedReps` (it is currently discarded).
2. **Tick a row** (`onToggleSet(exerciseIndex, setNumber)`):
   - If not done: validate with `parseSetInput` (`allowBlankWeight = exercise.equipmentType.equals("Bodyweight", ignoreCase = true)`). Invalid -> set `errorField` on that row (highlight the field) and do nothing else. Valid -> call `workoutRepository.logSet(..., targetRir = exercise.targetRir)`, mark the row done, clear errorField, copy the weight into LATER rows of the same exercise that are not done and have a BLANK kg field, and start the rest timer for that row (see 4).
   - If done (UNTICK = undo): call `workoutRepository.unlogSet(...)`, mark the row not done, and cancel the rest timer if that row owns it.
   - Done rows are read-only: their kg/reps/RIR fields are disabled (untick to edit).
3. **Edit fields**: `onSetFieldChanged(exerciseIndex, setNumber, field, text)` updates text and clears that row's errorField. Ignored while the row is done.
4. **Rest timer**: ticking a set starts (or restarts, replacing any other running timer) a timer of that exercise's `restSeconds`, stored as `restTimer` with `endsAtMillis`. Use timestamps, never a decrementing counter, so it stays correct across screen-off. A coroutine in the ViewModel waits until `endsAtMillis`, then fires a short vibration once and clears `restTimer`; cancel that job on untick, skip, restart and when the ViewModel is cleared. Provide `onAdjustRest(delta)` for the running timer (±15 s via `adjustRestSeconds`, updates `endsAtMillis`), and `onSkipRest()`.
   - `onSetRestSeconds(exerciseIndex, seconds)` changes that exercise's `restSeconds` (all its dividers and future added sets), clamped with `adjustRestSeconds`'s bounds.
   - Vibration: add a small abstraction in the data or presentation layer (e.g. `RestAlert`) implemented with the system Vibrator (`VibratorManager` on API 31+, `Vibrator` below), injected via the Factory from `AutoFitNavHost` using the application context. Add `<uses-permission android:name="android.permission.VIBRATE" />` to the manifest. No sound and no notifications in this task.
5. **Add set** (`onAddSet(exerciseIndex)`): appends a row with number = rows.size + 1, kg/reps/RIR pre-filled from the last row of that exercise, not done.
6. **Remove last set** (`onRemoveLastSet(exerciseIndex)`): allowed only if there is more than 1 row and the last row is NOT done.
7. **Swap**: keep the existing AI swap, but it must be disabled for an exercise while any of its rows is done (the logged sets belong to the old exercise). After a swap, rebuild fresh rows for the new exercise (previous-session sets for the NEW exercise, its own prescription) and reset its `restSeconds` from the new exercise's compound flag.
8. **Finish** (`onFinishClicked`): compute counts of done and not-done rows.
   - Zero done sets: do NOT mark the workout completed; just navigate away (nothing was trained).
   - Some not-done rows: show a confirmation (state flag) "N sets aren't ticked. Unticked sets are discarded." with "Finish anyway" / "Keep training".
   - Otherwise (or after confirming): `completeWorkout` and set `isCompleted = true` (existing navigation then runs).
   Unticked rows are simply never saved, since sets are saved only when ticked.

## Part C: WorkoutScreen UI
- Top bar (keep the back arrow and the existing Leave dialog): title = routine day name; a **Finish** button on the right.
- Under the title: today's date, and a clock icon with the elapsed time `formatClock((now - startedAtMillis) / 1000)`, ticking every second. Drive the 1-second tick from a lifecycle-aware flow (`collectAsStateWithLifecycle`) so it stops when the screen is not visible; it is derived from `startedAtMillis`, so it is correct on return.
- Per exercise: name, a "⋯" menu (Swap exercise [disabled with the text "Untick sets to swap" if any row is done], Remove last set), the one-line prescription "3 sets x 8-12 reps @ RIR 2.0", and the existing overload rationale text in small type.
- Table header row: Set | Previous | kg | Reps | RIR | tick. Rows: set number; Previous as "40 kg x 8" (or "-" when none); three COMPACT numeric inputs (use `BasicTextField` in a rounded box; the standard OutlinedTextField is too tall for six columns on a phone; keyboard type decimal for kg and RIR, number for reps); a checkbox/check button. Highlight the field named by `errorField`. Disabled look for done rows.
- Divider under every row (including the last): a thin line with the rest time centred as "m:ss" (tap it to open a small dialog or sheet with -15 s / +15 s buttons that calls `onSetRestSeconds`). While the timer for that row is running, the divider shows the live remaining time, a progress fill, and small "-15", "+15" and "Skip" controls.
- "+ Add Set (m:ss)" button below the rows, showing that exercise's rest time.
- Keep the screen awake while the workout screen is visible (`DisposableEffect` setting `View.keepScreenOn` and restoring it on dispose).
- For first-time exercises keep a short hint ("No previous data: enter your starting weight") but do NOT show it for bodyweight exercises.
- Confirmation dialog for the Finish case in Part B.8, and the existing Leave dialog stays (its message is still accurate: ticked sets are saved immediately).

## Part D: tests (pure JVM)
- `parseSetInput`: valid input; comma decimals; blank kg is Invalid unless `allowBlankWeight`, and then yields 0; kg 0 is Invalid when blank not allowed; out-of-range kg/reps/RIR; non-numeric text; which `SetField` is reported.
- `defaultRestSeconds` (compound vs isolation), `adjustRestSeconds` (clamps at min and max), `formatClock` (0, 59, 65, 3600, 3725, negative).
- `buildInitialRows`: prefers recommended values, falls back to previous-session values per set number, then to `repRangeLow` and blank kg; formatting without a trailing ".0"; RIR starts at the target.
- Update existing tests/fakes touched by the new `logSet` parameter. Do not delete or weaken existing tests.

## Known limitations (leave as is, do not fix here)
- Overload still progresses by weight, so bodyweight exercises (kg blank = 0) get no meaningful progression. Rep-based progression for bodyweight exercises is a later task.
- `getLastPerformanceForExercise` (used for the overload prescription) still reads the latest logged set from any workout, including abandoned ones. Do not change it in this task.
- Rest time changes apply to the current session only (not remembered per exercise).
- No background notification when the rest timer ends; vibration only fires if the app process is alive.
- An in-progress session is not restored after process death (ticked sets are saved; unsaved text is lost).

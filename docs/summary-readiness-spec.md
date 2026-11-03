# Task: workout summary screen, readiness RIR auto-fill, today-only readiness

Three related changes that close the loop log -> summarise -> readiness -> next workout:
1. After Finish, show a **Workout summary** screen.
2. The Readiness screen's Target/Actual RIR steppers are **pre-filled from the last completed workout** (they are manual-only today).
3. **Bug fix:** the workout must use ONLY today's readiness assessment, defaulting to YELLOW when not evaluated today.
   Today `WorkoutViewModel` calls `readinessRepository.getLatestAssessment()`, which can return an old day's GREEN and
   silently drive load increases. That breaks the documented rule "unevaluated readiness defaults to YELLOW".

No database change in this task: do NOT bump the Room version and do not add a migration.

## Ground rules
- Follow CLAUDE.md. Smallest change that does the job; no unrelated refactors.
- Paths are LOGICAL package locations under `com.autofit`. Find existing files by name; match each file's own `package` line.
- Earlier work stays. Do NOT change model strings in ClaudeAiClient.kt. Do NOT read local.properties.
- The overload and readiness LOGIC must not change behaviour (existing tests must pass unchanged).
- Domain stays pure Kotlin. Thresholds come from `AutoFitConstants`; never copy numbers.
- Plain Material 3 for now (a visual restyle comes later).

## Verify (report real output; do not claim success without running)
1. `.\gradlew.bat assembleDebug --console=plain` : show ONLY lines starting with `e:`, containing `FAILED`, or the final BUILD line.
2. `.\gradlew.bat testDebugUnitTest --console=plain` : same filter.
3. Do not commit. List every file you created or changed.

## Part A: domain
### domain/workout/SessionSummary.kt (pure Kotlin)
```kotlin
package com.autofit.domain.workout

import com.autofit.domain.model.ReadinessLevel

data class SessionSet(
    val exerciseName: String,
    val setNumber: Int,
    val weightKg: Float,
    val reps: Int,
    val rirAchieved: Float,
    /** Null for sets logged before target RIR was stored. */
    val targetRir: Float?
)

data class BestSet(val weightKg: Float, val reps: Int)

data class ExerciseSessionSummary(
    val exerciseName: String,
    val setCount: Int,
    /** Highest weight; ties broken by most reps. */
    val bestSet: BestSet,
    val volumeKg: Float
)

/** Only computed from sets that HAVE a target RIR. */
data class SessionEffort(
    val avgTargetRir: Float,
    val avgAchievedRir: Float,
    /** avgAchievedRir - avgTargetRir. Negative = harder than planned. */
    val delta: Float,
    val level: ReadinessLevel
)

data class WorkoutSessionSummary(
    val workoutId: Long,
    val routineDayName: String,
    val completedAtMillis: Long,
    val durationSeconds: Long,
    val totalSets: Int,
    val totalVolumeKg: Float,
    /** Exercises in the order they were first logged. */
    val exercises: List<ExerciseSessionSummary>,
    /** Null when no set in this session had a target RIR recorded. */
    val effort: SessionEffort?
)

/** Same thresholds as the readiness RIR signal: delta >= 0 GREEN, delta >= RIR_FATIGUE_DELTA YELLOW, else RED. */
fun classifyRirDelta(delta: Float): ReadinessLevel = TODO("use AutoFitConstants.RIR_FATIGUE_DELTA")

/** Nearest 0.5, clamped to 0..5 (the Readiness stepper range). */
fun roundToHalfRir(value: Float): Float = TODO()

fun buildSessionSummary(
    workoutId: Long,
    routineDayName: String,
    startedAtMillis: Long,
    completedAtMillis: Long,
    sets: List<SessionSet>
): WorkoutSessionSummary = TODO()
```
Implement the TODOs. `durationSeconds = (completed - started) / 1000` floored at 0. Volume = sum(weight x reps) (bodyweight sets at 0 kg contribute 0).
Effort: consider only sets with non-null targetRir; `avgTargetRir`, `avgAchievedRir` are means over THOSE sets; `level = classifyRirDelta(delta)`.
If `EvaluateReadinessUseCase` already contains this RIR classification, extract it into `classifyRirDelta` and have the use case call it,
so there is one source of truth (behaviour identical; existing readiness tests must pass unchanged).

### WorkoutRepository (interface + impl) and WorkoutLogDao
- DAO: `@Transaction @Query("SELECT * FROM workout_logs WHERE id = :id") suspend fun getWithPerformances(id: Long): WorkoutWithPerformances?`
- Repository: `suspend fun getWorkoutSessionSummary(workoutId: Long): WorkoutSessionSummary?` and
  `suspend fun getLastCompletedSessionSummary(): WorkoutSessionSummary?` (use the existing `getRecentCompletedWorkoutsWithPerformances(1)`).
  Both resolve exercise names via `masterExerciseDao` (batch, like `getRecentCompletedWorkouts` does), map entities to `SessionSet`
  (sorted by timestamp so "first logged" order is stable) and call `buildSessionSummary`. Return null if the workout does not exist, is not completed,
  or has no sets. Map in a mapper function; never leak entities.

## Part B: Workout summary screen
- `presentation/workout/WorkoutSummaryViewModel.kt` + `WorkoutSummaryScreen.kt`; states: loading, loaded, not found (show "Workout not found" and a Done button).
- Content: title "Workout complete"; routine day name and completion date; three stat tiles: **Duration** (use `formatClock`), **Sets**, **Volume** (kg; hide the tile if volume is 0);
  a **Session effort** card (when `effort != null`): "RIR achieved X.X vs target Y.Y" with the signed delta, a coloured chip by level
  (GREEN "On target or easier", YELLOW "Slightly harder than planned", RED "Much harder than planned"), and one plain sentence explaining that this feeds tomorrow's readiness check.
  When `effort == null` show "No target RIR was recorded for this session."; a list per exercise: name, "N sets", "Best 40 kg x 8" (for 0 kg show "Bodyweight x 8"), and volume if above 0.
- Button **Done**: navigates to Readiness and clears the summary from the back stack.
- Put the three flag colours in one place, e.g. `presentation/common/ReadinessColors.kt`: GREEN #12714A, YELLOW #A8741A, RED #A8342A (the design palette), plus a helper from `ReadinessLevel`. Reuse them where the Readiness screen currently picks flag colours if that is trivial; otherwise leave that screen alone.
- Navigation (`AutoFitNavHost`): add route `workout_summary/{workoutId}` (Long argument). The Workout route's completion callback now carries the `workoutId` and navigates to the summary with `popUpTo(WORKOUT) { inclusive = true }`.
  IMPORTANT: do not clear `pendingWorkout` before navigating, because the Workout route bounces to Readiness when it is null and would fight the transition.
  Clear it afterwards (for example in a `LaunchedEffect(Unit)` inside the summary route). The "zero ticked sets" exit keeps its current behaviour (pop back, no summary).

## Part C: readiness auto-fill
- `ReadinessViewModel` takes `WorkoutRepository` (add to its Factory and to the construction in `AutoFitNavHost`). On init, load `getLastCompletedSessionSummary()`.
  `ReadinessUiState` gains: `suggestedTargetRir: Float?`, `suggestedActualRir: Float?`, `suggestionLabel: String?`.
  Fill them only when `effort != null`: values = `roundToHalfRir(effort.avgTargetRir)` and `roundToHalfRir(effort.avgAchievedRir)`;
  label = "Based on your last workout: <day name>, <date>".
- `ReadinessScreen`: initialise the two stepper values from the suggestions when they arrive (key the `remember` on them so late arrival is applied, and never overwrite a value the user has already changed after that);
  default stays 2.0 / 2.0 with the label "No recent workout data: adjust manually." when there is no suggestion.
  Show the label as a small caption under "Session RIR". The steppers stay fully editable.

## Part D: today-only readiness (bug fix)
- `WorkoutViewModel`: replace `getLatestAssessment()` with `getAssessmentForDate(LocalDate.now())`. Not evaluated today -> `ReadinessLevel.YELLOW` (unchanged default).
- Expose the readiness basis in `WorkoutUiState` (e.g. `readinessLevel` and `readinessEvaluatedToday: Boolean`) and show one small line under the workout title:
  evaluated today -> "Today's readiness: Recovered / Moderate / Fatigued" (coloured via `ReadinessColors`);
  not evaluated -> "Readiness not checked today: keeping loads steady."

## Part E: tests (pure JVM)
- `classifyRirDelta`: +1 and 0 -> GREEN; -0.5 and exactly -1.0 -> YELLOW; -1.01 -> RED (boundaries follow `AutoFitConstants`).
- `roundToHalfRir`: 1.74 -> 1.5, 1.75 -> 2.0, 6.0 -> 5.0, -1.0 -> 0.0.
- `buildSessionSummary`: totals and volume; best-set tie-break (same weight, more reps wins); exercise order = first logged; duration (including `completed < started` -> 0);
  effort null when no set has a target; effort uses only targeted sets when the session mixes null and non-null targets; a bodyweight set (0 kg) adds 0 volume.
- Do not delete or weaken existing tests; update fakes touched by the new repository methods.

## Known limitations (leave as is)
- Readiness is still evaluated manually (tap Evaluate); this task only pre-fills its inputs.
- Summary shows only the session just finished; there is no workout history screen yet.

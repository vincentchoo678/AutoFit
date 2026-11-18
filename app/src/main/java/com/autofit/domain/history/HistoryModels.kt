package com.autofit.domain.history

import com.autofit.domain.model.CardioEffort
import com.autofit.domain.model.ReadinessLevel
import com.autofit.domain.model.RirSource
import kotlinx.coroutines.flow.Flow
import java.time.Instant

data class LoggedSet(
    val setNumber: Int,
    val weightKg: Float,
    val reps: Int,
    /** Null for a cardio row and for an imported set without RPE: unknown effort is shown as nothing, never as RIR 0. */
    val rir: Float?,
    /** Cardio only. */
    val durationSec: Int? = null,
    val distanceMeters: Int? = null,
    val effort: CardioEffort? = null,
    /** Where [rir] came from (an EFFORT_TAP rir is an estimate and is never shown as a number). */
    val rirSource: RirSource? = null,
    /** Prescription accuracy inputs. Null prescribed = nothing was prescribed (imported, first time, cardio). */
    val prescribedWeightKg: Float? = null,
    val prescribedReps: Int? = null,
    val targetRir: Float? = null
)

data class CompletedExercise(
    val exerciseId: Long,
    val name: String,
    /** Same rule as the workout's "+kg" column: equipment type "Bodyweight". */
    val isBodyweight: Boolean,
    /** Ordered by set number. */
    val sets: List<LoggedSet>,
    /** Cardio exercises are logged as time + effort and excluded from volume, PRs, e1RM and RIR figures. */
    val isCardio: Boolean = false
)

data class CompletedWorkout(
    val id: Long,
    val dayName: String,
    val startedAt: Instant,
    val finishedAt: Instant,
    val durationMinutes: Int,
    /** In the order first logged. */
    val exercises: List<CompletedExercise>,
    /** workout_logs stores no readiness, so this is null until a column exists. */
    val readiness: ReadinessLevel? = null,
    /** The routine it came from; null for quick workouts. */
    val routineId: Long? = null,
    /** True for a workout brought in from a CSV export (not recorded in AutoFit). */
    val isImported: Boolean = false
) {
    val totalSets: Int get() = exercises.filterNot { it.isCardio }.sumOf { it.sets.size }
    val volumeKg: Double get() = exercises.filterNot { it.isCardio }.sumOf { ex -> ex.sets.sumOf { it.weightKg.toDouble() * it.reps } }

    /** Whole minutes of cardio logged in this workout. */
    val cardioMinutes: Int get() = exercises.filter { it.isCardio }.sumOf { ex -> ex.sets.sumOf { (it.durationSec ?: 0) } } / 60
}

/** One exercise as performed in one workout, for the progress screen. */
data class ExerciseSession(
    val workoutId: Long,
    val finishedAt: Instant,
    val exercise: CompletedExercise
)

/** Identifies one PR set: (workoutId, exerciseId, setNumber). */
data class PrKey(val workoutId: Long, val exerciseId: Long, val setNumber: Int)

/**
 * LOCAL HISTORY UI ONLY. Reads ALL completed workouts, so it must never feed an AI payload.
 * The AI path is WorkoutRepository.getRecentCompletedWorkouts(limit = 2).
 */
interface HistoryRepository {
    /** Newest first. */
    fun observeCompletedWorkouts(): Flow<List<CompletedWorkout>>

    fun observeCompletedWorkout(id: Long): Flow<CompletedWorkout?>

    /** Every session of one exercise, newest first. */
    fun observeExerciseHistory(exerciseId: Long): Flow<List<ExerciseSession>>

    /**
     * Deletes a workout (its sets cascade). This also removes it from progression inputs
     * (the "last performance" used for the next prescription), which is intended.
     */
    suspend fun deleteWorkout(id: Long)

    /** Edits ONLY the two timestamps of a completed workout. Readiness rows are not touched. */
    suspend fun updateWorkoutTimes(id: Long, startedAtMillis: Long, completedAtMillis: Long)
}

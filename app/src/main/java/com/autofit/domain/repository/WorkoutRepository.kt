package com.autofit.domain.repository

import com.autofit.domain.model.CompletedWorkoutSummary
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.PerformanceLog
import com.autofit.domain.model.PreviousSet
import com.autofit.domain.workout.LoggedSetRecord
import com.autofit.domain.workout.UnfinishedWorkout
import com.autofit.domain.workout.WorkoutSessionSummary
import kotlinx.coroutines.flow.Flow

interface WorkoutRepository {

    /** Creates a new in-progress workout log and returns its id. */
    suspend fun startWorkout(routineDayName: String, routineId: Long?): Long

    /** The newest workout with no completion time (null if none). */
    suspend fun getUnfinishedWorkout(): UnfinishedWorkout?

    /** Every saved set of a workout (for rebuilding an interrupted session). */
    suspend fun getLoggedSets(workoutId: Long): List<LoggedSetRecord>

    /** Marks a workout completed at [completedAtMillis] (used to save an old unfinished workout). */
    suspend fun completeWorkoutAt(workoutId: Long, completedAtMillis: Long)

    /** Completes a workout with a manually chosen start and end (both stored as given). */
    suspend fun completeWorkoutBetween(workoutId: Long, startedAtMillis: Long, completedAtMillis: Long)

    /** Marks a workout as completed (sets completedAtMillis to now). No-op if the id doesn't exist. */
    suspend fun completeWorkout(workoutId: Long)

    /**
     * Logs a single completed set. Idempotent per (workoutId, exerciseId, setNumber):
     * any existing row is replaced, so a double tap can never create duplicates.
     */
    suspend fun logSet(
        workoutId: Long,
        exerciseId: Long,
        setNumber: Int,
        weightKg: Float,
        reps: Int,
        rirAchieved: Float,
        targetRir: Float
    )

    /** Removes a previously logged set (untick). */
    suspend fun unlogSet(workoutId: Long, exerciseId: Long, setNumber: Int)

    /** Sets of the latest COMPLETED workout (not [excludeWorkoutId]) containing [exerciseId], by set number. */
    suspend fun getPreviousSessionSets(exerciseId: Long, excludeWorkoutId: Long): List<PreviousSet>

    /**
     * Assembles a ready-to-use [PerformanceLog] for
     * [com.autofit.domain.overload.CalculateProgressiveOverloadUseCase] by
     * combining the last logged set for [exerciseId] with the current
     * readiness streak. Returns null if this exercise has never been
     * logged (caller should fall back to program-prescribed starting
     * weight rather than call the overload calculator).
     *
     * [exerciseName] and [targetRir] are supplied by the caller (from the
     * active program/UI context) rather than looked up here, since they
     * aren't derivable from logged performance history alone.
     */
    suspend fun buildPerformanceLogForExercise(
        exerciseId: Long,
        exerciseName: String,
        targetRir: Float,
        experienceLevel: ExperienceLevel
    ): PerformanceLog?

    /**
     * The last [limit] COMPLETED workouts, domain-safe (exercise names
     * already resolved). Intended as the raw material for the Cloud AI
     * token-pruned payload — this method itself already enforces the
     * "only last two" constraint via the underlying DAO query.
     */
    suspend fun getRecentCompletedWorkouts(limit: Int = 2): List<CompletedWorkoutSummary>

    /** Summary of one workout; null if it does not exist, is not completed, or has no sets. */
    suspend fun getWorkoutSessionSummary(workoutId: Long): WorkoutSessionSummary?

    /** Summary of the most recent completed workout, or null if there is none with sets. Local use only. */
    suspend fun getLastCompletedSessionSummary(): WorkoutSessionSummary?

    /** Latest completion time (millis) of a COMPLETED workout per routine day name. Re-emits after a workout finishes. */
    fun observeLastDoneByDay(): Flow<Map<String, Long>>

    /** Deletes a logged set (if it was ever saved) and renumbers later saved sets of that exercise down by one, atomically. */
    suspend fun deleteSetAndRenumber(workoutId: Long, exerciseId: Long, setNumber: Int)

    /** Deletes the whole session; its performances go with it (ON DELETE CASCADE). */
    suspend fun discardWorkout(workoutId: Long)
}

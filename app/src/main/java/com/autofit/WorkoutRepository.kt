package com.autofit.domain.repository

import com.autofit.domain.model.CompletedWorkoutSummary
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.PerformanceLog

interface WorkoutRepository {

    /** Creates a new in-progress workout log and returns its id. */
    suspend fun startWorkout(routineDayName: String): Long

    /** Marks a workout as completed (sets completedAtMillis to now). No-op if the id doesn't exist. */
    suspend fun completeWorkout(workoutId: Long)

    /** Logs a single completed set within an in-progress or completed workout. */
    suspend fun logSet(
        workoutId: Long,
        exerciseId: Long,
        setNumber: Int,
        weightKg: Float,
        reps: Int,
        rirAchieved: Float
    )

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
}

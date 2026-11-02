package com.autofit.data.mapper

import com.autofit.data.local.entity.ExercisePerformanceEntity
import com.autofit.data.local.entity.WorkoutWithPerformances
import com.autofit.domain.model.CompletedWorkoutSummary
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.LoggedSetSummary
import com.autofit.domain.model.PerformanceLog
import java.time.Instant
import java.time.ZoneId

/**
 * Builds a [PerformanceLog] — the exact input type
 * [com.autofit.domain.overload.CalculateProgressiveOverloadUseCase] expects
 * — from a single logged set entity plus context supplied by the caller
 * (exercise name, prescribed target RIR, experience level, current streak).
 */
fun ExercisePerformanceEntity.toPerformanceLog(
    exerciseName: String,
    targetRir: Float,
    experienceLevel: ExperienceLevel,
    consecutiveRedFlags: Int
): PerformanceLog = PerformanceLog(
    exerciseName = exerciseName,
    lastWeightKg = weightKg,
    lastReps = reps,
    lastRirAchieved = rirAchieved,
    targetRir = targetRir,
    experienceLevel = experienceLevel,
    consecutiveRedFlags = consecutiveRedFlags
)

/**
 * Maps a workout + its sets into a domain-safe summary, resolving exercise
 * names via the pre-fetched [exerciseNamesById] map rather than doing a DB
 * lookup per row (repository batches the name lookups once, see
 * WorkoutRepositoryImpl.getRecentCompletedWorkouts).
 */
fun WorkoutWithPerformances.toSummary(exerciseNamesById: Map<Long, String>): CompletedWorkoutSummary {
    val completedMillis = requireNotNull(workoutLog.completedAtMillis) {
        "toSummary() called on a workout that isn't completed (id=${workoutLog.id}). " +
            "Callers must filter to completed workouts before mapping."
    }

    return CompletedWorkoutSummary(
        routineDayName = workoutLog.routineDayName,
        completedAt = Instant.ofEpochMilli(completedMillis).atZone(ZoneId.systemDefault()).toLocalDate(),
        sets = performances.map { performance ->
            LoggedSetSummary(
                exerciseName = exerciseNamesById[performance.exerciseId] ?: "Unknown Exercise",
                setNumber = performance.setNumber,
                weightKg = performance.weightKg,
                reps = performance.reps,
                rirAchieved = performance.rirAchieved
            )
        }
    )
}

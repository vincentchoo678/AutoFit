package com.autofit.data.mapper

import com.autofit.data.local.entity.ExercisePerformanceEntity
import com.autofit.domain.workout.EditedExercise
import com.autofit.domain.workout.withContent

/**
 * The rows an edited workout is saved as: sets renumbered 1..n per exercise, a cardio exercise as ONE row (set 1,
 * weight 0, reps 0). Exercises with nothing ticked are dropped.
 *
 * [baseMillis] is the first timestamp of the original workout; rows get baseMillis, +1, +2 ... in screen order. The
 * history mapper orders exercises by (timestamp, id) and "last performance" queries order by timestamp, so this keeps
 * the on-screen exercise order and makes the last set of the workout the newest, without moving the workout in time.
 */
fun toPerformanceEntities(workoutId: Long, exercises: List<EditedExercise>, baseMillis: Long): List<ExercisePerformanceEntity> {
    var t = baseMillis
    val rows = mutableListOf<ExercisePerformanceEntity>()
    for (exercise in withContent(exercises)) {
        exercise.cardio?.let { c ->
            rows += ExercisePerformanceEntity(
                workoutLogId = workoutId, exerciseId = exercise.exerciseId, setNumber = 1, weightKg = 0f, reps = 0,
                rirAchieved = null, timestampMillis = t++, targetRir = null,
                durationSec = c.durationSec, distanceMeters = c.distanceMeters, effort = c.effort?.toDbText()
            )
        }
        exercise.sets.forEachIndexed { i, s ->
            rows += ExercisePerformanceEntity(
                workoutLogId = workoutId, exerciseId = exercise.exerciseId, setNumber = i + 1, weightKg = s.weightKg, reps = s.reps,
                rirAchieved = s.rirAchieved, timestampMillis = t++, targetRir = s.targetRir, rirSource = s.rirSource?.toDb(),
                prescribedWeightKg = s.prescribedWeightKg, prescribedReps = s.prescribedReps
            )
        }
    }
    return rows
}

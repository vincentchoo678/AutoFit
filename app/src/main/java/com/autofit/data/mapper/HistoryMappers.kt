package com.autofit.data.mapper

import com.autofit.data.local.entity.MasterExerciseEntity
import com.autofit.data.local.entity.TrackingTypeDb
import com.autofit.data.local.entity.WorkoutWithPerformances
import com.autofit.domain.history.CompletedExercise
import com.autofit.domain.history.CompletedWorkout
import com.autofit.domain.history.LoggedSet
import java.time.Instant

/**
 * Maps a stored workout + its sets to the history model. Returns null for a workout that is not completed
 * or has no sets. Exercises come out in the order they were first logged; sets by set number.
 * [exercisesById] is the master list, so names and the bodyweight flag are resolved without per-row lookups.
 */
fun WorkoutWithPerformances.toCompletedWorkout(exercisesById: Map<Long, MasterExerciseEntity>): CompletedWorkout? {
    val finishedMillis = workoutLog.completedAtMillis ?: return null
    if (performances.isEmpty()) return null

    val exercises = performances
        .sortedWith(compareBy({ it.timestampMillis }, { it.id }))
        .groupBy { it.exerciseId } // LinkedHashMap: keeps first-logged order
        .map { (exerciseId, rows) ->
            val master = exercisesById[exerciseId]
            CompletedExercise(
                exerciseId = exerciseId,
                name = master?.name ?: "Unknown Exercise",
                // Same rule as the workout's "+kg" column.
                isBodyweight = master?.equipmentType.equals("Bodyweight", ignoreCase = true),
                sets = rows.sortedBy { it.setNumber }.map {
                    LoggedSet(
                        it.setNumber, it.weightKg, it.reps, it.rirAchieved,
                        durationSec = it.durationSec, distanceMeters = it.distanceMeters,
                        effort = cardioEffortFromDb(it.effort), rirSource = rirSourceFromDb(it.rirSource),
                        prescribedWeightKg = it.prescribedWeightKg, prescribedReps = it.prescribedReps,
                        targetRir = it.targetRir
                    )
                },
                isCardio = master?.trackingType == TrackingTypeDb.CARDIO
            )
        }

    val minutes = ((finishedMillis - workoutLog.startedAtMillis) / 60_000.0).let { Math.round(it).toInt() }.coerceAtLeast(0)
    return CompletedWorkout(
        id = workoutLog.id,
        dayName = workoutLog.routineDayName,
        startedAt = Instant.ofEpochMilli(workoutLog.startedAtMillis),
        finishedAt = Instant.ofEpochMilli(finishedMillis),
        durationMinutes = minutes,
        exercises = exercises,
        readiness = null, // workout_logs stores no readiness
        routineId = workoutLog.routineId,
        isImported = workoutLog.importSource != null
    )
}

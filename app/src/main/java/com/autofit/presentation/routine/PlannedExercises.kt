package com.autofit.presentation.routine

import com.autofit.domain.model.RoutineDay
import com.autofit.domain.repository.MasterExerciseRepository
import com.autofit.presentation.workout.PlannedExercise

/**
 * Turns a routine day into the exercises a workout starts with. Shared by the Routine preview sheet and the
 * Today "Start workout" button so both use the same start path. Null if any name cannot be resolved against
 * the library (the caller asks the user to regenerate), never a partial list.
 */
suspend fun resolvePlannedExercises(day: RoutineDay, masterExerciseRepository: MasterExerciseRepository): List<PlannedExercise>? {
    val planned = day.exercises.mapNotNull { routineExercise ->
        val master = masterExerciseRepository.findByName(routineExercise.exerciseName) ?: return@mapNotNull null
        PlannedExercise(
            exercise = master,
            targetSets = routineExercise.sets,
            repRangeLow = routineExercise.repRangeLow,
            repRangeHigh = routineExercise.repRangeHigh,
            targetRir = routineExercise.targetRir,
            minutes = routineExercise.minutes,
            effort = routineExercise.effort
        )
    }
    return planned.takeIf { it.size == day.exercises.size }
}

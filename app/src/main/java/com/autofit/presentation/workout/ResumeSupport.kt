package com.autofit.presentation.workout

import com.autofit.domain.repository.MasterExerciseRepository
import com.autofit.domain.repository.RoutineRepository
import com.autofit.domain.workout.UnfinishedWorkout
import com.autofit.presentation.routine.resolvePlannedExercises

/**
 * The planned exercises to rebuild an interrupted workout from: that routine's day if the routine and the day
 * still exist, otherwise nothing (the session is then rebuilt from the logged exercises only). Quick workouts
 * (routineId null) always rebuild from logged exercises only.
 */
suspend fun resumePlannedExercises(
    unfinished: UnfinishedWorkout,
    routineRepository: RoutineRepository,
    masterExerciseRepository: MasterExerciseRepository
): List<PlannedExercise> {
    val routine = unfinished.routineId?.let { routineRepository.getRoutine(it) } ?: return emptyList()
    val day = routine.routine.days.firstOrNull { it.dayName == unfinished.dayName } ?: return emptyList()
    return resolvePlannedExercises(day, masterExerciseRepository) ?: emptyList()
}

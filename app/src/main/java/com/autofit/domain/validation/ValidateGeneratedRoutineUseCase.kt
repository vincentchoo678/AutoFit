package com.autofit.domain.validation

import com.autofit.domain.model.ExerciseValidationResult
import com.autofit.domain.model.GeneratedRoutine
import com.autofit.domain.model.RoutineValidationResult

/**
 * FAIL-CLOSED GUARDRAIL: if even one exercise across the whole routine
 * isn't found in the Master Exercise List, the entire routine is flagged
 * invalid — never silently drop or auto-swap the bad entry and hand back
 * a partially-hallucinated program. Forcing a clean re-generation (or
 * surfacing an error) is safer than a workout plan the user can't fully
 * trust.
 */
class ValidateGeneratedRoutineUseCase(
    private val validateExerciseName: ValidateExerciseNameUseCase
) {
    suspend operator fun invoke(routine: GeneratedRoutine): RoutineValidationResult {
        val allExerciseNames = routine.days.flatMap { day -> day.exercises.map { it.exerciseName } }

        val results = allExerciseNames.map { name -> name to validateExerciseName(name) }
        val rejectedNames = results
            .map { it.second }
            .filterIsInstance<ExerciseValidationResult.Rejected>()
            .map { it.attemptedName }
            .distinct()
        // The match is case-insensitive, so keep the library's own spelling for each accepted name (review L8).
        val canonical = results
            .mapNotNull { (name, result) -> (result as? ExerciseValidationResult.Valid)?.let { name.lowercase() to it.exercise.name } }
            .toMap()

        return RoutineValidationResult(
            isFullyValid = rejectedNames.isEmpty(),
            rejectedExerciseNames = rejectedNames,
            canonicalNames = canonical
        )
    }
}

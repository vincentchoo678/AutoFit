package com.autofit.domain.model

/** Result of validating a single AI-suggested exercise name against the Master Exercise List. */
sealed class ExerciseValidationResult {
    data class Valid(val exercise: MasterExercise) : ExerciseValidationResult()
    data class Rejected(val attemptedName: String) : ExerciseValidationResult()
}

/**
 * Result of validating every exercise in a generated routine.
 * [isFullyValid] is false if even one exercise was rejected — see
 * [com.autofit.domain.validation.ValidateGeneratedRoutineUseCase] for the
 * fail-closed rationale.
 */
data class RoutineValidationResult(
    val isFullyValid: Boolean,
    val rejectedExerciseNames: List<String>,
    /** Lower-cased AI name -> the matched library row's own name, for every name that passed. */
    val canonicalNames: Map<String, String> = emptyMap()
)

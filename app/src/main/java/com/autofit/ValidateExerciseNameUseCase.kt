package com.autofit.domain.validation

import com.autofit.domain.model.ExerciseValidationResult
import com.autofit.domain.repository.MasterExerciseRepository

/**
 * The core hallucination guardrail primitive: checks a single exercise
 * name (as returned by the Cloud AI, routine generation or swap) against
 * the local Master Exercise List. Pure domain — depends only on the
 * [MasterExerciseRepository] interface, so it's unit-testable with a fake
 * repository and needs no Room/network in tests.
 */
class ValidateExerciseNameUseCase(
    private val masterExerciseRepository: MasterExerciseRepository
) {
    suspend operator fun invoke(exerciseName: String): ExerciseValidationResult {
        val match = masterExerciseRepository.findByName(exerciseName)
        return if (match != null) {
            ExerciseValidationResult.Valid(match)
        } else {
            ExerciseValidationResult.Rejected(exerciseName)
        }
    }
}

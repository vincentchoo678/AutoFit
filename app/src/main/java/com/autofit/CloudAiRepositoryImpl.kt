package com.autofit.data.repository

import com.autofit.data.ai.AiClient
import com.autofit.data.ai.ExerciseSwapEngine
import com.autofit.data.ai.RoutinePayloadBuilder
import com.autofit.data.mapper.toDomain
import com.autofit.domain.model.AiFailureReason
import com.autofit.domain.model.AiOutcome
import com.autofit.domain.model.GeneratedRoutine
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.model.UserProfile
import com.autofit.domain.repository.CloudAiRepository
import com.autofit.domain.validation.ValidateGeneratedRoutineUseCase

class CloudAiRepositoryImpl(
    private val aiClient: AiClient,
    private val payloadBuilder: RoutinePayloadBuilder,
    private val validateGeneratedRoutine: ValidateGeneratedRoutineUseCase,
    private val exerciseSwapEngine: ExerciseSwapEngine
) : CloudAiRepository {

    override suspend fun generateRoutine(profile: UserProfile): AiOutcome<GeneratedRoutine> {
        // Token-pruned payload — see RoutinePayloadBuilder for the enforcement details.
        val payload = payloadBuilder.buildRoutineGenerationPayload(profile)

        val networkOutcome = aiClient.generateRoutine(payload)
        if (networkOutcome is AiOutcome.Failure) return networkOutcome

        val routine = (networkOutcome as AiOutcome.Success).data.toDomain()

        // Hallucination guardrail — fail-closed on the whole routine.
        val validation = validateGeneratedRoutine(routine)
        return if (validation.isFullyValid) {
            AiOutcome.Success(routine)
        } else {
            AiOutcome.Failure(
                AiFailureReason.HALLUCINATED_EXERCISE,
                "Generated routine contained unrecognized exercises: " +
                    validation.rejectedExerciseNames.joinToString()
            )
        }
    }

    override suspend fun getExerciseSwap(originalExercise: MasterExercise): AiOutcome<MasterExercise> {
        // Cache-first + guardrail + persistence all live in the swap engine.
        return exerciseSwapEngine.getSwap(originalExercise)
    }
}

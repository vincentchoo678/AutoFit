package com.autofit.data.ai

import com.autofit.data.ai.dto.ExerciseSwapRequestPayload
import com.autofit.domain.model.AiOutcome
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.swap.SwapAiService
import com.autofit.domain.swap.SwapChoice

class ClaudeSwapAiService(private val aiClient: AiClient) : SwapAiService {
    override suspend fun chooseSubstitute(current: MasterExercise, candidates: List<MasterExercise>): AiOutcome<SwapChoice> {
        val payload = ExerciseSwapRequestPayload(
            originalExerciseName = current.name,
            muscleGroup = current.primaryMuscleGroup,
            candidateNames = candidates.map { it.name }
        )
        return when (val outcome = aiClient.substituteExercise(payload)) {
            is AiOutcome.Failure -> outcome
            is AiOutcome.Success -> AiOutcome.Success(SwapChoice(outcome.data.substituteExerciseName, outcome.data.rationale))
        }
    }
}

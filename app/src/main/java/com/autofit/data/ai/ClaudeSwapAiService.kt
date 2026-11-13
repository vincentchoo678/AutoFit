package com.autofit.data.ai

import com.autofit.data.ai.dto.ExerciseSwapRequestPayload
import com.autofit.domain.model.AiOutcome
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.swap.SwapAiService
import com.autofit.domain.swap.SwapChoice

class ClaudeSwapAiService(
    private val aiClient: AiClient,
    /** Debug builds only (null in release): token counts per call, never content. */
    private val usageLog: AiUsageLog? = null
) : SwapAiService {
    override suspend fun chooseSubstitute(current: MasterExercise, candidates: List<MasterExercise>): AiOutcome<SwapChoice> {
        val payload = ExerciseSwapRequestPayload(
            originalExerciseName = current.name,
            muscleGroup = current.primaryMuscleGroup,
            candidateNames = candidates.map { it.name }
        )
        val outcome = aiClient.substituteExercise(payload)
        usageLog?.record("swap", "swap", 1, outcome.usage, if (outcome is AiOutcome.Failure) outcome.reason.name else "OK")
        return when (outcome) {
            is AiOutcome.Failure -> outcome
            is AiOutcome.Success -> AiOutcome.Success(SwapChoice(outcome.data.substituteExerciseName, outcome.data.rationale), outcome.usage)
        }
    }
}

package com.autofit.data.ai

import com.autofit.data.ai.dto.AiRoutineResponseDto
import com.autofit.data.ai.dto.AiSwapResponseDto
import com.autofit.data.ai.dto.ExerciseSwapRequestPayload
import com.autofit.data.ai.dto.RoutineGenerationRequestPayload
import com.autofit.domain.model.AiOutcome

/**
 * Standardized boundary between AutoFit and whichever Generative AI
 * provider is behind it. Everything above this interface (repository,
 * swap engine, ViewModels) is provider-agnostic — swapping Claude for a
 * different provider later means writing one new implementation of this
 * interface, nothing else in the app changes.
 */
interface AiClient {
    /** [repairNote]: set on the ONE automatic repair attempt; it lists the rules the previous answer broke. */
    suspend fun generateRoutine(payload: RoutineGenerationRequestPayload, repairNote: String? = null): AiOutcome<AiRoutineResponseDto>
    suspend fun substituteExercise(payload: ExerciseSwapRequestPayload): AiOutcome<AiSwapResponseDto>
}

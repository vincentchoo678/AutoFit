package com.autofit.data.ai.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** [candidateNames] is the only new content: the locally built list the AI must choose from. */
data class ExerciseSwapRequestPayload(
    val originalExerciseName: String,
    val muscleGroup: String,
    val candidateNames: List<String>
)

@Serializable
data class AiSwapResponseDto(
    @SerialName("exercise") val substituteExerciseName: String,
    @SerialName("reason") val rationale: String? = null
)

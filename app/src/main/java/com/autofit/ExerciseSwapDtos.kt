package com.autofit.data.ai.dto

import kotlinx.serialization.Serializable

@Serializable
data class ExerciseSwapRequestPayload(
    val originalExerciseName: String,
    val muscleGroup: String
)

@Serializable
data class AiSwapResponseDto(
    val substituteExerciseName: String,
    val rationale: String? = null
)

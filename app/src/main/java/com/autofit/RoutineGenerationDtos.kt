package com.autofit.data.ai.dto

import kotlinx.serialization.Serializable

// ---- Request payload (what AutoFit sends to the Cloud AI) ----

@Serializable
data class ProfileMetadataDto(
    val experienceLevel: String,
    val goal: String,
    val daysPerWeek: Int,
    val equipmentAccess: List<String>
)

/**
 * One exercise's history WITHIN a single workout, compressed to summary
 * stats rather than a per-set list. This is the token-pruning payoff:
 * a 4-set bench press entry becomes one small object instead of 4.
 */
@Serializable
data class CompressedExerciseDto(
    val name: String,
    val topWeightKg: Float,
    val repsRange: String,
    val avgRir: Float,
    val setCount: Int
)

@Serializable
data class CompressedWorkoutDto(
    val day: String,
    val date: String,
    val exercises: List<CompressedExerciseDto>
)

/** The exact JSON body sent to the Cloud AI for routine generation. */
@Serializable
data class RoutineGenerationRequestPayload(
    val profile: ProfileMetadataDto,
    val recentWorkouts: List<CompressedWorkoutDto>,
    val allowedExercises: List<String>
)

// ---- Response (what the Cloud AI must return, schema-enforced via system prompt) ----

@Serializable
data class AiRoutineExerciseDto(
    val exerciseName: String,
    val sets: Int,
    val repRangeLow: Int,
    val repRangeHigh: Int,
    val targetRir: Float
)

@Serializable
data class AiRoutineDayDto(
    val dayName: String,
    val exercises: List<AiRoutineExerciseDto>
)

@Serializable
data class AiRoutineResponseDto(
    val routineName: String,
    val days: List<AiRoutineDayDto>
)

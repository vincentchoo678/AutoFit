package com.autofit.data.ai.dto

import kotlinx.serialization.Serializable

// ---- Request payload (what AutoFit sends to the Cloud AI) ----

@Serializable
data class ProfileMetadataDto(
    val experienceLevel: String,
    /** The level's description, so the AI reads the same words the user chose (docs/training-principles.md 0a). */
    val experienceDescription: String,
    val goal: String,
    val daysPerWeek: Int,
    /** GYM or HOME. */
    val trainingLocation: String,
    val equipmentAccess: List<String>,
    // profile-v2. Null (and then omitted from the JSON) until the user has answered. Enum values only.
    val age: Int? = null,
    val gender: String? = null,
    val dailyActivity: String? = null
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
    /** Mean of the sets that have a RIR; null (and then omitted from the JSON) when none does, e.g. imported workouts. */
    val avgRir: Float? = null,
    val setCount: Int
)

// PRIVACY: no day name and no date. A day name can be user text (custom routine day, Strong workout name), and the
// prompt uses recent workouts only for exercise continuity. The list order (newest first) is all the AI needs.
@Serializable
data class CompressedWorkoutDto(
    val exercises: List<CompressedExerciseDto>
)

/** The exact JSON body sent to the Cloud AI for routine generation. */
@Serializable
data class RoutineGenerationRequestPayload(
    val profile: ProfileMetadataDto,
    val recentWorkouts: List<CompressedWorkoutDto>,
    /** Strength exercises: equipment-filtered, non-custom. */
    val allowedExercises: List<String>,
    /** Cardio exercises: equipment-filtered, non-custom. Names for the AI to copy, nothing else. */
    val allowedCardio: List<String>
)

// ---- Response (what the Cloud AI must return, schema-enforced by structured outputs) ----

/**
 * One exercise item. ALL fields are required (the schema has no optional fields), so a strength item sends
 * minutes 0 and effort "NONE" and a cardio item sends sets, reps and RIR as 0; the mapper converts that back.
 */
@Serializable
data class AiRoutineExerciseDto(
    /** "STRENGTH" or "CARDIO". */
    val kind: String,
    val exerciseName: String,
    val sets: Int,
    val repRangeLow: Int,
    val repRangeHigh: Int,
    val targetRir: Float,
    val minutes: Int,
    /** "NONE" for strength; "EASY", "MODERATE" or "HARD" for cardio. */
    val effort: String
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

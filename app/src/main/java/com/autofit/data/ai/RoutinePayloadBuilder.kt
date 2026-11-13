package com.autofit.data.ai

import com.autofit.data.ai.dto.CompressedExerciseDto
import com.autofit.data.ai.dto.CompressedWorkoutDto
import com.autofit.data.ai.dto.ProfileMetadataDto
import com.autofit.data.ai.dto.RoutineGenerationRequestPayload
import com.autofit.data.mapper.toDbToken
import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.model.CompletedWorkoutSummary
import com.autofit.domain.model.Equipment
import com.autofit.domain.model.UserProfile
import com.autofit.domain.model.isAvailableWith
import com.autofit.domain.repository.WorkoutRepository
import com.autofit.domain.repository.MasterExerciseRepository

/**
 * TOKEN PRUNING RULE, fully enforced here in two layers:
 *
 *  1. WHICH workouts: delegates to [WorkoutRepository.getRecentCompletedWorkouts] with the fixed
 *     [AutoFitConstants.AI_HISTORY_WORKOUTS] (a constant, not a parameter a caller could widen), hard-capped
 *     at the DAO query level. There is no "get everything" path to reach for by mistake.
 *
 *  2. HOW MUCH per workout: each exercise's sets are compressed to a single
 *     summary object (top weight, rep range, average RIR, set count)
 *     instead of every individual set. A 5-exercise, 20-set session
 *     becomes 5 small objects instead of 20 — this is the actual token
 *     savings, not just the 2-workout cap.
 *
 * This class is the ONLY place a routine-generation payload should be
 * assembled — if you need the AI to see more context later, widen it here
 * deliberately rather than bypassing it with a raw history dump elsewhere.
 */
class RoutinePayloadBuilder(
    private val workoutRepository: WorkoutRepository,
    private val masterExerciseRepository: MasterExerciseRepository

) {

    suspend fun buildRoutineGenerationPayload(
        profile: UserProfile,
        /** False only for the debug evaluation runner: a fixed profile and no history, so the owner's workouts are never read. */
        includeRecentWorkouts: Boolean = true
    ): RoutineGenerationRequestPayload {
        val recentWorkouts =
            if (includeRecentWorkouts) workoutRepository.getRecentCompletedWorkouts(limit = AutoFitConstants.AI_HISTORY_WORKOUTS) else emptyList()
        // Only offer exercises whose requirements the user FULLY has. CloudAiRepositoryImpl
        // re-checks the response against this same list (fail-closed), after the master-list guardrail.
        val owned = profile.availableEquipment
        val library = masterExerciseRepository.getAll()
        // AI BOUNDARY: custom exercises are user-entered text and are NEVER sent to the AI, so they are left out of
        // the allowed list. (The equipment guardrail then also rejects any AI answer that names one.)
        val offered = library.filter { it.isAvailableWith(owned) && !it.isCustom }
        // Strength and cardio are separate lists: a cardio item carries minutes and effort, not sets and reps.
        val allowed = offered.filter { !it.isCardio }.map { it.name }
        val allowedCardio = offered.filter { it.isCardio }.map { it.name }
        // The same rule applies to the two recent workouts: a custom exercise's name must not leak through them.
        val customNames = library.filter { it.isCustom }.map { it.name.lowercase() }.toSet()

        return RoutineGenerationRequestPayload(
            profile = profile.toDto(),
            recentWorkouts = recentWorkouts.map { it.toCompressedDto(customNames) },
            allowedExercises = allowed,
            allowedCardio = allowedCardio
        )
    }
}

// PRIVACY (NFR-04): only the age in years, a gender enum and a daily-activity enum are sent as profile metadata, because
// routine design needs them. No name, no date of birth, nothing biometric (no heart rate, no measurements).
private fun UserProfile.toDto(): ProfileMetadataDto = ProfileMetadataDto(
    experienceLevel = experienceLevel.name,
    experienceDescription = experienceLevel.description,
    goal = primaryGoal.name,
    daysPerWeek = daysPerWeek,
    trainingLocation = trainingLocation.name,
    // Field name kept for the AI contract; now carries the user's effective equipment tokens.
    equipmentAccess = availableEquipment.filter { it !in Equipment.CARDIO_ALL }.sortedBy { it.ordinal }.map { it.toDbToken() },
    age = age,
    gender = gender?.name,
    dailyActivity = dailyActivity?.name
)

private fun CompletedWorkoutSummary.toCompressedDto(customNames: Set<String>): CompressedWorkoutDto {
    val exercises = sets
        .filter { it.exerciseName.lowercase() !in customNames }
        .groupBy { it.exerciseName }
        .map { (name, setList) ->
            CompressedExerciseDto(
                name = name,
                topWeightKg = setList.maxOf { it.weightKg },
                repsRange = "${setList.minOf { it.reps }}-${setList.maxOf { it.reps }}",
                // Only sets that have a RIR count; none at all (imported / untapped) -> null, left out of the JSON.
                avgRir = setList.mapNotNull { it.rirAchieved }.takeIf { it.isNotEmpty() }?.average()?.toFloat(),
                setCount = setList.size
            )
        }

    // routineDayName and completedAt are deliberately NOT sent (free text / not needed): exercise summaries only.
    return CompressedWorkoutDto(exercises = exercises)
}

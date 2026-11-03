package com.autofit.data.ai

import com.autofit.data.ai.dto.CompressedExerciseDto
import com.autofit.data.ai.dto.CompressedWorkoutDto
import com.autofit.data.ai.dto.ProfileMetadataDto
import com.autofit.data.ai.dto.RoutineGenerationRequestPayload
import com.autofit.data.mapper.toDbToken
import com.autofit.domain.model.CompletedWorkoutSummary
import com.autofit.domain.model.UserProfile
import com.autofit.domain.model.isAvailableWith
import com.autofit.domain.repository.WorkoutRepository
import com.autofit.domain.repository.MasterExerciseRepository

/**
 * TOKEN PRUNING RULE, fully enforced here in two layers:
 *
 *  1. WHICH workouts: delegates to [WorkoutRepository.getRecentCompletedWorkouts],
 *     which is hard-capped to `limit` at the DAO query level — there is no
 *     "get everything" path available to reach for by mistake.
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
        recentWorkoutLimit: Int = 2
    ): RoutineGenerationRequestPayload {
        val recentWorkouts = workoutRepository.getRecentCompletedWorkouts(limit = recentWorkoutLimit)
        // Only offer exercises whose requirements the user FULLY has. CloudAiRepositoryImpl
        // re-checks the response against this same list (fail-closed), after the master-list guardrail.
        val owned = profile.availableEquipment
        val allowed = masterExerciseRepository.getAll()
            .filter { it.isAvailableWith(owned) }
            .map { it.name }

        return RoutineGenerationRequestPayload(
            profile = profile.toDto(),
            recentWorkouts = recentWorkouts.map { it.toCompressedDto() },
            allowedExercises = allowed
        )
    }
}

private fun UserProfile.toDto(): ProfileMetadataDto = ProfileMetadataDto(
    experienceLevel = experienceLevel.name,
    goal = primaryGoal.name,
    daysPerWeek = daysPerWeek,
    // Field name kept for the AI contract; now carries the user's effective equipment tokens.
    equipmentAccess = availableEquipment.sortedBy { it.ordinal }.map { it.toDbToken() }
)

private fun CompletedWorkoutSummary.toCompressedDto(): CompressedWorkoutDto {
    val exercises = sets
        .groupBy { it.exerciseName }
        .map { (name, setList) ->
            CompressedExerciseDto(
                name = name,
                topWeightKg = setList.maxOf { it.weightKg },
                repsRange = "${setList.minOf { it.reps }}-${setList.maxOf { it.reps }}",
                avgRir = setList.map { it.rirAchieved }.average().toFloat(),
                setCount = setList.size
            )
        }

    return CompressedWorkoutDto(
        day = routineDayName,
        date = completedAt.toString(),
        exercises = exercises
    )
}

package com.autofit.domain.model

enum class TrainingGoal {
    HYPERTROPHY,
    STRENGTH,
    GENERAL_FITNESS
}

/**
 * Static profile metadata sent to the Cloud AI for routine generation.
 * Deliberately small and structural — no workout history lives here, that
 * comes from [CompletedWorkoutSummary] via [com.autofit.domain.repository.WorkoutRepository].
 */
data class UserProfile(
    val experienceLevel: ExperienceLevel,
    val primaryGoal: TrainingGoal,
    val daysPerWeek: Int,
    val trainingLocation: TrainingLocation,
    /** Only used when trainingLocation == HOME. Kept when the user toggles back to GYM so a toggle doesn't lose their ticks. */
    val homeEquipment: Set<Equipment>
) {
    val availableEquipment: Set<Equipment>
        get() = if (trainingLocation == TrainingLocation.GYM) Equipment.entries.toSet() else homeEquipment
}

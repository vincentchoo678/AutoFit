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
    val homeEquipment: Set<Equipment>,
    /** Swimming pool access. A separate tick for BOTH locations: a gym is not assumed to have a pool. */
    val hasPool: Boolean = false,
    /** Age in years only (no date of birth). Null for profiles saved before profile-v2. Sent to the AI as profile metadata. */
    val age: Int? = null,
    val gender: Gender? = null,
    /** Null until answered (existing users); routine generation then sends null and the prompt treats it as SEDENTARY. */
    val dailyActivity: DailyActivity? = null
) {
    val availableEquipment: Set<Equipment>
        get() {
            val base = if (trainingLocation == TrainingLocation.GYM) Equipment.GYM_ALL else homeEquipment - Equipment.POOL
            return if (hasPool) base + Equipment.POOL else base
        }
}

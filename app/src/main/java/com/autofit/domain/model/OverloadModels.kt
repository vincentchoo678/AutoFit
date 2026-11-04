package com.autofit.domain.model

/**
 * Lifter experience level. Affects how aggressively the Green-state
 * progression percentage is chosen — beginners default toward the top of
 * the 2.5%-5% band, intermediates toward the bottom.
 */
enum class ExperienceLevel {
    BEGINNER,
    INTERMEDIATE
}

/**
 * The category of recommendation the calculator produced. Useful for the
 * UI to pick copy/iconography without re-deriving it from the numbers.
 */
enum class OverloadActionType {
    INCREASE_LOAD,
    INCREASE_REPS,
    MAINTAIN,
    REDUCE_LOAD,
    DELOAD
}

/**
 * Input to [com.autofit.domain.overload.CalculateProgressiveOverloadUseCase].
 * Represents the most recent completed performance for a single exercise.
 *
 * @param consecutiveRedFlags How many workouts in a row this exercise (or
 *   session) has been flagged RED. Drives the single-reduction vs
 *   full-deload decision. Caller is responsible for tracking/persisting
 *   this streak (e.g. in Room) and resetting it once readiness returns to
 *   GREEN/YELLOW.
 */
data class PerformanceLog(
    val exerciseName: String,
    val lastWeightKg: Float,
    val lastReps: Int,
    val lastRirAchieved: Float,
    val targetRir: Float,
    val experienceLevel: ExperienceLevel,
    val consecutiveRedFlags: Int = 0
)

/**
 * What the recommendation changes. Bodyweight exercises with no added load are overloaded through
 * REPS (their weight is 0 kg, so a kg progression would always be 0); everything else is WEIGHT.
 */
enum class OverloadBasis { WEIGHT, REPS }

/**
 * Output of the progressive overload calculation — a concrete, ready-to-display
 * prescription for the next session of this exercise.
 */
data class OverloadRecommendation(
    val actionType: OverloadActionType,
    val recommendedWeightKg: Float,
    val recommendedReps: Int,
    /** Signed percent change applied to weight, e.g. +3.5f or -15f. Zero for MAINTAIN/INCREASE_REPS. */
    val percentChange: Float,
    val rationale: String,
    /** WEIGHT for the classic path. For REPS, [recommendedReps] is the target and [recommendedWeightKg] is 0. */
    val basis: OverloadBasis = OverloadBasis.WEIGHT,
    /** REPS basis only: already at the top of the rep range, so the UI suggests adding load. */
    val topOfRange: Boolean = false,
    /** Barbell only: the weight the algorithm computed before it was snapped to a loadable one. Null = not rounded. */
    val computedWeightKg: Float? = null
)

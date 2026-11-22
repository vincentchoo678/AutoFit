package com.autofit.domain.model

/**
 * Self-described training experience (docs/training-principles.md 0a). Shown with [label] and [description]; the enum
 * name is what the AI receives. The overload maths never looks at the level itself, only at [progressionTier].
 */
enum class ExperienceLevel(val label: String, val description: String) {
    NEW("New to training", "I have never trained regularly or been to a gym."),
    SOME("Some experience", "I've played sports or tried the gym, but never consistently."),
    RETURNING("Returning", "I trained consistently before, but not recently."),
    CONSISTENT("Consistent", "I've trained regularly for 6+ months and want better tracking and progression.");

    /**
     * WHY: the app used to have two levels (Beginner / Intermediate) and every number was tuned for them. Mapping the
     * four levels onto those two tiers keeps the progression maths identical for existing users (Beginner became
     * SOME, Intermediate became CONSISTENT) while the profile and the AI get the finer scale.
     */
    fun progressionTier(): ProgressionTier = when (this) {
        NEW, SOME, RETURNING -> ProgressionTier.BEGINNER
        CONSISTENT -> ProgressionTier.INTERMEDIATE
    }
}

/** The two rate sets the local overload maths knows. */
enum class ProgressionTier { BEGINNER, INTERMEDIATE }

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
    val computedWeightKg: Float? = null,
    /**
     * Set only when the last set was outside the routine's rep range and was re-based into it: the real set the
     * estimate came from. The UI must then not present the prescription as "same as / down from last time".
     */
    val rebasedFrom: RebasedFrom? = null,
    /** Weighted path only: the reference set's weight the rule worked from (the card's "previous"). Null = last set. */
    val referenceKg: Float? = null,
    /** Why this prescription is what it is (data; words are in presentation/ReasonText.kt). */
    // TEMP (stage 2 only): the default is removed in stage 3 so a missed branch is a compile error.
    val reason: PrescriptionReason = PrescriptionReason(ReasonCode.GREEN_INCREASE)
)

/** The real last set (outside the rep range) that a re-based prescription was estimated from. */
data class RebasedFrom(val weightKg: Float, val reps: Int)

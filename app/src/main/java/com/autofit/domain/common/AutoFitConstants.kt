package com.autofit.domain.common

/**
 * Central tuning knobs for the Local Math Engine.
 *
 * Keeping every threshold in one object means the readiness/overload
 * algorithms stay pure functions of these constants — easy to tune during
 * FYP testing/validation without touching business logic, and easy to cite
 * as configurable parameters in your report.
 */
object AutoFitConstants {

    // ---- Readiness: RHR deviation thresholds (percent above 7-day baseline) ----
    /** Deviation at or below this is considered normal (fresh). */
    const val RHR_NORMAL_THRESHOLD_PERCENT = 3.0f

    /** Deviation at or below this (but above NORMAL) is moderate fatigue. */
    const val RHR_MODERATE_THRESHOLD_PERCENT = 7.0f

    // Anything above RHR_MODERATE_THRESHOLD_PERCENT is scored as fatigued (red signal).

    // ---- Readiness: RIR delta thresholds (actualRir - targetRir) ----
    /** If actual RIR fell short of target by more than this, score as fatigued. */
    const val RIR_FATIGUE_DELTA = -1.0f

    // delta >= 0            -> fresh
    // -1.0f <= delta < 0    -> moderate
    // delta < -1.0f         -> fatigued

    // ---- Progressive Overload: Green state ----
    const val OVERLOAD_PERCENT_MIN = 2.5f
    const val OVERLOAD_PERCENT_MAX = 5.0f
    const val BEGINNER_BASE_PERCENT = 5.0f
    const val INTERMEDIATE_BASE_PERCENT = 2.5f

    /** Extra % awarded per unit of RIR surplus above target, capped below. */
    const val RIR_SURPLUS_BONUS_PER_UNIT = 0.5f
    const val RIR_SURPLUS_CAP = 3.0f

    // ---- Progressive Overload: Red state ----
    const val SINGLE_RED_REDUCTION_PERCENT = -15.0f
    const val DELOAD_REDUCTION_PERCENT = -20.0f
    const val DELOAD_VOLUME_MULTIPLIER = 0.7f

    /** Consecutive red flags required before a single reduction escalates to a full deload. */
    const val CONSECUTIVE_RED_FLAGS_FOR_DELOAD = 2

    // ---- Rounding ----
    /** Standard plate/dumbbell increment (kg) used to round recommended loads. */
    const val DEFAULT_WEIGHT_INCREMENT_KG = 1.25f

    // ---- Workout screen: rest timer ----
    const val REST_COMPOUND_SECONDS = 180
    const val REST_ISOLATION_SECONDS = 90
    const val REST_STEP_SECONDS = 15
    const val REST_MIN_SECONDS = 15
    const val REST_MAX_SECONDS = 600
}

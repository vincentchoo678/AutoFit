package com.autofit.domain.model

/**
 * Why a prescription is what it is, as data. The numbers live here (domain); the words live in
 * presentation/workout/ReasonText.kt. Every branch of the overload maths sets exactly one code, so tests can check
 * the reason branch by branch instead of matching free text.
 */
enum class ReasonCode {
    // Weighted, readiness rules
    GREEN_INCREASE, GREEN_REP_STEP, GREEN_WEIGHT_STEP,
    OVERSHOOT_HOLD, CALIBRATION_HOLD,
    YELLOW_ADD_REP, YELLOW_HOLD, YELLOW_HOLD_TOP_OF_RANGE,
    RED_REDUCE, DELOAD,
    // Return from a break / re-based into the rep range
    LONG_BREAK_HOLD, LONG_BREAK_REDUCE, REBASED,
    // Simplified (beginner) rep-completion rules
    BEGINNER_LOAD_UP, BEGINNER_ADD_REP, BEGINNER_HOLD_HARD, BEGINNER_HOLD_MISSED,
    BEGINNER_HOLD_TOP_OF_RANGE, BEGINNER_YELLOW_HOLD, BEGINNER_RED_HOLD,
    // Bodyweight reps
    BW_GREEN_REPS, BW_YELLOW, BW_RED, BW_DELOAD, BW_TOP_OF_RANGE, BW_LONG_BREAK_HOLD
}

/** Extra facts that change the wording but not the code. */
enum class ReasonModifier { CALIBRATION_PUSH, LOADABLE_SNAP, DEMO }

/** Only the fields the [code] needs are set; the rest stay null. */
data class PrescriptionReason(
    val code: ReasonCode,
    val percent: Float? = null,
    val days: Int? = null,
    val repMin: Int? = null,
    val repMax: Int? = null,
    val targetReps: Int? = null,
    val rirSurplus: Float? = null,
    val redStreak: Int? = null,
    val rebasedFromKg: Float? = null,
    val rebasedFromReps: Int? = null,
    val modifiers: Set<ReasonModifier> = emptySet()
)

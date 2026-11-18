package com.autofit.domain.model

/**
 * The three visual readiness levels shown on-device.
 */
enum class ReadinessLevel {
    GREEN,   // Fully recovered -> normal progressive overload
    YELLOW,  // Moderate fatigue -> maintain / slight adjustment
    RED      // Fatigued -> reduce load or deload
}

/** One-tap answer to "How do you feel today?". Null (skipped) means no signal. Health data: never sent to the AI. */
enum class CheckIn { FRESH, TIRED, RUN_DOWN }

/**
 * Input to [com.autofit.domain.readiness.EvaluateReadinessUseCase].
 *
 * @param sevenDayRhrBaseline Raw daily RHR readings for the trailing 7 days,
 *   as pulled from Health Connect. Pass an empty list if no wearable/RHR
 *   data is available — the use case will gracefully fall back to pure
 *   RIR-based autoregulation.
 * @param todayRhr Today's measured resting heart rate, or null if unavailable.
 * @param targetRir The RIR prescribed by the program for this session/set.
 * @param actualRir The RIR actually logged by the user (session average or
 *   last working set — caller decides granularity).
 */
data class ReadinessInput(
    val sevenDayRhrBaseline: List<Int>,
    val todayRhr: Int?,
    val targetRir: Float,
    val actualRir: Float,
    /** Today's check-in answer, or null when skipped (then behaviour is exactly as before). */
    val checkIn: CheckIn? = null
)

/**
 * Output of the readiness evaluation. Carries enough detail for the UI to
 * explain *why* a flag was raised, and for the overload calculator to
 * consume directly.
 */
data class ReadinessAssessment(
    val level: ReadinessLevel,
    /** Percent deviation of today's RHR from the 7-day baseline average. Null when in fallback mode. */
    val rhrDeviationPercent: Float?,
    /** actualRir - targetRir. Negative means the user worked closer to failure than prescribed. */
    val rirDelta: Float,
    /** True if this assessment was computed without wearable RHR data. */
    val usedFallback: Boolean,
    /** Human-readable explanation, safe to surface directly in the UI. */
    val reasoning: String,
    /** The check-in that went into this assessment (saved with the day's row). */
    val checkIn: CheckIn? = null
)

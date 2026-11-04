package com.autofit.presentation.readiness

import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.model.ReadinessLevel
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

// Wording derived from the flag + AutoFitConstants, so if a constant changes the text follows.
// Pure Kotlin: no Android imports.

/** Deload = a red flag after enough consecutive red evaluations (same rule the overload maths uses). */
fun isDeload(level: ReadinessLevel, consecutiveRedFlags: Int): Boolean =
    level == ReadinessLevel.RED && consecutiveRedFlags >= AutoFitConstants.CONSECUTIVE_RED_FLAGS_FOR_DELOAD

private fun percentText(value: Float): String = String.format(Locale.US, "%d%%", abs(value).roundToInt())

/** The Green % is NOT computed here (it needs per-exercise history), so no number is shown for it. */
fun prescriptionHeadline(level: ReadinessLevel, consecutiveRedFlags: Int): String = when (level) {
    ReadinessLevel.GREEN -> "Increase load"
    ReadinessLevel.YELLOW -> "Hold load, add one rep"
    ReadinessLevel.RED ->
        if (isDeload(level, consecutiveRedFlags)) {
            "Deload, reduce load ${percentText(AutoFitConstants.DELOAD_REDUCTION_PERCENT)}"
        } else {
            "Reduce load ${percentText(AutoFitConstants.SINGLE_RED_REDUCTION_PERCENT)}"
        }
}

fun deloadVolumeTitle(): String =
    "Volume cut to ${percentText(AutoFitConstants.DELOAD_VOLUME_MULTIPLIER * 100f)} as well"

fun deloadExplanation(): String =
    "${numberWord(AutoFitConstants.CONSECUTIVE_RED_FLAGS_FOR_DELOAD)} red days in a row triggers a full deload."

private fun numberWord(n: Int): String = when (n) {
    2 -> "Two"
    3 -> "Three"
    else -> n.toString()
}

fun stateHeadline(level: ReadinessLevel): String = when (level) {
    ReadinessLevel.GREEN -> "Fully recovered"
    ReadinessLevel.YELLOW -> "Moderate fatigue"
    ReadinessLevel.RED -> "Fatigued"
}

fun stateBody(level: ReadinessLevel): String = when (level) {
    ReadinessLevel.GREEN -> "Your body is ready for more load today."
    ReadinessLevel.YELLOW -> "Hold your weights steady today."
    ReadinessLevel.RED -> "Back off today so next week can go up."
}

/** Same thresholds the evaluator uses for the RHR signal, read from AutoFitConstants (no new numbers). */
fun classifyRhrDeviation(deviationPercent: Float): ReadinessLevel = when {
    deviationPercent <= AutoFitConstants.RHR_NORMAL_THRESHOLD_PERCENT -> ReadinessLevel.GREEN
    deviationPercent <= AutoFitConstants.RHR_MODERATE_THRESHOLD_PERCENT -> ReadinessLevel.YELLOW
    else -> ReadinessLevel.RED
}

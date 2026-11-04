package com.autofit.presentation.workout

import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.model.OverloadActionType
import com.autofit.domain.model.ReadinessLevel
import com.autofit.presentation.common.format.formatKg
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

// Pure text builders for the workout screen (no Android imports, so they are JVM-tested).
// Nothing is recalculated here: every number comes from the existing OverloadRecommendation.

/** Copied from the existing prescription result by the ViewModel; shown, never recomputed. */
data class PrescriptionInfo(
    val actionType: OverloadActionType,
    val percentChange: Float,
    val previousWeightKg: Float,
    val recommendedWeightKg: Float
)

/** Where an exercise came from in this session (presentation-only chip). */
enum class ExerciseOrigin { PLANNED, SWAPPED, ADDED }

sealed interface PrescriptionCallout {
    /** Neutral Fill card (no readiness colour). */
    data class Neutral(val text: String) : PrescriptionCallout

    /** Flag-tinted card: SemiBold [title] and a [detail] reason line. */
    data class Flagged(val title: String, val detail: String) : PrescriptionCallout
}

fun buildPrescriptionCallout(
    info: PrescriptionInfo?,
    rationale: String,
    isFirstTime: Boolean,
    isBodyweight: Boolean
): PrescriptionCallout {
    // Bodyweight with nothing to load (first time, or last time logged without added kg).
    if (isBodyweight && (isFirstTime || info == null || info.previousWeightKg == 0f)) {
        return PrescriptionCallout.Neutral("Bodyweight: log reps, +kg optional")
    }
    if (isFirstTime || info == null) {
        return PrescriptionCallout.Neutral("First time: enter a starting weight")
    }
    val previous = formatKg(info.previousWeightKg)
    val title = when (info.actionType) {
        OverloadActionType.INCREASE_LOAD ->
            "Up ${String.format(Locale.US, "%.1f", abs(info.percentChange))}% from $previous kg"
        OverloadActionType.INCREASE_REPS -> "Same as last time: $previous kg, add one rep"
        OverloadActionType.MAINTAIN -> "Same as last time: $previous kg"
        OverloadActionType.REDUCE_LOAD ->
            "Down ${String.format(Locale.US, "%.0f", abs(info.percentChange))}% from $previous kg"
        OverloadActionType.DELOAD ->
            "Deload: ${formatKg(info.recommendedWeightKg)} kg, " +
                "${(AutoFitConstants.DELOAD_VOLUME_MULTIPLIER * 100).roundToInt()}% volume"
    }
    return PrescriptionCallout.Flagged(title, rationale)
}

/** The "today's readiness" line under the workout header. */
fun readinessLine(level: ReadinessLevel, evaluatedToday: Boolean): String {
    if (!evaluatedToday) return "Not evaluated, holding loads (Yellow)"
    return when (level) {
        ReadinessLevel.GREEN -> "Green, increase load"
        ReadinessLevel.YELLOW -> "Yellow, hold loads"
        ReadinessLevel.RED -> "Red, reduce load"
    }
}

/** Ticked / total as 0..1 for the top progress bar. Empty session = 0. */
fun workoutProgress(tickedSets: Int, totalSets: Int): Float =
    if (totalSets <= 0) 0f else (tickedSets.toFloat() / totalSets).coerceIn(0f, 1f)

/** "3 sets of 6-10 reps at RIR 2.0". */
fun targetSummary(sets: Int, repLow: Int, repHigh: Int, rir: Float): String =
    "$sets ${if (sets == 1) "set" else "sets"} of $repLow-$repHigh reps at RIR ${String.format(Locale.US, "%.1f", rir)}"

package com.autofit.domain.overload

import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.model.OverloadActionType
import com.autofit.domain.model.OverloadBasis
import com.autofit.domain.model.OverloadRecommendation
import com.autofit.domain.model.PerformanceLog
import com.autofit.domain.model.PreviousSet
import com.autofit.domain.model.ReadinessLevel
import kotlin.math.floor
import java.util.Locale

/**
 * Rep-based overload for bodyweight exercises with NO added load last session. Their kg is 0, so the
 * weight maths could only ever answer "0 kg"; the real overload variable is reps.
 *
 * Pure Kotlin, local maths only (never the cloud). Returns null when there is no history, so the caller
 * shows "first time" instead of inventing a target.
 *
 * @param previousSets all sets of the last session of this exercise (reps, RIR).
 */
fun prescribeBodyweightReps(
    previousSets: List<PreviousSet>,
    repMin: Int,
    repMax: Int,
    targetRir: Float,
    readiness: ReadinessLevel,
    consecutiveRedFlags: Int
): OverloadRecommendation? {
    if (previousSets.isEmpty()) return null

    val lastReps = previousSets.maxOf { it.reps }
    // Sets without a recorded RIR (imported history) count as "on target": unknown effort is not evidence.
    val achievedRir = previousSets.mapNotNull { it.rirAchieved }.takeIf { it.isNotEmpty() }?.average()?.toFloat() ?: targetRir
    val surplus = achievedRir - targetRir
    val ceiling = repMax.coerceAtLeast(repMin)

    return when (readiness) {
        ReadinessLevel.GREEN -> {
            val step = AutoFitConstants.BW_REP_STEP *
                (if (surplus >= AutoFitConstants.BW_BONUS_REP_RIR_SURPLUS) 2 else 1)
            upOrHold(lastReps, lastReps + step, ceiling, "Fully recovered.")
        }

        ReadinessLevel.YELLOW -> {
            // Same "target RIR met" test the weighted Yellow rule uses.
            val met = achievedRir >= targetRir
            upOrHold(
                lastReps,
                if (met) lastReps + AutoFitConstants.BW_REP_STEP else lastReps,
                ceiling,
                if (met) "Moderate fatigue, target RIR met." else "Moderate fatigue and target RIR missed."
            )
        }

        ReadinessLevel.RED -> {
            // For bodyweight the reps ARE the load, so the rep cut is the deload; the set count is
            // unchanged, exactly as in the weighted deload.
            val deload = consecutiveRedFlags >= AutoFitConstants.CONSECUTIVE_RED_FLAGS_FOR_DELOAD
            val factor = if (deload) AutoFitConstants.BW_DELOAD_REP_FACTOR else AutoFitConstants.BW_RED_REP_FACTOR
            val target = scaledReps(lastReps, factor)
            val percent = (factor - 1f) * 100f
            OverloadRecommendation(
                actionType = if (deload) OverloadActionType.DELOAD else OverloadActionType.REDUCE_LOAD,
                recommendedWeightKg = 0f,
                recommendedReps = target,
                percentChange = percent,
                rationale = if (deload) {
                    // Only reps change here (the set count is unchanged), so the text promises no volume cut.
                    "Fatigued for $consecutiveRedFlags consecutive sessions. Deload: reps ${"%.0f".format(Locale.US, percent)}%."
                } else {
                    "Fatigued this session. Reps reduced ${"%.0f".format(Locale.US, percent)}% to aid recovery."
                },
                basis = OverloadBasis.REPS
            )
        }
    }
}

/** floor(reps * factor), never below 1. The epsilon absorbs float error (20 * 0.85f must give 17). */
private fun scaledReps(reps: Int, factor: Float): Int =
    floor(reps * factor.toDouble() + 1e-4).toInt().coerceAtLeast(1)

/** Green/Yellow: move to [wanted] but never past [ceiling]; already at the ceiling = top of range. */
private fun upOrHold(lastReps: Int, wanted: Int, ceiling: Int, reason: String): OverloadRecommendation {
    val topOfRange = lastReps >= ceiling
    val target = if (topOfRange) ceiling else minOf(wanted, ceiling)
    val type = if (target > lastReps) OverloadActionType.INCREASE_REPS else OverloadActionType.MAINTAIN
    return OverloadRecommendation(
        actionType = type,
        recommendedWeightKg = 0f,
        recommendedReps = target,
        percentChange = 0f,
        rationale = when {
            topOfRange -> "$reason Top of your rep range: reps held at $ceiling."
            type == OverloadActionType.INCREASE_REPS -> "$reason Aim for ${target - lastReps} more rep(s)."
            else -> "$reason Reps held."
        },
        basis = OverloadBasis.REPS,
        topOfRange = topOfRange
    )
}

/**
 * Single entry point for "what should this exercise be next time". Bodyweight exercises whose last best
 * set had 0 added kg use [prescribeBodyweightReps]; everything else (including bodyweight with added load)
 * goes through the unchanged weighted [CalculateProgressiveOverloadUseCase].
 */
class PrescribeOverloadUseCase(
    private val weighted: CalculateProgressiveOverloadUseCase = CalculateProgressiveOverloadUseCase()
) {
    operator fun invoke(
        log: PerformanceLog?,
        previousSets: List<PreviousSet>,
        isBodyweight: Boolean,
        repMin: Int,
        repMax: Int,
        targetRir: Float,
        readiness: ReadinessLevel,
        loadable: LoadableSettings? = null,
        simplified: Boolean = false,
        hasRealSignal: Boolean = true
    ): OverloadRecommendation? {
        val result = compute(log, previousSets, isBodyweight, repMin, repMax, targetRir, readiness, loadable, simplified, hasRealSignal)
        // Simplified mode never shows "RIR", whichever rule produced the sentence.
        return if (simplified && result != null) result.copy(rationale = plainRationale(result.rationale)) else result
    }

    private fun compute(
        log: PerformanceLog?,
        previousSets: List<PreviousSet>,
        isBodyweight: Boolean,
        repMin: Int,
        repMax: Int,
        targetRir: Float,
        readiness: ReadinessLevel,
        loadable: LoadableSettings?,
        simplified: Boolean,
        hasRealSignal: Boolean
    ): OverloadRecommendation? {
        if (isBodyweight && previousSets.isNotEmpty() && bestSetAddedKg(previousSets) == 0f) {
            return prescribeBodyweightReps(
                previousSets, repMin, repMax, targetRir, readiness, log?.consecutiveRedFlags ?: 0
            )
        }
        // Simplified mode: rep completion for weighted exercises. Null (Red, no history) falls through to the
        // unchanged weighted path, so Red and deload keep their existing rules.
        if (log == null) return null
        val beginner = if (simplified) {
            prescribeBeginner(previousSets, repMin, repMax, readiness, hasRealSignal, lastEffortOf(previousSets))
        } else null
        val result = beginner ?: capYellowAtRangeTop(weighted(log, readiness), log, readiness, repMax)
        // The base the rule actually worked from: the beginner rule uses the TOP working weight of the last session,
        // the weighted rule uses the last logged set. Snapping from a different base (e.g. a lighter back-off set)
        // would prescribe a barbell lift differently from the same history on a dumbbell lift (review M3).
        val baseKg = if (beginner != null) previousSets.maxOfOrNull { it.weightKg } ?: log.lastWeightKg else log.lastWeightKg
        if (loadable == null || result.basis != OverloadBasis.WEIGHT || baseKg <= 0f) return result
        // Runs AFTER the unchanged overload maths; action type and rationale are kept.
        // Snap from the UNROUNDED target (base x (1 + algorithm percent)), not from the 1.25-rounded weight, so the
        // 1.25 rounding cannot push a value onto the wrong side of a loadable midpoint (80 kg deload: raw 64, not 63.75).
        val rawTarget = baseKg * (1f + result.percentChange / 100f)
        val kg = toLoadableBarbellWeight(result.actionType, rawTarget, baseKg, loadable)
        return result.copy(
            recommendedWeightKg = kg,
            percentChange = actualPercentChange(kg, baseKg),
            computedWeightKg = result.recommendedWeightKg
        )
    }

    /**
     * The weighted Yellow rule nudges +1 rep but has no rep range; the range is known here, so the cap lives here
     * (review M2). At the top of the range Yellow holds weight and reps: more load is Green's job, not Yellow's.
     */
    private fun capYellowAtRangeTop(
        result: OverloadRecommendation,
        log: PerformanceLog,
        readiness: ReadinessLevel,
        repMax: Int
    ): OverloadRecommendation =
        if (readiness == ReadinessLevel.YELLOW && result.actionType == OverloadActionType.INCREASE_REPS && log.lastReps + 1 > repMax) {
            result.copy(
                actionType = OverloadActionType.MAINTAIN,
                recommendedReps = log.lastReps,
                rationale = "Moderate fatigue: weight and reps held at the top of the range."
            )
        } else result

    /** The best set = most reps (ties: more added kg). */
    private fun bestSetAddedKg(sets: List<PreviousSet>): Float =
        sets.maxWithOrNull(compareBy<PreviousSet> { it.reps }.thenBy { it.weightKg })?.weightKg ?: 0f
}

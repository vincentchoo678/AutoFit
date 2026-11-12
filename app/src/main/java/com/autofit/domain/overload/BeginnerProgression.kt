package com.autofit.domain.overload

import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.model.EffortTap
import com.autofit.domain.model.OverloadActionType
import com.autofit.domain.model.OverloadRecommendation
import com.autofit.domain.model.PreviousSet
import com.autofit.domain.model.ReadinessLevel
import com.autofit.domain.model.effortFromRir
import kotlin.math.roundToInt

/** The last tap Easy / Good / Hard found in [previousSets] (estimated effort only; typed RIR is not an effort tap). */
fun lastEffortOf(previousSets: List<PreviousSet>): EffortTap? =
    previousSets.firstNotNullOfOrNull { effortFromRir(it.rirAchieved, it.rirSource) }

/**
 * Next-session prescription for a weighted exercise in simplified (no RIR) mode.
 *
 * WHY: beginners progress by completing reps, which needs no self-rating skill. And a Yellow that comes only from
 * "no data" (no wearable, no effort tap yet) must not freeze progress forever, so it behaves like Green here.
 *
 * Returns null for Red (the existing reduction and deload rules apply, safety first) and when there is no usable
 * history, so the caller falls through to the unchanged weighted path / first-time behaviour.
 *
 * | Situation | Next session |
 * |---|---|
 * | Yellow from a REAL signal (RHR or effort) | hold weight and reps |
 * | Green, or Yellow with no data, effort not Hard, ALL sets reached `repMax` | +5 %, reps back to `repMin` |
 * | ... all sets reached at least `repMin` | same weight, target +1 rep (capped at `repMax`) |
 * | ... otherwise | hold |
 * | effort Hard | never increase load (hold, or +1 rep if all sets reached `repMin`) |
 */
fun prescribeBeginner(
    previousSets: List<PreviousSet>,
    repMin: Int,
    repMax: Int,
    readiness: ReadinessLevel,
    /** True when the readiness rests on a real signal (heart rate or an effort tap), false for "no data". */
    hasRealSignal: Boolean,
    lastEffort: EffortTap?
): OverloadRecommendation? {
    if (readiness == ReadinessLevel.RED) return null
    val topKg = previousSets.maxOfOrNull { it.weightKg } ?: return null
    if (topKg <= 0f) return null
    val sets = previousSets.filter { it.weightKg == topKg }
    val minReps = sets.minOf { it.reps }
    val allHigh = sets.all { it.reps >= repMax }
    val allLow = minReps >= repMin

    fun rec(type: OverloadActionType, kg: Float, reps: Int, percent: Float, why: String) = OverloadRecommendation(
        actionType = type, recommendedWeightKg = kg, recommendedReps = reps, percentChange = percent, rationale = why
    )

    if (readiness == ReadinessLevel.YELLOW && hasRealSignal) {
        return rec(
            OverloadActionType.MAINTAIN, topKg, minReps.coerceAtLeast(repMin), 0f,
            "Moderate fatigue today. Weight and reps held."
        )
    }
    val hard = lastEffort == EffortTap.HARD
    if (allHigh && !hard) {
        val step = AutoFitConstants.DEFAULT_WEIGHT_INCREMENT_KG
        val raised = (topKg * (1f + AutoFitConstants.BEGINNER_LOAD_STEP_PCT / 100f) / step).roundToInt() * step
        val kg = if (raised > topKg) raised else topKg + step // never "increase" to the same number on tiny loads
        return rec(
            OverloadActionType.INCREASE_LOAD, kg, repMin, AutoFitConstants.BEGINNER_LOAD_STEP_PCT,
            "Every set reached $repMax reps. Load up ${AutoFitConstants.BEGINNER_LOAD_STEP_PCT.toInt()}%, reps back to $repMin."
        )
    }
    if (allLow) {
        val target = (minReps + 1).coerceAtMost(repMax)
        val raisedReps = target > minReps
        val why = when {
            hard && raisedReps -> "That felt hard last time, so no load increase. Same weight, aim for $target reps."
            hard -> "That felt hard last time, so no load increase. Same weight and reps."
            raisedReps -> "Every set reached at least $repMin reps. Same weight, aim for $target reps."
            else -> "Same weight, keep working at $repMax reps."
        }
        return rec(if (raisedReps) OverloadActionType.INCREASE_REPS else OverloadActionType.MAINTAIN, topKg, target, 0f, why)
    }
    return rec(OverloadActionType.MAINTAIN, topKg, repMin, 0f, "Not every set reached $repMin reps. Same weight, work back up to $repMin reps.")
}

/**
 * Simplified mode shows no "RIR" anywhere, including the one-line reason under a prescription. The rules that talk
 * about RIR (Yellow and the bodyweight rule) keep their maths; only the sentence is reworded here.
 */
fun plainRationale(text: String): String = text
    .replace(" + RIR surplus bonus", "")
    .replace("target RIR was still met", "last session felt fine")
    .replace("target RIR was missed", "last session felt hard")
    .replace("target RIR met", "last session felt fine")
    .replace("target RIR missed", "last session felt hard")

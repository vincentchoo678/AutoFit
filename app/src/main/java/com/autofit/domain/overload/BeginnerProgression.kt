package com.autofit.domain.overload

import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.model.EffortTap
import com.autofit.domain.model.OverloadActionType
import com.autofit.domain.model.OverloadRecommendation
import com.autofit.domain.model.PreviousSet
import com.autofit.domain.model.PrescriptionReason
import com.autofit.domain.model.ReasonCode
import com.autofit.domain.model.ReadinessLevel
import com.autofit.domain.model.effortFromRir
import kotlin.math.roundToInt

/** Rationale of the beginner Red hold (also used by the re-based hold, post-deload 2.5). */
internal const val BEGINNER_RED_HOLD_TEXT = "You're not feeling your best today, so weight and reps stay the same."

/** The last tap Easy / Good / Hard found in [previousSets] (estimated effort only; typed RIR is not an effort tap). */
fun lastEffortOf(previousSets: List<PreviousSet>): EffortTap? =
    previousSets.firstNotNullOfOrNull { effortFromRir(it.rirAchieved, it.rirSource) }

/**
 * The top-weight set with the fewest reps when EVERY set at the top weight is below [repMin]; null otherwise
 * (no history, no load, or at least one top set reached the range).
 */
fun topSetBelowRange(previousSets: List<PreviousSet>, repMin: Int): PreviousSet? {
    val topKg = previousSets.maxOfOrNull { it.weightKg } ?: return null
    if (topKg <= 0f) return null
    val top = previousSets.filter { it.weightKg == topKg }
    return if (top.all { it.reps < repMin }) top.minByOrNull { it.reps } else null
}

/**
 * Next-session prescription for a weighted exercise in simplified (no RIR) mode.
 *
 * WHY: beginners progress by completing reps, which needs no self-rating skill. And a Yellow that comes only from
 * "no data" (no wearable, no effort tap yet) must not freeze progress forever, so it behaves like Green here.
 *
 * Returns null for Red unless [holdOnRed] (then it holds; otherwise the reduction and deload rules apply) and when there is no usable
 * history, so the caller falls through to the unchanged weighted path / first-time behaviour.
 *
 * | Situation | Next session |
 * |---|---|
 * | Yellow from a REAL signal (RHR or effort) | hold weight and reps |
 * | Green, or Yellow with no data, effort not Hard, ALL sets reached `repMax` | +5 %, reps back to `repMin` |
 * | ... all sets reached at least `repMin` | same weight, target +1 rep (capped at `repMax`) |
 * | ... otherwise | hold |
 * | effort Hard | never increase load (hold, or +1 rep if all sets reached `repMin`) |
 * | EVERY top-weight set below `repMin` | null: the caller re-bases the weight into the rep range |
 */
fun prescribeBeginner(
    previousSets: List<PreviousSet>,
    repMin: Int,
    repMax: Int,
    readiness: ReadinessLevel,
    /** True when the readiness rests on a real signal (heart rate or an effort tap), false for "no data". */
    hasRealSignal: Boolean,
    lastEffort: EffortTap?,
    /** Real weight step of the exercise's equipment (see weightStepFor). */
    step: Float = AutoFitConstants.DEFAULT_WEIGHT_INCREMENT_KG,
    /** Red that rests on how the user felt only (no Red heart rate): hold instead of returning null (cut). */
    holdOnRed: Boolean = false
): OverloadRecommendation? {
    if (readiness == ReadinessLevel.RED && !holdOnRed) return null
    val topKg = previousSets.maxOfOrNull { it.weightKg } ?: return null
    if (topKg <= 0f) return null
    // WHY: "same weight, work back up to repMin" only makes sense for a near miss. When no top set got into the
    // range at all (110 kg x 1 for 6-10), that weight is too heavy for it, so the caller re-bases it instead.
    if (topSetBelowRange(previousSets, repMin) != null) return null
    val sets = previousSets.filter { it.weightKg == topKg }
    val minReps = sets.minOf { it.reps }
    val allHigh = sets.all { it.reps >= repMax }
    val allLow = minReps >= repMin

    fun rec(type: OverloadActionType, kg: Float, reps: Int, percent: Float, why: String, reason: PrescriptionReason) = OverloadRecommendation(
        actionType = type, recommendedWeightKg = kg, recommendedReps = reps, percentChange = percent, rationale = why, reason = reason
    )

    // WHY: a self-reported bad day is a weak signal for a novice; no increase, but no cut that erases progress either.
    if (readiness == ReadinessLevel.RED) {
        return rec(
            OverloadActionType.MAINTAIN, topKg, minReps.coerceIn(repMin, repMax.coerceAtLeast(repMin)), 0f,
            BEGINNER_RED_HOLD_TEXT,
            PrescriptionReason(ReasonCode.BEGINNER_RED_HOLD)
        )
    }
    if (readiness == ReadinessLevel.YELLOW && hasRealSignal) {
        return rec(
            OverloadActionType.MAINTAIN, topKg, minReps.coerceIn(repMin, repMax.coerceAtLeast(repMin)), 0f,
            "Moderate fatigue today. Weight and reps held.",
            PrescriptionReason(ReasonCode.BEGINNER_YELLOW_HOLD)
        )
    }
    val hard = lastEffort == EffortTap.HARD
    if (allHigh && !hard) {
        val raised = (topKg * (1f + AutoFitConstants.BEGINNER_LOAD_STEP_PCT / 100f) / step).roundToInt() * step
        val kg = if (raised > topKg) raised else topKg + step // never "increase" to the same number on tiny loads
        return rec(
            OverloadActionType.INCREASE_LOAD, kg, repMin, AutoFitConstants.BEGINNER_LOAD_STEP_PCT,
            "Every set reached $repMax reps. Load up ${AutoFitConstants.BEGINNER_LOAD_STEP_PCT.toInt()}%, reps back to $repMin.",
            PrescriptionReason(
                ReasonCode.BEGINNER_LOAD_UP, percent = AutoFitConstants.BEGINNER_LOAD_STEP_PCT, repMin = repMin, repMax = repMax
            )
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
        // The last branch of `why` ("keep working at repMax") cannot be reached today (allHigh would have loaded up unless hard),
        // but it still needs a code of its own so the mapping stays exhaustive.
        val code = when {
            hard -> ReasonCode.BEGINNER_HOLD_HARD
            raisedReps -> ReasonCode.BEGINNER_ADD_REP
            else -> ReasonCode.BEGINNER_HOLD_TOP_OF_RANGE
        }
        return rec(
            if (raisedReps) OverloadActionType.INCREASE_REPS else OverloadActionType.MAINTAIN, topKg, target, 0f, why,
            PrescriptionReason(code, repMin = repMin, repMax = repMax, targetReps = target.takeIf { raisedReps })
        )
    }
    return rec(OverloadActionType.MAINTAIN, topKg, repMin, 0f, "Not every set reached $repMin reps. Same weight, work back up to $repMin reps.",
        PrescriptionReason(ReasonCode.BEGINNER_HOLD_MISSED, repMin = repMin, repMax = repMax)
    )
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
    // The re-based sentence ("... re-estimated for 6 reps at RIR 1.5.") reaches simplified mode through Red.
    .replace(Regex(" at RIR \\d+(\\.\\d+)?"), "")

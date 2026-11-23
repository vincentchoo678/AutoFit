package com.autofit.domain.overload

import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.history.estimatedOneRepMax
import com.autofit.domain.model.OverloadActionType
import com.autofit.domain.model.OverloadBasis
import com.autofit.domain.model.OverloadRecommendation
import com.autofit.domain.model.PerformanceLog
import com.autofit.domain.model.PrescriptionReason
import com.autofit.domain.model.ReasonCode
import com.autofit.domain.model.PreviousSet
import com.autofit.domain.model.ReasonModifier
import com.autofit.domain.model.ReadinessLevel
import com.autofit.domain.model.RebasedFrom
import kotlin.math.abs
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
            upOrHold(lastReps, lastReps + step, ceiling, "Fully recovered.", ReasonCode.BW_GREEN_REPS)
        }

        ReadinessLevel.YELLOW -> {
            // Same "target RIR met" test the weighted Yellow rule uses.
            val met = achievedRir >= targetRir
            upOrHold(
                lastReps,
                if (met) lastReps + AutoFitConstants.BW_REP_STEP else lastReps,
                ceiling,
                if (met) "Moderate fatigue, target RIR met." else "Moderate fatigue and target RIR missed.",
                ReasonCode.BW_YELLOW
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
                basis = OverloadBasis.REPS,
                reason = if (deload) {
                    PrescriptionReason(ReasonCode.BW_DELOAD, percent = percent, redStreak = consecutiveRedFlags)
                } else {
                    PrescriptionReason(ReasonCode.BW_RED, percent = percent)
                }
            )
        }
    }
}

/** floor(reps * factor), never below 1. The epsilon absorbs float error (20 * 0.85f must give 17). */
private fun scaledReps(reps: Int, factor: Float): Int =
    floor(reps * factor.toDouble() + 1e-4).toInt().coerceAtLeast(1)

/** Green/Yellow: move to [wanted] but never past [ceiling]; already at the ceiling = top of range. */
private fun upOrHold(lastReps: Int, wanted: Int, ceiling: Int, reason: String, code: ReasonCode): OverloadRecommendation {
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
        topOfRange = topOfRange,
        reason = if (topOfRange) {
            PrescriptionReason(ReasonCode.BW_TOP_OF_RANGE, repMax = ceiling)
        } else {
            PrescriptionReason(code, targetReps = target)
        }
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
        hasRealSignal: Boolean = true,
        /** Whole days since the previous COMPLETED session of this exercise; null = long-break rule off (first time, unknown, demo). */
        daysSinceLast: Int? = null,
        /** Real weight step for this exercise's equipment (weightStepFor); the default is the old 1.25 kg rounding. */
        stepKg: Float = AutoFitConstants.DEFAULT_WEIGHT_INCREMENT_KG,
        /** What the last two sessions of this exercise said about the prescriptions (Green weighted path only). */
        calibration: Calibration = Calibration.NORMAL,
        /** Simplified beginner only: a Red that rests on the check-in/effort (Assessment.redFromSelfReportOnly) holds instead of cutting. */
        holdOnRed: Boolean = false
    ): OverloadRecommendation? {
        val result = compute(log, previousSets, isBodyweight, repMin, repMax, targetRir, readiness, loadable, simplified, hasRealSignal, daysSinceLast, stepKg, calibration, holdOnRed)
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
        hasRealSignal: Boolean,
        daysSinceLast: Int?,
        stepKg: Float,
        calibration: Calibration,
        holdOnRed: Boolean
    ): OverloadRecommendation? {
        if (isBodyweight && previousSets.isNotEmpty() && bestSetAddedKg(previousSets) == 0f) {
            val reps = prescribeBodyweightReps(
                previousSets, repMin, repMax, targetRir, readiness, log?.consecutiveRedFlags ?: 0
            )
            // Long break, reps path: hold the last reps from 14 days on, never a reduction (reps ARE the load; Red keeps its cut).
            if (reps != null && daysSinceLast != null && readiness != ReadinessLevel.RED &&
                daysSinceLast >= AutoFitConstants.LAYOFF_HOLD_DAYS
            ) {
                return reps.copy(
                    actionType = OverloadActionType.MAINTAIN,
                    recommendedReps = previousSets.maxOf { it.reps },
                    percentChange = 0f,
                    rationale = longBreakHoldText(daysSinceLast),
                    topOfRange = false,
                    reason = PrescriptionReason(ReasonCode.BW_LONG_BREAK_HOLD, days = daysSinceLast)
                )
            }
            return reps
        }
        // Simplified mode: rep completion for weighted exercises. Null (Red, no history) falls through to the
        // unchanged weighted path, so Red and deload keep their existing rules.
        if (log == null) return null
        val beginner = if (simplified) {
            prescribeBeginner(previousSets, repMin, repMax, readiness, hasRealSignal, lastEffortOf(previousSets), stepKg, holdOnRed)
        } else null
        // WHY: the weighted rule copies the last set's reps. A last set outside the routine's rep range (a heavy
        // single, an imported set, a changed routine) would be prescribed again as-is (110 kg x 1 for a 6-10 range),
        // so it is first re-based into the range. The beginner rule already works from the range, so it is left alone.
        val rangeTop = repMax.coerceAtLeast(repMin)
        // WHY: the last logged set is a poor stand-in for the session (a lighter back-off set, a fatigue drop). The
        // reference set (top weight, lower-median reps, lowest RIR) is applied HERE, the one place the weighted rule
        // is fed, so Workout, the demo preview and the card all agree. A beginner result already works from the top sets.
        val reference = if (beginner == null) referenceSet(previousSets, repMin, rangeTop) else null
        val base = reference?.let {
            // Unknown RIR means "on target" (existing rule), so no surplus bonus.
            log.copy(lastWeightKg = it.weightKg, lastReps = it.reps, lastRirAchieved = it.rirAchieved ?: log.targetRir)
        } ?: log
        // Simplified mode judges the TOP-weight sets, so when the beginner rule stepped aside because every one of
        // them was below the range, the re-base starts from that set too (a lighter back-off set logged last must
        // not hide it). Red keeps the last logged set, exactly as before.
        val missedTop = if (simplified && beginner == null && readiness != ReadinessLevel.RED) {
            topSetBelowRange(previousSets, repMin)
        } else null
        val source = if (missedTop != null) base.copy(lastWeightKg = missedTop.weightKg, lastReps = missedTop.reps) else base
        val rebased = if (beginner == null && source.lastWeightKg > 0f && (source.lastReps < repMin || source.lastReps > rangeTop)) {
            rebaseIntoRange(source, repMin, rangeTop, targetRir)
        } else null
        // Calibration applies to the plain weighted Green path only (not beginner, re-based, Yellow, Red).
        val plainGreen = beginner == null && rebased == null && readiness == ReadinessLevel.GREEN
        val pushBonus = if (plainGreen && calibration == Calibration.PUSH) AutoFitConstants.CALIBRATION_PUSH_BONUS_PERCENT else 0f
        val weightedResult = when {
            beginner != null -> beginner
            rebased != null -> prescribeRebased(source, rebased, repMin, rangeTop, targetRir, readiness, stepKg, holdOnRed && simplified)
            else -> capYellowAtRangeTop(
                weighted(base, readiness, stepKg, pushBonus), base, readiness, repMax
            )
        }
        // Overshoot hold: a reference set that was clearly harder than planned must not earn an increase. Yellow already
        // holds on a missed RIR; Green had a bonus for easy sets but no brake for hard ones. Only a KNOWN RIR counts
        // (unknown = on target), re-based and beginner results are untouched, and it runs before the stall guard, the
        // snap and the long-break rule (which still wins).
        val referenceRir = reference?.rirAchieved
        val readinessResult = if (
            beginner == null && rebased == null && readiness == ReadinessLevel.GREEN &&
            weightedResult.actionType == OverloadActionType.INCREASE_LOAD &&
            referenceRir != null && referenceRir < targetRir - AutoFitConstants.OVERSHOOT_HOLD_RIR_GAP
        ) {
            weightedResult.copy(
                actionType = OverloadActionType.MAINTAIN,
                recommendedWeightKg = base.lastWeightKg,
                recommendedReps = base.lastReps,
                percentChange = 0f,
                rationale = "Last time was harder than planned: same weight today.",
                reason = PrescriptionReason(ReasonCode.OVERSHOOT_HOLD)
            )
        } else weightedResult
        // Calibration (after the readiness and overshoot rules, before the long break and rounding). Overshoot-hold
        // wins: a result that is already a hold is no longer INCREASE_LOAD, so neither sentence is added on top of it.
        val calibrated = when {
            !plainGreen || readinessResult.actionType != OverloadActionType.INCREASE_LOAD -> readinessResult
            calibration == Calibration.EASE -> readinessResult.copy(
                actionType = OverloadActionType.MAINTAIN,
                recommendedWeightKg = base.lastWeightKg,
                recommendedReps = base.lastReps,
                percentChange = 0f,
                rationale = "Recent targets were missed, so the weight is held today.",
                reason = PrescriptionReason(ReasonCode.CALIBRATION_HOLD)
            )
            calibration == Calibration.PUSH -> readinessResult.copy(
                rationale = "${readinessResult.rationale} Recent sets were easy, so a slightly bigger step.",
                reason = readinessResult.reason.copy(modifiers = readinessResult.reason.modifiers + ReasonModifier.CALIBRATION_PUSH)
            )
            else -> readinessResult
        }
        // Long break comes AFTER the readiness rule and BEFORE rounding / the barbell snap (reductions snap down).
        val topSets = previousSets.filter { it.weightKg == (previousSets.maxOfOrNull { s -> s.weightKg } ?: 0f) }
        val held = when {
            beginner != null -> HeldSet(topSets.firstOrNull()?.weightKg ?: base.lastWeightKg, (topSets.minOfOrNull { it.reps } ?: base.lastReps).coerceIn(repMin, rangeTop))
            rebased != null -> HeldSet(rebased.lastWeightKg, rebased.lastReps)
            else -> HeldSet(base.lastWeightKg, base.lastReps)
        }
        // A beginner hold has not cut anything, so the long-break rule treats it like Yellow (other Reds already cut).
        val heldOnRed = holdOnRed && readiness == ReadinessLevel.RED && (beginner != null || (simplified && rebased != null))
        val breakReadiness = if (heldOnRed) ReadinessLevel.YELLOW else readiness
        val result = applyLongBreak(calibrated, held, breakReadiness, daysSinceLast, rebased != null, stepKg)
        // The base the rule actually worked from: the beginner rule uses the TOP working weight of the last session,
        // the weighted rule uses the last logged set (re-based into the rep range when it was outside it). Snapping
        // from a different base (e.g. a lighter back-off set) would prescribe a barbell lift differently from the
        // same history on a dumbbell lift (review M3).
        val baseKg = when {
            beginner != null -> previousSets.maxOfOrNull { it.weightKg } ?: base.lastWeightKg
            rebased != null -> rebased.lastWeightKg
            else -> base.lastWeightKg
        }
        val finished = if (loadable == null || result.basis != OverloadBasis.WEIGHT || baseKg <= 0f) {
            result
        } else {
            // Runs AFTER the unchanged overload maths; action type and rationale are kept.
            // Snap from the UNROUNDED target (base x (1 + algorithm percent)), not from the 1.25-rounded weight, so the
            // 1.25 rounding cannot push a value onto the wrong side of a loadable midpoint (80 kg deload: raw 64, not 63.75).
            val rawTarget = baseKg * (1f + result.percentChange / 100f)
            // A re-based hold is an estimate, so it snaps DOWN (largest loadable weight not above it), never up.
            val heldEstimateKg = if (rebased != null && result.actionType == OverloadActionType.MAINTAIN) {
                loadableWeights(loadable.barKg, loadable.platesKg, baseKg + 1e-3).lastOrNull()?.toFloat()
            } else null
            val kg = heldEstimateKg ?: toLoadableBarbellWeight(result.actionType, rawTarget, baseKg, loadable)
            // Same threshold as the callout's "Rounded to ..." note, so the words and the modifier always agree.
            val snapped = abs(kg - result.recommendedWeightKg) > AutoFitConstants.LOADABLE_NOTE_THRESHOLD_KG
            result.copy(
                recommendedWeightKg = kg,
                percentChange = actualPercentChange(kg, baseKg),
                computedWeightKg = result.recommendedWeightKg,
                reason = if (snapped) result.reason.copy(modifiers = result.reason.modifiers + ReasonModifier.LOADABLE_SNAP) else result.reason
            )
        }
        if (reference == null) return finished
        // referenceKg lets the card say "from <reference weight>" instead of the last logged set's weight.
        val checked = if (beginner == null && rebased == null) greenNeverStalls(finished, base, readiness, repMin, rangeTop, stepKg) else finished
        // Only when it differs from the last set, so results that match the old behaviour stay byte-identical.
        return if (reference.weightKg != log.lastWeightKg) checked.copy(referenceKg = reference.weightKg) else checked
    }

    /** The weight and reps the rule worked from (reference set, re-based set, or a beginner's top sets). */
    private class HeldSet(val weightKg: Float, val reps: Int)

    /**
     * Long break (weighted path). Green/Yellow only: Red and deload already cut load by more, and the two are never stacked.
     * 14-27 days: hold [held] (no increase, no extra rep). 28+ days: take 10% off it, same reps. A re-based result is
     * already a hold, so at 14-27 days it is kept as is; at 28+ the 10% comes off the RE-BASED weight.
     */
    private fun applyLongBreak(
        result: OverloadRecommendation,
        held: HeldSet,
        readiness: ReadinessLevel,
        days: Int?,
        wasRebased: Boolean,
        step: Float
    ): OverloadRecommendation {
        if (days == null || readiness == ReadinessLevel.RED || days < AutoFitConstants.LAYOFF_HOLD_DAYS || held.weightKg <= 0f) return result
        if (days < AutoFitConstants.LAYOFF_REDUCE_DAYS) {
            if (wasRebased) return result
            return result.copy(
                actionType = OverloadActionType.MAINTAIN,
                recommendedWeightKg = held.weightKg,
                recommendedReps = held.reps,
                percentChange = 0f,
                rationale = longBreakHoldText(days),
                reason = PrescriptionReason(ReasonCode.LONG_BREAK_HOLD, days = days)
            )
        }
        // Never above the held weight, even when a large step rounds up.
        val reduced = minOf(
            Math.round(held.weightKg * (1f + AutoFitConstants.LAYOFF_REDUCTION_PERCENT / 100f) / step) * step,
            held.weightKg
        )
        return result.copy(
            actionType = OverloadActionType.REDUCE_LOAD,
            recommendedWeightKg = reduced,
            recommendedReps = held.reps,
            // The REAL change after rounding (40 -> 36.25 is -9.4%), like the barbell path, so the card never overstates it.
            percentChange = actualPercentChange(reduced, held.weightKg),
            // A re-based sentence stays (the card says why the weight is an estimate); the break sentence follows it.
            rationale = if (wasRebased) "${result.rationale} ${longBreakReduceText(days)}" else longBreakReduceText(days),
            // A re-based set keeps its facts, so the sentence can still say the weight is an estimate.
            reason = PrescriptionReason(
                ReasonCode.LONG_BREAK_REDUCE,
                percent = actualPercentChange(reduced, held.weightKg),
                days = days,
                repMin = result.reason.repMin, repMax = result.reason.repMax,
                rebasedFromKg = result.reason.rebasedFromKg, rebasedFromReps = result.reason.rebasedFromReps
            )
        )
    }

    /**
     * Green must never prescribe "no progress" while saying it increased load: on light weights the 1.25 kg rounding
     * can return the reference weight itself. Then one rep is added first, or, at the top of the rep range, the weight
     * goes up one step with reps back to [repMin]. Runs after rounding and any barbell snap; a result that already
     * moved up is left alone.
     */
    private fun greenNeverStalls(
        result: OverloadRecommendation,
        base: PerformanceLog,
        readiness: ReadinessLevel,
        repMin: Int,
        repMax: Int,
        step: Float
    ): OverloadRecommendation {
        if (readiness != ReadinessLevel.GREEN || result.basis != OverloadBasis.WEIGHT ||
            result.actionType != OverloadActionType.INCREASE_LOAD || result.recommendedWeightKg > base.lastWeightKg
        ) return result
        if (base.lastReps < repMax) {
            return result.copy(
                actionType = OverloadActionType.INCREASE_REPS,
                recommendedWeightKg = base.lastWeightKg,
                recommendedReps = base.lastReps + 1,
                percentChange = 0f,
                rationale = "Fully recovered. The next weight step is too big a jump, so add one rep first.",
                reason = PrescriptionReason(ReasonCode.GREEN_REP_STEP)
            )
        }
        val kg = base.lastWeightKg + step
        return result.copy(
            recommendedWeightKg = kg,
            recommendedReps = repMin,
            percentChange = actualPercentChange(kg, base.lastWeightKg),
            rationale = "Fully recovered and at the top of the rep range: one weight step up, reps back to $repMin.",
            reason = PrescriptionReason(ReasonCode.GREEN_WEIGHT_STEP, repMin = repMin)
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
                rationale = "Moderate fatigue: weight and reps held at the top of the range.",
                reason = PrescriptionReason(ReasonCode.YELLOW_HOLD_TOP_OF_RANGE, repMax = repMax)
            )
        } else result

    /**
     * Turns a last set whose reps are outside [repMin]..[repMax] into the equivalent set inside the range: its e1RM,
     * then the weight for the nearest in-range rep count at the target RIR. The set's own RIR is ignored on purpose:
     * treating an out-of-range set as hard gives the lower, safer estimate.
     */
    private fun rebaseIntoRange(log: PerformanceLog, repMin: Int, repMax: Int, targetRir: Float): PerformanceLog {
        // Long sets measure endurance, not strength, so the source reps are capped where the e1RM helper stops.
        val sourceReps = log.lastReps.coerceIn(1, AutoFitConstants.E1RM_MAX_REPS)
        val e1rm = estimatedOneRepMax(log.lastWeightKg, sourceReps) ?: return log
        val targetReps = log.lastReps.coerceIn(repMin, repMax)
        val rebasedKg = (e1rm / (1.0 + (targetReps + targetRir) / 30.0)).toFloat()
        return log.copy(lastWeightKg = rebasedKg, lastReps = targetReps, lastRirAchieved = targetRir)
    }

    /**
     * Readiness on top of a re-based set. Green and Yellow hold it: the weight is already an estimate, so adding
     * load or a rep on top would stack two guesses. Red and deload run the unchanged weighted rule from it.
     */
    private fun prescribeRebased(
        log: PerformanceLog,
        rebased: PerformanceLog,
        repMin: Int,
        repMax: Int,
        targetRir: Float,
        readiness: ReadinessLevel,
        step: Float,
        holdOnRed: Boolean
    ): OverloadRecommendation {
        val why = "Last time was ${kgText(log.lastWeightKg)} kg x ${log.lastReps}, outside the $repMin-$repMax rep range. " +
            "Weight re-estimated for ${rebased.lastReps} reps at RIR ${"%.1f".format(Locale.US, targetRir)}."
        val from = RebasedFrom(log.lastWeightKg, log.lastReps)
        // post-deload 2.5: the beginner Red hold (CLAUDE.md §4, 22 Nov) applies here too: hold the re-based set, never cut.
        if (readiness == ReadinessLevel.RED && holdOnRed) {
            return OverloadRecommendation(
                actionType = OverloadActionType.MAINTAIN,
                recommendedWeightKg = Math.round(rebased.lastWeightKg / step) * step,
                recommendedReps = rebased.lastReps,
                percentChange = 0f,
                rationale = "$why $BEGINNER_RED_HOLD_TEXT",
                rebasedFrom = from,
                reason = PrescriptionReason(
                    ReasonCode.BEGINNER_RED_HOLD, repMin = repMin, repMax = repMax,
                    rebasedFromKg = log.lastWeightKg, rebasedFromReps = log.lastReps
                )
            )
        }
        if (readiness == ReadinessLevel.RED) {
            val reduced = weighted(rebased, readiness, step)
            return reduced.copy(
                rationale = "$why ${reduced.rationale}",
                rebasedFrom = from,
                reason = reduced.reason.copy(rebasedFromKg = log.lastWeightKg, rebasedFromReps = log.lastReps, repMin = repMin, repMax = repMax)
            )
        }
        return OverloadRecommendation(
            actionType = OverloadActionType.MAINTAIN,
            recommendedWeightKg = Math.round(rebased.lastWeightKg / step) * step,
            recommendedReps = rebased.lastReps,
            percentChange = 0f,
            rationale = why,
            rebasedFrom = from,
            reason = PrescriptionReason(
                ReasonCode.REBASED, repMin = repMin, repMax = repMax,
                rebasedFromKg = log.lastWeightKg, rebasedFromReps = log.lastReps
            )
        )
    }

    /** 110.0 -> "110", 82.5 -> "82.5", 81.25 -> "81.25". */
    private fun kgText(kg: Float): String = "%.2f".format(Locale.US, kg).trimEnd('0').trimEnd('.')

    /** The best set = most reps (ties: more added kg). */
    private fun bestSetAddedKg(sets: List<PreviousSet>): Float =
        sets.maxWithOrNull(compareBy<PreviousSet> { it.reps }.thenBy { it.weightKg })?.weightKg ?: 0f
}

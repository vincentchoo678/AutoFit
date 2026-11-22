package com.autofit.domain.overload

import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.model.OverloadActionType
import com.autofit.domain.model.OverloadRecommendation
import com.autofit.domain.model.PrescriptionReason
import com.autofit.domain.model.ReasonCode
import com.autofit.domain.model.PerformanceLog
import com.autofit.domain.model.ProgressionTier
import com.autofit.domain.model.ReadinessLevel
import kotlin.math.roundToInt
import java.util.Locale

/**
 * Pure Kotlin use case that turns a readiness flag + last performance into a
 * concrete next-session prescription. This is the "Autoregulation Calculator"
 * from the spec — it never talks to the network; it only does math.
 *
 * Design notes:
 * - GREEN: percent increase is NOT flat. It scales between
 *   [OVERLOAD_PERCENT_MIN, OVERLOAD_PERCENT_MAX] based on experience level
 *   (beginners default higher) and RIR surplus (more reps left in the tank
 *   last session -> push closer to the top of the band).
 * - YELLOW: weight is held. If the user still met/exceeded target RIR,
 *   volume is nudged with +1 rep instead of load, per the "slight volume
 *   adjustment" clause in the spec. Otherwise, hold flat.
 * - RED: single flag -> flat reduction. Two or more CONSECUTIVE red flags
 *   -> full deload (load cut + volume cut), satisfying the spec's
 *   "trigger a deload routine" branch. Streak tracking is the caller's
 *   responsibility (persisted in Room), not this use case's.
 */
class CalculateProgressiveOverloadUseCase {

    operator fun invoke(
        log: PerformanceLog,
        readiness: ReadinessLevel,
        /** The real weight step of this exercise's equipment (see weightStepFor); the default keeps the old 1.25 rounding. */
        stepKg: Float = AutoFitConstants.DEFAULT_WEIGHT_INCREMENT_KG,
        /** Extra Green percent (calibration PUSH). Added BEFORE the OVERLOAD_PERCENT_MAX clamp, so the cap still holds. */
        greenBonusPercent: Float = 0f
    ): OverloadRecommendation = when (readiness) {
        ReadinessLevel.GREEN -> handleGreen(log, stepKg, greenBonusPercent)
        ReadinessLevel.YELLOW -> handleYellow(log)
        ReadinessLevel.RED -> handleRed(log, stepKg)
    }

    private fun handleGreen(log: PerformanceLog, stepKg: Float, greenBonusPercent: Float): OverloadRecommendation {
        // The tier (not the level) picks the rates, so migrated users keep exactly the old numbers.
        val basePercent = if (log.experienceLevel.progressionTier() == ProgressionTier.BEGINNER) {
            AutoFitConstants.BEGINNER_BASE_PERCENT
        } else {
            AutoFitConstants.INTERMEDIATE_BASE_PERCENT
        }

        val rirSurplus = (log.lastRirAchieved - log.targetRir)
            .coerceIn(0f, AutoFitConstants.RIR_SURPLUS_CAP)
        val bonus = rirSurplus * AutoFitConstants.RIR_SURPLUS_BONUS_PER_UNIT

        val percent = (basePercent + bonus + greenBonusPercent).coerceIn(
            AutoFitConstants.OVERLOAD_PERCENT_MIN,
            AutoFitConstants.OVERLOAD_PERCENT_MAX
        )

        val newWeight = roundToIncrement(log.lastWeightKg * (1f + percent / 100f), stepKg)

        return OverloadRecommendation(
            actionType = OverloadActionType.INCREASE_LOAD,
            recommendedWeightKg = newWeight,
            recommendedReps = log.lastReps,
            percentChange = percent,
            rationale = "Fully recovered. Load increased ${"%.1f".format(Locale.US, percent)}% " +
                "(${log.experienceLevel.progressionTier().name.lowercase()} baseline + RIR surplus bonus).",
            reason = PrescriptionReason(ReasonCode.GREEN_INCREASE, percent = percent, rirSurplus = rirSurplus)
        )
    }

    private fun handleYellow(log: PerformanceLog): OverloadRecommendation {
        return if (log.lastRirAchieved >= log.targetRir) {
            OverloadRecommendation(
                actionType = OverloadActionType.INCREASE_REPS,
                recommendedWeightKg = log.lastWeightKg,
                recommendedReps = log.lastReps + 1,
                percentChange = 0f,
                rationale = "Moderate fatigue, but target RIR was still met. Weight held, " +
                    "volume nudged with +1 rep instead of increasing load.",
                reason = PrescriptionReason(ReasonCode.YELLOW_ADD_REP)
            )
        } else {
            OverloadRecommendation(
                actionType = OverloadActionType.MAINTAIN,
                recommendedWeightKg = log.lastWeightKg,
                recommendedReps = log.lastReps,
                percentChange = 0f,
                rationale = "Moderate fatigue and target RIR was missed. Weight and reps held flat.",
                reason = PrescriptionReason(ReasonCode.YELLOW_HOLD)
            )
        }
    }

    private fun handleRed(log: PerformanceLog, stepKg: Float): OverloadRecommendation {
        val isDeload = log.consecutiveRedFlags >= AutoFitConstants.CONSECUTIVE_RED_FLAGS_FOR_DELOAD

        val percent = if (isDeload) {
            AutoFitConstants.DELOAD_REDUCTION_PERCENT
        } else {
            AutoFitConstants.SINGLE_RED_REDUCTION_PERCENT
        }

        // A cut never lands above the previous weight, even when a large step rounds up.
        val newWeight = minOf(roundToIncrement(log.lastWeightKg * (1f + percent / 100f), stepKg), log.lastWeightKg)
        val newReps = if (isDeload) {
            (log.lastReps * AutoFitConstants.DELOAD_VOLUME_MULTIPLIER).roundToInt()
        } else {
            log.lastReps
        }

        return OverloadRecommendation(
            actionType = if (isDeload) OverloadActionType.DELOAD else OverloadActionType.REDUCE_LOAD,
            recommendedWeightKg = newWeight,
            recommendedReps = newReps,
            percentChange = percent,
            rationale = if (isDeload) {
                "Fatigued for ${log.consecutiveRedFlags} consecutive sessions. Full deload " +
                    "triggered: load ${"%.0f".format(Locale.US, percent)}%, volume reduced to " +
                    "${(AutoFitConstants.DELOAD_VOLUME_MULTIPLIER * 100).roundToInt()}% of prior reps."
            } else {
                "Fatigued this session. Load reduced ${"%.0f".format(Locale.US, percent)}% to aid recovery."
            },
            reason = if (isDeload) {
                PrescriptionReason(ReasonCode.DELOAD, percent = percent, redStreak = log.consecutiveRedFlags)
            } else {
                PrescriptionReason(ReasonCode.RED_REDUCE, percent = percent)
            }
        )
    }

    private fun roundToIncrement(
        weightKg: Float,
        increment: Float = AutoFitConstants.DEFAULT_WEIGHT_INCREMENT_KG
    ): Float {
        return (Math.round(weightKg / increment) * increment)
    }
}

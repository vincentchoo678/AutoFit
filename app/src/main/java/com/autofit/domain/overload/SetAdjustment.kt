package com.autofit.domain.overload

import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.model.ReadinessLevel
import kotlin.math.ceil
import kotlin.math.floor

enum class AdjustDirection { DOWN, UP }

/** A suggested weight for the NOT-done sets of one exercise. Reps and RIR are never part of it. */
data class SetAdjustment(val direction: AdjustDirection, val newKg: Float, val reason: String)

private const val EPS = 1e-4

/**
 * In-session autoregulation: the set just logged is the most direct readiness signal there is, so it can suggest a
 * different weight for the remaining sets. Local maths only; the user still has to accept it.
 *
 * - DOWN: reps below [repMin], or a typed RIR more than [AutoFitConstants.SET_ADJUST_HARD_RIR_GAP] below [targetRir]
 *   (the gap that makes readiness Red). Logged x 0.95 rounded DOWN, at least one step below.
 * - UP: only on a Green, non-deload day, with a typed RIR at least [AutoFitConstants.SET_ADJUST_EASY_RIR_GAP] above
 *   target and reps in range. Logged x 1.025 rounded UP, at least one step above.
 * - DOWN wins when both could apply. Null for the last set, no load, or after [AutoFitConstants.SET_ADJUST_MAX_STEPS].
 * Barbell ([loadable] non-null) snaps to weights the plates can make.
 */
fun suggestSetAdjustment(
    loggedKg: Float,
    loggedReps: Int,
    loggedRir: Float?,
    targetRir: Float,
    repMin: Int,
    @Suppress("UNUSED_PARAMETER") repMax: Int,
    readiness: ReadinessLevel,
    isDeload: Boolean,
    remainingSets: Int,
    stepsAlreadyApplied: Int,
    loadable: LoadableSettings?,
    /** Real weight step of the exercise's equipment (weightStepFor); only used when [loadable] is null. */
    stepKg: Float = AutoFitConstants.DEFAULT_WEIGHT_INCREMENT_KG,
    @Suppress("UNUSED_PARAMETER") prescribedReps: Int? = null
): SetAdjustment? {
    if (remainingSets <= 0 || loggedKg <= 0f || stepsAlreadyApplied >= AutoFitConstants.SET_ADJUST_MAX_STEPS) return null
    val step = stepKg.toDouble()
    val logged = loggedKg.toDouble()

    val harder = loggedReps < repMin ||
        (loggedRir != null && loggedRir < targetRir - AutoFitConstants.SET_ADJUST_HARD_RIR_GAP - EPS.toFloat())
    if (harder) {
        val target = logged * (1.0 + AutoFitConstants.SET_ADJUST_DOWN_PERCENT / 100.0)
        val newKg = if (loadable == null) {
            // Rounded down to the step, and always at least one step below what was logged.
            minOf(floor(target / step + EPS) * step, logged - step)
        } else {
            loadableWeights(loadable.barKg, loadable.platesKg, logged)
                .filter { it <= target + EPS && it < logged - EPS }
                .lastOrNull() ?: return null
        }
        if (newKg <= EPS) return null
        return SetAdjustment(AdjustDirection.DOWN, newKg.toFloat(), "That set was harder than planned.")
    }

    val easier = readiness == ReadinessLevel.GREEN && !isDeload && loggedRir != null && loggedReps >= repMin &&
        loggedRir >= targetRir + AutoFitConstants.SET_ADJUST_EASY_RIR_GAP - EPS.toFloat()
    if (!easier) return null
    val target = logged * (1.0 + AutoFitConstants.SET_ADJUST_UP_PERCENT / 100.0)
    val newKg = if (loadable == null) {
        maxOf(ceil(target / step - EPS) * step, logged + step)
    } else {
        val upper = maxOf(target, logged) + 2 * (loadable.platesKg.maxOrNull() ?: 0.0) + 10.0
        loadableWeights(loadable.barKg, loadable.platesKg, upper)
            .firstOrNull { it >= target - EPS && it > logged + EPS } ?: return null
    }
    return SetAdjustment(AdjustDirection.UP, newKg.toFloat(), "That set was easier than planned.")
}

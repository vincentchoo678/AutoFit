package com.autofit.domain.workout

import com.autofit.domain.common.AutoFitConstants
import kotlin.math.floor

// Automatic warm-up sets. Pure local maths. WARM-UP SETS NEVER COUNT: they are session-only rows that are never
// saved as performances, so they cannot feed progression, volume, PRs, readiness, history or the AI.

/** One warm-up set: a weight and a rep target. [isEmptyBar] = the "Empty bar x 10" step. */
data class WarmupStep(val weightKg: Double, val reps: Int, val isEmptyBar: Boolean = false)

/** What [planWarmups] needs to know about one exercise of the session (in session order). */
data class WarmupCandidate(
    val muscleGroup: String,
    val isCompound: Boolean,
    /** Loaded with an external weight (not a bodyweight/rep-based exercise). */
    val isWeighted: Boolean,
    val isBarbell: Boolean,
    /** The prescribed or typed working weight; null for a first-time exercise with no weight yet. */
    val workingKg: Double?
)

/** Rounds DOWN to a multiple of [stepKg]; the epsilon stops 0.6 * 80 = 47.99999 from losing a whole step. */
fun roundDownToStep(valueKg: Double, stepKg: Double): Double = floor(valueKg / stepKg + 1e-9) * stepKg

/**
 * Warm-ups for every exercise, same order as [candidates] (an empty list = none). An exercise gets warm-ups only if
 * the setting is on, it is compound AND weighted, its working weight is at least WARMUP_MIN_WORKING_KG, and it is
 * the FIRST compound exercise for its muscle group in the session (later lifts for that muscle are already warm).
 */
fun planWarmups(
    candidates: List<WarmupCandidate>,
    autoWarmups: Boolean,
    barKg: Double,
    platesKg: List<Double> = AutoFitConstants.DEFAULT_PLATES_KG,
    stepKg: Double = AutoFitConstants.DEFAULT_WEIGHT_INCREMENT_KG.toDouble()
): List<List<WarmupStep>> {
    val warmedGroups = mutableSetOf<String>()
    return candidates.map { c ->
        // Any compound lift warms its muscle group, whether or not it earns warm-up rows itself.
        val firstCompoundForGroup = c.isCompound && warmedGroups.add(c.muscleGroup.lowercase())
        val working = c.workingKg
        if (!autoWarmups || !firstCompoundForGroup || !c.isWeighted || working == null ||
            working < AutoFitConstants.WARMUP_MIN_WORKING_KG
        ) {
            emptyList()
        } else {
            warmupSteps(working, c.isBarbell, barKg, platesKg, stepKg)
        }
    }
}

private fun warmupSteps(workingKg: Double, isBarbell: Boolean, barKg: Double, platesKg: List<Double>, stepKg: Double): List<WarmupStep> {
    val raw = AutoFitConstants.WARMUP_STEPS.map { (fraction, reps) ->
        val target = fraction * workingKg
        val weight = if (isBarbell) {
            // Barbell steps must be loadable with the user's plates: take the closest lighter loadable weight.
            // A target below the bar stays as is so it collapses into the empty-bar step below.
            val plates = platesPerSide(target, barKg, platesKg)
            if (plates.lighterThanBar) target else plates.loaded
        } else {
            roundDownToStep(target, stepKg)
        }
        WarmupStep(weight, reps)
    }
    val shaped = if (isBarbell) {
        // Steps lighter than the bar collapse into ONE "Empty bar x 10" step.
        var emptyBarAdded = false
        buildList {
            raw.forEach { step ->
                if (step.weightKg < barKg) {
                    if (!emptyBarAdded) {
                        add(WarmupStep(barKg, AutoFitConstants.WARMUP_EMPTY_BAR_REPS, isEmptyBar = true))
                        emptyBarAdded = true
                    }
                } else {
                    add(step)
                }
            }
        }
    } else {
        // Dumbbells, machines, cables...: a step below the minimum is not worth a set.
        raw.filter { it.weightKg >= AutoFitConstants.WARMUP_MIN_STEP_KG }
    }
    // Drop steps that repeat the previous weight or reach the working weight; light to heavy by construction.
    val result = mutableListOf<WarmupStep>()
    shaped.forEach { step ->
        if (step.weightKg < workingKg && step.weightKg != result.lastOrNull()?.weightKg) result += step
    }
    return result
}

/**
 * Warm-ups are recomputed when the working weight changes, but ONLY while no working set of that exercise is
 * ticked; once the lift has started its warm-ups are left alone.
 */
fun <T> recomputeWarmups(current: T, fresh: T, anyWorkingSetTicked: Boolean): T =
    if (anyWorkingSetTicked) current else fresh

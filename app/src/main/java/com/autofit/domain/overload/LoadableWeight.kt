package com.autofit.domain.overload

import com.autofit.domain.model.OverloadActionType
import com.autofit.domain.workout.platesPerSide
import kotlin.math.abs
import kotlin.math.roundToLong

/** Bar and plates the prescription must be loadable with (from AppSettings). */
data class LoadableSettings(val barKg: Double, val platesKg: List<Double>)

private const val EPS = 1e-4

/**
 * Every weight the user can put on the bar (bar + 2 x any sum of plates, plates may repeat) from the bar up to
 * [maxKg], ascending. Sums are generated, then kept only if [platesPerSide] also reports them exact, so a weight
 * offered here is one the Plates sheet will show as "exact".
 */
fun loadableWeights(barKg: Double, platesKg: List<Double>, maxKg: Double): List<Double> {
    val plates = platesKg.filter { it > 0 }.distinct()
    val maxPerSide = ((maxKg - barKg) / 2.0).coerceAtLeast(0.0)
    val perSideSums = sortedSetOf(0L) // thousandths of a kg, so float drift cannot duplicate a sum
    val queue = ArrayDeque(listOf(0L))
    while (queue.isNotEmpty()) {
        val sum = queue.removeFirst()
        for (p in plates) {
            val next = sum + (p * 1000).roundToLong()
            if (next <= maxPerSide * 1000 + 0.5 && perSideSums.add(next)) queue.addLast(next)
        }
    }
    return perSideSums
        .map { barKg + 2 * it / 1000.0 }
        .filter { platesPerSide(it, barKg, platesKg).exact }
}

/**
 * Makes a barbell prescription physically loadable. WHY: working weights round to 1.25 kg, which plates often cannot
 * make (63.75 kg = 21.875 kg a side). The overload maths in CalculateProgressiveOverloadUseCase is unchanged and
 * runs FIRST; this only snaps its answer to a loadable weight, keeping the direction of the decision:
 *  - INCREASE_LOAD: nearest loadable; if that is not above [lastKg], the next loadable above it (never stalls).
 *  - MAINTAIN / INCREASE_REPS: [lastKg] if loadable, else the largest loadable below it (never rounds up).
 *  - REDUCE_LOAD / DELOAD: nearest loadable; if that is not below [lastKg], the next loadable below it.
 * Never below the bar. Ties go to the lighter weight.
 */
fun toLoadableBarbellWeight(
    action: OverloadActionType,
    /** The UNROUNDED target: last weight x (1 + the algorithm's percent change). */
    recommendedKg: Float,
    lastKg: Float,
    settings: LoadableSettings
): Float {
    val bar = settings.barKg
    val upper = maxOf(recommendedKg.toDouble(), lastKg.toDouble(), bar) + 2 * (settings.platesKg.maxOrNull() ?: 0.0) + 10.0
    val loadable = loadableWeights(bar, settings.platesKg, upper)
    if (loadable.isEmpty()) return recommendedKg

    fun nearest(x: Double) = loadable.minWith(compareBy<Double>({ abs(it - x) }, { it }))
    val last = lastKg.toDouble()
    val chosen = when (action) {
        OverloadActionType.INCREASE_LOAD -> {
            val n = nearest(recommendedKg.toDouble())
            if (n > last + EPS) n else loadable.firstOrNull { it > last + EPS } ?: n
        }
        OverloadActionType.MAINTAIN, OverloadActionType.INCREASE_REPS ->
            // A hold must never be heavier than the last weight, so snap DOWN (88.75 -> 85, not 90).
            loadable.firstOrNull { abs(it - last) < EPS }
                ?: loadable.lastOrNull { it < last } ?: nearest(last)
        OverloadActionType.REDUCE_LOAD, OverloadActionType.DELOAD -> {
            val n = nearest(recommendedKg.toDouble())
            if (n < last - EPS) n else loadable.lastOrNull { it < last - EPS } ?: n
        }
    }
    return maxOf(chosen, bar).toFloat()
}

/** Actual change after loadable rounding: (loadable - last) / last * 100, to one decimal. 0 when there is no last weight. */
fun actualPercentChange(loadableKg: Float, lastKg: Float): Float =
    if (lastKg <= 0f) {
        0f
    } else {
        // Half away from zero so -18.75 shows as -18.8 (Math.round would give -18.7).
        val tenths = (loadableKg - lastKg) / lastKg * 1000f
        kotlin.math.sign(tenths) * kotlin.math.floor(kotlin.math.abs(tenths) + 0.5f) / 10f
    }

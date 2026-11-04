package com.autofit.domain.workout

import kotlin.math.abs

/**
 * Plates for ONE side of the bar. [exact] = [loaded] equals the target. If it is not exact, [loaded] is the closest
 * lighter load and [nextUp] is the next heavier one. [lighterThanBar] = the target is below the bar itself.
 */
data class PlateResult(
    val exact: Boolean,
    val perSide: List<Double>,
    val loaded: Double,
    val nextUp: PlateResult?,
    val lighterThanBar: Boolean = false
)

private const val EPS = 1e-6

/**
 * Greedy pass over the plates, heaviest first, taking each plate as many times as it fits (plates come in pairs, so
 * the same denomination can repeat). Greedy is exact for the standard denominations (each plate is a multiple of
 * the next smaller one, or close enough that a gap is smaller than the smallest plate), which is why the closest
 * lighter load it reaches is also the best one. [nextUp] adds one smallest plate to each side.
 */
fun platesPerSide(targetKg: Double, barKg: Double, plates: List<Double>): PlateResult {
    val sorted = plates.filter { it > 0 }.sortedDescending()
    if (targetKg < barKg - EPS) {
        return PlateResult(exact = false, perSide = emptyList(), loaded = barKg, nextUp = null, lighterThanBar = true)
    }
    val greedy = greedyOneSide(((targetKg - barKg) / 2.0), sorted)
    val loaded = barKg + 2 * greedy.sum()
    val exact = abs(loaded - targetKg) < EPS
    val smallest = sorted.minOrNull()
    val next = if (!exact && smallest != null) {
        val up = loaded + 2 * smallest
        PlateResult(exact = true, perSide = greedyOneSide((up - barKg) / 2.0, sorted), loaded = up, nextUp = null)
    } else {
        null
    }
    return PlateResult(exact, greedy, loaded, next)
}

private fun greedyOneSide(perSideKg: Double, sortedDesc: List<Double>): List<Double> {
    var remaining = perSideKg
    val taken = mutableListOf<Double>()
    for (plate in sortedDesc) {
        while (remaining + EPS >= plate) {
            taken += plate
            remaining -= plate
        }
    }
    return taken
}

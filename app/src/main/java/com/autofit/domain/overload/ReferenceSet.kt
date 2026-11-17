package com.autofit.domain.overload

import com.autofit.domain.model.PreviousSet

/**
 * The one set that represents last session for progression (progression-fix spec, rule A). The last logged set is a
 * poor proxy: a lighter back-off set or a fatigue drop would drive the next prescription.
 *
 * 1. Candidates: weight > 0 and reps >= 1 (none -> null, the caller keeps the last-set behaviour).
 * 2. If any candidate is inside [repMin]..[repMax], only those count (a heavy single must not beat in-range work).
 * 3. Top weight = the heaviest kept set; top sets = kept sets at that weight.
 * 4. Reps = the LOWER median of the top sets' reps (sorted ascending, index (n - 1) / 2).
 * 5. RIR = the LOWEST known RIR of the top sets (null if none: unknown means "on target").
 *
 * The result is a synthetic set (setNumber 0), not a row from the database.
 */
fun referenceSet(previousSets: List<PreviousSet>, repMin: Int, repMax: Int): PreviousSet? {
    val candidates = previousSets.filter { it.weightKg > 0f && it.reps >= 1 }
    if (candidates.isEmpty()) return null
    val inRange = candidates.filter { it.reps in repMin..repMax.coerceAtLeast(repMin) }
    val kept = inRange.ifEmpty { candidates }
    val topKg = kept.maxOf { it.weightKg }
    val top = kept.filter { it.weightKg == topKg }
    val reps = top.map { it.reps }.sorted()[(top.size - 1) / 2]
    val rir = top.mapNotNull { it.rirAchieved }.minOrNull()
    return PreviousSet(setNumber = 0, weightKg = topKg, reps = reps, rirAchieved = rir)
}

package com.autofit.domain.overload

import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.history.bestSet
import com.autofit.domain.history.setScore
import com.autofit.domain.history.weightForReps
import com.autofit.domain.history.CompletedWorkout
import com.autofit.domain.model.MasterExercise
import java.time.Instant
import java.time.temporal.ChronoUnit
import kotlin.math.floor

// A suggested first weight for an exercise with no history of its own. Local maths only: the AI never gives a weight.

/** A similar lift the user trained recently, with its best e1RM. */
data class RelatedLift(val name: String, val bestE1rm: Double)

data class StartingSuggestion(val weightKg: Float, val reps: Int, val basedOn: String)

private fun MasterExercise.isBodyweightLift() = equipmentType.equals("Bodyweight", ignoreCase = true)

/**
 * Lifts related to [target]: same primary muscle group, same equipment CLASS (from requiredEquipment, not the label) and
 * same compound flag, each with its best e1RM from workouts finished in the last
 * [AutoFitConstants.STARTING_LOOKBACK_DAYS] days. Imported sessions count. Cardio and bodyweight lifts never do.
 */
fun relatedLifts(
    target: MasterExercise,
    library: List<MasterExercise>,
    workouts: List<CompletedWorkout>,
    now: Instant
): List<RelatedLift> {
    val cutoff = now.minus(AutoFitConstants.STARTING_LOOKBACK_DAYS.toLong(), ChronoUnit.DAYS)
    val targetClass = equipmentClassOf(target)
    val candidates = library
        .filter { it.id != target.id && !it.isCardio && !it.isBodyweightLift() }
        .filter {
            it.primaryMuscleGroup.equals(target.primaryMuscleGroup, ignoreCase = true) &&
                it.isCompound == target.isCompound && equipmentClassOf(it) == targetClass
        }
        .associateBy { it.id }
    val best = mutableMapOf<Long, Double>()
    for (workout in workouts.filter { it.finishedAt.isAfter(cutoff) }) {
        for (ex in workout.exercises) {
            if (ex.exerciseId !in candidates) continue
            val score = bestSet(ex)?.let { setScore(ex, it) } ?: continue
            if (score > (best[ex.exerciseId] ?: 0.0)) best[ex.exerciseId] = score
        }
    }
    return best.map { (id, e1rm) -> RelatedLift(candidates.getValue(id).name, e1rm) }
}

/**
 * Base = the LOWEST related e1RM (conservative) x [AutoFitConstants.STARTING_ESTIMATE_FACTOR]. The weight is the one that
 * gives that base at repMin + targetRir reps (the inverse of the e1RM formula), rounded DOWN: to [step], or, for a barbell
 * ([loadable] non-null), to the largest weight the user's plates can make, never below the bar. Below one step or below
 * the bar there is no suggestion. Reps = [repMin]. Never for bodyweight or cardio.
 */
fun suggestStartingWeight(
    target: MasterExercise,
    related: List<RelatedLift>,
    repMin: Int,
    targetRir: Float,
    step: Float,
    loadable: LoadableSettings? = null
): StartingSuggestion? {
    if (target.isCardio || target.isBodyweightLift()) return null
    val lowest = related.minByOrNull { it.bestE1rm } ?: return null
    val raw = weightForReps(lowest.bestE1rm * AutoFitConstants.STARTING_ESTIMATE_FACTOR, repMin + targetRir.toDouble())
    val weight = if (loadable != null) {
        loadableWeights(loadable.barKg, loadable.platesKg, raw).lastOrNull { it <= raw + EPS } ?: return null
    } else {
        if (step <= 0f) return null
        val rounded = floor(raw / step + EPS) * step
        if (rounded < step - EPS) return null
        rounded
    }
    return StartingSuggestion(weight.toFloat(), repMin, lowest.name)
}

private const val EPS = 1e-6

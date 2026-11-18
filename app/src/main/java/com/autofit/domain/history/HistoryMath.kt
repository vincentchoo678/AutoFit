package com.autofit.domain.history

import com.autofit.domain.common.AutoFitConstants
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

// Pure helpers for History, personal records and the week charts. Local maths only.

/**
 * Epley estimated one-rep max: weight * (1 + reps / 30). One rep is the weight itself. Above
 * [AutoFitConstants.E1RM_MAX_REPS] reps the formula over-estimates badly (long sets measure endurance,
 * not strength), so it returns null instead of a misleading number.
 */
fun estimatedOneRepMax(weightKg: Float, reps: Int): Double? = when {
    reps < 1 -> null
    reps == 1 -> weightKg.toDouble()
    reps > AutoFitConstants.E1RM_MAX_REPS -> null
    else -> weightKg * (1.0 + reps / 30.0)
}

/**
 * The inverse of [estimatedOneRepMax] (same Epley formula): the weight that gives [oneRepMax] at [reps]. [reps] is a
 * Double because the starting-weight estimate uses reps + target RIR (for example 8 + 1.5). One rep or less is the
 * e1RM itself. Kept next to the forward formula so a suggestion and an e1RM can never disagree.
 */
fun weightForReps(oneRepMax: Double, reps: Double): Double =
    if (reps <= 1.0) oneRepMax else oneRepMax / (1.0 + reps / 30.0)

/**
 * The single place a set is turned into a comparable number:
 *  - weighted exercise: e1RM;
 *  - bodyweight with 0 added kg: reps;
 *  - bodyweight with added kg: e1RM of the added load (so +kg sets compare among themselves).
 * Null when the set cannot be scored (a weighted set above the e1RM rep limit).
 */
fun setScore(exercise: CompletedExercise, set: LoggedSet): Double? =
    // Cardio is time, not strength: it never scores, so it can never be a PR, an e1RM or an "improver".
    if (exercise.isCardio) null
    else if (exercise.isBodyweight && set.weightKg == 0f) set.reps.toDouble() else estimatedOneRepMax(set.weightKg, set.reps)

/** The highest-scoring set; ties go to the EARLIER set (later set number loses). Unscorable sets rank last. */
fun bestSet(exercise: CompletedExercise): LoggedSet? =
    if (exercise.isCardio) null else exercise.sets.sortedBy { it.setNumber }.let { sets ->
        var best: LoggedSet? = null
        var bestScore = Double.NEGATIVE_INFINITY
        for (set in sets) {
            val score = setScore(exercise, set) ?: Double.NEGATIVE_INFINITY
            if (best == null || score > bestScore) {
                best = set
                bestScore = score
            }
        }
        // Everything unscorable (long weighted sets): fall back to the heaviest, then most reps.
        if (best != null && bestScore == Double.NEGATIVE_INFINITY) {
            sets.maxWithOrNull(compareBy<LoggedSet> { it.weightKg }.thenBy { it.reps }) ?: best
        } else {
            best
        }
    }

/**
 * Personal records. For each exercise, sessions are walked in time order; the session's best set is a PR when
 * its score beats the best score of ALL EARLIER sessions of that exercise. The first session never counts
 * (it has nothing to beat), and at most one set per exercise per workout can be the PR.
 */
fun detectPersonalRecords(workoutsOldestFirst: List<CompletedWorkout>): Set<PrKey> {
    val bestSoFar = mutableMapOf<Long, Double>() // exerciseId -> best score of earlier sessions
    val prs = mutableSetOf<PrKey>()
    for (workout in workoutsOldestFirst) {
        for (exercise in workout.exercises) {
            val best = bestSet(exercise) ?: continue
            val score = setScore(exercise, best) ?: continue
            val previous = bestSoFar[exercise.exerciseId]
            if (previous != null && score > previous) {
                prs += PrKey(workout.id, exercise.exerciseId, best.setNumber)
            }
            if (previous == null || score > previous) bestSoFar[exercise.exerciseId] = score
        }
    }
    return prs
}

/** Start of the week containing [date] ([AutoFitConstants.WEEK_START]). */
fun weekStart(date: LocalDate): LocalDate = date.with(TemporalAdjusters.previousOrSame(AutoFitConstants.WEEK_START))

data class WeekCount(val weekStart: LocalDate, val count: Int)

/** Workouts per week for the last [weeks] weeks including the current one: oldest first, zero-filled. */
fun workoutsPerWeek(dates: List<LocalDate>, today: LocalDate, weeks: Int): List<WeekCount> {
    val thisWeek = weekStart(today)
    val counts = dates.groupingBy { weekStart(it) }.eachCount()
    return (weeks - 1 downTo 0).map { back ->
        val start = thisWeek.minusWeeks(back.toLong())
        WeekCount(start, counts[start] ?: 0)
    }
}

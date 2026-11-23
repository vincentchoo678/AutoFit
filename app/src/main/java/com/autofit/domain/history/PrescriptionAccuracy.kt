package com.autofit.domain.history

import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.model.RirSource

// Prescription accuracy: did the logged set match what the app prescribed? Pure Kotlin, local only (never in an AI payload).

enum class SetOutcome { HIT, EASY, MISS }

/**
 * Scores one working set against its prescription. Null when nothing was prescribed (first-time exercise, imported set,
 * cardio, set added by the user): such a set is never scored.
 * - MISS: weight below prescribed, OR reps below prescribed, OR RIR known and strictly below target - gap.
 * - EASY: not a miss, RIR known and at least target + gap.
 * - HIT: everything else (an unknown RIR can never make a set EASY or MISS).
 * A null [prescribedKg] (bodyweight reps) skips the weight check.
 */
fun setOutcome(
    prescribedKg: Float?,
    prescribedReps: Int?,
    targetRir: Float?,
    loggedKg: Float,
    loggedReps: Int,
    loggedRir: Float?
): SetOutcome? {
    if (prescribedKg == null && prescribedReps == null) return null
    val lighter = prescribedKg != null && loggedKg < prescribedKg
    val fewerReps = prescribedReps != null && loggedReps < prescribedReps
    val tooHard = targetRir != null && loggedRir != null && loggedRir < targetRir - AutoFitConstants.ACCURACY_MISS_RIR_GAP
    if (lighter || fewerReps || tooHard) return SetOutcome.MISS
    val tooEasy = targetRir != null && loggedRir != null && loggedRir >= targetRir + AutoFitConstants.ACCURACY_EASY_RIR_GAP
    return if (tooEasy) SetOutcome.EASY else SetOutcome.HIT
}

/**
 * Scores a stored set; null when it carries no prescription. A PLANNED set (untouched tick) is not scored either: its RIR is
 * the target, assumed, so it is no evidence of how well the prescription fitted. Calibration reads the DAO rows through
 * [setOutcome] directly and still scores them (prescription inputs unchanged, done-as-planned follow-up).
 */
fun LoggedSet.outcome(): SetOutcome? =
    if (durationSec != null || rirSource == RirSource.PLANNED) null
    else setOutcome(prescribedWeightKg, prescribedReps, targetRir, weightKg, reps, rir)

data class AccuracySummary(val scored: Int, val hit: Int, val easy: Int, val miss: Int) {
    val hitPercent: Int get() = percent(hit)
    val easyPercent: Int get() = percent(easy)
    val missPercent: Int get() = percent(miss)

    /** The card is hidden below [AutoFitConstants.ACCURACY_MIN_SETS] scored sets. */
    val isEnough: Boolean get() = scored >= AutoFitConstants.ACCURACY_MIN_SETS

    private fun percent(n: Int): Int = if (scored == 0) 0 else Math.round(n * 100f / scored)

    /** "Prescription accuracy (30 days): 82% on target, 11% too easy, 7% too hard". */
    fun cardText(days: Int = AutoFitConstants.ACCURACY_WINDOW_DAYS): String =
        "Prescription accuracy ($days days): $hitPercent% on target, $easyPercent% too easy, $missPercent% too hard"
}

/** Counts outcomes (nulls are not scored). */
fun accuracySummary(outcomes: List<SetOutcome?>): AccuracySummary {
    val scored = outcomes.filterNotNull()
    return AccuracySummary(
        scored = scored.size,
        hit = scored.count { it == SetOutcome.HIT },
        easy = scored.count { it == SetOutcome.EASY },
        miss = scored.count { it == SetOutcome.MISS }
    )
}

/**
 * Accuracy over workouts finished within the last [days] days of [nowMillis]. Imported workouts have no prescriptions,
 * so they score nothing. [exerciseId] limits it to one exercise (the progress screen line).
 */
fun accuracySummary(
    workouts: List<CompletedWorkout>,
    nowMillis: Long,
    days: Int = AutoFitConstants.ACCURACY_WINDOW_DAYS,
    exerciseId: Long? = null
): AccuracySummary {
    val since = nowMillis - days * 86_400_000L
    return accuracySummary(
        workouts.filter { it.finishedAt.toEpochMilli() >= since }
            .flatMap { it.exercises }
            .filter { !it.isCardio && (exerciseId == null || it.exerciseId == exerciseId) }
            .flatMap { ex -> ex.sets.map { it.outcome() } }
    )
}

/** Per-exercise accuracy for the progress screen (sessions of ONE exercise), same window and scoring. */
fun accuracySummaryForSessions(
    sessions: List<ExerciseSession>,
    nowMillis: Long,
    days: Int = AutoFitConstants.ACCURACY_WINDOW_DAYS
): AccuracySummary {
    val since = nowMillis - days * 86_400_000L
    return accuracySummary(
        sessions.filter { it.finishedAt.toEpochMilli() >= since && !it.exercise.isCardio }
            .flatMap { s -> s.exercise.sets.map { it.outcome() } }
    )
}

/**
 * Debug CSV for the report's evaluation chapter: one row per scored set. Exercise ids only (never a name, so custom
 * exercise names cannot leak). [prescribed] and [logged] read "kg x reps"; a rep-only prescription reads "x reps".
 */
fun prescriptionAccuracyCsv(workouts: List<CompletedWorkout>, zone: java.time.ZoneId): String {
    fun kgReps(kg: Float?, reps: Int?): String = (kg?.let { "$it" } ?: "") + " x " + (reps?.toString() ?: "")
    val sb = StringBuilder("date,exercise_id,prescribed,logged,outcome\n")
    workouts.sortedBy { it.finishedAt }.forEach { w ->
        val date = w.finishedAt.atZone(zone).toLocalDate()
        w.exercises.filter { !it.isCardio }.forEach { ex ->
            ex.sets.forEach { s ->
                val outcome = s.outcome() ?: return@forEach
                sb.append(date).append(',').append(ex.exerciseId).append(',')
                    .append(kgReps(s.prescribedWeightKg, s.prescribedReps).trim()).append(',')
                    .append(kgReps(s.weightKg, s.reps).trim()).append(',').append(outcome.name).append('\n')
            }
        }
    }
    return sb.toString()
}

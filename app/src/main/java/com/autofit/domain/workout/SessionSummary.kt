package com.autofit.domain.workout

import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.model.CardioResult
import com.autofit.domain.model.ReadinessLevel
import com.autofit.domain.model.RirSource
import com.autofit.domain.model.EffortTap
import com.autofit.domain.model.effortFromRir
import com.autofit.domain.model.mostlyEffort
import kotlin.math.roundToInt

data class SessionSet(
    val exerciseName: String,
    val setNumber: Int,
    val weightKg: Float,
    val reps: Int,
    /** Null for a cardio row, a beginner set with no effort tap, or an imported set without RPE: no effort signal. */
    val rirAchieved: Float?,
    /** Null for sets logged before target RIR was stored. */
    val targetRir: Float?,
    /** Set for a cardio row. Cardio is excluded from volume, set counts, best set and every RIR figure. */
    val cardio: CardioResult? = null,
    val rirSource: RirSource? = null
)

data class BestSet(val weightKg: Float, val reps: Int)

data class ExerciseSessionSummary(
    val exerciseName: String,
    val setCount: Int,
    /** Highest weight; ties broken by most reps. */
    val bestSet: BestSet,
    val volumeKg: Float,
    /** Set for a cardio exercise: shown as "20 min, easy" instead of a best set. */
    val cardio: CardioResult? = null
)

/** Only computed from sets that HAVE a target RIR. */
data class SessionEffort(
    val avgTargetRir: Float,
    val avgAchievedRir: Float,
    /** avgAchievedRir - avgTargetRir. Negative = harder than planned. */
    val delta: Float,
    val level: ReadinessLevel
)

data class WorkoutSessionSummary(
    val workoutId: Long,
    val routineDayName: String,
    val completedAtMillis: Long,
    val durationSeconds: Long,
    val totalSets: Int,
    val totalVolumeKg: Float,
    /** Exercises in the order they were first logged. */
    val exercises: List<ExerciseSessionSummary>,
    /** Null when no set in this session had a target RIR recorded. */
    val effort: SessionEffort?,
    /** Strength exercises the user rated with the beginner Easy / Good / Hard tap, out of [strengthExercises]. */
    val ratedExercises: Int = 0,
    val strengthExercises: Int = 0,
    /** The most common tap this session; null when nothing was rated. */
    val mostlyEffort: EffortTap? = null
)

/** Same thresholds as the readiness RIR signal: delta >= 0 GREEN, delta >= RIR_FATIGUE_DELTA YELLOW, else RED. */
fun classifyRirDelta(delta: Float): ReadinessLevel = when {
    delta >= 0f -> ReadinessLevel.GREEN
    delta >= AutoFitConstants.RIR_FATIGUE_DELTA -> ReadinessLevel.YELLOW
    else -> ReadinessLevel.RED
}

/**
 * Single source of truth for the RHR signal: deviation (% above the 7-day baseline) <= RHR_NORMAL GREEN,
 * <= RHR_MODERATE YELLOW, above that RED. Negative deviations (RHR below baseline) are GREEN.
 */
fun classifyRhrDeviation(deviationPercent: Float): ReadinessLevel = when {
    deviationPercent <= AutoFitConstants.RHR_NORMAL_THRESHOLD_PERCENT -> ReadinessLevel.GREEN
    deviationPercent <= AutoFitConstants.RHR_MODERATE_THRESHOLD_PERCENT -> ReadinessLevel.YELLOW
    else -> ReadinessLevel.RED
}

/** Nearest 0.5, clamped to 0..5 (the Readiness stepper range). */
fun roundToHalfRir(value: Float): Float = ((value * 2f).roundToInt() / 2f).coerceIn(0f, 5f)

/**
 * The ONE formula for a session's RIR delta: mean of (achieved - target) over the sets that have BOTH
 * values. Null when no set qualifies. Used by the workout summary and by automatic readiness.
 */
fun sessionRirDelta(sets: List<SessionSet>): Double? {
    // Cardio rows have no RIR and must never move the readiness signal; nor may an assumed (PLANNED) RIR.
    val deltas = sets.filter { it.cardio == null && it.rirSource != RirSource.PLANNED }
        .mapNotNull { s ->
            val target = s.targetRir ?: return@mapNotNull null
            val achieved = s.rirAchieved ?: return@mapNotNull null // no RIR and no effort tap: no signal, never "RIR 0"
            (achieved - target).toDouble()
        }
    return if (deltas.isEmpty()) null else deltas.average()
}

/** [sets] must already be in logged order; exercise order in the result follows first appearance. */
fun buildSessionSummary(
    workoutId: Long,
    routineDayName: String,
    startedAtMillis: Long,
    completedAtMillis: Long,
    sets: List<SessionSet>
): WorkoutSessionSummary {
    // LinkedHashMap keeps first-logged order.
    val exercises = sets.groupBy { it.exerciseName }.mapNotNull { (name, exerciseSets) ->
        exerciseSets.firstNotNullOfOrNull { it.cardio }?.let { cardio ->
            return@mapNotNull ExerciseSessionSummary(name, 1, BestSet(0f, 0), 0f, cardio)
        }
        val best = exerciseSets.maxWithOrNull(compareBy<SessionSet> { it.weightKg }.thenBy { it.reps })
            ?: return@mapNotNull null
        ExerciseSessionSummary(
            exerciseName = name,
            setCount = exerciseSets.size,
            bestSet = BestSet(best.weightKg, best.reps),
            volumeKg = exerciseSets.sumOf { (it.weightKg * it.reps).toDouble() }.toFloat()
        )
    }

    // Only sets that recorded a target RIR take part in the effort figure; PLANNED sets carry an assumed RIR, not evidence.
    val strengthSets = sets.filter { it.cardio == null }
    val targeted = strengthSets.filter { it.rirSource != RirSource.PLANNED }.mapNotNull { s ->
        val target = s.targetRir ?: return@mapNotNull null
        val achieved = s.rirAchieved ?: return@mapNotNull null
        target to achieved
    }
    val effort = if (targeted.isEmpty()) {
        null
    } else {
        val avgTarget = targeted.map { it.first }.average().toFloat()
        val avgAchieved = targeted.map { it.second }.average().toFloat()
        val delta = (sessionRirDelta(sets) ?: 0.0).toFloat()
        SessionEffort(avgTarget, avgAchieved, delta, classifyRirDelta(delta))
    }

    // Beginner effort taps: one tap per exercise, stored as an estimated RIR on its working sets.
    val strengthByExercise = strengthSets.groupBy { it.exerciseName }
    val taps = strengthByExercise.values.mapNotNull { list ->
        list.firstNotNullOfOrNull { effortFromRir(it.rirAchieved, it.rirSource) }
    }

    return WorkoutSessionSummary(
        workoutId = workoutId,
        routineDayName = routineDayName,
        completedAtMillis = completedAtMillis,
        durationSeconds = ((completedAtMillis - startedAtMillis) / 1000).coerceAtLeast(0),
        totalSets = strengthSets.size,
        totalVolumeKg = exercises.sumOf { it.volumeKg.toDouble() }.toFloat(),
        exercises = exercises,
        effort = effort,
        ratedExercises = taps.size,
        strengthExercises = strengthByExercise.size,
        mostlyEffort = mostlyEffort(taps)
    )
}

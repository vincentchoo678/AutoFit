package com.autofit.domain.workout

import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.model.ReadinessLevel
import kotlin.math.roundToInt

data class SessionSet(
    val exerciseName: String,
    val setNumber: Int,
    val weightKg: Float,
    val reps: Int,
    val rirAchieved: Float,
    /** Null for sets logged before target RIR was stored. */
    val targetRir: Float?
)

data class BestSet(val weightKg: Float, val reps: Int)

data class ExerciseSessionSummary(
    val exerciseName: String,
    val setCount: Int,
    /** Highest weight; ties broken by most reps. */
    val bestSet: BestSet,
    val volumeKg: Float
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
    val effort: SessionEffort?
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
    val deltas = sets.mapNotNull { s -> s.targetRir?.let { target -> (s.rirAchieved - target).toDouble() } }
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
        val best = exerciseSets.maxWithOrNull(compareBy<SessionSet> { it.weightKg }.thenBy { it.reps })
            ?: return@mapNotNull null
        ExerciseSessionSummary(
            exerciseName = name,
            setCount = exerciseSets.size,
            bestSet = BestSet(best.weightKg, best.reps),
            volumeKg = exerciseSets.sumOf { (it.weightKg * it.reps).toDouble() }.toFloat()
        )
    }

    // Only sets that recorded a target RIR take part in the effort figure.
    val targeted = sets.mapNotNull { s -> s.targetRir?.let { target -> target to s.rirAchieved } }
    val effort = if (targeted.isEmpty()) {
        null
    } else {
        val avgTarget = targeted.map { it.first }.average().toFloat()
        val avgAchieved = targeted.map { it.second }.average().toFloat()
        val delta = (sessionRirDelta(sets) ?: 0.0).toFloat()
        SessionEffort(avgTarget, avgAchieved, delta, classifyRirDelta(delta))
    }

    return WorkoutSessionSummary(
        workoutId = workoutId,
        routineDayName = routineDayName,
        completedAtMillis = completedAtMillis,
        durationSeconds = ((completedAtMillis - startedAtMillis) / 1000).coerceAtLeast(0),
        totalSets = sets.size,
        totalVolumeKg = exercises.sumOf { it.volumeKg.toDouble() }.toFloat(),
        exercises = exercises,
        effort = effort
    )
}

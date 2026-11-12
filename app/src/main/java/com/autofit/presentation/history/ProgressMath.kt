package com.autofit.presentation.history

import com.autofit.presentation.common.format.plural
import com.autofit.domain.history.CompletedWorkout
import com.autofit.domain.history.ExerciseSession
import com.autofit.domain.history.PrKey
import com.autofit.domain.history.bestSet
import com.autofit.domain.history.detectPersonalRecords
import com.autofit.domain.history.setScore
import com.autofit.presentation.common.format.formatKg
import com.autofit.presentation.common.format.formatSignedPercent
import java.time.Instant

// Pure helpers behind the Exercise progress screen (no Android imports, JVM-tested).

enum class ProgressMetric(val label: String) {
    EST_1RM("Est. 1RM"),
    REPS("Reps"),
    MINUTES("Minutes")
}

data class ProgressPoint(val workoutId: Long, val time: Instant, val value: Double, val isPr: Boolean)

/** Bodyweight exercise that never carried added load: reps are its only meaningful metric. */
fun isRepsOnly(sessions: List<ExerciseSession>): Boolean =
    sessions.isNotEmpty() &&
        sessions.all { it.exercise.isBodyweight && it.exercise.sets.all { s -> s.weightKg == 0f } }

/** A cardio exercise: minutes over time is its only metric. */
fun isCardioHistory(sessions: List<ExerciseSession>): Boolean = sessions.isNotEmpty() && sessions.all { it.exercise.isCardio }

fun availableMetrics(sessions: List<ExerciseSession>): List<ProgressMetric> =
    if (isCardioHistory(sessions)) listOf(ProgressMetric.MINUTES)
    else if (isRepsOnly(sessions)) listOf(ProgressMetric.REPS) else listOf(ProgressMetric.EST_1RM)

/** The chart value of one session for [metric]; null when the session cannot be scored (e.g. only long sets for e1RM). */
fun metricValue(session: ExerciseSession, metric: ProgressMetric): Double? = when (metric) {
    // The best set by score, shown as its score (e1RM, or reps for unloaded bodyweight).
    ProgressMetric.EST_1RM, ProgressMetric.REPS -> bestSet(session.exercise)?.let { setScore(session.exercise, it) }
    ProgressMetric.MINUTES -> session.exercise.sets.sumOf { it.durationSec ?: 0 }.takeIf { it > 0 }?.let { it / 60.0 }
}

/** PRs inside one exercise's own history (PR logic is per exercise, so this matches the global result). */
fun exercisePrs(sessionsOldestFirst: List<ExerciseSession>): Set<PrKey> =
    detectPersonalRecords(
        sessionsOldestFirst.map {
            CompletedWorkout(it.workoutId, "", it.finishedAt, it.finishedAt, 0, listOf(it.exercise))
        }
    )

/** Oldest-first chart points; sessions that cannot be scored are skipped. */
fun progressPoints(sessionsOldestFirst: List<ExerciseSession>, metric: ProgressMetric, prs: Set<PrKey>): List<ProgressPoint> =
    sessionsOldestFirst.mapNotNull { session ->
        val value = metricValue(session, metric) ?: return@mapNotNull null
        ProgressPoint(session.workoutId, session.finishedAt, value, isPr = prs.any { it.workoutId == session.workoutId })
    }

/** "102.4 kg e1RM" / "25 reps" / "100.0 kg". */
fun formatMetricValue(value: Double, metric: ProgressMetric): String = when (metric) {
    ProgressMetric.EST_1RM -> "${formatKg(value)} kg e1RM"
    ProgressMetric.REPS -> plural(Math.round(value).toInt(), "rep", "reps")
    ProgressMetric.MINUTES -> "${Math.round(value)} min"
}

fun bestOf(points: List<ProgressPoint>): Double? = points.maxOfOrNull { it.value }

/** First vs last value as a signed percent ("+8.0%"); null with fewer than 2 points or a zero start. */
fun changeText(points: List<ProgressPoint>): String? {
    if (points.size < 2) return null
    val first = points.first().value
    if (first == 0.0) return null
    return formatSignedPercent((points.last().value - first) / first * 100.0)
}

/** Spoken summary for the chart's contentDescription. */
fun chartDescription(points: List<ProgressPoint>, metric: ProgressMetric): String {
    if (points.size < 2) return "Not enough data for a trend."
    val change = changeText(points)
    return "${metric.label} from ${formatMetricValue(points.first().value, metric)} to " +
        "${formatMetricValue(points.last().value, metric)}" + (change?.let { ", $it" } ?: "") +
        " over ${plural(points.size, "session", "sessions")}."
}

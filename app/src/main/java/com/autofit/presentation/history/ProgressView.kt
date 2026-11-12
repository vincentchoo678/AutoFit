package com.autofit.presentation.history

import com.autofit.domain.history.Change
import com.autofit.domain.history.DateBounds
import com.autofit.domain.history.DatedValue
import com.autofit.domain.history.ExerciseSession
import com.autofit.domain.history.PrKey
import com.autofit.domain.history.ProgressRange
import com.autofit.domain.history.changeOver
import com.autofit.domain.history.rangeBounds
import com.autofit.presentation.common.format.formatKg
import com.autofit.presentation.common.format.plural
import java.time.LocalDate
import java.time.ZoneId

// Everything the Exercise progress screen shows for one range choice. Pure Kotlin: recomputed instantly from the
// sessions already loaded, so changing a chip never causes a new query.
// The metric is not a user choice: strength exercises chart Est. 1RM, bodyweight-only reps, cardio minutes.

/** One session on the chart. [detail] is the readout without the date ("152.0 kg e1RM"). */
data class ChartDot(val workoutId: Long, val date: LocalDate, val value: Double, val isPr: Boolean, val detail: String)

data class ProgressView(
    val metric: ProgressMetric,
    val range: ProgressRange,
    val bounds: DateBounds,
    /** Sessions inside [bounds] that have this metric, oldest first. They scope the chart AND the three stats. */
    val dots: List<ChartDot>,
    val best: Double?,
    val bestIsPr: Boolean,
    val change: Change
) {
    val sessionsInRange: Int get() = dots.size
}

fun buildProgressView(
    sessionsOldestFirst: List<ExerciseSession>,
    prs: Set<PrKey>,
    range: ProgressRange,
    custom: DateBounds?,
    today: LocalDate,
    zone: ZoneId
): ProgressView {
    val metric = availableMetrics(sessionsOldestFirst).firstOrNull() ?: ProgressMetric.EST_1RM
    val all = sessionsOldestFirst.mapNotNull { session ->
        val value = metricValue(session, metric) ?: return@mapNotNull null
        ChartDot(
            session.workoutId, session.finishedAt.atZone(zone).toLocalDate(), value,
            isPr = prs.any { it.workoutId == session.workoutId }, detail = formatMetricValue(value, metric)
        )
    }
    val bounds = rangeBounds(range, today, all.firstOrNull()?.date, custom)
    val dots = all.filter { it.date in bounds }
    val best = dots.maxByOrNull { it.value }
    return ProgressView(
        metric = metric, range = range, bounds = bounds, dots = dots,
        best = best?.value, bestIsPr = best?.isPr == true,
        change = changeOver(dots.map { DatedValue(it.date, it.value) })
    )
}

/** The "Best" stat label names the metric ("Best e1RM") so the value itself stays short ("190.67 kg"). */
fun bestLabel(metric: ProgressMetric): String = if (metric == ProgressMetric.EST_1RM) "Best e1RM" else "Best"

/** The Best value without the "e1RM" suffix (it lives in [bestLabel]). */
fun formatBestValue(value: Double, metric: ProgressMetric): String = formatMetricValue(value, metric).removeSuffix(" e1RM")

/** Y tick label with its unit: "60 kg", "62.5 kg", "30 min", "12 reps". */
fun formatAxisValue(value: Double, metric: ProgressMetric): String {
    val number = if (value == Math.rint(value)) value.toLong().toString() else formatKg(value)
    return when (metric) {
        ProgressMetric.EST_1RM -> "$number kg"
        ProgressMetric.REPS -> "$number reps"
        ProgressMetric.MINUTES -> "$number min"
    }
}

/** Spoken description of the chart when nothing is selected; the selected readout replaces it. */
fun progressDescription(view: ProgressView): String {
    if (view.dots.isEmpty()) return "No data in this range."
    return "${view.metric.label}, ${plural(view.dots.size, "session", "sessions")}. " +
        "From ${formatMetricValue(view.dots.first().value, view.metric)} to ${formatMetricValue(view.dots.last().value, view.metric)}."
}

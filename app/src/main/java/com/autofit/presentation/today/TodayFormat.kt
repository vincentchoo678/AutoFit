package com.autofit.presentation.today

import com.autofit.presentation.common.EffortWording
import com.autofit.presentation.common.format.plural
import com.autofit.domain.dashboard.Insight
import com.autofit.domain.measurements.MeasurementType
import com.autofit.domain.readiness.Assessment
import com.autofit.presentation.common.format.formatSignedDelta
import com.autofit.presentation.common.format.formatSignedPercent
import com.autofit.presentation.common.format.plural
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

// Pure wording for the Today dashboard (fixed Locale, JVM-tested).

/** "78.4 kg", "18.5 %", "82.0 cm". One decimal place, as entered. */
fun formatMeasurement(type: MeasurementType, value: Double): String =
    String.format(Locale.US, "%.1f", value) + (if (type == MeasurementType.BODY_FAT) "%" else " ${type.unit}")

/** "−1.2 kg in 30 days" (real minus sign). A zero change reads "No change in 30 days". */
fun formatMeasurementChange(type: MeasurementType, change: Double, days: Int): String {
    val rounded = Math.round(change * 10) / 10.0
    if (rounded == 0.0) return "No change in ${plural(days, "day", "days")}"
    val sign = if (rounded > 0) "+" else "−"
    return sign + formatMeasurement(type, abs(rounded)) + " in ${plural(days, "day", "days")}"
}

/**
 * Which signals produced the flag, e.g. "Resting HR +1.7%, last session RIR +0.5" or
 * "Last session RIR -1.0, heart rate not connected" or "Not enough data yet, loads held".
 */
fun readinessSignalsCaption(a: Assessment, simplified: Boolean = false): String {
    if (simplified) {
        checkInOnlyCaption(a)?.let { return it }
        return EffortWording.signalsCaption(
            a.rhrDeviationPct?.let { "Resting HR ${formatSignedPercent(it.toDouble())}" }, a.lastEffort, a.rirDelta
        )
    }
    checkInOnlyCaption(a)?.let { return it }
    val rhr = a.rhrDeviationPct?.let { "Resting HR ${formatSignedPercent(it.toDouble())}" }
    val rir = a.rirDelta?.let { "last session RIR ${formatSignedDelta(it.toDouble())}" }
    return when {
        rhr != null && rir != null -> "$rhr, $rir"
        rhr != null -> "$rhr, no recent session"
        rir != null -> "${rir.replaceFirstChar { it.uppercase() }}, heart rate not connected"
        else -> "Not enough data yet, loads held"
    }
}

/**
 * ui-polish-v2 rule 1: when today's check-in is the only signal, the caption names it instead of "Not enough data yet"
 * (which sat next to a Red "Fatigued"). No heart-rate reading = "heart rate not connected", as in the effort-only caption.
 */
private fun checkInOnlyCaption(a: Assessment): String? {
    val answer = a.checkIn ?: return null
    if (a.rirDelta != null || a.lastEffort != null || a.rhrDeviationPct != null) return null
    return "You said: ${com.autofit.domain.readiness.checkInWording(answer)}, heart rate not connected"
}

/** Template sentences filled with local numbers (never generated text). */
fun insightText(insight: Insight): String = when (insight) {
    // Only the saved streak is known here, so no number (ui-polish-v2 rule 7).
    Insight.DeloadDue -> "After fatigued days in a row, your next session is a deload."
    is Insight.WeeklyGoal -> "Weekly goal reached: ${insight.count} of ${plural(insight.goal, "workout", "workouts")}."
    is Insight.BestImprover -> "${insight.exerciseName} is up ${insight.percent.roundToInt()}% in 4 weeks."
    is Insight.Stalled -> "${insight.exerciseName} has stalled for ${insight.sessions} sessions"
    is Insight.Streak -> "${plural(insight.weeks, "week", "weeks")} in a row on target."
    is Insight.Gap -> "It's been ${plural(insight.days, "day", "days")}. A lighter session still counts."
}

/** "3 weeks in a row on target" or "Goal: 3 workouts a week". */
fun weekCaption(streakWeeks: Int, goal: Int): String =
    if (streakWeeks >= 2) "${plural(streakWeeks, "week", "weeks")} in a row on target"
    else "Goal: ${plural(goal, "workout", "workouts")} a week"

fun exerciseAndSetCount(exercises: Int, sets: Int): String =
    "${plural(exercises, "exercise", "exercises")}, ${plural(sets, "set", "sets")}"

/** Label for one weekly bar: the week start as d/M. */
fun weekLabel(day: java.time.LocalDate): String = "${day.dayOfMonth}/${day.monthValue}"

/** Spoken summary of the bar chart. */
fun barChartDescription(counts: List<Int>, goal: Int): String =
    "Workouts per week over the last ${plural(counts.size, "week", "weeks")}: ${counts.joinToString(", ")}. " +
        "Goal ${plural(goal, "workout", "workouts")} a week."


private val StartedTime: java.time.format.DateTimeFormatter =
    java.time.format.DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)
private val WeekdayName: java.time.format.DateTimeFormatter =
    java.time.format.DateTimeFormatter.ofPattern("EEEE", Locale.ENGLISH)

/** "Push A, started 18:05, 2 sets logged". */
fun inProgressSubtitle(dayName: String, startedAt: java.time.LocalDateTime, setCount: Int): String =
    "$dayName, started ${startedAt.format(StartedTime)}, ${plural(setCount, "set", "sets")} logged"

/** "Unfinished workout from Tuesday". */
fun staleTitle(startedAt: java.time.LocalDateTime): String = "Unfinished workout from ${startedAt.format(WeekdayName)}"

fun setsLoggedText(setCount: Int): String = "${plural(setCount, "set", "sets")} logged"

/** "40 of 90 min" (the Today "Cardio this week" value). */
fun cardioWeekText(doneMinutes: Int, plannedMinutes: Int): String = "$doneMinutes of $plannedMinutes min"

/** Shown once under the cardio line. */
const val CARDIO_WEEK_CAPTION = "Small and steady counts."

/** "2 of 3"; once the goal is passed "16 workouts (goal 3)" instead of "16 of 3" (rule 10). */
fun weekCountText(count: Int, goal: Int): String =
    if (count > goal) "${plural(count, "workout", "workouts")} (goal $goal)" else "$count of $goal"

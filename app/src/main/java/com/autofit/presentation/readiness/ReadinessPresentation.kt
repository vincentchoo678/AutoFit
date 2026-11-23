package com.autofit.presentation.readiness

import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.model.ReadinessLevel
import com.autofit.presentation.common.EffortWording
import com.autofit.presentation.common.format.formatSignedDelta
import com.autofit.presentation.common.format.formatSignedPercent
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

// Wording derived from the flag + AutoFitConstants, so if a constant changes the text follows.
// Pure Kotlin: no Android imports.

/** Deload = a red flag after enough consecutive red evaluations (same rule the overload maths uses). */
fun isDeload(level: ReadinessLevel, consecutiveRedFlags: Int): Boolean =
    level == ReadinessLevel.RED && consecutiveRedFlags >= AutoFitConstants.CONSECUTIVE_RED_FLAGS_FOR_DELOAD

private fun percentText(value: Float): String = String.format(Locale.US, "%d%%", abs(value).roundToInt())

/** The Green % is NOT computed here (it needs per-exercise history), so no number is shown for it. */
/** [hasData] false: Yellow only because nothing is known (rule 8), so the line says loads are held, not "add one rep". */
fun prescriptionHeadline(level: ReadinessLevel, consecutiveRedFlags: Int, beginnerHold: Boolean = false, hasData: Boolean = true): String = when (level) {
    ReadinessLevel.GREEN -> "Increase load"
    ReadinessLevel.YELLOW -> if (hasData) "Hold load, add one rep" else "Holding loads"
    ReadinessLevel.RED ->
        if (beginnerHold) {
            "Hold load and reps"
        } else if (isDeload(level, consecutiveRedFlags)) {
            "Deload, reduce load ${percentText(AutoFitConstants.DELOAD_REDUCTION_PERCENT)}"
        } else {
            "Reduce load ${percentText(AutoFitConstants.SINGLE_RED_REDUCTION_PERCENT)}"
        }
}

fun deloadVolumeTitle(): String =
    "Volume cut to ${percentText(AutoFitConstants.DELOAD_VOLUME_MULTIPLIER * 100f)} as well"

fun deloadExplanation(): String =
    "${numberWord(AutoFitConstants.CONSECUTIVE_RED_FLAGS_FOR_DELOAD)} fatigued days in a row trigger a full deload."

private fun numberWord(n: Int): String = when (n) {
    2 -> "Two"
    3 -> "Three"
    else -> n.toString()
}

/** [hasData] false: a Yellow that is only the "no data" default (rule 6) says so instead of "Moderate fatigue" (rule 8). */
fun stateHeadline(level: ReadinessLevel, hasData: Boolean = true): String = when (level) {
    ReadinessLevel.GREEN -> "Fully recovered"
    ReadinessLevel.YELLOW -> if (hasData) "Moderate fatigue" else "No data yet: holding steady"
    ReadinessLevel.RED -> "Fatigued"
}

fun stateBody(level: ReadinessLevel): String = when (level) {
    ReadinessLevel.GREEN -> "Your body is ready for more load today."
    ReadinessLevel.YELLOW -> "Hold your weights steady today."
    ReadinessLevel.RED -> "Back off today so next week can go up."
}

/** A recent session with no typed effort (all PLANNED, or a beginner with no tap). No "RIR": simplified mode uses it too. */
const val NO_EFFORT_TYPED_TEXT = "Last session: no effort typed (done as planned)"

const val NOT_ENOUGH_DATA_TEXT = "Not enough data yet, so loads are held (Yellow). Finish a workout or connect Health Connect."

// ---------------------------------------------------------------- recent readiness (saved history)

const val NO_READINESS_HISTORY_TEXT = "Your readiness results will appear here after your first workout."

const val DEMO_READINESS_HISTORY_TEXT = "Demo mode results are not saved, so they do not appear here."

/** The sentence for an empty "Recent readiness" list; null when there are rows to show. */
fun readinessHistoryEmptyText(demoActive: Boolean, hasRows: Boolean): String? = when {
    hasRows -> null
    demoActive -> DEMO_READINESS_HISTORY_TEXT
    else -> NO_READINESS_HISTORY_TEXT
}

/** One saved day, ready to draw. [level] picks the colour token in the screen; the words come from here. */
data class ReadinessHistoryRow(
    val dateLabel: String,
    val level: ReadinessLevel,
    val levelWord: String,
    val isDeload: Boolean,
    val reason: String,
    val effect: String
)

/** What the rule did that day, built from the constants so the text follows them. */
fun historyEffectText(level: ReadinessLevel, deload: Boolean, beginnerHold: Boolean = false): String = when {
    level == ReadinessLevel.GREEN -> "Loads went up"
    level == ReadinessLevel.YELLOW -> "Loads held, one more rep where possible"
    beginnerHold -> "Loads held (based on how you felt)"
    deload -> "Deload: loads cut ${percentText(AutoFitConstants.DELOAD_REDUCTION_PERCENT)}, fewer reps"
    else -> "Loads cut ${percentText(AutoFitConstants.SINGLE_RED_REDUCTION_PERCENT)}"
}

private val HistoryDateFormat = "EEE d MMM"

/** "Today", "Yesterday", otherwise e.g. "Mon 3 Nov" in [locale]. */
fun historyDateLabel(date: java.time.LocalDate, today: java.time.LocalDate, locale: Locale): String = when (date) {
    today -> "Today"
    today.minusDays(1) -> "Yesterday"
    else -> date.format(java.time.format.DateTimeFormatter.ofPattern(HistoryDateFormat, locale))
}

/**
 * Saved rows -> display rows, order kept (the repository returns newest first). The reason is the FIRST "Based on"
 * signal: resting heart rate when it was recorded, otherwise the last-session effort. The stored baseline bpm is not
 * kept per day, so the "(60 bpm)" part is left out. [simplified] never shows "RIR".
 */
fun readinessHistoryRows(
    records: List<com.autofit.domain.model.DailyReadinessRecord>,
    today: java.time.LocalDate,
    simplified: Boolean,
    locale: Locale = Locale.getDefault()
): List<ReadinessHistoryRow> = records.map { r ->
    val level = r.assessment.level
    val deload = isDeload(level, r.consecutiveRedFlags)
    val deviation = r.assessment.rhrDeviationPercent
    // Same rule as Assessment.redFromSelfReportOnly, from the stored deviation and TODAY's simplified setting.
    val hold = simplified && level == ReadinessLevel.RED &&
        (deviation == null || com.autofit.domain.workout.classifyRhrDeviation(deviation) != ReadinessLevel.RED)
    val baseReason = when {
        deviation != null -> "Resting heart rate: ${formatSignedPercent(deviation.toDouble())} vs your 7-day average"
        simplified -> EffortWording.effortWord(null, r.assessment.rirDelta)
            ?.let { "Last session effort: $it" } ?: "Not enough data"
        else -> "Last session effort: RIR ${formatSignedDelta(r.assessment.rirDelta.toDouble())} vs target"
    }
    // A check-in is shown first: it is the signal about that day itself.
    val reason = r.assessment.checkIn
        ?.let { "You said: ${com.autofit.domain.readiness.checkInWording(it)}. $baseReason" } ?: baseReason
    ReadinessHistoryRow(
        dateLabel = historyDateLabel(r.date, today, locale),
        level = level,
        levelWord = stateHeadline(level),
        isDeload = deload && !hold,
        reason = reason,
        effect = historyEffectText(level, deload, hold)
    )
}

/** One merged TalkBack sentence per row: "Mon 3 Nov, Fatigued, deload. Resting heart rate: ... Loads cut 15%." */
fun ReadinessHistoryRow.talkBackText(): String =
    "$dateLabel, $levelWord${if (isDeload) ", deload" else ""}. $reason. $effect."

private val DayFormat: java.time.format.DateTimeFormatter =
    java.time.format.DateTimeFormatter.ofPattern("EEE", Locale.ENGLISH)

/** "Resting heart rate: +1.7% vs your 7-day average (60 bpm)" / "not connected" / "no reading today". */
fun rhrBasedOnText(deviationPct: Float?, baselineBpm: Int?, hcReading: Boolean): String = when {
    deviationPct != null && baselineBpm != null ->
        "Resting heart rate: ${formatSignedPercent(deviationPct.toDouble())} vs your 7-day average ($baselineBpm bpm)"
    hcReading -> "Resting heart rate: no reading today"
    else -> "Resting heart rate: not connected"
}

/** "Last session effort: RIR +0.5 vs target (Mon, Push A)" / "No session in the last 7 days". */
fun rirBasedOnText(delta: Float?, date: java.time.LocalDate?, sessionName: String?): String {
    // ui-polish-v2 rule 2: a recent session whose sets were all done as planned has a date but no effort signal.
    if (delta == null && date != null) return NO_EFFORT_TYPED_TEXT
    if (delta == null) return "No session in the last ${AutoFitConstants.RIR_SIGNAL_MAX_AGE_DAYS} days"
    val whenWhat = listOfNotNull(date?.format(DayFormat), sessionName).joinToString(", ")
    return "Last session effort: RIR ${formatSignedDelta(delta.toDouble())} vs target" +
        if (whenWhat.isNotEmpty()) " ($whenWhat)" else ""
}

/** Readiness pill next to a Red flag: the assessment's consecutiveReds, today included (rules 6-7). */
fun streakPillText(consecutiveReds: Int): String = "$consecutiveReds fatigued days in a row"

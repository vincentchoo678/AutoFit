package com.autofit.presentation.workout

import com.autofit.domain.model.CheckIn
import com.autofit.domain.model.EffortTap
import com.autofit.domain.model.PrescriptionReason
import com.autofit.domain.model.ReadinessLevel
import com.autofit.domain.model.ReasonCode
import com.autofit.domain.model.ReasonModifier
import com.autofit.domain.readiness.Assessment
import com.autofit.domain.workout.classifyRhrDeviation
import com.autofit.domain.workout.classifyRirDelta
import com.autofit.presentation.common.format.formatKg
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

// Pure text builders for "Why this weight?" (no Android imports, so they are JVM-tested). The numbers come from the
// domain's PrescriptionReason; this file only chooses words. Nothing is recalculated here.

/** The signal that set today's flag. Worst signal wins, in the same order as EvaluateReadinessUseCase. */
sealed interface ReadinessCause {
    /** Green: nothing held the day back. */
    data object None : ReadinessCause

    /** Resting heart rate [percent] above the user's normal. */
    data class Rhr(val percent: Float) : ReadinessCause

    data class CheckInAnswer(val answer: CheckIn) : ReadinessCause

    /** Last session was harder than planned (RIR below target, or a Hard tap). */
    data object Effort : ReadinessCause

    /** Yellow only because nothing was known yet. */
    data object NoData : ReadinessCause
}

private fun score(level: ReadinessLevel) = when (level) {
    ReadinessLevel.GREEN -> 0
    ReadinessLevel.YELLOW -> 1
    ReadinessLevel.RED -> 2
}

/** Which signal drove [assessment]'s level (null assessment = nothing known). */
fun readinessCauseOf(assessment: Assessment?): ReadinessCause {
    if (assessment == null || !assessment.hasData) return ReadinessCause.NoData
    if (assessment.level == ReadinessLevel.GREEN) return ReadinessCause.None
    val rhrScore = assessment.rhrDeviationPct?.let { score(classifyRhrDeviation(it)) } ?: 0
    val rirScore = assessment.rirDelta?.let { score(classifyRirDelta(it)) } ?: 0
    val checkInScore = when (assessment.checkIn) {
        null, CheckIn.FRESH -> 0
        CheckIn.TIRED -> 1
        CheckIn.RUN_DOWN -> 2
    }
    return when {
        // Same tie-breaks as EvaluateReadinessUseCase: a check-in must be strictly worse than both others to be named.
        checkInScore > rhrScore && checkInScore > rirScore -> ReadinessCause.CheckInAnswer(requireNotNull(assessment.checkIn))
        rhrScore > 0 && rhrScore >= rirScore -> ReadinessCause.Rhr(requireNotNull(assessment.rhrDeviationPct))
        rirScore > 0 -> ReadinessCause.Effort
        else -> ReadinessCause.NoData
    }
}

/** The real last session of one exercise, for the expanded "Based on" line. */
data class LastSessionFacts(
    val weightKg: Float,
    val reps: Int,
    /** Typed or imported RIR of that set; null when unknown or when the effort came from a tap. */
    val rir: Float? = null,
    val effort: EffortTap? = null
)

private fun pct(value: Float): String {
    val rounded = (value * 10).roundToInt() / 10f
    return if (rounded == rounded.toInt().toFloat()) rounded.toInt().toString() else String.format(Locale.US, "%.1f", rounded)
}

private const val MINUS = "−"

/** The clause for a Yellow/Red day, e.g. "your resting heart rate is up 5%". Null when no signal is worth naming. */
private fun causeClause(cause: ReadinessCause, simplified: Boolean, red: Boolean): String? = when (cause) {
    is ReadinessCause.Rhr ->
        if (red) "your resting heart rate is ${abs(cause.percent).roundToInt()}% above your normal"
        else "your resting heart rate is up ${abs(cause.percent).roundToInt()}%"
    is ReadinessCause.CheckInAnswer -> when (cause.answer) {
        CheckIn.RUN_DOWN -> "you said you're run down"
        CheckIn.TIRED -> "you're a bit tired"
        CheckIn.FRESH -> null
    }
    ReadinessCause.Effort -> if (simplified) "last session felt hard" else "last session was harder than planned"
    ReadinessCause.NoData, ReadinessCause.None -> null
}

/**
 * One sentence: what changes first, then why. [roundedToKg] is the final weight when the barbell snap moved it
 * (reason has [ReasonModifier.LOADABLE_SNAP]). Simplified mode never says RIR / e1RM / tier / baseline / surplus.
 */
fun reasonText(
    reason: PrescriptionReason,
    cause: ReadinessCause,
    simplified: Boolean,
    kg: (Float) -> String = ::formatKg,
    roundedToKg: Float? = null,
    /** ui-polish-v2 rule 3: the callout title already says "Up X%, rounded to Y kg", so the sentence drops both. */
    percentInTitle: Boolean = false
): String {
    val red = reason.code in setOf(ReasonCode.RED_REDUCE, ReasonCode.BW_RED)
    val why = causeClause(cause, simplified, red)
    val percent = reason.percent
    val days = reason.days
    val sentence = when (reason.code) {
        ReasonCode.GREEN_INCREASE -> {
            val up = if (percentInTitle) "You're recovered and " else "Up ${pct(abs(percent ?: 0f))}%: you're recovered and "
            val last = if (!simplified && (reason.rirSurplus ?: 0f) > 0f) "last time had a rep to spare." else "hit your target last time."
            val push = if (ReasonModifier.CALIBRATION_PUSH in reason.modifiers) " Your recent sets were easy, so a slightly bigger step." else ""
            up + last + push
        }
        ReasonCode.GREEN_REP_STEP -> "Same weight, one more rep: the next weight step would be too big a jump."
        ReasonCode.GREEN_WEIGHT_STEP ->
            "One weight step up, reps back to ${reason.repMin ?: 0}: you were at the top of your rep range."
        ReasonCode.OVERSHOOT_HOLD -> "Same weight: last time was harder than planned."
        ReasonCode.CALIBRATION_HOLD -> "Same weight: you missed your targets in your last two sessions."
        ReasonCode.YELLOW_ADD_REP ->
            "Same weight, one more rep: ${why ?: "you're not fully fresh"}, so no weight jump today."
        ReasonCode.YELLOW_HOLD -> when {
            cause == ReadinessCause.Effort -> "Same weight and reps: $why."
            else -> "Same weight and reps: " + (why?.let { "$it and " } ?: "") +
                if (simplified) "last time felt hard." else "last time was below target."
        }
        ReasonCode.YELLOW_HOLD_TOP_OF_RANGE ->
            "Same weight and reps: " + (why?.let { "$it, and " } ?: "") + "you're at the top of your rep range, so more weight waits for a fully recovered day."
        ReasonCode.RED_REDUCE ->
            if (percentInTitle) "Lighter today: ${why ?: "you need an easier day"}."
            else "Lighter today ($MINUS${pct(abs(percent ?: 0f))}%): ${why ?: "you need an easier day"}."
        ReasonCode.DELOAD ->
            "${recoveryLead(reason.redStreak)}, so $MINUS${pct(abs(percent ?: 0f))}% and fewer reps."
        ReasonCode.LONG_BREAK_HOLD -> "Same as last time: it's been ${days ?: 0} days, easing you back in."
        ReasonCode.LONG_BREAK_REDUCE ->
            if (percentInTitle) "A bit lighter: it's been ${days ?: 0} days since you last did this."
            else "A bit lighter ($MINUS${abs(percent ?: 0f).roundToInt()}%): it's been ${days ?: 0} days since you last did this."
        ReasonCode.REBASED -> rebasedSentence(reason, kg)
        ReasonCode.BEGINNER_LOAD_UP ->
            "Heavier: you hit ${reason.repMax ?: 0} reps on every set, so the weight goes up and you start at ${reason.repMin ?: 0}."
        ReasonCode.BEGINNER_ADD_REP -> "Same weight, aim for ${reason.targetReps ?: 0} reps: every set reached your minimum."
        ReasonCode.BEGINNER_HOLD_HARD ->
            if (reason.targetReps != null) "Same weight, aim for ${reason.targetReps} reps: that felt hard last time, so no heavier weight."
            else "Same weight: that felt hard last time."
        ReasonCode.BEGINNER_HOLD_MISSED -> "Same weight: work back up to ${reason.repMin ?: 0} reps on every set."
        ReasonCode.BEGINNER_HOLD_TOP_OF_RANGE -> "Same weight: keep working at ${reason.repMax ?: 0} reps."
        ReasonCode.BEGINNER_YELLOW_HOLD -> "Same weight and reps: ${why ?: "you're a bit under par today"}."
        ReasonCode.BEGINNER_RED_HOLD -> "Same weight and reps: you're not feeling your best today."
        ReasonCode.BW_GREEN_REPS -> "Aim for ${reason.targetReps ?: 0} reps: you're recovered and ready for a little more."
        ReasonCode.BW_YELLOW -> "Aim for ${reason.targetReps ?: 0} reps: ${why ?: "you're not fully fresh"}, so only a small step."
        ReasonCode.BW_RED -> "Fewer reps today ($MINUS${pct(abs(percent ?: 0f))}%): ${why ?: "you need an easier day"}."
        ReasonCode.BW_DELOAD ->
            "${recoveryLead(reason.redStreak)}, so $MINUS${pct(abs(percent ?: 0f))}% reps."
        ReasonCode.BW_TOP_OF_RANGE -> "You're at the top of your rep range (${reason.repMax ?: 0}): add a little weight or keep the reps."
        ReasonCode.BW_LONG_BREAK_HOLD -> "Same reps as last time: it's been ${days ?: 0} days, easing you back in."
    }
    // A re-based set that then went through Red or a long break still says why the weight is an estimate.
    val rebased = if (reason.code != ReasonCode.REBASED && reason.rebasedFromKg != null) " ${rebasedSentence(reason, kg)}" else ""
    val snap = if (!percentInTitle && ReasonModifier.LOADABLE_SNAP in reason.modifiers && roundedToKg != null) {
        " Rounded to ${kg(roundedToKg)} kg so your plates can make it."
    } else ""
    val demo = if (ReasonModifier.DEMO in reason.modifiers) "Demo: " else ""
    return demo + sentence + rebased + snap
}

/**
 * ui-polish-v2 rules 6-7: one phrase ("fatigued days in a row") and one number, the assessment's consecutiveReds (today
 * included), which the ViewModel copies into the log and so into [PrescriptionReason.redStreak]. Unknown: no number.
 */
private fun recoveryLead(streak: Int?): String =
    if (streak == null) "Recovery session after fatigued days in a row" else "Recovery session: $streak fatigued days in a row"

private fun rebasedSentence(reason: PrescriptionReason, kg: (Float) -> String): String {
    val from = reason.rebasedFromKg ?: 0f
    return "Set for ${reason.repMin ?: 0}–${reason.repMax ?: 0} reps: last time was ${kg(from)} kg × ${reason.rebasedFromReps ?: 0}, outside that range."
}

/**
 * The expanded line: what the prescription was based on. Normal mode: "Based on: last session 60 kg × 8 (1 rep to
 * spare) · today: resting HR +8% (Red)". Simplified: "(felt Good)" instead, and no RIR.
 */
fun basedOnText(
    last: LastSessionFacts?,
    cause: ReadinessCause,
    level: ReadinessLevel,
    simplified: Boolean,
    demo: Boolean = false,
    kg: (Float) -> String = ::formatKg
): String {
    val parts = mutableListOf<String>()
    if (last != null) {
        val tail = when {
            simplified -> last.effort?.let { " (felt ${it.label})" } ?: ""
            last.rir != null -> {
                val n = last.rir.roundToInt().coerceAtLeast(0)
                if (n == 0) " (nothing to spare)" else " ($n ${if (n == 1) "rep" else "reps"} to spare)"
            }
            else -> ""
        }
        parts += "last session ${kg(last.weightKg)} kg × ${last.reps}$tail"
    }
    val flag = level.name.lowercase().replaceFirstChar { it.uppercase() }
    val today = when (cause) {
        is ReadinessCause.Rhr -> "resting HR ${if (cause.percent >= 0) "+" else MINUS}${abs(cause.percent).roundToInt()}%"
        is ReadinessCause.CheckInAnswer -> "you said " + when (cause.answer) {
            CheckIn.RUN_DOWN -> "run down"
            CheckIn.TIRED -> "a bit tired"
            CheckIn.FRESH -> "fresh"
        }
        ReadinessCause.Effort -> "last session's effort"
        ReadinessCause.NoData -> "not enough data yet"
        ReadinessCause.None -> "you're recovered"
    }
    parts += "today: $today ($flag${if (demo) ", demo" else ""})"
    return "Based on: " + parts.joinToString(" · ")
}

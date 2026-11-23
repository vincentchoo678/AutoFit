package com.autofit.presentation.workout

import com.autofit.presentation.common.format.plural
import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.overload.StartingSuggestion
import com.autofit.domain.model.OverloadActionType
import com.autofit.domain.model.OverloadBasis
import com.autofit.domain.model.ReadinessLevel
import com.autofit.presentation.common.format.formatKg
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

// Pure text builders for the workout screen (no Android imports, so they are JVM-tested).
// Nothing is recalculated here: every number comes from the existing OverloadRecommendation.

/** Copied from the existing prescription result by the ViewModel; shown, never recomputed. */
data class PrescriptionInfo(
    val actionType: OverloadActionType,
    val percentChange: Float,
    val previousWeightKg: Float,
    val recommendedWeightKg: Float,
    /** REPS = rep-based bodyweight progression; the fields below are only meaningful then. */
    val basis: OverloadBasis = OverloadBasis.WEIGHT,
    val previousReps: Int = 0,
    val recommendedReps: Int = 0,
    val repMax: Int = 0,
    val topOfRange: Boolean = false,
    /** Barbell only: what the algorithm computed before rounding to a loadable weight. */
    val computedWeightKg: Float? = null,
    /** Non-null when the last set was outside this rep range and the prescription was re-based into it. */
    val rebasedRange: IntRange? = null
)

/** Where an exercise came from in this session (presentation-only chip). */
enum class ExerciseOrigin { PLANNED, SWAPPED, ADDED }

sealed interface PrescriptionCallout {
    /** Neutral Fill card (no readiness colour). [hasSuggestion]: the card also offers a "Use" button (starting weight). */
    data class Neutral(val text: String, val hasSuggestion: Boolean = false) : PrescriptionCallout

    /** Flag-tinted card: SemiBold [title] and a [detail] reason line. */
    data class Flagged(val title: String, val detail: String, val note: String? = null) : PrescriptionCallout
}

fun buildPrescriptionCallout(
    info: PrescriptionInfo?,
    rationale: String,
    isFirstTime: Boolean,
    isBodyweight: Boolean,
    /** First-time only: an estimate from related lifts, or null. */
    suggestion: StartingSuggestion? = null,
    /** Top of the planned rep range, for the "about N reps" sentence (the ViewModel always passes the real one). */
    repMax: Int = 12,
    /** Plain-words reason (ReasonText.kt). When set it replaces [rationale] and the rounding note, which it already contains. */
    reasonDetail: String? = null,
    /** The rule's own percent (PrescriptionReason.percent), shown in the title when the plates moved the weight (rule 3). */
    reasonPercent: Float? = null
): PrescriptionCallout {
    val detail = reasonDetail ?: rationale
    fun noteFor(i: PrescriptionInfo) = if (reasonDetail != null) null else roundedNote(i)
    if (info != null && info.basis == OverloadBasis.REPS && !isFirstTime) {
        return PrescriptionCallout.Flagged(repsTitle(info), detail)
    }
    // Bodyweight with nothing to load (first time, or last time logged without added kg).
    if (isBodyweight && (isFirstTime || info == null || info.previousWeightKg == 0f)) {
        return PrescriptionCallout.Neutral("Bodyweight: log reps, +kg optional")
    }
    if (isFirstTime || info == null) {
        // The estimate is labelled as one; without it, a plain way to pick a first weight (same in simplified mode).
        if (suggestion != null) {
            return PrescriptionCallout.Neutral(
                "First time. Suggested start: ${formatNumber(suggestion.weightKg)} kg x ${suggestion.reps}, " +
                    "estimated from your ${suggestion.basedOn}.",
                hasSuggestion = true
            )
        }
        return PrescriptionCallout.Neutral("First time: pick a weight you could lift for about ${repMax + 2} reps.")
    }
    // A re-based prescription is an estimate for the rep range, not a change from the last set, so the title must
    // not compare it with the pre-re-base weight. The reason line carries the detail (and any Red reduction).
    info.rebasedRange?.let { range ->
        return PrescriptionCallout.Flagged("Adjusted to the ${range.first}-${range.last} rep range", detail, noteFor(info))
    }
    // ui-polish-v2 rule 3: when the plates moved the weight, the title carries the ONE percentage (the rule's own) and
    // the final weight; the reason line then leaves both out (reasonText percentInTitle), so no second number appears.
    if (roundedNote(info) != null && info.actionType in SNAP_TITLE_TYPES) {
        val pct = String.format(Locale.US, if (info.actionType == OverloadActionType.INCREASE_LOAD) "%.1f" else "%.0f", abs(reasonPercent ?: info.percentChange))
        val verb = if (info.actionType == OverloadActionType.INCREASE_LOAD) "Up" else "Down"
        return PrescriptionCallout.Flagged("$verb $pct%, rounded to ${formatKg(info.recommendedWeightKg)} kg for your plates", detail)
    }
    val previous = formatKg(info.previousWeightKg)
    val title = when (info.actionType) {
        OverloadActionType.INCREASE_LOAD ->
            "Up ${String.format(Locale.US, "%.1f", abs(info.percentChange))}% from $previous kg"
        OverloadActionType.INCREASE_REPS -> "Same as last time: $previous kg, add one rep"
        OverloadActionType.MAINTAIN -> "Same as last time: $previous kg"
        OverloadActionType.REDUCE_LOAD ->
            "Down ${String.format(Locale.US, "%.0f", abs(info.percentChange))}% from $previous kg"
        OverloadActionType.DELOAD ->
            "Deload: ${formatKg(info.recommendedWeightKg)} kg, " +
                "${(AutoFitConstants.DELOAD_VOLUME_MULTIPLIER * 100).roundToInt()}% volume"
    }
    return PrescriptionCallout.Flagged(title, detail, noteFor(info))
}

/** The actions whose snapped title says "Up/Down X%, rounded to ..." (rule 3). */
private val SNAP_TITLE_TYPES = setOf(OverloadActionType.INCREASE_LOAD, OverloadActionType.REDUCE_LOAD)

/** True when [buildPrescriptionCallout] puts the percentage and the rounded weight in the title (rule 3). */
fun percentInSnappedTitle(info: PrescriptionInfo?): Boolean =
    info != null && info.basis == OverloadBasis.WEIGHT && info.rebasedRange == null && info.actionType in SNAP_TITLE_TYPES && roundedNote(info) != null

/** "Rounded to 82.5 kg so it can be loaded with your plates." when rounding moved the weight noticeably. */
fun roundedNote(info: PrescriptionInfo): String? {
    val computed = info.computedWeightKg ?: return null
    if (abs(info.recommendedWeightKg - computed) <= AutoFitConstants.LOADABLE_NOTE_THRESHOLD_KG) return null
    return "Rounded to ${formatKg(info.recommendedWeightKg)} kg so it can be loaded with your plates."
}

/** Rep-based (bodyweight) callout title. Percentages come from the existing recommendation, not recomputed. */
private fun repsTitle(info: PrescriptionInfo): String {
    val target = info.recommendedReps
    return when {
        info.topOfRange ->
            "Top of your rep range: add ${formatKg(AutoFitConstants.BW_SUGGESTED_ADDED_LOAD_KG)} kg or keep at ${plural(info.repMax, "rep", "reps")}"
        info.actionType == OverloadActionType.DELOAD ->
            "Deload: ${plural(target, "rep", "reps")} (${String.format(Locale.US, "%.0f", info.percentChange)}%)"
        info.actionType == OverloadActionType.REDUCE_LOAD ->
            "Down to ${plural(target, "rep", "reps")} (${String.format(Locale.US, "%.0f", info.percentChange)}%)"
        target > info.previousReps -> {
            val n = target - info.previousReps
            "Up ${plural(n, "rep", "reps")}: aim for ${plural(target, "rep", "reps")}"
        }
        else -> "Same as last time: ${plural(target, "rep", "reps")}"
    }
}

/** The "today's readiness" line under the workout header. [hasData] false = Yellow only because nothing was known. */
/** [isDeload] only matters for Red: it matches the exercise callouts. [beginnerHold]: a simplified beginner's self-report Red holds weights. */
fun readinessLine(level: ReadinessLevel, hasData: Boolean, isDeload: Boolean = false, beginnerHold: Boolean = false): String {
    if (!hasData) return "Yellow, not enough data yet, holding loads"
    return when (level) {
        ReadinessLevel.GREEN -> "Green, increase load"
        ReadinessLevel.YELLOW -> "Yellow, hold loads"
        ReadinessLevel.RED -> if (beginnerHold) "Red, holding weights today" else if (isDeload) "Red, deload" else "Red, reduce load"
    }
}

/** Ticked / total as 0..1 for the top progress bar. Empty session = 0. */
fun workoutProgress(tickedSets: Int, totalSets: Int): Float =
    if (totalSets <= 0) 0f else (tickedSets.toFloat() / totalSets).coerceIn(0f, 1f)

/** "3 sets of 6-10 reps at RIR 2.0"; with a null [rir] (simplified mode) just "3 sets of 6-10 reps". [deloadReps]: ", today: 4 reps (deload)". */
fun targetSummary(sets: Int, repLow: Int, repHigh: Int, rir: Float?, deloadReps: Int? = null): String {
    val base = "${plural(sets, "set", "sets")} of $repLow-$repHigh reps"
    val withRir = if (rir == null) base else "$base at RIR ${String.format(Locale.US, "%.1f", rir)}"
    // ui-polish-v2 rule 4: a deload prescribes fewer reps than the range, so the header says so.
    return if (deloadReps == null) withRir else "$withRir, today: ${plural(deloadReps, "rep", "reps")} (deload)"
}

/** Rest timer step buttons: "-5 s" / "+5 s" (rule 5). */
fun restAdjustLabel(step: Int): String = if (step < 0) "-${-step} s" else "+$step s"

/** TalkBack for the rest step buttons: "Remove 5 seconds" / "Add 5 seconds". */
fun restAdjustDescription(step: Int): String {
    val n = abs(step)
    return "${if (step < 0) "Remove" else "Add"} $n ${if (n == 1) "second" else "seconds"}"
}

/** Finish sheet: more than half the sets unticked makes "Keep training" the primary action (rule 12). */
fun keepTrainingFirst(unticked: Int, total: Int): Boolean = total > 0 && unticked * 2 > total

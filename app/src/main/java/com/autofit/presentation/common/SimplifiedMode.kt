package com.autofit.presentation.common

import androidx.compose.runtime.compositionLocalOf
import com.autofit.domain.model.EffortTap
import com.autofit.domain.model.ReadinessLevel
import com.autofit.domain.workout.classifyRirDelta
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * True while the user is in simplified mode (NEW / SOME with "Show RIR (advanced)" off): screens then hide every RIR
 * number and use [EffortWording]. Provided once in MainActivity; false in previews and tests unless set.
 */
val LocalSimplifiedMode = compositionLocalOf { false }

/** Plain wording for simplified mode. NOTHING here may contain "RIR": a unit test checks every string. */
object EffortWording {
    const val EFFORT_ONLY_PILL = "Effort-only mode"
    const val EFFORT_ONLY_ACTION = "Effort-only mode on. Use Health Connect again"
    /** Readiness stat label where advanced users see "RIR delta". */
    const val EFFORT_STAT_LABEL = "Last effort"
    const val NO_RATED_SESSION = "No rated session in the last 7 days"

    private val DayFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE", Locale.ENGLISH)

    /** "You rated 4 of 6 exercises (mostly Good)"; null (hidden) when nothing was rated. */
    fun summaryCaption(rated: Int, total: Int, mostly: EffortTap?): String? {
        if (rated <= 0 || total <= 0) return null
        val exercises = if (total == 1) "exercise" else "exercises"
        return "You rated $rated of $total $exercises" + (mostly?.let { " (mostly ${it.label})" } ?: "")
    }

    /** What the effort signal says in words. A tap gives its own label; an old typed-RIR session falls back to its flag. */
    fun effortWord(mostly: EffortTap?, rirDelta: Float?): String? = when {
        mostly != null -> mostly.label
        rirDelta != null -> when (classifyRirDelta(rirDelta)) {
            ReadinessLevel.GREEN -> "went well"
            ReadinessLevel.YELLOW -> "a bit hard"
            ReadinessLevel.RED -> "hard"
        }
        else -> null
    }

    /** "Last session effort: mostly Good (Mon, Push A)" instead of an RIR number. */
    fun lastSessionEffort(mostly: EffortTap?, rirDelta: Float?, date: LocalDate?, sessionName: String?): String {
        // ui-polish-v2 rule 2: a recent session with no tap is not "no session".
        val word = effortWord(mostly, rirDelta)
            ?: return if (date != null) com.autofit.presentation.readiness.NO_EFFORT_TYPED_TEXT else NO_RATED_SESSION
        val whenWhat = listOfNotNull(date?.format(DayFormat), sessionName).joinToString(", ")
        val phrase = if (mostly != null) "mostly $word" else word
        return "Last session effort: $phrase" + if (whenWhat.isNotEmpty()) " ($whenWhat)" else ""
    }

    /** Today's "which signals produced the flag" caption, without RIR. */
    fun signalsCaption(rhr: String?, mostly: EffortTap?, rirDelta: Float?): String {
        val effort = effortWord(mostly, rirDelta)?.let { w -> "last session effort " + if (mostly != null) "mostly $w" else w }
        return when {
            rhr != null && effort != null -> "$rhr, $effort"
            rhr != null -> "$rhr, no recent session"
            effort != null -> "${effort.replaceFirstChar { it.uppercase() }}, heart rate not connected"
            else -> "Not enough data yet, loads held"
        }
    }

    /** Every fixed string and sample output, for the "no RIR in simplified mode" test. */
    fun allSamples(): List<String> = listOf(
        EFFORT_ONLY_PILL, EFFORT_ONLY_ACTION, EFFORT_STAT_LABEL, NO_RATED_SESSION,
        summaryCaption(4, 6, EffortTap.GOOD).orEmpty(), summaryCaption(1, 1, null).orEmpty(),
        lastSessionEffort(EffortTap.GOOD, null, LocalDate.of(2026, 11, 9), "Push A"),
        lastSessionEffort(null, -1.5f, null, null), lastSessionEffort(null, 0.5f, null, null),
        lastSessionEffort(null, null, null, null),
        signalsCaption("Resting HR +1.7%", EffortTap.HARD, null), signalsCaption("Resting HR +1.7%", null, null),
        signalsCaption(null, EffortTap.EASY, null), signalsCaption(null, null, null), signalsCaption(null, null, -2f)
    ) + EffortTap.entries.map { it.label }
}

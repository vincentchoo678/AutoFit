package com.autofit.presentation.workout

import com.autofit.domain.model.PreviousSet
import com.autofit.domain.workout.SetField

/** One editable row of the set table. Text fields stay strings so partial typing never gets rewritten. */
data class SetRowUiState(
    /** Stable identity (list/swipe key): setNumber changes when an earlier set is deleted. */
    val rowId: Long = 0L,
    val setNumber: Int,
    val kgText: String,
    val repsText: String,
    val rirText: String,
    val isDone: Boolean = false,
    val previous: PreviousSet? = null,
    val errorField: SetField? = null,
    /** Rest after THIS set; 0 = no rest. */
    val restSeconds: Int = 0,
    /**
     * What the app prefilled when this row was built (before any user edit, set-adjust or ghost). Null = nothing was
     * prescribed (first-time exercise, blank weight, set added by the user). Saved with the set; never edited.
     */
    val prescribedKg: Float? = null,
    val prescribedReps: Int? = null,
    /**
     * True once weight, reps or RIR changed after the row was built (typed, set-adjusted, carried forward, ghosted).
     * A flag, not a text compare: retyping the target RIR still counts as typed (done-as-planned decision, option A).
     */
    val touched: Boolean = false,
    /** This ticked row was saved as RirSource.PLANNED; the live session shows "as planned" under it. */
    val savedAsPlanned: Boolean = false
) {
    /** The app prescribed this row and nothing was changed since: ticking it means "done exactly as planned". */
    val isUntouchedPrescription: Boolean get() = !touched && (prescribedKg != null || prescribedReps != null)
}

/** 40.0 -> "40", 42.5 -> "42.5". */
fun formatNumber(value: Float): String =
    if (value == value.toInt().toFloat()) value.toInt().toString() else value.toString()

/**
 * Pre-fills the rows of one exercise. Priority per field:
 * kg   = recommended weight, else last session's weight for that set number, else blank;
 * reps = recommended reps, else last session's reps for that set number, else [repRangeLow];
 * RIR  = [targetRir].
 */
fun buildInitialRows(
    targetSets: Int,
    recommendedWeightKg: Float?,
    recommendedReps: Int?,
    repRangeLow: Int,
    targetRir: Float,
    previous: List<PreviousSet>
): List<SetRowUiState> {
    val previousBySet = previous.associateBy { it.setNumber }
    // The app only "prescribed" something when the use case recommended a weight or reps; a Previous-only prefill
    // (first-time exercise) is not a prescription, so accuracy never scores it.
    val prescribed = recommendedWeightKg != null || recommendedReps != null
    return (1..targetSets).map { setNumber ->
        val prev = previousBySet[setNumber]
        val kg = recommendedWeightKg ?: prev?.weightKg
        val reps = recommendedReps ?: prev?.reps ?: repRangeLow
        SetRowUiState(
            setNumber = setNumber,
            kgText = kg?.let(::formatNumber) ?: "",
            repsText = reps.toString(),
            rirText = formatNumber(targetRir),
            previous = prev,
            prescribedKg = if (prescribed) kg else null,
            prescribedReps = if (prescribed) reps else null
        )
    }
}

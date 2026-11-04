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
    val restSeconds: Int = 0
)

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
    return (1..targetSets).map { setNumber ->
        val prev = previousBySet[setNumber]
        SetRowUiState(
            setNumber = setNumber,
            kgText = (recommendedWeightKg ?: prev?.weightKg)?.let(::formatNumber) ?: "",
            repsText = (recommendedReps ?: prev?.reps ?: repRangeLow).toString(),
            rirText = formatNumber(targetRir),
            previous = prev
        )
    }
}

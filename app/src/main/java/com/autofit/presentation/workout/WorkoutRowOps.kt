package com.autofit.presentation.workout

import com.autofit.domain.overload.AdjustDirection
import com.autofit.domain.overload.SetAdjustment
import com.autofit.domain.workout.SetField

// Pure row transformations shared by the live session (WorkoutViewModel) and edit mode (EditWorkoutViewModel), so the
// two screens edit rows the same way. No Android, no state.

/** Text edit of one field; clears the field's error marker and marks the row touched (no longer "as planned"). */
fun SetRowUiState.withField(field: SetField, text: String): SetRowUiState =
    when (field) {
        SetField.WEIGHT -> copy(kgText = text)
        SetField.REPS -> copy(repsText = text)
        SetField.RIR -> copy(rirText = text)
    }.copy(errorField = null, touched = true)

/**
 * The grey "ghost" weight of a not-yet-ticked row: the weight of the nearest EARLIER row (ticked or not) that has one,
 * shown only while this row's own weight is blank. Typing into a later row makes the rows below follow it; clearing the
 * source removes the ghosts under it. Null when there is nothing to show.
 */
fun ghostWeightFor(rows: List<SetRowUiState>, setNumber: Int): String? = ghostSourceFor(rows, setNumber)?.kgText

/** The row [ghostWeightFor] copies from (the screen reads its set number for the TalkBack text). */
fun ghostSourceFor(rows: List<SetRowUiState>, setNumber: Int): SetRowUiState? {
    val row = rows.firstOrNull { it.setNumber == setNumber } ?: return null
    if (row.isDone || row.kgText.isNotBlank()) return null
    return rows.filter { it.setNumber < setNumber && it.kgText.isNotBlank() }.maxByOrNull { it.setNumber }
}

/**
 * The set-adjust sentence: "That set was harder than planned. Lower the remaining sets to 82.5 kg?". The reason text
 * comes from the domain and never mentions RIR, so simplified mode can show it as is.
 */
fun setAdjustPrompt(adjustment: SetAdjustment): String {
    val verb = if (adjustment.direction == AdjustDirection.DOWN) "Lower" else "Raise"
    return "${adjustment.reason} $verb the remaining sets to ${formatNumber(adjustment.newKg)} kg?"
}

/** "+ Add set": a new unticked row that copies the last row's texts (or the exercise defaults when there is none). */
fun ActiveExerciseUiState.withAddedSet(rowId: Long): ActiveExerciseUiState {
    val last = rows.lastOrNull()
    val newRow = SetRowUiState(
        rowId = rowId,
        setNumber = rows.size + 1,
        kgText = last?.kgText ?: "",
        repsText = last?.repsText ?: repRangeLow.toString(),
        rirText = last?.rirText ?: formatNumber(targetRir),
        restSeconds = restSeconds
    )
    return copy(rows = rows + newRow)
}

/** Swipe-delete: removes the set and shifts later rows down by one (ticks and text kept). Unchanged if it is the only set. */
fun ActiveExerciseUiState.withoutSet(setNumber: Int): ActiveExerciseUiState {
    if (rows.size <= 1 || rows.none { it.setNumber == setNumber }) return this
    return copy(
        rows = rows.filter { it.setNumber != setNumber }
            .map { if (it.setNumber > setNumber) it.copy(setNumber = it.setNumber - 1) else it }
    )
}

fun ActiveExerciseUiState.withRow(setNumber: Int, transform: (SetRowUiState) -> SetRowUiState): ActiveExerciseUiState =
    copy(rows = rows.map { if (it.setNumber == setNumber) transform(it) else it })

fun ActiveExerciseUiState.withCardio(transform: (CardioUiState) -> CardioUiState): ActiveExerciseUiState =
    cardio?.let { copy(cardio = transform(it)) } ?: this

package com.autofit.presentation.workout

import com.autofit.domain.workout.SetField

// Pure row transformations shared by the live session (WorkoutViewModel) and edit mode (EditWorkoutViewModel), so the
// two screens edit rows the same way. No Android, no state.

/** Text edit of one field; clears the field's error marker. */
fun SetRowUiState.withField(field: SetField, text: String): SetRowUiState =
    when (field) {
        SetField.WEIGHT -> copy(kgText = text)
        SetField.REPS -> copy(repsText = text)
        SetField.RIR -> copy(rirText = text)
    }.copy(errorField = null)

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

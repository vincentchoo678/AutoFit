package com.autofit.domain.workout

import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.model.PreviousSet
import kotlin.math.roundToInt

// Pure helpers behind the Workout/Editor gestures. Kept free of Compose so they are unit-testable.

/** Returns a NEW list with the item at [from] moved to [to]; out-of-range or from == to returns [list] unchanged. */
fun <T> moveItem(list: List<T>, from: Int, to: Int): List<T> {
    if (from == to || from !in list.indices || to !in list.indices) return list
    val copy = list.toMutableList()
    copy.add(to, copy.removeAt(from))
    return copy
}

/** Slot the dragged item should occupy after moving [dragOffsetPx] vertically (nearest slot, clamped). */
fun dragTargetIndex(fromIndex: Int, dragOffsetPx: Float, itemHeightPx: Float, itemCount: Int): Int {
    if (itemHeightPx <= 0f || itemCount <= 0) return fromIndex
    return (fromIndex + (dragOffsetPx / itemHeightPx).roundToInt()).coerceIn(0, itemCount - 1)
}

/** Where the rest timer's exercise index lands after moveItem(from, to): the timer follows its exercise. */
fun remapTimerExerciseIndex(timerIndex: Int, from: Int, to: Int): Int = when {
    from == to -> timerIndex
    timerIndex == from -> to
    from < to && timerIndex in (from + 1)..to -> timerIndex - 1
    from > to && timerIndex in to until from -> timerIndex + 1
    else -> timerIndex
}

/** Timer's set number after [deletedSet] is removed: null = the timer belonged to it and must be cancelled. */
fun remapTimerSetNumber(timerSet: Int, deletedSet: Int): Int? = when {
    timerSet == deletedSet -> null
    timerSet > deletedSet -> timerSet - 1
    else -> timerSet
}

/** Previous-session cell: "-" if none; reps only for 0 kg (bodyweight); otherwise "40 kg x 8". */
fun formatPrevious(set: PreviousSet?): String {
    if (set == null) return "-"
    if (set.weightKg == 0f) return if (set.reps == 1) "1 rep" else "${set.reps} reps"
    val w = set.weightKg
    val weight = if (w == w.toInt().toFloat()) w.toInt().toString() else w.toString()
    return "$weight kg x ${set.reps}"
}

/** Per-set rest stepper: 0 ("no rest") + positive step turns rest on at one step; 0 stays 0 on minus. */
fun adjustSetRestSeconds(current: Int, deltaSeconds: Int): Int = when {
    current == AutoFitConstants.REST_NONE_SECONDS && deltaSeconds > 0 -> AutoFitConstants.REST_STEP_SECONDS
    current == AutoFitConstants.REST_NONE_SECONDS -> AutoFitConstants.REST_NONE_SECONDS
    else -> adjustRestSeconds(current, deltaSeconds)
}

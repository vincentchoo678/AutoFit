package com.autofit.domain.workout

import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.settings.AppSettings

enum class SetField { WEIGHT, REPS, RIR }

sealed interface SetInputResult {
    /** [rir] is null only when the caller said RIR is not asked for (simplified mode). */
    data class Valid(val weightKg: Float, val reps: Int, val rir: Float?) : SetInputResult
    data class Invalid(val field: SetField) : SetInputResult
}

/**
 * Validates the three text fields of one set row. Accepts a comma as the decimal separator.
 * Bodyweight exercises may leave kg blank (logged as 0). Limits: kg 0..1000, reps 1..100, RIR 0..10.
 */
fun parseSetInput(
    kgText: String,
    repsText: String,
    rirText: String,
    allowBlankWeight: Boolean,
    /** False in simplified mode: the RIR text is ignored (never typed, never validated). */
    rirRequired: Boolean = true
): SetInputResult {
    val kgRaw = kgText.trim().replace(',', '.')
    val weight = when {
        kgRaw.isEmpty() -> if (allowBlankWeight) 0f else return SetInputResult.Invalid(SetField.WEIGHT)
        else -> kgRaw.toFloatOrNull()?.takeIf { it in 0f..1000f && (it > 0f || allowBlankWeight) }
            ?: return SetInputResult.Invalid(SetField.WEIGHT)
    }
    val reps = repsText.trim().toIntOrNull()?.takeIf { it in 1..100 }
        ?: return SetInputResult.Invalid(SetField.REPS)
    val rir = if (rirRequired) {
        rirText.trim().replace(',', '.').toFloatOrNull()?.takeIf { it in 0f..10f }
            ?: return SetInputResult.Invalid(SetField.RIR)
    } else {
        null
    }
    return SetInputResult.Valid(weight, reps, rir)
}

/** The user's default rest (Settings) for a new row or "+ Add set". */
fun defaultRestSeconds(isCompound: Boolean, settings: AppSettings): Int =
    if (isCompound) settings.defaultRestCompoundSec else settings.defaultRestIsolationSec

/** "+ Add set (2:00)" / "+ Add set (no rest)". */
fun addSetLabel(restSeconds: Int): String =
    if (restSeconds == AutoFitConstants.REST_NONE_SECONDS) "+ Add set (no rest)"
    else "+ Add set (${formatClock(restSeconds.toLong())})"

/** What the rest dialog shows in the slot above "No rest" / "Apply to all sets". */
sealed interface RestDialogSlot {
    /** Set is at "No rest": offer to restore the exercise default. */
    data class AddRest(val seconds: Int) : RestDialogSlot
    /** A different rest is set: offer to go back to the default. */
    data class Reset(val seconds: Int) : RestDialogSlot
    /** Already at the default: nothing to offer. */
    data object Hidden : RestDialogSlot
}

fun restDialogSlot(currentSeconds: Int, defaultSeconds: Int): RestDialogSlot = when {
    currentSeconds == AutoFitConstants.REST_NONE_SECONDS -> RestDialogSlot.AddRest(defaultSeconds)
    currentSeconds != defaultSeconds -> RestDialogSlot.Reset(defaultSeconds)
    else -> RestDialogSlot.Hidden
}

fun adjustRestSeconds(current: Int, deltaSeconds: Int): Int =
    (current + deltaSeconds).coerceIn(AutoFitConstants.REST_MIN_SECONDS, AutoFitConstants.REST_MAX_SECONDS)

/** 59 -> "0:59", 65 -> "1:05", 3600 -> "1:00:00". Negative input is treated as 0. */
fun formatClock(totalSeconds: Long): String {
    val s = totalSeconds.coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(java.util.Locale.US, h, m, sec) else "%d:%02d".format(java.util.Locale.US, m, sec)
}

/** What tapping Finish should do. */
sealed interface FinishOutcome {
    /** Nothing ticked: ask, then discard the empty session. */
    data object DiscardEmpty : FinishOutcome
    /** Some sets ticked, [count] not: confirm before finishing. */
    data class ConfirmUnticked(val count: Int) : FinishOutcome
    data object FinishNow : FinishOutcome
}

fun finishOutcome(doneSets: Int, totalSets: Int): FinishOutcome = when {
    doneSets <= 0 -> FinishOutcome.DiscardEmpty
    doneSets < totalSets -> FinishOutcome.ConfirmUnticked(totalSets - doneSets)
    else -> FinishOutcome.FinishNow
}

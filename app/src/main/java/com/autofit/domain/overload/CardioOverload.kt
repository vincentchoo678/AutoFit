package com.autofit.domain.overload

import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.model.CardioEffort
import com.autofit.domain.model.CardioResult
import com.autofit.domain.model.ReadinessLevel
import com.autofit.domain.model.RoutineExercise
import kotlin.math.floor
import kotlin.math.roundToInt

// Local cardio progression (pure, no AI). Time progresses; distance never does. Cardio never touches the
// strength overload maths.

enum class CardioChange { START, UP, HOLD, RED, DELOAD }

data class CardioPrescription(
    val minutes: Int,
    val effort: CardioEffort,
    val change: CardioChange,
    /** Shown above the logging card; null when there is nothing to say (first time). */
    val callout: String?
)

private fun text(minutes: Int, effort: CardioEffort) = "$minutes min ${effort.label.lowercase()}"

/**
 * - No log: the routine's minutes and effort.
 * - Last completed at EASY / MODERATE (or no effort recorded) with minutes >= the routine target: +10 % (rounded,
 *   at least +1 min), capped at CARDIO_MAX_MINUTES and at routine minutes x CARDIO_MAX_GROWTH. The cap never
 *   goes below the routine's own minutes.
 * - Last at HARD, or below target: hold.
 * - Red: minutes x CARDIO_RED_FACTOR and one effort level easier. Deload: the same, and HARD becomes EASY.
 * Yellow behaves like Green here: the spec only lets Red and deload change cardio.
 * "Target" is the routine item's minutes (the prescribed minutes of the previous session are not stored).
 */
fun prescribeCardio(
    lastLog: CardioResult?,
    routineItem: RoutineExercise,
    readiness: ReadinessLevel,
    isDeload: Boolean
): CardioPrescription {
    val routineMinutes = routineItem.minutes
    val routineEffort = routineItem.effort

    var minutes = routineMinutes
    var effort = routineEffort
    var change = CardioChange.START

    if (lastLog != null) {
        val lastMinutes = lastLog.minutes
        val metTarget = lastMinutes >= routineMinutes
        val tooHard = lastLog.effort == CardioEffort.HARD
        if (metTarget && !tooHard) {
            val step = (lastMinutes * AutoFitConstants.CARDIO_PROGRESSION_PCT).roundToInt().coerceAtLeast(1)
            val growthCap = floor(routineMinutes * AutoFitConstants.CARDIO_MAX_GROWTH).toInt()
            val cap = maxOf(minOf(AutoFitConstants.CARDIO_MAX_MINUTES, growthCap), routineMinutes)
            minutes = minOf(lastMinutes + step, cap).coerceAtLeast(routineMinutes)
            change = if (minutes > lastMinutes) CardioChange.UP else CardioChange.HOLD
            if (minutes < lastMinutes) minutes = lastMinutes // never ask for less than was just done
        } else {
            minutes = maxOf(lastMinutes, routineMinutes)
            change = CardioChange.HOLD
        }
    }

    if (isDeload || readiness == ReadinessLevel.RED) {
        minutes = (minutes * AutoFitConstants.CARDIO_RED_FACTOR).roundToInt().coerceAtLeast(AutoFitConstants.CARDIO_MIN_MINUTES)
        effort = if (isDeload && effort == CardioEffort.HARD) CardioEffort.EASY else effort.easier()
        change = if (isDeload) CardioChange.DELOAD else CardioChange.RED
    }

    val callout = when (change) {
        CardioChange.START -> null
        CardioChange.UP -> "Up ${minutes - (lastLog?.minutes ?: minutes)} min: ${text(minutes, effort)}"
        CardioChange.HOLD -> "Hold: ${text(minutes, effort)}"
        CardioChange.RED -> "Red: ${text(minutes, effort)}"
        CardioChange.DELOAD -> "Deload: ${text(minutes, effort)}"
    }
    return CardioPrescription(minutes, effort, change, callout)
}

package com.autofit.domain.workout

import com.autofit.domain.model.CardioEffort
import com.autofit.domain.model.CardioResult

enum class CardioField { MINUTES, DISTANCE }

sealed interface CardioInputResult {
    data class Valid(val result: CardioResult) : CardioInputResult
    data class Invalid(val field: CardioField) : CardioInputResult
}

private const val MAX_LOGGED_MINUTES = 600
private const val MAX_DISTANCE_KM = 1000.0

/**
 * Validates the cardio card: minutes are a whole number 1..600, distance is optional (km, comma or dot, stored as
 * whole metres). Distance never affects progression; it is only stored and shown.
 */
fun parseCardioInput(minutesText: String, distanceKmText: String, effort: CardioEffort?): CardioInputResult {
    val minutes = minutesText.trim().toIntOrNull()?.takeIf { it in 1..MAX_LOGGED_MINUTES }
        ?: return CardioInputResult.Invalid(CardioField.MINUTES)
    val distanceRaw = distanceKmText.trim().replace(',', '.')
    val meters = if (distanceRaw.isEmpty()) {
        null
    } else {
        distanceRaw.toDoubleOrNull()?.takeIf { it >= 0.0 && it <= MAX_DISTANCE_KM }
            ?.let { Math.round(it * 1000).toInt() }
            ?: return CardioInputResult.Invalid(CardioField.DISTANCE)
    }
    return CardioInputResult.Valid(CardioResult(minutes * 60, meters?.takeIf { it > 0 }, effort))
}

/** 3500 -> "3.5" (one decimal, as the field shows it). */
fun formatDistanceKm(meters: Int): String = "%.1f".format(java.util.Locale.US, meters / 1000.0)

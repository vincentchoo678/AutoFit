package com.autofit.domain.model

/** How hard a cardio session felt / is planned to feel. Nullable on a log (imported rows have none). */
enum class CardioEffort(val label: String) {
    EASY("Easy"),
    MODERATE("Moderate"),
    HARD("Hard");

    /** One level easier (EASY stays EASY). Used by Red and deload days. */
    fun easier(): CardioEffort = when (this) {
        EASY -> EASY
        MODERATE -> EASY
        HARD -> MODERATE
    }
}

/** One cardio log: time (+ optional distance) and effort. Distance never affects progression. */
data class CardioResult(
    val durationSec: Int,
    val distanceMeters: Int? = null,
    val effort: CardioEffort? = null
) {
    val minutes: Int get() = (durationSec + 30) / 60 // nearest minute
}

/** Text such as "20 min, easy" (effort omitted when unknown). */
fun cardioText(minutes: Int, effort: CardioEffort?): String =
    if (effort == null) "$minutes min" else "$minutes min, ${effort.label.lowercase()}"

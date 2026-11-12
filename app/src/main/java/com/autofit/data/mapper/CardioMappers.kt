package com.autofit.data.mapper

import com.autofit.domain.model.CardioEffort

// Exhaustive `when` out, safe fallback in (an unknown stored value is "no effort", never a crash).
fun CardioEffort.toDbText(): String = when (this) {
    CardioEffort.EASY -> "EASY"
    CardioEffort.MODERATE -> "MODERATE"
    CardioEffort.HARD -> "HARD"
}

fun cardioEffortFromDb(text: String?): CardioEffort? = when (text) {
    "EASY" -> CardioEffort.EASY
    "MODERATE" -> CardioEffort.MODERATE
    "HARD" -> CardioEffort.HARD
    else -> null
}

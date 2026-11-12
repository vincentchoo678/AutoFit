package com.autofit.domain.model

/** [rirAchieved] is null for an imported set without RPE. */
data class PreviousSet(
    val setNumber: Int,
    val weightKg: Float,
    val reps: Int,
    val rirAchieved: Float?,
    /** LOGGED (typed), EFFORT_TAP (estimated from Easy/Good/Hard), IMPORTED_RPE; null = unknown. */
    val rirSource: RirSource? = null
)

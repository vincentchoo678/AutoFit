package com.autofit.domain.model

/**
 * One logged row of a finished workout, for "From my history" only. LOCAL UI ONLY: never part of an AI payload
 * (the AI path is [com.autofit.domain.repository.WorkoutRepository.getRecentCompletedWorkouts], limit 2).
 * A strength row has reps and maybe RIR; a cardio row has [durationSec] (and maybe distance and effort).
 */
data class HistorySet(
    val exerciseName: String,
    val reps: Int,
    val rirAchieved: Float?,
    val durationSec: Int? = null,
    val distanceMeters: Int? = null,
    val effort: CardioEffort? = null
) {
    val isCardioRow: Boolean get() = durationSec != null
}

/** A completed workout (AutoFit or imported) with its rows in logged order. */
data class HistorySession(
    val dayName: String,
    val completedAtMillis: Long,
    val sets: List<HistorySet>
)

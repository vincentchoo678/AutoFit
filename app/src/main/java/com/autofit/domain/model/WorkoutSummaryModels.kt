package com.autofit.domain.model

import java.time.LocalDate

/**
 * A single logged set, with the exercise name already resolved (never a
 * raw exerciseId) — safe to pass straight into a Cloud AI payload builder
 * or display in the UI without another DB round-trip.
 */
data class LoggedSetSummary(
    val exerciseName: String,
    val setNumber: Int,
    val weightKg: Float,
    val reps: Int,
    /** Null for an imported set without RPE, or a set the user gave no effort for. */
    val rirAchieved: Float?
)

/**
 * A completed workout with all its sets, in domain-safe form. This is the
 * exact shape [com.autofit.domain.repository.WorkoutRepository.getRecentCompletedWorkouts]
 * returns — intended to be the raw material for the Cloud AI's
 * token-pruned "last two completed workouts" payload in the next layer.
 */
data class CompletedWorkoutSummary(
    val routineDayName: String,
    val completedAt: LocalDate,
    val sets: List<LoggedSetSummary>
)

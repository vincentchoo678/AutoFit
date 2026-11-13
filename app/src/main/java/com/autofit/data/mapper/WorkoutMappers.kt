package com.autofit.data.mapper

import com.autofit.data.local.entity.ExercisePerformanceEntity
import com.autofit.data.local.entity.WorkoutWithPerformances
import com.autofit.domain.model.CardioResult
import com.autofit.domain.model.CompletedWorkoutSummary
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.HistorySession
import com.autofit.domain.model.HistorySet
import com.autofit.domain.model.LoggedSetSummary
import com.autofit.domain.model.PerformanceLog
import com.autofit.domain.workout.SessionSet
import com.autofit.domain.workout.WorkoutSessionSummary
import com.autofit.domain.workout.buildSessionSummary
import java.time.Instant
import java.time.ZoneId

/**
 * Builds a [PerformanceLog] — the exact input type
 * [com.autofit.domain.overload.CalculateProgressiveOverloadUseCase] expects
 * — from a single logged set entity plus context supplied by the caller
 * (exercise name, prescribed target RIR, experience level, current streak).
 */
fun ExercisePerformanceEntity.toPerformanceLog(
    exerciseName: String,
    targetRir: Float,
    experienceLevel: ExperienceLevel,
    consecutiveRedFlags: Int
): PerformanceLog = PerformanceLog(
    exerciseName = exerciseName,
    lastWeightKg = weightKg,
    lastReps = reps,
    lastRirAchieved = rirAchieved ?: targetRir, // imported sets have no RIR: unknown = on target, never a hard session
    targetRir = targetRir,
    experienceLevel = experienceLevel,
    consecutiveRedFlags = consecutiveRedFlags
)

/**
 * Maps a COMPLETED workout into the domain session summary. Returns null when the
 * workout is not completed or has no sets. Sets are ordered by timestamp so the
 * "first logged" exercise order is stable.
 */
fun WorkoutWithPerformances.toSessionSummary(exerciseNamesById: Map<Long, String>): WorkoutSessionSummary? {
    val completedMillis = workoutLog.completedAtMillis ?: return null
    if (performances.isEmpty()) return null

    val sets = performances.sortedWith(compareBy({ it.timestampMillis }, { it.id })).map { p ->
        SessionSet(
            exerciseName = exerciseNamesById[p.exerciseId] ?: "Unknown Exercise",
            setNumber = p.setNumber,
            weightKg = p.weightKg,
            reps = p.reps,
            rirAchieved = p.rirAchieved, // null stays null: no RIR and no tap means no effort signal
            targetRir = p.targetRir,
            cardio = p.durationSec?.let { CardioResult(it, p.distanceMeters, cardioEffortFromDb(p.effort)) },
            rirSource = rirSourceFromDb(p.rirSource)
        )
    }
    return buildSessionSummary(
        workoutId = workoutLog.id,
        routineDayName = workoutLog.routineDayName,
        startedAtMillis = workoutLog.startedAtMillis,
        completedAtMillis = completedMillis,
        sets = sets
    )
}

/**
 * LOCAL UI ONLY ("From my history"): every row of a completed workout in logged order, cardio rows included.
 * Never used for AI payloads (that path is [toSummary]).
 */
fun WorkoutWithPerformances.toHistorySession(exerciseNamesById: Map<Long, String>): HistorySession = HistorySession(
    dayName = workoutLog.routineDayName,
    completedAtMillis = requireNotNull(workoutLog.completedAtMillis) { "toHistorySession() needs a completed workout" },
    sets = performances.sortedWith(compareBy({ it.timestampMillis }, { it.setNumber })).map { p ->
        HistorySet(
            exerciseName = exerciseNamesById[p.exerciseId] ?: "Unknown Exercise",
            reps = p.reps,
            rirAchieved = p.rirAchieved,
            durationSec = p.durationSec,
            distanceMeters = p.distanceMeters,
            effort = cardioEffortFromDb(p.effort)
        )
    }
)

/**
 * Maps a workout + its sets into a domain-safe summary, resolving exercise
 * names via the pre-fetched [exerciseNamesById] map rather than doing a DB
 * lookup per row (repository batches the name lookups once, see
 * WorkoutRepositoryImpl.getRecentCompletedWorkouts).
 */
fun WorkoutWithPerformances.toSummary(exerciseNamesById: Map<Long, String>): CompletedWorkoutSummary {
    val completedMillis = requireNotNull(workoutLog.completedAtMillis) {
        "toSummary() called on a workout that isn't completed (id=${workoutLog.id}). " +
            "Callers must filter to completed workouts before mapping."
    }

    return CompletedWorkoutSummary(
        routineDayName = workoutLog.routineDayName,
        completedAt = Instant.ofEpochMilli(completedMillis).atZone(ZoneId.systemDefault()).toLocalDate(),
        // AI payload path: cardio rows are dropped here so they can never reach the token-pruned history.
        // Strength sets WITHOUT a RIR (imported, or a beginner who did not tap) are kept: their RIR stays null and the
        // payload builder leaves avgRir out, so those workouts still tell the AI which exercises the user does.
        sets = performances.filter { it.durationSec == null }.map { performance ->
            LoggedSetSummary(
                exerciseName = exerciseNamesById[performance.exerciseId] ?: "Unknown Exercise",
                setNumber = performance.setNumber,
                weightKg = performance.weightKg,
                reps = performance.reps,
                rirAchieved = performance.rirAchieved
            )
        }
    )
}

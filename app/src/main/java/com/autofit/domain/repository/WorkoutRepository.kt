package com.autofit.domain.repository

import com.autofit.domain.history.SetOutcome
import com.autofit.domain.model.CardioResult
import com.autofit.domain.model.CompletedWorkoutSummary
import com.autofit.domain.model.HistorySession
import com.autofit.domain.model.EffortTap
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.PerformanceLog
import com.autofit.domain.model.PreviousSet
import com.autofit.domain.model.RirSource
import com.autofit.domain.workout.EditedExercise
import com.autofit.domain.workout.WorkoutTimes
import com.autofit.domain.workout.LoggedSetRecord
import com.autofit.domain.workout.UnfinishedWorkout
import com.autofit.domain.workout.WorkoutSessionSummary
import kotlinx.coroutines.flow.Flow

interface WorkoutRepository {

    /** Creates a new in-progress workout log and returns its id. */
    suspend fun startWorkout(routineDayName: String, routineId: Long?): Long

    /** The newest workout with no completion time (null if none). */
    suspend fun getUnfinishedWorkout(): UnfinishedWorkout?

    /** Every saved set of a workout (for rebuilding an interrupted session). */
    suspend fun getLoggedSets(workoutId: Long): List<LoggedSetRecord>

    /** Marks a workout completed at [completedAtMillis] (used to save an old unfinished workout). */
    suspend fun completeWorkoutAt(workoutId: Long, completedAtMillis: Long)

    /** Completes a workout with a manually chosen start and end (both stored as given). */
    suspend fun completeWorkoutBetween(workoutId: Long, startedAtMillis: Long, completedAtMillis: Long)

    /** Marks a workout as completed (sets completedAtMillis to now). No-op if the id doesn't exist. */
    suspend fun completeWorkout(workoutId: Long)

    /**
     * Logs a single completed set. Idempotent per (workoutId, exerciseId, setNumber):
     * any existing row is replaced, so a double tap can never create duplicates.
     */
    suspend fun logSet(
        workoutId: Long,
        exerciseId: Long,
        setNumber: Int,
        weightKg: Float,
        reps: Int,
        /** Null in simplified (no RIR) mode until the user taps Easy / Good / Hard. */
        rirAchieved: Float?,
        targetRir: Float,
        /** Where [rirAchieved] came from; null when it is null. */
        rirSource: RirSource?,
        /** What the app prefilled for this set when the exercise was built; null = nothing prescribed. */
        prescribedWeightKg: Float? = null,
        prescribedReps: Int? = null
    )

    /**
     * The beginner effort tap: writes the estimated RIR (EFFORT_TAP) onto EVERY working set of [exerciseId] in the
     * workout (a changed tap overwrites). A null [tap] clears it back to "no RIR".
     */
    suspend fun setExerciseEffort(workoutId: Long, exerciseId: Long, tap: EffortTap?)

    /**
     * Logs a cardio exercise as ONE row (set 1, weight 0, reps 0, no RIR). Idempotent like [logSet].
     * Cardio never enters strength maths.
     */
    suspend fun logCardio(workoutId: Long, exerciseId: Long, result: CardioResult)

    /** The last COMPLETED cardio log of an exercise (null if none): the input of cardio progression. */
    suspend fun getLastCardioResult(exerciseId: Long): CardioResult?

    /** Removes a previously logged set (untick). */
    suspend fun unlogSet(workoutId: Long, exerciseId: Long, setNumber: Int)

    /** Sets of the latest COMPLETED workout (not [excludeWorkoutId]) containing [exerciseId], by set number. */
    suspend fun getPreviousSessionSets(exerciseId: Long, excludeWorkoutId: Long): List<PreviousSet>

    /**
     * Sets of the session the next prescription works from (post-deload, 23 Nov): the previous session, or, when that
     * was a deload session, the most recent non-deload one (see selectReferenceSession). The "Previous" column keeps
     * [getPreviousSessionSets]. Default: the previous session, which keeps older implementations valid.
     */
    suspend fun getReferenceSessionSets(exerciseId: Long, excludeWorkoutId: Long): List<PreviousSet> =
        getPreviousSessionSets(exerciseId, excludeWorkoutId)

    /**
     * When the previous COMPLETED session of this exercise (the one [getPreviousSessionSets] returns) finished, in epoch
     * millis; null when there is none. Feeds the long-break rule. Default null keeps older implementations valid.
     */
    suspend fun getPreviousSessionCompletedAt(exerciseId: Long, excludeWorkoutId: Long): Long? = null

    /**
     * Calibration input: the scored outcomes (HIT / EASY / MISS) of each of the last two COMPLETED sessions of this
     * exercise, newest first. A session without a prescription (imported, first time) gives an empty list. Local only.
     * Default empty keeps older implementations valid (= NORMAL calibration).
     */
    suspend fun getRecentSessionOutcomes(exerciseId: Long, excludeWorkoutId: Long): List<List<SetOutcome>> = emptyList()

    /**
     * Edit workout: like [getPreviousSessionSets] but only workouts that finished before [beforeMillis] (the edited
     * workout's start), so the "Previous" column shows the session BEFORE it, never a newer one.
     */
    suspend fun getPreviousSessionSetsBefore(exerciseId: Long, excludeWorkoutId: Long, beforeMillis: Long): List<PreviousSet>

    /**
     * Edit workout: replaces this workout's sets with [exercises] (ticked sets only, renumbered 1..n per exercise) and,
     * when [times] is given, its start and end, in ONE transaction. routineId, import fields and readiness are untouched.
     */
    suspend fun replaceWorkout(workoutId: Long, exercises: List<EditedExercise>, times: WorkoutTimes?)

    /**
     * Assembles a ready-to-use [PerformanceLog] for
     * [com.autofit.domain.overload.CalculateProgressiveOverloadUseCase] by
     * combining the last logged set for [exerciseId] with the current
     * readiness streak. Returns null if this exercise has never been
     * logged (caller should fall back to program-prescribed starting
     * weight rather than call the overload calculator).
     *
     * [exerciseName] and [targetRir] are supplied by the caller (from the
     * active program/UI context) rather than looked up here, since they
     * aren't derivable from logged performance history alone.
     */
    suspend fun buildPerformanceLogForExercise(
        exerciseId: Long,
        exerciseName: String,
        targetRir: Float,
        experienceLevel: ExperienceLevel
    ): PerformanceLog?

    /**
     * The last [limit] COMPLETED workouts, domain-safe (exercise names
     * already resolved). Intended as the raw material for the Cloud AI
     * token-pruned payload — this method itself already enforces the
     * "only last two" constraint via the underlying DAO query.
     */
    suspend fun getRecentCompletedWorkouts(limit: Int = 2): List<CompletedWorkoutSummary>

    /**
     * LOCAL UI ONLY: never used for AI payloads (CLAUDE.md rule 1: the only AI history read stays
     * [getRecentCompletedWorkouts] with limit = 2). Completed workouts (AutoFit and imported) finished at or after
     * [sinceMillis], with their sets and cardio rows in logged order. The caller's window bounds the result.
     */
    suspend fun getCompletedSessionsSince(sinceMillis: Long): List<HistorySession>

    /** Summary of one workout; null if it does not exist, is not completed, or has no sets. */
    suspend fun getWorkoutSessionSummary(workoutId: Long): WorkoutSessionSummary?

    /** Summary of the most recent completed workout, or null if there is none with sets. Local use only. */
    suspend fun getLastCompletedSessionSummary(): WorkoutSessionSummary?

    /** Latest completion time (millis) of a COMPLETED workout per routine day name. Re-emits after a workout finishes. */
    fun observeLastDoneByDay(): Flow<Map<String, Long>>

    /** Deletes a logged set (if it was ever saved) and renumbers later saved sets of that exercise down by one, atomically. */
    suspend fun deleteSetAndRenumber(workoutId: Long, exerciseId: Long, setNumber: Int)

    /** Removes every saved set (or the cardio log) of one exercise from this session: "Remove exercise". */
    suspend fun removeExerciseFromWorkout(workoutId: Long, exerciseId: Long)

    /** Deletes the whole session; its performances go with it (ON DELETE CASCADE). */
    suspend fun discardWorkout(workoutId: Long)
}

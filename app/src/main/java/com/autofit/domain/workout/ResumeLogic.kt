package com.autofit.domain.workout

import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.model.CardioResult
import com.autofit.domain.model.RirSource
import com.autofit.domain.readiness.AssessReadinessUseCase
import com.autofit.domain.readiness.ReadinessSignalOverride
import com.autofit.domain.repository.ReadinessRepository
import com.autofit.domain.repository.WorkoutRepository
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

// Rules for an unfinished workout (started, never finished or discarded): detect it, rebuild it, or save it.

/** A workout whose `completedAtMillis` is still null. At most one is expected to exist. */
data class UnfinishedWorkout(
    val id: Long,
    val dayName: String,
    /** Null for quick workouts. */
    val routineId: Long?,
    val startedAtMillis: Long,
    val setCount: Int,
    /** Time of the last logged set; null when nothing was logged. */
    val lastSetMillis: Long?
)

/** One set that was ticked and saved before the interruption. */
data class LoggedSetRecord(
    val exerciseId: Long,
    val setNumber: Int,
    val weightKg: Float,
    val reps: Int,
    /** Null for a no-tap beginner set, a cardio row and an imported set without RPE. */
    val rirAchieved: Float?,
    val targetRir: Float?,
    val timestampMillis: Long,
    /** Cardio row (setNumber 1, weight 0, reps 0, rir 0). Null for strength sets. */
    val cardio: CardioResult? = null,
    val rirSource: RirSource? = null,
    /** What the app prefilled for this set (null = nothing prescribed). Kept so resume and edit mode do not lose it. */
    val prescribedWeightKg: Float? = null,
    val prescribedReps: Int? = null
)

sealed interface UnfinishedStatus {
    data object None : UnfinishedStatus

    /** Started within [AutoFitConstants.RESUME_MAX_AGE_HOURS]: offer Resume / Discard. */
    data class Recent(val workout: UnfinishedWorkout) : UnfinishedStatus

    /** Older: offer Save it / Discard. */
    data class Stale(val workout: UnfinishedWorkout) : UnfinishedStatus
}

private const val HOUR_MILLIS = 60L * 60 * 1000

/** Pure classification; an old workout with nothing logged is reported as [UnfinishedStatus.Stale] with 0 sets. */
fun classifyUnfinished(workout: UnfinishedWorkout?, nowMillis: Long): UnfinishedStatus = when {
    workout == null -> UnfinishedStatus.None
    nowMillis - workout.startedAtMillis <= AutoFitConstants.RESUME_MAX_AGE_HOURS * HOUR_MILLIS -> UnfinishedStatus.Recent(workout)
    else -> UnfinishedStatus.Stale(workout)
}

/**
 * Looks for the unfinished workout. An old one with 0 sets is deleted silently (nothing to lose) and reported
 * as [UnfinishedStatus.None].
 */
class ResolveUnfinishedWorkoutUseCase(private val workoutRepository: WorkoutRepository) {
    suspend operator fun invoke(nowMillis: Long = System.currentTimeMillis()): UnfinishedStatus {
        val status = classifyUnfinished(workoutRepository.getUnfinishedWorkout(), nowMillis)
        if (status is UnfinishedStatus.Stale && status.workout.setCount == 0) {
            workoutRepository.discardWorkout(status.workout.id)
            return UnfinishedStatus.None
        }
        return status
    }
}

/**
 * "Save it" for an old unfinished workout: completes it at the time of its LAST logged set. A readiness row is saved
 * (exactly like Finish) only when that time is TODAY: the assessment is made today, so filing it against an older
 * session would put it on the wrong day and could grow the red streak on a day with no training (review M4, the same
 * rule as [shouldSaveReadiness] for a backdated finish).
 */
class SaveUnfinishedWorkoutUseCase(
    private val workoutRepository: WorkoutRepository,
    private val readinessRepository: ReadinessRepository,
    private val assessReadiness: AssessReadinessUseCase,
    /** Demo mode (debug only): demo values never enter readiness_history. */
    private val override: ReadinessSignalOverride = ReadinessSignalOverride.None
) {
    suspend operator fun invoke(
        workout: UnfinishedWorkout,
        today: LocalDate = LocalDate.now(),
        zone: ZoneId = ZoneId.systemDefault()
    ) {
        val endMillis = workout.lastSetMillis ?: workout.startedAtMillis
        if (Instant.ofEpochMilli(endMillis).atZone(zone).toLocalDate() != today) {
            workoutRepository.completeWorkoutAt(workout.id, endMillis)
            return
        }
        val assessment = assessReadiness()
        workoutRepository.completeWorkoutAt(workout.id, endMillis)
        if (override.current() != null) return
        readinessRepository.saveReadinessAssessment(
            date = today,
            input = assessment.toReadinessInput(),
            assessment = assessment.toReadinessAssessment()
        )
    }
}

data class PlannedRef(val exerciseId: Long, val targetSets: Int)

/** One exercise of the rebuilt session. [isPlanned] false = it was swapped/added before the interruption. */
data class ResumeExercise(
    val exerciseId: Long,
    val isPlanned: Boolean,
    val targetSets: Int,
    /** Logged sets of this exercise, ordered by set number. */
    val logged: List<LoggedSetRecord>
)

/**
 * Rebuilds the exercise list: the plan in its own order (each with whatever was logged), then logged exercises
 * that are not in the plan, in the order they were first logged. With no plan (routine or day gone, quick
 * workout) only the logged exercises remain.
 */
fun planResume(planned: List<PlannedRef>, logged: List<LoggedSetRecord>): List<ResumeExercise> {
    val byExercise = logged.groupBy { it.exerciseId }
    val plannedIds = planned.map { it.exerciseId }.toSet()

    val fromPlan = planned.map { p ->
        ResumeExercise(p.exerciseId, isPlanned = true, targetSets = p.targetSets, logged = byExercise[p.exerciseId].orEmpty().sortedBy { it.setNumber })
    }
    val extras = logged
        .filter { it.exerciseId !in plannedIds }
        .groupBy { it.exerciseId }
        .entries
        .sortedBy { (_, sets) -> sets.minOf { it.timestampMillis } }
        .map { (id, sets) ->
            val ordered = sets.sortedBy { it.setNumber }
            ResumeExercise(id, isPlanned = false, targetSets = ordered.maxOf { it.setNumber }, logged = ordered)
        }
    return fromPlan + extras
}

enum class StartDecision { START_NOW, MUST_RESOLVE_UNFINISHED }

/** Only one unfinished workout can exist: any start except resuming it waits until it is resumed or discarded. */
fun startDecision(unfinished: UnfinishedWorkout?, isResume: Boolean): StartDecision =
    if (unfinished == null || isResume) StartDecision.START_NOW else StartDecision.MUST_RESOLVE_UNFINISHED

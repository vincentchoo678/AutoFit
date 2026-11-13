package com.autofit.domain.workout

import com.autofit.domain.readiness.Assessment
import com.autofit.domain.readiness.ReadinessSignalOverride
import com.autofit.domain.repository.ReadinessRepository
import com.autofit.domain.repository.WorkoutRepository
import java.time.LocalDate
import java.time.ZoneId

/**
 * Finishing a workout: completes it, then saves the readiness assessment that was USED for it.
 * This is the only place an automatic assessment is saved, so one finished workout = one
 * readiness_history row, and consecutiveRedFlags counts consecutive red SESSIONS (rest days and
 * app openings never add to it). A discarded workout never reaches here, so it saves nothing.
 * (Two workouts finished on the same day share the table's one-row-per-day slot; the later one
 * replaces the row, but the streak is still derived from the latest row first, so it keeps counting.)
 */
class FinishWorkoutUseCase(
    private val workoutRepository: WorkoutRepository,
    private val readinessRepository: ReadinessRepository,
    /** Demo mode (debug only): while a scenario is active its sample values must never reach readiness_history. */
    private val override: ReadinessSignalOverride = ReadinessSignalOverride.None
) {
    /** [times] = manually chosen start/end; null = automatic (started when the session did, ended now). */
    suspend operator fun invoke(
        workoutId: Long,
        usedAssessment: Assessment?,
        today: LocalDate = LocalDate.now(),
        times: WorkoutTimes? = null,
        zone: ZoneId = ZoneId.systemDefault()
    ) {
        if (times == null) workoutRepository.completeWorkout(workoutId)
        else workoutRepository.completeWorkoutBetween(workoutId, times.startMillis, times.endMillis)
        // A backdated workout files no readiness row: today's assessment would land on the wrong day.
        if (usedAssessment != null && override.current() == null && shouldSaveReadiness(times, today, zone)) {
            readinessRepository.saveReadinessAssessment(
                date = today,
                input = usedAssessment.toReadinessInput(),
                assessment = usedAssessment.toReadinessAssessment()
            )
        }
    }
}

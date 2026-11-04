package com.autofit.domain.workout

import com.autofit.domain.readiness.Assessment
import com.autofit.domain.repository.ReadinessRepository
import com.autofit.domain.repository.WorkoutRepository
import java.time.LocalDate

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
    private val readinessRepository: ReadinessRepository
) {
    suspend operator fun invoke(workoutId: Long, usedAssessment: Assessment?, today: LocalDate = LocalDate.now()) {
        workoutRepository.completeWorkout(workoutId)
        if (usedAssessment != null) {
            readinessRepository.saveReadinessAssessment(
                date = today,
                input = usedAssessment.toReadinessInput(),
                assessment = usedAssessment.toReadinessAssessment()
            )
        }
    }
}

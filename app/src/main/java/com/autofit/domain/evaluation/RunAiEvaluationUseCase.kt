package com.autofit.domain.evaluation

import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.model.AiFailureReason
import com.autofit.domain.model.AiOutcome
import com.autofit.domain.repository.MasterExerciseRepository
import com.autofit.domain.routine.routineReminders
import com.autofit.domain.routine.weeklySetsByGroup
import kotlinx.coroutines.delay

/**
 * Debug-only routine evaluation runner: every fixed profile [runsPerProfile] times, one generation at a time, through
 * [RoutineEvaluationSource] (the real pipeline, no history). It only READS the exercise library (for the reminders) and
 * never saves a routine or touches the profile, the active routine or any other user data.
 *
 * Stops early on AUTH or RATE_LIMITED (more calls would fail the same way). Cancelling the coroutine stops it; the
 * caller gets the rows so far through [invoke]'s onRow, so a cancelled run can still be written.
 */
class RunAiEvaluationUseCase(
    private val source: RoutineEvaluationSource,
    private val masterExerciseRepository: MasterExerciseRepository,
    private val profiles: List<EvalProfile> = EVAL_PROFILES,
    private val runsPerProfile: Int = AutoFitConstants.EVAL_RUNS_PER_PROFILE,
    private val pauseMs: Long = AutoFitConstants.EVAL_PAUSE_MS,
    private val nanoTime: () -> Long = System::nanoTime,
    private val pause: suspend (Long) -> Unit = { delay(it) }
) {
    val plannedGenerations: Int get() = profiles.size * runsPerProfile

    suspend operator fun invoke(
        onProgress: (generation: Int, total: Int) -> Unit = { _, _ -> },
        onRow: (EvalRow) -> Unit = {}
    ): EvalResult {
        val infoByName = masterExerciseRepository.getAll().associateBy { it.name }
        val total = plannedGenerations
        val rows = mutableListOf<EvalRow>()
        var generation = 0
        for (eval in profiles) {
            for (run in 1..runsPerProfile) {
                if (generation > 0) pause(pauseMs)
                generation++
                onProgress(generation, total)

                val start = nanoTime()
                val trace = source.generateForEvaluation(eval.profile)
                val totalMs = (nanoTime() - start) / 1_000_000
                val row = toRow(eval, run, trace, totalMs, infoByName)
                rows += row
                onRow(row)

                val reason = (trace.outcome as? AiOutcome.Failure)?.reason
                if (reason != null && reason in STOP_REASONS) {
                    return EvalResult(rows, total, stoppedReason = reason.name)
                }
            }
        }
        return EvalResult(rows, total)
    }

    private fun toRow(
        eval: EvalProfile,
        run: Int,
        trace: GenerationTrace,
        totalMs: Long,
        infoByName: Map<String, com.autofit.domain.model.MasterExercise>
    ): EvalRow {
        val base = EvalRow(
            profileId = eval.id,
            run = run,
            promptVersion = trace.promptVersion,
            attempts = trace.attempts.size,
            outcome = when (val o = trace.outcome) {
                is AiOutcome.Success -> EvalRow.OUTCOME_OK
                is AiOutcome.Failure -> o.reason.name
            },
            firstIssueTypes = trace.firstIssueTypes,
            rejectedName = (trace.outcome as? AiOutcome.Failure)?.rejectedName,
            nameRejection = trace.attempts.lastOrNull()?.nameRejection,
            calls = trace.attempts,
            totalDurationMs = totalMs
        )
        val routine = (trace.outcome as? AiOutcome.Success)?.data ?: return base
        return base.copy(
            dayCount = routine.days.size,
            itemsPerDay = routine.days.map { it.exercises.size },
            weeklySetsByGroup = weeklySetsByGroup(routine, infoByName),
            reminderKinds = routineReminders(routine, eval.profile, infoByName).map { it.kind }
        )
    }
}

/** Failures that would repeat on every later call (bad credential, not a tester, rate or monthly limit): stop the run. */
private val STOP_REASONS = setOf(
    AiFailureReason.AUTH, AiFailureReason.RATE_LIMITED, AiFailureReason.NOT_A_TESTER, AiFailureReason.MONTHLY_LIMIT
)

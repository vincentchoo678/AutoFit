package com.autofit.domain.evaluation

import com.autofit.domain.model.AiOutcome
import com.autofit.domain.model.GeneratedRoutine
import com.autofit.domain.model.UserProfile
import com.autofit.domain.routine.ReminderKind

// Debug-only routine evaluation (docs/ai-evaluation-spec.md). Pure models: no Android, no data-layer types.

/** Which name guardrail rejected a routine: an invented name, or a real exercise outside the profile's allowed lists. */
enum class NameRejection { NOT_IN_MASTER_LIST, OUTSIDE_ALLOWED_LIST }

/** One AI call of a generation. Counts and labels only. [outcome] is "OK" or an [com.autofit.domain.model.AiFailureReason] name. */
data class AttemptTrace(
    val inputTokens: Int?,
    val outputTokens: Int?,
    val durationMs: Long?,
    val outcome: String,
    val nameRejection: NameRejection? = null
)

/** What the real generation pipeline did for one request, attempt by attempt (1, or 2 after a structure repair). */
data class GenerationTrace(
    val outcome: AiOutcome<GeneratedRoutine>,
    val attempts: List<AttemptTrace>,
    /** Structure issue types of the FIRST attempt (empty when it passed the structure checks). */
    val firstIssueTypes: List<String>,
    val promptVersion: String
)

/**
 * The seam into the SAME pipeline as normal generation (client, parse, structure checks, name guardrails, one repair),
 * but with the caller's profile and NO workout history. Implementations never save anything.
 */
interface RoutineEvaluationSource {
    suspend fun generateForEvaluation(profile: UserProfile): GenerationTrace
}

data class EvalProfile(val id: String, val profile: UserProfile)

/** One generation of the evaluation run (one CSV row). Routine metrics are null / empty unless the routine was accepted. */
data class EvalRow(
    val profileId: String,
    val run: Int,
    val promptVersion: String,
    val attempts: Int,
    /** "OK" or the final failure reason name. */
    val outcome: String,
    val firstIssueTypes: List<String>,
    val rejectedName: String?,
    val nameRejection: NameRejection?,
    val calls: List<AttemptTrace>,
    val totalDurationMs: Long,
    val dayCount: Int? = null,
    val itemsPerDay: List<Int> = emptyList(),
    val weeklySetsByGroup: Map<String, Int> = emptyMap(),
    val reminderKinds: List<ReminderKind> = emptyList()
) {
    val ok: Boolean get() = outcome == OUTCOME_OK

    companion object {
        const val OUTCOME_OK = "OK"
    }
}

/** [stoppedReason]: null when every generation ran; else AUTH / RATE_LIMITED / NOT_A_TESTER / MONTHLY_LIMIT / CANCELLED. */
data class EvalResult(val rows: List<EvalRow>, val plannedGenerations: Int, val stoppedReason: String? = null)

/** Writes the run's CSV + summary (data layer, debug only). Returns the base file name, e.g. `ai_eval_20261113_1405`. */
interface EvaluationReportWriter {
    fun write(result: EvalResult): String
}

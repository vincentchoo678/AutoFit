package com.autofit.data.repository

import android.util.Log
import com.autofit.BuildConfig
import com.autofit.data.ai.AiClient
import com.autofit.data.ai.AiUsageLog
import com.autofit.data.ai.prompt.ROUTINE_PROMPT_VERSION
import com.autofit.data.ai.RoutinePayloadBuilder
import com.autofit.data.ai.dto.RoutineGenerationRequestPayload
import com.autofit.data.mapper.toDomainOrNull
import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.evaluation.AttemptTrace
import com.autofit.domain.evaluation.GenerationTrace
import com.autofit.domain.evaluation.NameRejection
import com.autofit.domain.evaluation.RoutineEvaluationSource
import com.autofit.domain.routine.ValidateRoutineStructureUseCase
import com.autofit.domain.routine.repairNote
import com.autofit.domain.model.AiFailureReason
import com.autofit.domain.model.AiOutcome
import com.autofit.domain.model.GeneratedRoutine
import com.autofit.domain.model.UserProfile
import com.autofit.domain.repository.CloudAiRepository
import com.autofit.domain.validation.ValidateGeneratedRoutineUseCase

class CloudAiRepositoryImpl(
    private val aiClient: AiClient,
    private val payloadBuilder: RoutinePayloadBuilder,
    private val validateGeneratedRoutine: ValidateGeneratedRoutineUseCase,
    private val validateStructure: ValidateRoutineStructureUseCase = ValidateRoutineStructureUseCase(),
    /** Diagnostics only: the repair note text, never the payload or profile. Shows in the same logcat filter as the client. */
    private val log: (String) -> Unit = { if (BuildConfig.DEBUG) Log.w("ClaudeAiClient", it) },
    /** Debug builds only (null in release): token counts per attempt, never content. */
    private val usageLog: AiUsageLog? = null
) : CloudAiRepository, RoutineEvaluationSource {

    /**
     * Order: parse, structure checks, name guardrails (master list, allowed lists), success.
     *
     * A STRUCTURE failure gets ONE automatic repair: the same request plus a short note listing the broken rules
     * ([AutoFitConstants.MAX_GENERATION_ATTEMPTS] attempts in total). A second structure failure is returned as
     * INVALID_ROUTINE_STRUCTURE. Network failures and unreadable answers are not retried here, and a hallucinated or
     * out-of-equipment NAME is never retried: it stays fail-closed, exactly as before.
     */
    override suspend fun generateRoutine(profile: UserProfile): AiOutcome<GeneratedRoutine> {
        // Token-pruned payload - see RoutinePayloadBuilder for the enforcement details.
        val payload = payloadBuilder.buildRoutineGenerationPayload(profile)
        return runPipeline(payload, profile, CALL_TYPE_ROUTINE).outcome
    }

    /**
     * Debug evaluation only: the SAME pipeline as [generateRoutine] with the caller's fixed profile and an EMPTY
     * recentWorkouts (reproducible; the owner's history is never read). Nothing is saved here or anywhere downstream.
     * Usage lines are logged as [CALL_TYPE_EVAL] so evaluation calls never mix into the normal usage numbers.
     */
    override suspend fun generateForEvaluation(profile: UserProfile): GenerationTrace {
        val payload = payloadBuilder.buildRoutineGenerationPayload(profile, includeRecentWorkouts = false)
        return runPipeline(payload, profile, CALL_TYPE_EVAL)
    }

    private suspend fun runPipeline(payload: RoutineGenerationRequestPayload, profile: UserProfile, callType: String): GenerationTrace {
        val attempts = mutableListOf<AttemptTrace>()
        var firstIssueTypes: List<String> = emptyList()
        fun trace(outcome: AiOutcome<GeneratedRoutine>) = GenerationTrace(outcome, attempts.toList(), firstIssueTypes, "v$ROUTINE_PROMPT_VERSION")

        var repairNote: String? = null
        var structureFailure: AiOutcome.Failure? = null
        for (attempt in 1..AutoFitConstants.MAX_GENERATION_ATTEMPTS) {
            val outcome = generateOnce(payload, profile, repairNote, attempt, callType, attempts)
            if (outcome is Attempt.Done) return trace(outcome.result)
            outcome as Attempt.StructureProblem
            if (attempt == 1) firstIssueTypes = outcome.issueTypes
            structureFailure = outcome.failure
            repairNote = outcome.note
            // Only when a repair call will actually follow.
            if (attempt < AutoFitConstants.MAX_GENERATION_ATTEMPTS) log("DEBUG repair: ${outcome.note}")
        }
        return trace(structureFailure ?: AiOutcome.Failure(AiFailureReason.UNKNOWN, "No attempt was made"))
    }

    private sealed interface Attempt {
        data class Done(val result: AiOutcome<GeneratedRoutine>) : Attempt
        data class StructureProblem(val failure: AiOutcome.Failure, val note: String, val issueTypes: List<String>) : Attempt
    }

    private suspend fun generateOnce(
        payload: RoutineGenerationRequestPayload,
        profile: UserProfile,
        repairNote: String?,
        attempt: Int,
        callType: String,
        attempts: MutableList<AttemptTrace>
    ): Attempt {
        val networkOutcome = aiClient.generateRoutine(payload, repairNote)
        val usage = networkOutcome.usage
        // Every path below calls this exactly once: one usage line and one trace entry per AI call.
        fun logUsage(outcome: String, nameRejection: NameRejection? = null) {
            usageLog?.record(callType, "v$ROUTINE_PROMPT_VERSION", attempt, usage, outcome)
            attempts += AttemptTrace(usage?.inputTokens, usage?.outputTokens, usage?.durationMs, outcome, nameRejection)
        }
        if (networkOutcome is AiOutcome.Failure) {
            logUsage(networkOutcome.reason.name)
            return Attempt.Done(networkOutcome)
        }

        val routine = (networkOutcome as AiOutcome.Success).data.toDomainOrNull()
            ?: return Attempt.Done(AiOutcome.Failure(AiFailureReason.INVALID_RESPONSE, "The AI used an unknown item kind or effort.", usage = usage))
                .also { logUsage(AiFailureReason.INVALID_RESPONSE.name) }

        // Hard structure rules, fail-closed on the whole routine (principles [H]).
        val issues = validateStructure(routine, profile.daysPerWeek)
        if (issues.isNotEmpty()) {
            val note = repairNote(issues)
            logUsage(AiFailureReason.INVALID_ROUTINE_STRUCTURE.name)
            return Attempt.StructureProblem(
                AiOutcome.Failure(AiFailureReason.INVALID_ROUTINE_STRUCTURE, note), note,
                issueTypes = issues.map { it::class.simpleName ?: "Unknown" }.distinct()
            )
        }

        // Hallucination guardrail — fail-closed on the whole routine.
        val validation = validateGeneratedRoutine(routine)
        if (!validation.isFullyValid) {
            logUsage(AiFailureReason.HALLUCINATED_EXERCISE.name, NameRejection.NOT_IN_MASTER_LIST)
            return Attempt.Done(
                AiOutcome.Failure(
                    AiFailureReason.HALLUCINATED_EXERCISE,
                    "Generated routine contained unrecognized exercises: " +
                        validation.rejectedExerciseNames.joinToString(),
                    rejectedName = validation.rejectedExerciseNames.firstOrNull()
                )
            )
        }

        // Equipment guardrail, also fail-closed: a REAL exercise the user can't perform (e.g. a
        // cable move for a home user) is rejected with the whole routine, never dropped or swapped.
        val allowedStrength = payload.allowedExercises.map { it.lowercase() }.toSet()
        val allowedCardio = payload.allowedCardio.map { it.lowercase() }.toSet()
        // A strength item must come from allowedExercises and a cardio item from allowedCardio.
        val outsideEquipment = routine.days
            .flatMap { it.exercises }
            .filter { it.exerciseName.lowercase() !in (if (it.isCardio) allowedCardio else allowedStrength) }
            .map { it.exerciseName }
            .distinct()
        if (outsideEquipment.isNotEmpty()) {
            logUsage(AiFailureReason.HALLUCINATED_EXERCISE.name, NameRejection.OUTSIDE_ALLOWED_LIST)
            return Attempt.Done(
                AiOutcome.Failure(
                    AiFailureReason.HALLUCINATED_EXERCISE,
                    "Generated routine used exercises outside your available equipment: " +
                        outsideEquipment.joinToString(),
                    rejectedName = outsideEquipment.firstOrNull()
                )
            )
        }

        logUsage("OK")
        // Only AFTER every check passed: store each exercise under the library's own name (case only; the name was
        // already matched to exactly one master row), so "barbell bench press" is saved as "Barbell Bench Press".
        val canonical = routine.copy(
            days = routine.days.map { day ->
                day.copy(exercises = day.exercises.map { ex ->
                    ex.copy(exerciseName = validation.canonicalNames[ex.exerciseName.lowercase()] ?: ex.exerciseName)
                })
            }
        )
        return Attempt.Done(AiOutcome.Success(canonical, usage))
    }

    companion object {
        /** `call_type` in ai_usage.csv for normal generation. */
        const val CALL_TYPE_ROUTINE = "routine"

        /** `call_type` for the debug evaluation runner, kept apart so nfr-evidence.md usage numbers stay clean. */
        const val CALL_TYPE_EVAL = "routine_eval"
    }
}

package com.autofit.domain.repository

import com.autofit.domain.model.DailyReadinessRecord
import com.autofit.domain.model.ReadinessAssessment
import com.autofit.domain.model.ReadinessInput
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

/**
 * Persists and retrieves readiness evaluations. Note this repository does
 * NOT run [com.autofit.domain.readiness.EvaluateReadinessUseCase] itself —
 * that pure calculation stays the caller's responsibility (ViewModel or an
 * application-level orchestrator). This repository's job is purely
 * persistence: saving a computed assessment alongside its raw inputs, and
 * maintaining the consecutive-RED streak.
 */
interface ReadinessRepository {

    /**
     * Persists today's readiness evaluation and returns the record with its
     * computed streak. [input] is required (not just [assessment]) because
     * the raw RHR/baseline values are stored for historical/audit purposes,
     * not just the derived deviation percentage.
     *
     * Streak rule: if [assessment].level == RED, streak = previous streak + 1;
     * otherwise the streak resets to 0.
     */
    suspend fun saveReadinessAssessment(
        date: LocalDate,
        input: ReadinessInput,
        assessment: ReadinessAssessment
    ): DailyReadinessRecord

    suspend fun getAssessmentForDate(date: LocalDate): DailyReadinessRecord?

    suspend fun getLatestAssessment(): DailyReadinessRecord?

    /** Current consecutive-RED streak. Returns 0 if readiness has never been evaluated. */
    suspend fun getConsecutiveRedFlagsStreak(): Int

    fun observeRecentHistory(limit: Int): Flow<List<DailyReadinessRecord>>
}

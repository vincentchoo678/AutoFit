package com.autofit.data.repository

import com.autofit.data.local.dao.ReadinessHistoryDao
import com.autofit.data.local.entity.ReadinessHistoryEntity
import com.autofit.data.mapper.toDb
import com.autofit.data.mapper.toDomain
import com.autofit.domain.model.DailyReadinessRecord
import com.autofit.domain.model.ReadinessAssessment
import com.autofit.domain.model.ReadinessInput
import com.autofit.domain.model.ReadinessLevel
import com.autofit.domain.repository.ReadinessRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate

class ReadinessRepositoryImpl(
    private val readinessHistoryDao: ReadinessHistoryDao
) : ReadinessRepository {

    override suspend fun saveReadinessAssessment(
        date: LocalDate,
        input: ReadinessInput,
        assessment: ReadinessAssessment
    ): DailyReadinessRecord {
        // --- Streak calculation ---
        // Read the streak as of the most recent existing evaluation (not
        // necessarily "yesterday" — if the user skips a day of evaluation,
        // this treats the streak as consecutive EVALUATIONS, not strictly
        // consecutive CALENDAR days. That's an intentional simplification
        // for FYP scope; tightening it to calendar-day-contiguous would
        // mean comparing `date` against the previous row's date and
        // resetting on any gap.
        val previousStreak = readinessHistoryDao.getLatestConsecutiveRedFlagsStreak() ?: 0
        val newStreak = if (assessment.level == ReadinessLevel.RED) previousStreak + 1 else 0

        val baselineAvg = input.sevenDayRhrBaseline
            .takeIf { it.isNotEmpty() }
            ?.average()
            ?.toFloat()

        val entity = ReadinessHistoryEntity(
            dateEpochDay = date.toEpochDay(),
            todayRhr = input.todayRhr,
            sevenDayRhrBaselineAvg = baselineAvg,
            targetRir = input.targetRir,
            actualRir = input.actualRir,
            evaluatedFlag = assessment.level.toDb(),
            usedFallback = assessment.usedFallback,
            consecutiveRedFlags = newStreak,
            createdAtMillis = System.currentTimeMillis(),
            checkIn = (assessment.checkIn ?: input.checkIn)?.toDb()
        )

        // REPLACE semantics on the DAO mean re-evaluating today overwrites,
        // rather than duplicates, today's row.
        readinessHistoryDao.upsert(entity)

        return DailyReadinessRecord(
            date = date,
            assessment = assessment,
            consecutiveRedFlags = newStreak
        )
    }

    override suspend fun getAssessmentForDate(date: LocalDate): DailyReadinessRecord? {
        return readinessHistoryDao.getByDate(date.toEpochDay())?.toDomain()
    }

    override suspend fun getLatestAssessment(): DailyReadinessRecord? {
        return readinessHistoryDao.getLatest()?.toDomain()
    }

    override suspend fun getConsecutiveRedFlagsStreak(): Int {
        return readinessHistoryDao.getLatestConsecutiveRedFlagsStreak() ?: 0
    }

    override fun observeRecentHistory(limit: Int): Flow<List<DailyReadinessRecord>> {
        return readinessHistoryDao.observeRecentHistory(limit).map { entities ->
            entities.map { it.toDomain() }
        }
    }
}

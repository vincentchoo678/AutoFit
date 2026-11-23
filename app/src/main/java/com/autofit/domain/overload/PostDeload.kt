package com.autofit.domain.overload

import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.model.DailyReadinessRecord
import com.autofit.domain.model.ReadinessLevel
import java.time.LocalDate

/** A completed session of one exercise: its workout id and the local date it was trained on. */
data class SessionRef(val workoutId: Long, val date: LocalDate)

/**
 * post-deload 2.1: a session was a deload when that day's readiness row was Red with a deload streak (the same test
 * CalculateProgressiveOverloadUseCase uses). No row for the day = not a deload.
 */
fun isDeloadSession(record: DailyReadinessRecord?): Boolean =
    record != null && record.assessment.level == ReadinessLevel.RED &&
        record.consecutiveRedFlags >= AutoFitConstants.CONSECUTIVE_RED_FLAGS_FOR_DELOAD

/**
 * post-deload 2.2: the session the next prescription works from. WHY: a deload is planned recovery, not a drop in
 * performance, so its lighter, shorter sets must not become the reference (they would compound the cut). Deload
 * sessions are skipped; when every session was a deload, the newest is kept (today's behaviour). Null = no session.
 *
 * @param sessionsNewestFirst completed sessions of ONE exercise, newest first.
 * @param readinessOn the saved readiness row for a date (null when there is none).
 */
suspend fun selectReferenceSession(
    sessionsNewestFirst: List<SessionRef>,
    readinessOn: suspend (LocalDate) -> DailyReadinessRecord?
): SessionRef? {
    for (session in sessionsNewestFirst) {
        if (!isDeloadSession(readinessOn(session.date))) return session
    }
    return sessionsNewestFirst.firstOrNull()
}

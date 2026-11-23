package com.autofit.domain.overload

import com.autofit.domain.model.DailyReadinessRecord
import java.time.LocalDate

/** A completed session of one exercise: its workout id and the local date it was trained on. */
data class SessionRef(val workoutId: Long, val date: LocalDate)

/** STUB (post-deload failing tests). */
fun isDeloadSession(record: DailyReadinessRecord?): Boolean = false

/** STUB (post-deload failing tests). */
suspend fun selectReferenceSession(
    sessionsNewestFirst: List<SessionRef>,
    readinessOn: suspend (LocalDate) -> DailyReadinessRecord?
): SessionRef? = sessionsNewestFirst.firstOrNull()

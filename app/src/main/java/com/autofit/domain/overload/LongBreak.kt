package com.autofit.domain.overload

import com.autofit.domain.common.AutoFitConstants
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * Whole calendar days (in [zone]) between the previous completed session and now; never negative.
 * Calendar days, not 24 h blocks, so a session at 23:00 and a workout at 07:00 the next day count as 1 day.
 */
fun daysBetween(completedAtMillis: Long, nowMillis: Long, zone: ZoneId): Int {
    val then: LocalDate = Instant.ofEpochMilli(completedAtMillis).atZone(zone).toLocalDate()
    val now: LocalDate = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
    return ChronoUnit.DAYS.between(then, now).toInt().coerceAtLeast(0)
}

/** "Back after 15 days: same as last time today." */
fun longBreakHoldText(days: Int): String = "Back after $days days: same as last time today."

/** "Back after 30 days: load reduced 10% to ease back in." (the percent follows the constant) */
fun longBreakReduceText(days: Int): String =
    "Back after $days days: load reduced ${kotlin.math.abs(AutoFitConstants.LAYOFF_REDUCTION_PERCENT).toInt()}% to ease back in."

package com.autofit.domain.routine

import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Test
import org.junit.Assert.assertEquals

class RoutineHomeTest {
    private val zone = ZoneId.of("Asia/Kuala_Lumpur")
    private fun at(y: Int, m: Int, d: Int, h: Int, min: Int = 0) =
        ZonedDateTime.of(y, m, d, h, min, 0, 0, zone).toInstant().toEpochMilli()

    private val now = at(2026, 6, 30, 12)
    private fun daysBefore(n: Long) = now - n * 86_400_000L // same wall time, n days earlier (no DST in KL)

    @Test fun sameDateDifferentHours_isToday() =
        assertEquals("Today", formatRelativeDay(at(2026, 6, 30, 0, 1), at(2026, 6, 30, 23, 59), zone))

    @Test fun justBeforeMidnight_isYesterday() =
        assertEquals("Yesterday", formatRelativeDay(at(2026, 6, 29, 23, 59), at(2026, 6, 30, 0, 1), zone))

    @Test fun justAfterMidnight_isToday() =
        assertEquals("Today", formatRelativeDay(at(2026, 6, 30, 0, 1), at(2026, 6, 30, 0, 2), zone))

    @Test fun twoDays() = assertEquals("2 days ago", formatRelativeDay(daysBefore(2), now, zone))
    @Test fun thirteenDays() = assertEquals("13 days ago", formatRelativeDay(daysBefore(13), now, zone))
    @Test fun fourteenDays() = assertEquals("2 weeks ago", formatRelativeDay(daysBefore(14), now, zone))
    @Test fun fiftyNineDays() = assertEquals("8 weeks ago", formatRelativeDay(daysBefore(59), now, zone))
    @Test fun sixtyDays() = assertEquals("2 months ago", formatRelativeDay(daysBefore(60), now, zone))
    @Test fun futureTime_isToday() = assertEquals("Today", formatRelativeDay(now + 3 * 86_400_000L, now, zone))

    private fun names(n: Int) = (1..n).map { "E$it" }
    @Test fun summarizeEmpty() = assertEquals("No exercises", summarizeExercises(emptyList()))
    @Test fun summarizeOne() = assertEquals("E1", summarizeExercises(names(1)))
    @Test fun summarizeThree() = assertEquals("E1, E2, E3", summarizeExercises(names(3)))
    @Test fun summarizeFour() = assertEquals("E1, E2, E3, +1 more", summarizeExercises(names(4)))
    @Test fun summarizeTen() = assertEquals("E1, E2, E3, +7 more", summarizeExercises(names(10)))
}

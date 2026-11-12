package com.autofit.domain.history

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ProgressRangeTest {
    private val today = LocalDate.of(2026, 11, 10)
    private fun d(y: Int, m: Int, day: Int) = LocalDate.of(y, m, day)

    // ------------------------------------------------------------------ range filter

    @Test fun defaultRange_isThreeMonths() = assertEquals(ProgressRange.THREE_MONTHS, ProgressRange.DEFAULT)

    @Test fun presetRanges_endTodayAndStartMonthsEarlier() {
        assertEquals(DateBounds(d(2026, 10, 10), today), rangeBounds(ProgressRange.ONE_MONTH, today, null))
        assertEquals(DateBounds(d(2026, 8, 10), today), rangeBounds(ProgressRange.THREE_MONTHS, today, null))
        assertEquals(DateBounds(d(2026, 5, 10), today), rangeBounds(ProgressRange.SIX_MONTHS, today, null))
        assertEquals(DateBounds(d(2025, 11, 10), today), rangeBounds(ProgressRange.ONE_YEAR, today, null))
    }

    @Test fun allStartsAtTheEarliestSession_orTodayWithNoData() {
        assertEquals(DateBounds(d(2024, 2, 1), today), rangeBounds(ProgressRange.ALL, today, d(2024, 2, 1)))
        assertEquals(DateBounds(today, today), rangeBounds(ProgressRange.ALL, today, null))
    }

    @Test fun customUsesTheChosenBounds() {
        val custom = DateBounds(d(2026, 1, 5), d(2026, 2, 5))
        assertEquals(custom, rangeBounds(ProgressRange.CUSTOM, today, null, custom))
    }

    @Test fun boundariesAreInclusive() {
        val b = rangeBounds(ProgressRange.ONE_MONTH, today, null)
        assertTrue(b.start in b)
        assertTrue(b.end in b)
        assertFalse(b.start.minusDays(1) in b)
        assertFalse(b.end.plusDays(1) in b)
        val days = listOf(b.start.minusDays(1), b.start, today, today.plusDays(1))
        assertEquals(listOf(b.start, today), days.inRange(b) { it })
    }

    @Test fun customRange_rejectsTheFuture_andFromAfterTo() {
        assertEquals(CustomRangeCheck.FutureDate, checkCustomRange(d(2026, 11, 1), today.plusDays(1), today))
        assertEquals(CustomRangeCheck.FutureDate, checkCustomRange(today.plusDays(1), today.plusDays(2), today))
        assertEquals(CustomRangeCheck.FromAfterTo, checkCustomRange(d(2026, 11, 9), d(2026, 11, 1), today))
        assertEquals(CustomRangeCheck.Ok(DateBounds(today, today)), checkCustomRange(today, today, today)) // from == to is fine
    }

    // ------------------------------------------------------------------ change %

    private fun v(day: Int, value: Double) = DatedValue(d(2026, 8, day), value)

    @Test fun change_sixtyToOneTwenty_isPlusOneHundred() {
        val c = changeOver(listOf(v(11, 60.0), v(20, 90.0), v(25, 120.0))) as Change.Value
        assertEquals(100.0, c.percent, 1e-9)
        assertEquals(d(2026, 8, 11), c.from)
        assertEquals(d(2026, 8, 25), c.to)
        assertEquals(ChangeTone.POSITIVE, changeTone(c.percent))
    }

    @Test fun change_usesFirstAndLastNotBestOrWorst() {
        val c = changeOver(listOf(v(1, 100.0), v(2, 150.0), v(3, 90.0))) as Change.Value
        assertEquals(-10.0, c.percent, 1e-9)
        assertEquals(ChangeTone.NEGATIVE, changeTone(c.percent))
    }

    @Test fun change_sameValue_isZeroAndNeutral() {
        val c = changeOver(listOf(v(1, 80.0), v(9, 80.0))) as Change.Value
        assertEquals(0.0, c.percent, 1e-9)
        assertEquals(ChangeTone.NEUTRAL, changeTone(c.percent))
        assertEquals(ChangeTone.NEUTRAL, changeTone(0.04)) // reads 0.0%
    }

    @Test fun change_oneSession_orFirstZero_isNotEnough_neverDividesByZero() {
        assertEquals(Change.NotEnoughSessions, changeOver(emptyList()))
        assertEquals(Change.NotEnoughSessions, changeOver(listOf(v(1, 50.0))))
        assertEquals(Change.NotEnoughSessions, changeOver(listOf(v(1, 0.0), v(2, 50.0))))
    }

    @Test fun spanCaption_withinOneYearAndUnderTwelveMonths_hasDayAndMonthOnly() {
        assertEquals("11 Aug - 10 Nov", spanCaption(d(2026, 8, 11), d(2026, 11, 10)))
        assertEquals("1 Jan - 31 Dec", spanCaption(d(2026, 1, 1), d(2026, 12, 31)))
        assertFalse(spanCaption(d(2026, 8, 11), d(2026, 11, 10)).contains("202"))
    }

    // Changed from "never a year": the year is now shown when the span is 12+ months or crosses a calendar year.
    @Test fun spanCaption_showsYears_whenTwelveMonthsOrMore() {
        assertEquals("11 Nov 2025 - 10 Nov 2026", spanCaption(d(2025, 11, 11), d(2026, 11, 10)))
        assertEquals("10 Nov 2025 - 10 Nov 2026", spanCaption(d(2025, 11, 10), d(2026, 11, 10))) // exactly 12 months
    }

    @Test fun spanCaption_showsYears_whenItCrossesACalendarYear() {
        assertEquals("20 Dec 2025 - 15 Feb 2026", spanCaption(d(2025, 12, 20), d(2026, 2, 15)))
    }

    @Test fun spanCaption_oneDayLessThanTwelveMonthsInOneYear_hasNoYear() {
        assertEquals("11 Jan - 10 Dec", spanCaption(d(2026, 1, 11), d(2026, 12, 10)))
    }
}

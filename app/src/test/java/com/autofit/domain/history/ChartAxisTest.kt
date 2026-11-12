package com.autofit.domain.history

import com.autofit.domain.common.AutoFitConstants
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ChartAxisTest {
    private val today = LocalDate.of(2026, 11, 10)
    private fun d(y: Int, m: Int, day: Int) = LocalDate.of(y, m, day)
    private val yearRegex = Regex("""\b(19|20)\d\d\b""")

    // ------------------------------------------------------------------ x ticks

    @Test fun oneMonth_hasAboutWeeklyDayMonthTicks() {
        val ticks = xTicks(rangeBounds(ProgressRange.ONE_MONTH, today, null))
        assertEquals(listOf("10 Oct", "17 Oct", "24 Oct", "31 Oct", "7 Nov"), ticks.map { it.label })
        assertEquals(0.0, ticks.first().fraction, 1e-9)
    }

    @Test fun threeMonths_hasOneTickPerMonth_includingTheStartMonth() {
        val ticks = xTicks(rangeBounds(ProgressRange.THREE_MONTHS, today, null))
        assertEquals(listOf("Aug", "Sep", "Oct", "Nov"), ticks.map { it.label })
        assertTrue(ticks.zipWithNext().all { (a, b) -> a.fraction < b.fraction })
    }

    @Test fun sixMonths_hasOneTickPerMonth() {
        val labels = xTicks(rangeBounds(ProgressRange.SIX_MONTHS, today, null)).map { it.label }
        assertEquals(listOf("May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov"), labels)
    }

    @Test fun oneYear_andAll_thinTheMonthTicks() {
        val year = xTicks(rangeBounds(ProgressRange.ONE_YEAR, today, null))
        assertTrue(year.size <= AutoFitConstants.CHART_MAX_MONTH_TICKS + 1)
        val allThreeYears = xTicks(rangeBounds(ProgressRange.ALL, today, d(2023, 11, 20)))
        assertTrue(allThreeYears.size <= AutoFitConstants.CHART_MAX_MONTH_TICKS + 1)
        assertTrue(allThreeYears.size >= 3)
    }

    @Test fun tickLabels_neverContainTheYear() {
        listOf(
            rangeBounds(ProgressRange.ONE_MONTH, today, null),
            rangeBounds(ProgressRange.THREE_MONTHS, today, null),
            rangeBounds(ProgressRange.ONE_YEAR, today, null),
            rangeBounds(ProgressRange.ALL, today, d(2022, 3, 3))
        ).forEach { b -> assertTrue(xTicks(b).none { yearRegex.containsMatchIn(it.label) }) }
    }

    @Test fun aOneDayRange_stillHasATick() {
        assertEquals(1, xTicks(DateBounds(today, today)).size)
    }

    // ------------------------------------------------------------------ year row

    @Test fun aRangeInsideOneYear_showsOneYearLabel_andNoDivider() {
        val row = yearRow(rangeBounds(ProgressRange.THREE_MONTHS, today, null))
        assertEquals(listOf(YearMark(2026, 0.0)), row.marks)
        assertTrue(row.dividers.isEmpty())
    }

    @Test fun yearRow_hasOneLabelPerCalendarYearSegment_withDividerAtJanuaryFirst() {
        val bounds = DateBounds(d(2025, 7, 1), d(2026, 11, 10))
        val row = yearRow(bounds)
        assertEquals(listOf(2025, 2026), row.marks.map { it.year })
        assertEquals(0.0, row.marks[0].fraction, 1e-9)
        val expected = fractionOf(d(2026, 1, 1), bounds)
        assertEquals(expected, row.marks[1].fraction, 1e-9)
        assertEquals(listOf(expected), row.dividers)
        assertTrue(expected in 0.0..1.0)
    }

    @Test fun yearRow_threeYears() {
        val row = yearRow(DateBounds(d(2024, 12, 20), d(2026, 2, 1)))
        assertEquals(listOf(2024, 2025, 2026), row.marks.map { it.year })
        assertEquals(2, row.dividers.size)
    }

    // ------------------------------------------------------------------ y axis

    private fun assertRound(step: Double) {
        // A "round" step is 1, 2, 2.5 or 5 times a power of ten.
        val mantissa = step / Math.pow(10.0, Math.floor(Math.log10(step)))
        assertTrue("step $step", listOf(1.0, 2.0, 2.5, 5.0, 10.0).any { Math.abs(it - mantissa) < 1e-6 })
    }

    @Test fun yAxis_hasFourOrFiveRoundTicks_thatBracketTheDataWithPadding() {
        val a = yAxis(62.5, 120.0)
        assertTrue(a.ticks.size in 4..5)
        assertRound(a.ticks[1] - a.ticks[0])
        assertTrue(a.min < 62.5)
        assertTrue(a.max > 120.0)
        assertEquals(a.ticks.first(), a.min, 0.0)
        assertEquals(a.ticks.last(), a.max, 0.0)
    }

    @Test fun yAxis_variousSeries_keepTheTickCountAndNeverTouchTheFrame() {
        listOf(0.5 to 3.0, 20.0 to 22.0, 100.0 to 1000.0, 7.0 to 7.5, 55.0 to 140.0, 3.0 to 4.0).forEach { (lo, hi) ->
            val a = yAxis(lo, hi)
            assertTrue("$lo-$hi: ${a.ticks}", a.ticks.size in 4..5)
            assertTrue("$lo-$hi", a.min < lo && a.max > hi)
        }
    }

    @Test fun yAxis_flatSeries_getsASensibleAxis() {
        val a = yAxis(80.0, 80.0)
        assertTrue(a.ticks.size in 4..5)
        assertTrue(a.min < 80.0 && a.max > 80.0)
        assertTrue(a.ticks.zipWithNext().all { (x, y) -> y > x })
        val zero = yAxis(0.0, 0.0)
        assertTrue(zero.max > 0.0)
        assertTrue(zero.ticks.size >= 2)
    }

    @Test fun yAxis_nonNegativeData_neverGetsANegativeTick() {
        assertTrue(yAxis(0.5, 2.0).ticks.all { it >= 0.0 })
    }

    // ------------------------------------------------------------------ label collisions

    private val gap = 8f

    @Test fun selectLabels_dropsALabelCloserThanTheGapToThePreviousDrawnOne() {
        val boxes = listOf(LabelBox(10f, 30f), LabelBox(45f, 30f), LabelBox(40f, 30f).copy(left = 46f), LabelBox(100f, 30f))
        // 10..40, next must start at 48 or later: 45 and 46 both collide (gap 8), 100 is clear.
        assertEquals(listOf(0, 3), selectLabels(boxes, 0f, 300f, gap))
    }

    @Test fun selectLabels_keepsALabelExactlyAtTheGap() {
        assertEquals(listOf(0, 1), selectLabels(listOf(LabelBox(10f, 30f), LabelBox(48f, 30f)), 0f, 300f, gap))
    }

    @Test fun selectLabels_neverDrawsAClippedLabel_atEitherEdge() {
        val boxes = listOf(LabelBox(-1f, 30f), LabelBox(100f, 30f), LabelBox(280f, 30f))
        assertEquals(listOf(1), selectLabels(boxes, 0f, 300f, gap)) // left < 0 and right > 300 are dropped
        assertEquals(listOf(0, 1), selectLabels(listOf(LabelBox(0f, 30f), LabelBox(270f, 30f)), 0f, 300f, gap)) // flush is fine
    }

    @Test fun selectLabels_theHigherPriorityLabelWins_evenIfItComesSecond() {
        val boxes = listOf(LabelBox(10f, 30f, priority = 0f), LabelBox(30f, 30f, priority = 1f), LabelBox(100f, 30f, priority = 0f))
        assertEquals(listOf(1, 2), selectLabels(boxes, 0f, 300f, gap))
        // Equal priority: the earlier label stays.
        assertEquals(listOf(0), selectLabels(listOf(LabelBox(10f, 30f), LabelBox(30f, 30f)), 0f, 300f, gap))
    }

    @Test fun selectLabels_aWinnerRechecksAgainstTheLabelBeforeTheOneItReplaced() {
        // B replaces A, but B still collides with the earlier label X (higher priority): B is dropped, X stays.
        val x = LabelBox(0f, 30f, priority = 5f)
        val a = LabelBox(40f, 30f, priority = 1f)
        val b = LabelBox(30f, 30f, priority = 2f)
        assertEquals(listOf(0), selectLabels(listOf(x, a, b), 0f, 300f, gap))
    }

    @Test fun rangeStartingOnThe11thOfNovember_neverShowsBothNovAndDecAtTheLeftEdge() {
        // 3M range 11 Nov - 11 Feb: ticks "Nov" (range start, x = 0) and "Dec" (1 Dec). Simulate a narrow plot where
        // the two labels would touch: real widths of ~28 px, 20 days of a 92-day range on a 100 px plot = ~22 px apart.
        val bounds = DateBounds(d(2026, 11, 11), d(2027, 2, 11))
        val ticks = xTicks(bounds)
        assertEquals(listOf("Nov", "Dec", "Jan", "Feb"), ticks.map { it.label })
        assertTrue(ticks.first().isRangeStart)
        val plotLeft = 40f
        val plotW = 100f
        val boxes = ticks.map { LabelBox(plotLeft + plotW * it.fraction.toFloat() - 14f, 28f, if (it.isRangeStart) 0f else 1f) }
        val drawn = selectLabels(boxes, 0f, 160f, gap).map { ticks[it].label }
        assertFalse("Nov" in drawn && "Dec" in drawn)
        assertTrue("Dec" in drawn) // the real month tick stays, the synthetic start label yields
        // Whatever is drawn is at least the gap apart.
        val chosen = selectLabels(boxes, 0f, 160f, gap).map { boxes[it] }
        assertTrue(chosen.zipWithNext().all { (p, q) -> q.left - (p.left + p.width) >= gap })
    }

    @Test fun rangeStartingOnThe11thOfNovember_withARoomyPlot_keepsBothLabels() {
        val ticks = xTicks(DateBounds(d(2026, 11, 11), d(2027, 2, 11)))
        val boxes = ticks.map { LabelBox(50f + 260f * it.fraction.toFloat() - 14f, 28f, if (it.isRangeStart) 0f else 1f) }
        assertEquals(listOf("Nov", "Dec", "Jan", "Feb"), selectLabels(boxes, 0f, 330f, gap).map { ticks[it].label })
    }

    @Test fun yearLabels_theNarrowerSegmentLosesWhenTwoWouldOverlap() {
        // Range 20 Dec 2025 - 10 Feb 2026 on a 200 px plot: 2025 owns 12 of 52 days, 2026 the rest. 2026's mark sits
        // 12/52 * 200 = ~46 px in; with a 60 px wide label for 2025 they overlap, and the narrower 2025 segment goes.
        val bounds = DateBounds(d(2025, 12, 20), d(2026, 2, 10))
        val row = yearRow(bounds)
        val span = bounds.spanDays.toDouble()
        val seg0 = row.marks[1].fraction - row.marks[0].fraction
        val seg1 = 1.0 - row.marks[1].fraction
        assertTrue(seg0 < seg1)
        val boxes = listOf(
            LabelBox(50f, 60f, priority = seg0.toFloat()),
            LabelBox(50f + 200f * row.marks[1].fraction.toFloat() + 4f, 60f, priority = seg1.toFloat())
        )
        assertEquals(listOf(1), selectLabels(boxes, 0f, 400f, gap))
        assertTrue(span > 0)
    }

    @Test fun yearLabels_bothStayWhenThereIsRoom() {
        val boxes = listOf(LabelBox(50f, 24f, priority = 0.5f), LabelBox(200f, 24f, priority = 0.5f))
        assertEquals(listOf(0, 1), selectLabels(boxes, 0f, 400f, gap))
    }

    // ------------------------------------------------------------------ scrubber

    @Test fun nearestIndex_snapsToTheClosestSession() {
        val xs = listOf(0.0, 0.2, 0.5, 1.0)
        assertEquals(0, nearestIndex(xs, 0.05))
        assertEquals(1, nearestIndex(xs, 0.3))
        assertEquals(2, nearestIndex(xs, 0.4))
        assertEquals(3, nearestIndex(xs, 5.0))
        assertEquals(0, nearestIndex(listOf(0.5, 0.5), 0.5)) // tie: the earlier one
        assertNull(nearestIndex(emptyList(), 0.3))
    }

    @Test fun readout_showsTheYear_andPr() {
        val text = readoutText("120.0 kg × 10", d(2026, 11, 10), isPr = false)
        assertEquals("120.0 kg × 10 - 10 Nov 2026", text)
        assertTrue(readoutText("120.0 kg × 10", d(2026, 11, 10), isPr = true).endsWith("PR"))
        assertFalse(text.contains("PR"))
    }

    @Test fun plainDots_hiddenAboveTheCap_butNotAtIt() {
        assertTrue(showPlainDots(AutoFitConstants.CHART_MAX_DOTS))
        assertFalse(showPlainDots(AutoFitConstants.CHART_MAX_DOTS + 1))
        assertFalse(showPlainDots(128))
    }
}

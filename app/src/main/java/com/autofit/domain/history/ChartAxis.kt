package com.autofit.domain.history

import com.autofit.domain.common.AutoFitConstants
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

// Axis, year row and scrubber maths for the progress chart. Pure Kotlin, no Android, JVM-tested.
// X positions are TIME-proportional: fraction 0.0 is the range start, 1.0 its end.

/** Where [date] sits inside [bounds] (0..1). A one-day range centres its points. */
fun fractionOf(date: LocalDate, bounds: DateBounds): Double {
    val span = bounds.spanDays
    if (span <= 0) return 0.5
    return (ChronoUnit.DAYS.between(bounds.start, date).toDouble() / span).coerceIn(0.0, 1.0)
}

/** [isRangeStart]: the extra label naming the month the range starts in. It yields to a real month tick when they collide. */
data class XTick(val date: LocalDate, val label: String, val fraction: Double, val isRangeStart: Boolean = false)

/**
 * A label to place, in pixels. [priority] decides who stays when two collide (higher wins; on a tie the earlier one
 * stays), for example an X tick's range-start flag or a year segment's width.
 */
data class LabelBox(val left: Float, val width: Float, val priority: Float = 0f)

/**
 * Which labels to draw, as indices into [boxes] (given left to right). A label is dropped when it would be clipped by
 * the left or right edge ([minX]..[maxX]) or would come closer than [gap] to the previous drawn label; nothing is
 * ever shifted or squeezed. Measured from real text widths by the caller.
 */
fun selectLabels(boxes: List<LabelBox>, minX: Float, maxX: Float, gap: Float): List<Int> {
    val kept = mutableListOf<Int>()
    for (i in boxes.indices) {
        val box = boxes[i]
        if (box.left < minX || box.left + box.width > maxX) continue
        var drop = false
        while (kept.isNotEmpty()) {
            val prev = boxes[kept.last()]
            if (box.left >= prev.left + prev.width + gap) break // clear of the previous drawn label
            if (box.priority > prev.priority) kept.removeAt(kept.lastIndex) else { drop = true; break }
        }
        if (!drop) kept += i
    }
    return kept
}

/**
 * X labels, never with a year. Up to ~1 month: about every week ("11 Oct"). Up to ~6 months: one per month
 * ("Sep"). Longer: month ticks thinned (every 2, 3, ... months) so they fit.
 */
fun xTicks(bounds: DateBounds): List<XTick> {
    val span = bounds.spanDays
    if (span <= AutoFitConstants.CHART_WEEKLY_MAX_DAYS) {
        val weekly = generateSequence(bounds.start) { it.plusDays(7) }.takeWhile { !it.isAfter(bounds.end) }
        return weekly.map { XTick(it, dayMonth(it), fractionOf(it, bounds)) }.toList()
    }
    val firstMonthStart = YearMonth.from(bounds.start).let { if (bounds.start.dayOfMonth == 1) it else it.plusMonths(1) }.atDay(1)
    val monthStarts = generateSequence(firstMonthStart) { it.plusMonths(1) }.takeWhile { !it.isAfter(bounds.end) }.toList()
    val step = if (span <= AutoFitConstants.CHART_MONTHLY_MAX_DAYS) 1
    else maxOf(2, ceil(monthStarts.size / AutoFitConstants.CHART_MAX_MONTH_TICKS.toDouble()).toInt())
    val ticks = monthStarts.filterIndexed { i, _ -> i % step == 0 }
        .map { XTick(it, monthShort(it), fractionOf(it, bounds)) }.toMutableList()
    // Name the month the range starts in ("Aug") when it is not just a few days long, like the reference chart.
    val gap = ticks.firstOrNull()?.let { ChronoUnit.DAYS.between(bounds.start, it.date) } ?: Long.MAX_VALUE
    if (bounds.start.dayOfMonth != 1 && gap >= AutoFitConstants.CHART_START_TICK_MIN_GAP_DAYS) {
        ticks.add(0, XTick(bounds.start, monthShort(bounds.start), 0.0, isRangeStart = true))
    }
    return ticks
}

data class YearMark(val year: Int, val fraction: Double)

/** [marks]: one label per calendar-year segment in range (the first segment included). [dividers]: Jan 1 positions. */
data class YearRow(val marks: List<YearMark>, val dividers: List<Double>)

fun yearRow(bounds: DateBounds): YearRow {
    val marks = mutableListOf(YearMark(bounds.start.year, 0.0))
    val dividers = mutableListOf<Double>()
    for (year in bounds.start.year + 1..bounds.end.year) {
        val f = fractionOf(LocalDate.of(year, 1, 1), bounds)
        marks += YearMark(year, f)
        dividers += f
    }
    return YearRow(marks, dividers)
}

data class YAxis(val ticks: List<Double>, val min: Double, val max: Double)

/**
 * 4 or 5 round ticks (1, 2, 2.5 or 5 times a power of ten) that bracket the data with padding, so the line never
 * touches the frame. A flat series (all equal) still gets a sensible axis. Non-negative data never gets a negative tick.
 */
fun yAxis(minValue: Double, maxValue: Double): YAxis {
    val range = maxValue - minValue
    val pad = if (range > 1e-9) range * AutoFitConstants.CHART_Y_PAD_FRACTION
    else (abs(maxValue) * AutoFitConstants.CHART_Y_PAD_FRACTION).takeIf { it > 1e-9 } ?: 1.0
    var lo = minValue - pad
    val hi = maxValue + pad
    if (minValue >= 0.0 && lo < 0.0) lo = 0.0

    val rawStep = (hi - lo) / (AutoFitConstants.CHART_Y_TICKS_MAX - 1)
    val base = 10.0.pow(floor(log10(rawStep)).toInt() - 1)
    val steps = (0..3).flatMap { e -> listOf(1.0, 2.0, 2.5, 5.0).map { it * base * 10.0.pow(e) } }.sorted()

    data class Candidate(val step: Double, val firstIndex: Long, val count: Int)
    val candidates = steps.map { step ->
        val firstIndex = floor(lo / step + 1e-9).toLong()
        val lastIndex = ceil(hi / step - 1e-9).toLong()
        Candidate(step, firstIndex, (lastIndex - firstIndex + 1).toInt())
    }
    val best = candidates.firstOrNull { it.count in AutoFitConstants.CHART_Y_TICKS_MIN..AutoFitConstants.CHART_Y_TICKS_MAX }
        ?: candidates.firstOrNull { it.count <= AutoFitConstants.CHART_Y_TICKS_MAX }
        ?: candidates.last()
    val ticks = (0 until best.count).map { (best.firstIndex + it) * best.step }
    return YAxis(ticks, ticks.first(), ticks.last())
}

/** Index of the position closest to [touch] (all 0..1); the earlier one wins a tie. Null when there are none. */
fun nearestIndex(fractions: List<Double>, touch: Double): Int? =
    fractions.indices.minByOrNull { abs(fractions[it] - touch) }

/** Plain dots are hidden above [AutoFitConstants.CHART_MAX_DOTS] visible sessions; PR rings are always drawn. */
fun showPlainDots(visibleSessions: Int): Boolean = visibleSessions <= AutoFitConstants.CHART_MAX_DOTS

/** "120.0 kg x 10 - 10 Nov 2026", plus " - PR" when it is a personal record. */
fun readoutText(detail: String, date: LocalDate, isPr: Boolean): String =
    "$detail - ${dayMonthYear(date)}" + if (isPr) " - PR" else ""

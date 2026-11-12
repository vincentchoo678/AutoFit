package com.autofit.domain.history

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.roundToLong

// Range and % change behind the Exercise progress screen. Pure Kotlin, no Android, JVM-tested.

enum class ProgressRange(val label: String) {
    ONE_MONTH("1M"),
    THREE_MONTHS("3M"),
    SIX_MONTHS("6M"),
    ONE_YEAR("1Y"),
    ALL("All"),
    CUSTOM("Custom");

    companion object {
        /** The screen opens on this range every time (not persisted). */
        val DEFAULT = THREE_MONTHS
    }
}

/** Inclusive on both ends. */
data class DateBounds(val start: LocalDate, val end: LocalDate) {
    operator fun contains(date: LocalDate): Boolean = !date.isBefore(start) && !date.isAfter(end)
    val spanDays: Long get() = ChronoUnit.DAYS.between(start, end)
}

/**
 * The window for [range]: ends [today], starts 1/3/6/12 months earlier. ALL starts at [earliest] (today when there is
 * no data); CUSTOM uses [custom] (the default range if none is chosen yet).
 */
fun rangeBounds(range: ProgressRange, today: LocalDate, earliest: LocalDate?, custom: DateBounds? = null): DateBounds = when (range) {
    ProgressRange.ONE_MONTH -> DateBounds(today.minusMonths(1), today)
    ProgressRange.THREE_MONTHS -> DateBounds(today.minusMonths(3), today)
    ProgressRange.SIX_MONTHS -> DateBounds(today.minusMonths(6), today)
    ProgressRange.ONE_YEAR -> DateBounds(today.minusYears(1), today)
    ProgressRange.ALL -> DateBounds(earliest?.takeIf { !it.isAfter(today) } ?: today, today)
    ProgressRange.CUSTOM -> custom ?: DateBounds(today.minusMonths(3), today)
}

sealed interface CustomRangeCheck {
    data class Ok(val bounds: DateBounds) : CustomRangeCheck
    /** The picker cannot select the future, but the rule is also enforced here. */
    data object FutureDate : CustomRangeCheck
    data object FromAfterTo : CustomRangeCheck
}

fun checkCustomRange(from: LocalDate, to: LocalDate, today: LocalDate): CustomRangeCheck = when {
    from.isAfter(today) || to.isAfter(today) -> CustomRangeCheck.FutureDate
    from.isAfter(to) -> CustomRangeCheck.FromAfterTo
    else -> CustomRangeCheck.Ok(DateBounds(from, to))
}

/** A session value on its local day. */
data class DatedValue(val date: LocalDate, val value: Double)

fun <T> List<T>.inRange(bounds: DateBounds, dateOf: (T) -> LocalDate): List<T> = filter { dateOf(it) in bounds }

sealed interface Change {
    /** [percent] is (last - first) / first x 100 over the sessions inside the range, which started on [from] and ended on [to]. */
    data class Value(val percent: Double, val from: LocalDate, val to: LocalDate) : Change

    /** Fewer than 2 sessions in the range, or a first value of 0 (never a division by zero). */
    data object NotEnoughSessions : Change
}

/** [valuesOldestFirst] are the sessions inside the range. */
fun changeOver(valuesOldestFirst: List<DatedValue>): Change {
    if (valuesOldestFirst.size < 2) return Change.NotEnoughSessions
    val first = valuesOldestFirst.first()
    val last = valuesOldestFirst.last()
    if (first.value == 0.0) return Change.NotEnoughSessions
    return Change.Value((last.value - first.value) / first.value * 100.0, first.date, last.date)
}

enum class ChangeTone { NEUTRAL, POSITIVE, NEGATIVE }

/** Judged on the rounded one-decimal value, so a "0.0%" reading is always neutral. */
fun changeTone(percent: Double): ChangeTone {
    val tenths = (percent * 10).roundToLong()
    return when {
        tenths > 0 -> ChangeTone.POSITIVE
        tenths < 0 -> ChangeTone.NEGATIVE
        else -> ChangeTone.NEUTRAL
    }
}

const val NOT_ENOUGH_SESSIONS_CAPTION = "Not enough sessions in this range"

/**
 * "11 Aug - 10 Nov" (day and month only). The years are added ("11 Nov 2025 - 10 Nov 2026") only when the span is
 * 12 months or more or crosses a calendar year, where day and month alone would be ambiguous.
 * Axis and tick labels never use this: they never contain a year.
 */
fun spanCaption(from: LocalDate, to: LocalDate): String {
    val withYears = from.year != to.year || !from.plusMonths(12).isAfter(to)
    return if (withYears) "${dayMonthYear(from)} - ${dayMonthYear(to)}" else "${dayMonth(from)} - ${dayMonth(to)}"
}

internal fun dayMonth(date: LocalDate): String = "${date.dayOfMonth} ${monthShort(date)}"

internal fun monthShort(date: LocalDate): String =
    date.month.getDisplayName(java.time.format.TextStyle.SHORT, Locale.ENGLISH)

/** "10 Nov 2026": the chart readout is the one place the year is shown next to a day. */
fun dayMonthYear(date: LocalDate): String = "${dayMonth(date)} ${date.year}"

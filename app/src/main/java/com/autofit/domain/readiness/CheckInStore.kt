package com.autofit.domain.readiness

import com.autofit.domain.model.CheckIn
import java.time.LocalDate

/**
 * Today's check-in answer. readiness_history only gets a row when a workout is FINISHED, so until then the answer
 * lives here (date + value). Only today's answer is ever returned; yesterday's is ignored and may be overwritten.
 */
interface CheckInStore {
    fun today(date: LocalDate): CheckIn?

    /** True once the user answered OR skipped today, so the sheet is never shown twice a day. */
    fun isAsked(date: LocalDate): Boolean

    /** [answer] null = skipped (still counts as asked). */
    fun set(date: LocalDate, answer: CheckIn?)
}

/**
 * The one rule for "may today's answer still be changed", shared by Today and Readiness: a store exists, no Demo
 * scenario is active and no finished readiness row exists for today (the answer is copied into that row).
 */
fun canEditCheckInToday(storePresent: Boolean, isDemo: Boolean, finishedToday: Boolean): Boolean =
    storePresent && !isDemo && !finishedToday

/** Default for tests and callers that have no check-in: never answered, never asked. */
object NoCheckInStore : CheckInStore {
    override fun today(date: LocalDate): CheckIn? = null
    override fun isAsked(date: LocalDate): Boolean = true
    override fun set(date: LocalDate, answer: CheckIn?) = Unit
}

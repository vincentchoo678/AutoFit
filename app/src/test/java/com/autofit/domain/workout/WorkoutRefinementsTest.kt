package com.autofit.domain.workout

import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.settings.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class WorkoutRefinementsTest {

    // ---- rest defaults from settings, "+ Add set" label ----

    @Test fun restDefaultsComeFromSettings() {
        val s = AppSettings(defaultRestCompoundSec = 150, defaultRestIsolationSec = 60)
        assertEquals(150, defaultRestSeconds(true, s))
        assertEquals(60, defaultRestSeconds(false, s))
        assertEquals(120, defaultRestSeconds(true, AppSettings()))
        assertEquals(90, defaultRestSeconds(false, AppSettings()))
    }

    @Test fun addSetLabel_showsTheDefaultRest() {
        assertEquals("+ Add set (2:00)", addSetLabel(defaultRestSeconds(true, AppSettings())))
        assertEquals("+ Add set (1:30)", addSetLabel(defaultRestSeconds(false, AppSettings())))
        assertEquals("+ Add set (no rest)", addSetLabel(0))
    }

    // ---- rest adjust: 5 s steps, 0:00-10:00 ----

    @Test fun setRest_adjustsInFiveSecondSteps() {
        val step = AutoFitConstants.REST_ADJUST_STEP_SEC
        assertEquals(5, step)
        assertEquals(125, adjustSetRestSeconds(120, step))
        assertEquals(115, adjustSetRestSeconds(120, -step))
    }

    @Test fun setRest_isClampedToZeroAndTenMinutes() {
        assertEquals(0, adjustSetRestSeconds(3, -5))
        assertEquals(0, adjustSetRestSeconds(0, -5))
        assertEquals(600, adjustSetRestSeconds(598, 5))
        assertEquals(600, adjustSetRestSeconds(600, 5))
    }

    @Test fun runningTimer_stepsByFive_andNeverReachesZero() {
        assertEquals(95, adjustRestSeconds(90, 5))
        assertEquals(AutoFitConstants.REST_MIN_SECONDS, adjustRestSeconds(7, -5))
        assertTrue(AutoFitConstants.REST_MIN_SECONDS > 0)
    }

    @Test fun restDialogSlot_addFromNoRest_resetWhenChanged_hiddenAtDefault() {
        assertEquals(RestDialogSlot.AddRest(120), restDialogSlot(0, 120))
        assertEquals(RestDialogSlot.Reset(120), restDialogSlot(95, 120))
        assertEquals(RestDialogSlot.Hidden, restDialogSlot(120, 120))
    }

    // ---- warm-up collapse ----

    @Test fun warmupHeader_hiddenWithNoRows() {
        assertFalse(warmupHeaderVisible(0))
        assertTrue(warmupHeaderVisible(1))
    }

    @Test fun warmupCaption_readsTickedOverTotal() = assertEquals("2/3 done, not counted", warmupCaption(2, 3))

    @Test fun warmup_tickingTheLastOneCollapses_otherTicksDoNot() {
        assertFalse(warmupsOpenAfterToggle(currentlyOpen = true, justTicked = true, tickedAfter = 3, total = 3))
        assertTrue(warmupsOpenAfterToggle(currentlyOpen = true, justTicked = true, tickedAfter = 2, total = 3))
    }

    @Test fun warmup_untickingKeepsTheUsersChoice_andTheyCanReopen() {
        assertFalse(warmupsOpenAfterToggle(currentlyOpen = false, justTicked = false, tickedAfter = 2, total = 3))
        assertTrue(warmupsOpenAfterToggle(currentlyOpen = true, justTicked = false, tickedAfter = 2, total = 3))


    }

    // ---- validateWorkoutTimes ----

    private val min = 60_000L
    private val hour = 60 * min
    private val day = 24 * hour
    private val now = 1_800_000_000_000L

    private fun check(start: Long, end: Long) = validateWorkoutTimes(start, end, now)

    @Test fun times_validTypicalWorkout() = assertNull(check(now - 2 * hour, now - hour))

    @Test fun times_endBeforeOrEqualStart() {
        assertEquals(WorkoutTimesError.END_NOT_AFTER_START, check(now - hour, now - 2 * hour))
        assertEquals(WorkoutTimesError.END_NOT_AFTER_START, check(now - hour, now - hour))
    }

    @Test fun times_oneMinuteIsAllowed_underOneMinuteIsNot() {
        assertNull(check(now - 5 * min, now - 4 * min))
        assertEquals(WorkoutTimesError.TOO_SHORT, check(now - 5 * min, now - 4 * min - 1))
    }

    @Test fun times_exactlySixHoursIsAllowed_moreIsNot() {
        assertNull(check(now - 7 * hour, now - hour))
        assertEquals(WorkoutTimesError.TOO_LONG, check(now - 7 * hour - 1, now - hour))
    }

    @Test fun times_endInTheFuture_allowsOneMinuteOfSkew() {
        assertNull(check(now - hour, now + min))
        assertEquals(WorkoutTimesError.END_IN_FUTURE, check(now - hour, now + min + 1))
    }

    @Test fun times_startExactlyThirtyDaysAgoIsAllowed_olderIsNot() {
        assertNull(check(now - 30 * day, now - 30 * day + hour))
        assertEquals(WorkoutTimesError.START_TOO_OLD, check(now - 30 * day - 1, now - 30 * day + hour))
    }

    @Test fun times_errorsCarryAMessage() {
        WorkoutTimesError.entries.forEach { assertTrue(it.message.isNotBlank()) }
    }

    // ---- which day a readiness row belongs to ----

    private val utc = ZoneId.of("UTC")
    private val today = LocalDate.of(2026, 9, 17)
    private fun at(date: LocalDate, hour: Int) = date.atStartOfDay(utc).plusHours(hour.toLong()).toInstant().toEpochMilli()

    @Test fun readiness_automaticAndSameDayAreSaved_backdatedIsNot() {
        assertTrue(shouldSaveReadiness(null, today, utc))
        assertTrue(shouldSaveReadiness(WorkoutTimes(at(today, 8), at(today, 9)), today, utc))
        assertFalse(shouldSaveReadiness(WorkoutTimes(at(today.minusDays(1), 18), at(today.minusDays(1), 19)), today, utc))
    }

    @Test fun formTimes_joinDateAndMinutesOfDay() {
        val t = timesFromForm(today, 18 * 60, 19 * 60 + 30, utc)
        assertEquals(at(today, 18), t.startMillis)
        assertEquals(at(today, 19) + 30 * min, t.endMillis)
    }
}

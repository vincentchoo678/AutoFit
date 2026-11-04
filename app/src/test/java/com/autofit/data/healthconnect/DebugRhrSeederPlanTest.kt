package com.autofit.data.healthconnect

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class DebugRhrSeederPlanTest {

    private val zone = ZoneId.of("Asia/Kuala_Lumpur")
    private val today = LocalDate.of(2026, 9, 17)
    private val startOfToday = today.atStartOfDay(zone).toInstant()
    private val baselineStart = startOfToday.minusSeconds(7 * 24 * 3600L)

    private fun at(hour: Int, minute: Int = 0): Instant = ZonedDateTime.of(today, java.time.LocalTime.of(hour, minute), zone).toInstant()

    @Test fun eightReadings_sevenBaselineAtSixtyPlusToday() {
        val plan = buildSeedPlan(today, at(14), zone, 63)
        assertEquals(8, plan.size)
        assertEquals(List(7) { 60L }, plan.take(7).map { it.bpm })
        assertEquals(63L, plan.last().bpm)
    }

    @Test fun baselineIsOnePerDayAtNineLocal_insideTheReadPathWindow() {
        val plan = buildSeedPlan(today, at(14), zone, 61).take(7)
        val dates = plan.map { it.time.atZone(zone).toLocalDate() }
        assertEquals((7L downTo 1L).map { today.minusDays(it) }, dates)
        plan.forEach {
            assertEquals(9, it.time.atZone(zone).hour)
            // HealthConnectManager baseline window: [startOfToday - 7d, startOfToday)
            assertTrue(!it.time.isBefore(baselineStart) && it.time.isBefore(startOfToday))
        }
    }

    @Test fun todayAfterNine_isNineLocal() {
        val now = at(14)
        val reading = buildSeedPlan(today, now, zone, 65).last()
        assertEquals(at(9), reading.time)
        assertTrue(!reading.time.isBefore(startOfToday) && !reading.time.isAfter(now))
    }

    @Test fun todayBeforeNine_isClampedIntoTodaysWindow() {
        val now = at(7, 30)
        val reading = buildSeedPlan(today, now, zone, 65).last()
        assertTrue(!reading.time.isBefore(startOfToday) && !reading.time.isAfter(now))
    }

    @Test fun justAfterMidnight_isClampedToStartOfToday() {
        val now = startOfToday.plusSeconds(20)
        val reading = buildSeedPlan(today, now, zone, 65).last()
        assertEquals(startOfToday, reading.time)
    }
}

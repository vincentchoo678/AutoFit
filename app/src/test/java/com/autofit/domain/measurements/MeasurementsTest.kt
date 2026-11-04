package com.autofit.domain.measurements

import com.autofit.data.local.entity.MeasurementTypeDb
import com.autofit.data.mapper.toDb
import com.autofit.data.mapper.toDomain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.temporal.ChronoUnit

class MeasurementsTest {

    private fun valid(type: MeasurementType, text: String) = parseMeasurement(type, text) is MeasurementInput.Valid

    // ---- validation boundaries ----

    @Test fun weight_20to300() {
        assertTrue(valid(MeasurementType.WEIGHT, "20"))
        assertTrue(valid(MeasurementType.WEIGHT, "300"))
        assertTrue(!valid(MeasurementType.WEIGHT, "19.9"))
        assertTrue(!valid(MeasurementType.WEIGHT, "300.1"))
        assertTrue(!valid(MeasurementType.WEIGHT, "5"))
    }

    @Test fun bodyFat_2to70() {
        assertTrue(valid(MeasurementType.BODY_FAT, "2"))
        assertTrue(valid(MeasurementType.BODY_FAT, "70"))
        assertTrue(!valid(MeasurementType.BODY_FAT, "1.9"))
        assertTrue(!valid(MeasurementType.BODY_FAT, "70.1"))
    }

    @Test fun waist_30to250() {
        assertTrue(valid(MeasurementType.WAIST, "30"))
        assertTrue(valid(MeasurementType.WAIST, "250"))
        assertTrue(!valid(MeasurementType.WAIST, "29.9"))
        assertTrue(!valid(MeasurementType.WAIST, "250.1"))
    }

    @Test fun parsing_commaOneDecimalAndGarbage() {
        assertEquals(MeasurementInput.Valid(78.4), parseMeasurement(MeasurementType.WEIGHT, "78,4"))
        assertEquals(MeasurementInput.Valid(78.4), parseMeasurement(MeasurementType.WEIGHT, " 78.43 "))
        assertTrue(parseMeasurement(MeasurementType.WEIGHT, "abc") is MeasurementInput.Invalid)
        assertTrue(parseMeasurement(MeasurementType.WEIGHT, "") is MeasurementInput.Invalid)
        assertEquals("Enter 20 to 300 kg.", (parseMeasurement(MeasurementType.WEIGHT, "5") as MeasurementInput.Invalid).message)
    }

    // ---- trend ----

    private val now = Instant.parse("2026-11-04T12:00:00Z")
    private fun m(id: Long, daysAgo: Long, v: Double) =
        Measurement(id, MeasurementType.WEIGHT, v, now.minus(daysAgo, ChronoUnit.DAYS))

    @Test fun trend_noEntries() {
        val t = measurementTrend(emptyList(), now)
        assertNull(t.latest)
        assertNull(t.change)
        assertTrue(t.points.isEmpty())
    }

    @Test fun trend_oneEntry_hasLatestButNoChange() {
        val t = measurementTrend(listOf(m(1, 0, 78.4)), now)
        assertEquals(78.4, t.latest!!, 1e-9)
        assertNull(t.change)
        assertEquals(1, t.points.size)
    }

    @Test fun trend_spanningMoreThan30Days_usesNewestEntryAtLeast30DaysOld() {
        // newest first
        val entries = listOf(m(4, 0, 78.0), m(3, 10, 78.6), m(2, 31, 79.2), m(1, 60, 82.0))
        val t = measurementTrend(entries, now)
        assertEquals(78.0, t.latest!!, 1e-9)
        assertEquals(-1.2, t.change!!, 1e-9) // vs the 31-day-old entry
        assertEquals(listOf(78.6, 78.0), t.points.map { it.second }) // only the last 30 days, oldest first
    }

    @Test fun trend_allWithin30Days_usesOldestEntry() {
        val t = measurementTrend(listOf(m(2, 0, 78.0), m(1, 12, 79.0)), now)
        assertEquals(-1.0, t.change!!, 1e-9)
    }

    // ---- mappers ----

    @Test fun mappers_bothWaysForEveryType() {
        MeasurementType.entries.forEach { assertEquals(it, it.toDb().toDomain()) }
        MeasurementTypeDb.entries.forEach { assertEquals(it, it.toDomain().toDb()) }
        assertEquals(MeasurementType.BODY_FAT, MeasurementTypeDb.BODY_FAT.toDomain())
        assertEquals(MeasurementTypeDb.WAIST, MeasurementType.WAIST.toDb())
    }
}

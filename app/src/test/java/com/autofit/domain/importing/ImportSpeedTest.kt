package com.autofit.domain.importing

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * final-audit 2.3: speed of the pure parse + plan step for a large Strong export (synthetic, never the owner's CSV).
 * Record only: there is no time budget, so the test asserts correctness (row and workout counts), not speed.
 */
class ImportSpeedTest {

    private val rowsWanted = 6_200
    private val exercises = listOf(
        "Bench Press (Barbell)", "Squat (Barbell)", "Deadlift (Barbell)",
        "Overhead Press (Barbell)", "Lat Pulldown (Cable)", "Bicep Curl (Dumbbell)"
    )

    /** 6 exercises x 4 sets = 24 rows per workout, one workout every 2 days, cut to exactly [rowsWanted] rows. */
    private fun syntheticCsv(): String {
        val fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
        val sb = StringBuilder("Date,Workout Name,Duration,Exercise Name,Set Order,Weight,Reps,Distance,Seconds,RPE\n")
        var rows = 0
        var day = 0L
        val start = LocalDateTime.of(2022, 1, 3, 18, 0, 0)
        while (rows < rowsWanted) {
            val date = start.plusDays(day * 2).format(fmt)
            for (e in exercises.indices) for (set in 1..4) {
                if (rows == rowsWanted) break
                sb.append(date).append(",\"Day ").append(day % 3).append("\",1h 5m,").append(exercises[e])
                    .append(',').append(set).append(',').append(40 + e * 10 + (day % 10)).append(".0,8.0,0,0.0,8\n")
                rows++
            }
            day++
        }
        return sb.toString()
    }

    private fun median(ms: List<Double>) = ms.sorted()[ms.size / 2]

    @Test fun parseAndPlan_of6200Rows_isRecorded() {
        val csv = syntheticCsv()
        repeat(3) { buildImportPlan((parseStrongCsv(csv) as StrongParseResult.Success).rows, 0, ImportOptions(), UTC) } // JIT warm-up

        val parseMs = ArrayList<Double>()
        val planMs = ArrayList<Double>()
        var plan: ImportPlan? = null
        var parsedRows = 0
        repeat(10) {
            val t0 = System.nanoTime()
            val parsed = parseStrongCsv(csv) as StrongParseResult.Success
            val t1 = System.nanoTime()
            plan = buildImportPlan(parsed.rows, parsed.invalidRows, ImportOptions(), UTC)
            val t2 = System.nanoTime()
            parseMs += (t1 - t0) / 1_000_000.0
            planMs += (t2 - t1) / 1_000_000.0
            parsedRows = parsed.rows.size
        }
        val total = parseMs.indices.map { parseMs[it] + planMs[it] }
        println(
            "IMPORT-SPEED rows=%d workouts=%d parse median=%.1f ms, plan median=%.1f ms, total median=%.1f ms (max %.1f ms, 10 runs, JVM)"
                .format(parsedRows, plan?.workouts?.size ?: 0, median(parseMs), median(planMs), median(total), total.max())
        )
        assertEquals(rowsWanted, parsedRows)
        assertEquals((rowsWanted + 23) / 24, plan?.workouts?.size)
    }
}

package com.autofit.data.ai

import com.autofit.domain.model.AiUsage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AiUsageLogTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun line_hasOnlyCountsAndLabels() {
        assertEquals(
            "1000,routine,v3,2,7750,1300,0,0,OK,",
            AiUsageLog.line(1000, "routine", "v3", 2, AiUsage(7750, 1300, 0, 0), "OK")
        )
    }

    @Test fun missingUsage_leavesTokenAndDurationColumnsEmpty() {
        assertEquals("5,swap,swap,1,,,,,NETWORK,", AiUsageLog.line(5, "swap", "swap", 1, null, "NETWORK"))
    }

    @Test fun durationMs_isWrittenAsTheLastColumn() {
        assertEquals(
            "7,routine,v3,1,100,200,0,0,OK,4321",
            AiUsageLog.line(7, "routine", "v3", 1, AiUsage(100, 200, 0, 0, durationMs = 4321), "OK")
        )
        assertEquals("duration_ms", AiUsageLog.HEADER.split(",").last())
    }

    @Test fun record_writesTheHeaderOnce_thenOneLinePerCall() {
        val file = tmp.root.resolve("ai_usage.csv")
        val log = AiUsageLog(file) { 42L }
        log.record("routine", "v3", 1, AiUsage(10, 20, 0, 0), "INVALID_ROUTINE_STRUCTURE")
        log.record("routine", "v3", 2, AiUsage(11, 21, 0, 0, durationMs = 900), "OK")
        val lines = file.readLines()
        assertEquals(AiUsageLog.HEADER, lines[0])
        assertEquals(3, lines.size)
        assertEquals("42,routine,v3,2,11,21,0,0,OK,900", lines[2])
        assertEquals("900", AiUsageLog.readRows(file)[1]["duration_ms"])
        assertFalse(lines.any { it.contains("sk-ant") })
    }

    @Test fun oldFileWithoutDurationColumn_stillParses_andKeepsItsHeader() {
        val oldHeader = "timestamp,call_type,prompt_version,attempt,input_tokens,output_tokens,cache_read_tokens,cache_write_tokens,outcome"
        val file = tmp.root.resolve("ai_usage.csv")
        file.writeText("$oldHeader\n1,routine,v3,1,7750,1300,0,0,OK\n")

        AiUsageLog(file) { 2L }.record("swap", "swap", 1, AiUsage(50, 10, 0, 0, durationMs = 300), "OK")

        val lines = file.readLines()
        assertEquals(oldHeader, lines[0]) // header is never rewritten for an existing file
        val rows = AiUsageLog.readRows(file)
        assertEquals(2, rows.size)
        assertEquals("7750", rows[0]["input_tokens"])
        assertEquals("OK", rows[0]["outcome"])
        assertEquals(null, rows[0]["duration_ms"])
        assertEquals("swap", rows[1]["call_type"])
    }
}

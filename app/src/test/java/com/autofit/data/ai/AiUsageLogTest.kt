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
            "1000,routine,v3,2,7750,1300,0,0,OK",
            AiUsageLog.line(1000, "routine", "v3", 2, AiUsage(7750, 1300, 0, 0), "OK")
        )
    }

    @Test fun missingUsage_leavesTokenColumnsEmpty() {
        assertEquals("5,swap,swap,1,,,,,NETWORK", AiUsageLog.line(5, "swap", "swap", 1, null, "NETWORK"))
    }

    @Test fun record_writesTheHeaderOnce_thenOneLinePerCall() {
        val file = tmp.root.resolve("ai_usage.csv")
        val log = AiUsageLog(file) { 42L }
        log.record("routine", "v3", 1, AiUsage(10, 20, 0, 0), "INVALID_ROUTINE_STRUCTURE")
        log.record("routine", "v3", 2, AiUsage(11, 21, 0, 0), "OK")
        val lines = file.readLines()
        assertEquals(AiUsageLog.HEADER, lines[0])
        assertEquals(3, lines.size)
        assertEquals("42,routine,v3,2,11,21,0,0,OK", lines[2])
        assertFalse(lines.any { it.contains("sk-ant") })
    }
}

package com.autofit.presentation.readiness

import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.model.ReadinessLevel
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

class ReadinessPresentationTest {

    @Test fun greenYellowHeadlines() {
        assertEquals("Increase load", prescriptionHeadline(ReadinessLevel.GREEN, 0))
        assertEquals("Hold load, add one rep", prescriptionHeadline(ReadinessLevel.YELLOW, 0))
    }

    @Test fun singleRedUsesConstant() {
        val pct = Math.abs(AutoFitConstants.SINGLE_RED_REDUCTION_PERCENT).toInt()
        assertEquals("Reduce load $pct%", prescriptionHeadline(ReadinessLevel.RED, 1))
        assertEquals("Reduce load 15%", prescriptionHeadline(ReadinessLevel.RED, 1))
    }

    @Test fun deloadUsesConstants() {
        val pct = Math.abs(AutoFitConstants.DELOAD_REDUCTION_PERCENT).toInt()
        assertEquals("Deload, reduce load $pct%", prescriptionHeadline(ReadinessLevel.RED, 2))
        assertEquals("Deload, reduce load 20%", prescriptionHeadline(ReadinessLevel.RED, 5))
        assertEquals("Hold load and reps", prescriptionHeadline(ReadinessLevel.RED, 2, beginnerHold = true))
        assertEquals("Loads held (based on how you felt)", historyEffectText(ReadinessLevel.RED, false, beginnerHold = true))
        assertEquals("Volume cut to 70% as well", deloadVolumeTitle())
        assertEquals("Two fatigued days in a row trigger a full deload.", deloadExplanation())
    }

    @Test fun deloadNeedsRedAndEnoughStreak() {
        assertTrue(isDeload(ReadinessLevel.RED, AutoFitConstants.CONSECUTIVE_RED_FLAGS_FOR_DELOAD))
        assertFalse(isDeload(ReadinessLevel.RED, 1))
        assertFalse(isDeload(ReadinessLevel.YELLOW, 3))
    }

    @Test fun stateWordingPerFlag() {
        assertEquals("Fully recovered", stateHeadline(ReadinessLevel.GREEN))
        assertEquals("Moderate fatigue", stateHeadline(ReadinessLevel.YELLOW))
        assertEquals("Fatigued", stateHeadline(ReadinessLevel.RED))
    }

    @Test fun basedOn_rhrLine() {
        assertEquals(
            "Resting heart rate: +1.7% vs your 7-day average (60 bpm)",
            rhrBasedOnText(1.7f, 60, hcReading = true)
        )
        assertEquals("Resting heart rate: no reading today", rhrBasedOnText(null, null, hcReading = true))
        assertEquals("Resting heart rate: not connected", rhrBasedOnText(null, null, hcReading = false))
    }

    @Test fun basedOn_rirLine() {
        // 2026-09-14 is a Monday
        assertEquals(
            "Last session effort: RIR +0.5 vs target (Mon, Push A)",
            rirBasedOnText(0.5f, java.time.LocalDate.of(2026, 9, 14), "Push A")
        )
        assertEquals("No session in the last 7 days", rirBasedOnText(null, null, null))
    }
}

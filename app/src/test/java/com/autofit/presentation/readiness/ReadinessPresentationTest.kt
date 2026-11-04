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
        assertEquals("Volume cut to 70% as well", deloadVolumeTitle())
        assertEquals("Two red days in a row triggers a full deload.", deloadExplanation())
    }

    @Test fun deloadNeedsRedAndEnoughStreak() {
        assertTrue(isDeload(ReadinessLevel.RED, AutoFitConstants.CONSECUTIVE_RED_FLAGS_FOR_DELOAD))
        assertFalse(isDeload(ReadinessLevel.RED, 1))
        assertFalse(isDeload(ReadinessLevel.YELLOW, 3))
    }

    @Test fun rhrClassificationFollowsConstants() {
        assertEquals(ReadinessLevel.GREEN, classifyRhrDeviation(AutoFitConstants.RHR_NORMAL_THRESHOLD_PERCENT))
        assertEquals(ReadinessLevel.YELLOW, classifyRhrDeviation(AutoFitConstants.RHR_NORMAL_THRESHOLD_PERCENT + 0.1f))
        assertEquals(ReadinessLevel.YELLOW, classifyRhrDeviation(AutoFitConstants.RHR_MODERATE_THRESHOLD_PERCENT))
        assertEquals(ReadinessLevel.RED, classifyRhrDeviation(AutoFitConstants.RHR_MODERATE_THRESHOLD_PERCENT + 0.1f))
    }

    @Test fun stateWordingPerFlag() {
        assertEquals("Fully recovered", stateHeadline(ReadinessLevel.GREEN))
        assertEquals("Moderate fatigue", stateHeadline(ReadinessLevel.YELLOW))
        assertEquals("Fatigued", stateHeadline(ReadinessLevel.RED))
    }
}

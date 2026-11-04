package com.autofit.domain.workout

import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.model.ReadinessLevel
import org.junit.Assert.assertEquals
import org.junit.Test

class ClassifyRhrDeviationTest {

    private val normal = AutoFitConstants.RHR_NORMAL_THRESHOLD_PERCENT
    private val moderate = AutoFitConstants.RHR_MODERATE_THRESHOLD_PERCENT

    @Test fun exactlyAtNormalThreshold_isGreen() {
        assertEquals(ReadinessLevel.GREEN, classifyRhrDeviation(normal))
        assertEquals(ReadinessLevel.GREEN, classifyRhrDeviation(3.0f))
    }

    @Test fun justAboveNormalThreshold_isYellow() {
        assertEquals(ReadinessLevel.YELLOW, classifyRhrDeviation(Math.nextUp(normal)))
        assertEquals(ReadinessLevel.YELLOW, classifyRhrDeviation(3.1f))
    }

    @Test fun exactlyAtModerateThreshold_isYellow() {
        assertEquals(ReadinessLevel.YELLOW, classifyRhrDeviation(moderate))
        assertEquals(ReadinessLevel.YELLOW, classifyRhrDeviation(7.0f))
    }

    @Test fun justAboveModerateThreshold_isRed() {
        assertEquals(ReadinessLevel.RED, classifyRhrDeviation(Math.nextUp(moderate)))
        assertEquals(ReadinessLevel.RED, classifyRhrDeviation(7.1f))
    }

    @Test fun negativeDeviation_isGreen() {
        assertEquals(ReadinessLevel.GREEN, classifyRhrDeviation(-5.0f))
        assertEquals(ReadinessLevel.GREEN, classifyRhrDeviation(-0.1f))
    }
}

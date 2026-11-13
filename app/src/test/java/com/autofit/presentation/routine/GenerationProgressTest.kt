package com.autofit.presentation.routine

import com.autofit.domain.common.AutoFitConstants
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GenerationProgressTest {
    private val expected = AutoFitConstants.GENERATION_EXPECTED_MS

    @Test fun startsAtZero() = assertEquals(0f, estimatedProgress(0), 0f)

    @Test fun negativeElapsedIsTreatedAsZero() = assertEquals(0f, estimatedProgress(-5), 0f)

    @Test fun reachesAboutNinetyPercentAtTheExpectedTime() =
        assertEquals(0.90f, estimatedProgress(expected), 0.005f)

    @Test fun staysBelowNinetyFivePercentEvenAtThreeTimesTheExpectedTime() {
        assertTrue(estimatedProgress(3 * expected) < 0.95f)
        assertTrue(estimatedProgress(100 * expected) < 0.95f)
    }

    @Test fun neverGoesBackwards() {
        var last = -1f
        for (ms in 0L..(5 * expected) step 100L) {
            val p = estimatedProgress(ms)
            assertTrue("at $ms ms: $p < $last", p >= last)
            last = p
        }
    }

    @Test fun keepsMovingAfterTheExpectedTime() =
        assertTrue(estimatedProgress(expected + 5_000) > estimatedProgress(expected))

    @Test fun stageBoundaries() {
        assertEquals("Reading your profile", generationStage(0f))
        assertEquals("Reading your profile", generationStage(0.149f))
        assertEquals("Choosing exercises for your equipment", generationStage(0.15f))
        assertEquals("Choosing exercises for your equipment", generationStage(0.549f))
        assertEquals("Setting sets and rep ranges", generationStage(0.55f))
        assertEquals("Setting sets and rep ranges", generationStage(0.799f))
        assertEquals("Checking every exercise against the library", generationStage(0.80f))
        assertEquals("Checking every exercise against the library", generationStage(1f))
    }
}

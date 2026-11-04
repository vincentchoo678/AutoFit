package com.autofit.presentation.summary

import org.junit.Assert.assertEquals
import org.junit.Test

/** Final-state checks for the completion animation (the clock's last value is what reduced motion and "skip" show). */
class CompletionTimelineTest {

    @Test fun countUp_isCompleteAtTheEndOfTheClock() {
        assertEquals(1f, countUpProgress(COMPLETION_END_MS), 0f)
        assertEquals(2_340f, countUpValue(countUpProgress(COMPLETION_END_MS), 2_340f), 0.5f)
    }

    @Test fun staggeredReveal_isCompleteAtTheEndOfTheClock() {
        for (i in 0..3) assertEquals(1f, revealProgress(COMPLETION_END_MS, i), 0.01f)
    }
}

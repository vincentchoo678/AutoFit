package com.autofit.presentation.summary

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CompletionAnimationTest {

    // ---- PR chip text ----
    @Test fun prChip_zeroHidden_oneSingular_manyPlural() {
        assertNull(prChipText(0))
        assertEquals("1 new PR", prChipText(1))
        assertEquals("3 new PRs", prChipText(3))
    }

    // ---- count-up ----
    @Test fun countUp_startsAtZero_endsAtTotal() {
        assertEquals(0f, countUpValue(0f, 2_340f), 0f)
        assertEquals(2_340f, countUpValue(1f, 2_340f), 0.001f)
    }

    @Test fun countUp_isMonotonic_andClamped() {
        var last = -1f
        for (i in 0..100) {
            val v = countUpValue(i / 100f, 1_000f)
            assertTrue("value went backwards at step $i", v >= last)
            last = v
        }
        assertEquals(0f, countUpValue(-1f, 1_000f), 0f)
        assertEquals(1_000f, countUpValue(5f, 1_000f), 0.001f)
    }

    @Test fun countUpProgress_runsOverSeven_hundredMsAfterTheCheck() {
        assertEquals(0f, countUpProgress(CHECK_END_MS), 0f)
        assertEquals(1f, countUpProgress(CHECK_END_MS + COUNT_UP_MS), 0f)
        assertEquals(0f, countUpProgress(0f), 0f)
    }

    // ---- reduced motion / replay ----
    @Test fun reducedMotion_scaleZeroSkipsStraightToTheFinalState() {
        assertFalse(completionStartsAnimated(animatorDurationScale = 0f, alreadyPlayed = false))
        assertTrue(completionStartsAnimated(animatorDurationScale = 1f, alreadyPlayed = false))
        assertTrue(completionStartsAnimated(animatorDurationScale = 0.5f, alreadyPlayed = false))
    }

    @Test fun alreadyPlayed_neverReplays() {
        assertFalse(completionStartsAnimated(animatorDurationScale = 1f, alreadyPlayed = true))
    }

    // ---- timeline ----
    @Test fun timeline_ringThenCheckThenSettle() {
        assertEquals(0f, ringSweepDegrees(0f), 0f)
        assertEquals(360f, ringSweepDegrees(RING_END_MS), 0.001f)
        assertEquals(0f, checkProgress(RING_END_MS), 0f)
        assertEquals(1f, checkProgress(CHECK_END_MS), 0f)
        assertEquals(0f, settleProgress(CHECK_END_MS), 0f)
        assertEquals(1f, settleProgress(COMPLETION_END_MS), 0f)
    }

    @Test fun reveal_isStaggered_andComplete_atTheEnd() {
        assertEquals(0f, revealProgress(CHECK_END_MS, 0), 0f)
        assertTrue(revealProgress(CHECK_END_MS + 200f, 0) > revealProgress(CHECK_END_MS + 200f, 3))
        for (i in 0..3) assertEquals(1f, revealProgress(COMPLETION_END_MS + 100f, i), 0.001f)
    }
}

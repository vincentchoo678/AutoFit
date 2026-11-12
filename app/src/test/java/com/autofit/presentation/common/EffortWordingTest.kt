package com.autofit.presentation.common

import com.autofit.domain.model.EffortTap
import com.autofit.presentation.workout.EFFORT_QUESTION
import com.autofit.presentation.workout.targetSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class EffortWordingTest {

    @Test fun everySimplifiedModeString_hasNoRir() {
        val strings = EffortWording.allSamples() + EFFORT_QUESTION + targetSummary(3, 10, 12, null) +
            "Felt ${EffortTap.GOOD.label}, change"
        strings.forEach { assertFalse("'$it' mentions RIR", it.contains("rir", ignoreCase = true)) }
    }

    @Test fun targetLine_inSimplifiedMode_isSetsAndRepsOnly() {
        assertEquals("3 sets of 10-12 reps", targetSummary(3, 10, 12, null))
        assertEquals("1 set of 8-12 reps", targetSummary(1, 8, 12, null))
        assertEquals("3 sets of 6-10 reps at RIR 2.0", targetSummary(3, 6, 10, 2f)) // advanced users: unchanged
    }

    @Test fun summaryCaption() {
        assertEquals("You rated 4 of 6 exercises (mostly Good)", EffortWording.summaryCaption(4, 6, EffortTap.GOOD))
        assertEquals("You rated 1 of 1 exercise (mostly Hard)", EffortWording.summaryCaption(1, 1, EffortTap.HARD))
        assertNull(EffortWording.summaryCaption(0, 6, null)) // nothing rated: hidden
    }

    @Test fun lastSessionEffort_basedOnRow() {
        assertEquals(
            "Last session effort: mostly Good (Mon, Push A)",
            EffortWording.lastSessionEffort(EffortTap.GOOD, null, LocalDate.of(2026, 11, 9), "Push A")
        )
        assertEquals("No rated session in the last 7 days", EffortWording.lastSessionEffort(null, null, null, null))
    }

    @Test fun signalsCaption_forToday() {
        assertEquals("Resting HR +1.7%, last session effort mostly Easy", EffortWording.signalsCaption("Resting HR +1.7%", EffortTap.EASY, null))
        assertEquals("Resting HR +1.7%, no recent session", EffortWording.signalsCaption("Resting HR +1.7%", null, null))
        assertEquals("Not enough data yet, loads held", EffortWording.signalsCaption(null, null, null))
    }
}

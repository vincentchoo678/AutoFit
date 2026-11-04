package com.autofit.domain.workout

import org.junit.Assert.assertEquals
import org.junit.Test

class FinishOutcomeTest {
    @Test fun noneOfFive() = assertEquals(FinishOutcome.DiscardEmpty, finishOutcome(0, 5))
    @Test fun noneOfZero() = assertEquals(FinishOutcome.DiscardEmpty, finishOutcome(0, 0))
    @Test fun twoOfFive() = assertEquals(FinishOutcome.ConfirmUnticked(3), finishOutcome(2, 5))
    @Test fun allFive() = assertEquals(FinishOutcome.FinishNow, finishOutcome(5, 5))
    @Test fun oneTickedIsNotEmpty() = assertEquals(FinishOutcome.ConfirmUnticked(4), finishOutcome(1, 5))
    @Test fun oneOfOneFinishes() = assertEquals(FinishOutcome.FinishNow, finishOutcome(1, 1))
}

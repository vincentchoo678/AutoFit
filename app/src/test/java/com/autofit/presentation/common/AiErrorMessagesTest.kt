package com.autofit.presentation.common

import com.autofit.domain.model.AiFailureReason
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals

class AiErrorMessagesTest {

    @Test fun hallucinationGetsTheLongRoutineText() {
        assertEquals(
            "One exercise wasn't found in your local exercise library, so the whole routine was discarded rather than sent through partly.",
            AiFailureReason.HALLUCINATED_EXERCISE.routineGenerationMessage()
        )
        assertNotEquals(
            AiFailureReason.HALLUCINATED_EXERCISE.userMessage(),
            AiFailureReason.HALLUCINATED_EXERCISE.routineGenerationMessage()
        )
    }

    @Test fun everyOtherReasonMatchesUserMessage() {
        AiFailureReason.entries.filter { it != AiFailureReason.HALLUCINATED_EXERCISE }.forEach {
            assertEquals("reason $it", it.userMessage(), it.routineGenerationMessage())
        }
    }

    // api-proxy spec §2: the proxy's three answers each get their own wording.
    @Test fun proxyReasons_haveTheSpecWording() {
        assertEquals("Please sign in again.", AiFailureReason.AUTH.userMessage())
        assertEquals("AutoFit is in a closed beta. Email hello@autofitmy.com to join.", AiFailureReason.NOT_A_TESTER.userMessage())
        assertEquals(
            "You've used this month's AI routines. Your workouts still adapt as normal.",
            AiFailureReason.MONTHLY_LIMIT.userMessage()
        )
    }

    @Test fun anUpstreamRateLimit_keepsTheBusyText_notTheMonthlyLimitText() {
        assertNotEquals(AiFailureReason.MONTHLY_LIMIT.userMessage(), AiFailureReason.RATE_LIMITED.userMessage())
    }
}

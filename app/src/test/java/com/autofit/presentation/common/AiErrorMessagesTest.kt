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
}

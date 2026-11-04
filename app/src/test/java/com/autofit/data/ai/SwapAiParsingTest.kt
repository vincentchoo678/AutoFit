package com.autofit.data.ai

import com.autofit.domain.model.AiFailureReason
import com.autofit.domain.model.AiOutcome
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SwapAiParsingTest {

    // ---- prompt
    @Test fun promptContainsCurrentAndEveryCandidate_andNothingElse() {
        val candidates = listOf("Dumbbell Bench Press", "Push-Up", "Cable Fly")
        val prompt = buildSwapPrompt("Barbell Bench Press", "Chest", candidates)
        assertTrue("Barbell Bench Press" in prompt)
        candidates.forEach { assertTrue(it in prompt) }
        assertFalse("Dumbbell Row" in prompt) // a library name that is not a candidate
        assertTrue("CANDIDATES" in prompt)
        assertTrue("\"exercise\"" in prompt && "\"reason\"" in prompt)
    }

    @Test fun promptForbidsNumbers() =
        assertTrue("Do not give weights, sets, reps" in buildSwapPrompt("A", "Chest", listOf("B")))

    // ---- response parsing
    @Test fun missingReasonParses() {
        val out = parseSwapResponse("""{"exercise": "Push-Up"}""") as AiOutcome.Success
        assertEquals("Push-Up", out.data.substituteExerciseName)
        assertNull(out.data.rationale)
    }

    @Test fun fullResponseParses_evenWithFences() {
        val out = parseSwapResponse("```json\n{\"exercise\": \"Push-Up\", \"reason\": \"Same pattern\"}\n```") as AiOutcome.Success
        assertEquals("Same pattern", out.data.rationale)
    }

    @Test fun missingNameIsInvalidResponse() {
        val out = parseSwapResponse("""{"reason": "x"}""") as AiOutcome.Failure
        assertEquals(AiFailureReason.INVALID_RESPONSE, out.reason)
    }

    @Test fun blankNameIsInvalidResponse() {
        val out = parseSwapResponse("""{"exercise": "  ", "reason": "x"}""") as AiOutcome.Failure
        assertEquals(AiFailureReason.INVALID_RESPONSE, out.reason)
    }

    @Test fun garbageIsInvalidResponse() {
        val out = parseSwapResponse("Sure! Try push-ups.") as AiOutcome.Failure
        assertEquals(AiFailureReason.INVALID_RESPONSE, out.reason)
    }

    // ---- error mapping
    @Test fun exceptionMapping() {
        assertEquals(AiFailureReason.NETWORK, mapAiException(UnknownHostException("api.anthropic.com")))
        assertEquals(AiFailureReason.NETWORK, mapAiException(ConnectException()))
        assertEquals(AiFailureReason.TIMEOUT, mapAiException(SocketTimeoutException()))
        assertEquals(AiFailureReason.UNKNOWN, mapAiException(IllegalStateException("x")))
    }

    @Test fun httpMapping() {
        assertEquals(AiFailureReason.RATE_LIMITED, mapHttpStatus(429))
        assertEquals(AiFailureReason.AUTH, mapHttpStatus(401))
        assertEquals(AiFailureReason.AUTH, mapHttpStatus(403))
        assertEquals(AiFailureReason.SERVER, mapHttpStatus(503))
        assertEquals(AiFailureReason.SERVER, mapHttpStatus(529))
        assertEquals(AiFailureReason.UNKNOWN, mapHttpStatus(404))
    }
}

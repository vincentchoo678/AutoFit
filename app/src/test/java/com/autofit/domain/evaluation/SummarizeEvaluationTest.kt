package com.autofit.domain.evaluation

import com.autofit.domain.routine.ReminderKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SummarizeEvaluationTest {

    private fun call(ms: Long?, input: Int? = 1000, output: Int? = 500, outcome: String = "OK") = AttemptTrace(input, output, ms, outcome)

    private fun row(
        id: String,
        outcome: String = "OK",
        calls: List<AttemptTrace> = listOf(call(1000)),
        totalMs: Long = calls.sumOf { it.durationMs ?: 0 },
        nameRejection: NameRejection? = null,
        reminders: List<ReminderKind> = emptyList()
    ) = EvalRow(
        profileId = id, run = 1, promptVersion = "v3", attempts = calls.size, outcome = outcome, firstIssueTypes = emptyList(),
        rejectedName = null, nameRejection = nameRejection, calls = calls, totalDurationMs = totalMs, reminderKinds = reminders
    )

    @Test fun rates_areSharesOfAllGenerations() {
        val rows = listOf(
            row("P01"),                                                                      // first-try pass
            row("P01", calls = listOf(call(1000, outcome = "INVALID_ROUTINE_STRUCTURE"), call(1000))), // repaired, pass
            row("P02", outcome = "HALLUCINATED_EXERCISE", nameRejection = NameRejection.NOT_IN_MASTER_LIST),
            row("P02", outcome = "HALLUCINATED_EXERCISE", nameRejection = NameRejection.OUTSIDE_ALLOWED_LIST),
            row("P03", outcome = "INVALID_ROUTINE_STRUCTURE", calls = listOf(call(1000), call(1000)))
        )
        val s = summarizeEvaluation(rows)
        assertEquals(5, s.generations)
        assertEquals(0.2, s.firstTryPassRate!!, 1e-9)
        assertEquals(0.4, s.finalPassRate!!, 1e-9)
        assertEquals(0.4, s.repairRate!!, 1e-9)
        assertEquals(0.2, s.hallucinationRate!!, 1e-9)
        assertEquals(0.2, s.outOfListRate!!, 1e-9)
        assertEquals(mapOf("INVALID_ROUTINE_STRUCTURE" to 1), s.otherFailures)
        assertEquals(3, s.perProfile.size)
        assertTrue(s.perProfile[0].startsWith("P01: 2/2 OK (1 first try)"))
    }

    @Test fun latencyPercentiles_useNearestRank() {
        assertEquals(50L, percentile((1L..100L).map { it }, 50))
        assertEquals(95L, percentile((1L..100L).map { it }, 95))
        assertEquals(20L, percentile(listOf(30L, 10L, 20L, 40L), 50))
        assertEquals(40L, percentile(listOf(30L, 10L, 20L, 40L), 95))
        assertEquals(7L, percentile(listOf(7L), 95))

        val rows = (1..20).map { row("P01", calls = listOf(call(it * 100L))) }
        val s = summarizeEvaluation(rows)
        assertEquals(1000L, s.generationLatency.medianMs)
        assertEquals(1900L, s.generationLatency.p95Ms)
        assertEquals(2000L, s.generationLatency.maxMs)
        assertEquals(1000L, s.callLatency.medianMs)
    }

    @Test fun callStats_ignoreCallsWithoutAResponse() {
        val rows = listOf(
            row("P01", calls = listOf(call(500, input = 900, output = 300))),
            row("P02", outcome = "NETWORK", calls = listOf(AttemptTrace(null, null, null, "NETWORK")), totalMs = 15_000)
        )
        val s = summarizeEvaluation(rows)
        assertEquals(500L, s.callLatency.maxMs)
        assertEquals(15_000L, s.generationLatency.maxMs) // the generation still took time
        assertEquals(900.0, s.inputTokens.mean!!, 1e-9)
        assertEquals(300, s.outputTokens.max)
    }

    @Test fun reminders_meanAndMostCommonKinds_overAcceptedRoutinesOnly() {
        val rows = listOf(
            row("P01", reminders = listOf(ReminderKind.CARDIO_AMOUNT, ReminderKind.PULL_VS_PUSH)),
            row("P01", reminders = listOf(ReminderKind.CARDIO_AMOUNT)),
            row("P02", outcome = "INVALID_RESPONSE", reminders = listOf(ReminderKind.LOW_VOLUME))
        )
        val s = summarizeEvaluation(rows)
        assertEquals(1.5, s.remindersPerRoutineMean!!, 1e-9)
        assertEquals(listOf(ReminderKind.CARDIO_AMOUNT to 2, ReminderKind.PULL_VS_PUSH to 1), s.topReminderKinds)
    }

    @Test fun emptyInput_givesNoRatesAndNoLatency_andStillRenders() {
        val s = summarizeEvaluation(emptyList())
        assertEquals(0, s.generations)
        assertNull(s.firstTryPassRate)
        assertNull(s.finalPassRate)
        assertNull(s.generationLatency.medianMs)
        assertNull(s.inputTokens.mean)
        assertNull(s.remindersPerRoutineMean)
        assertTrue(s.perProfile.isEmpty())
        val md = s.toMarkdown("t", 36, "AUTH")
        assertTrue(md.contains("Generations: 0 of 36 (stopped early: AUTH)"))
        assertTrue(md.contains("| First-try pass rate | n/a |"))
    }

    @Test fun allFailed_isZeroPass_andEveryReasonIsCounted() {
        val rows = listOf(
            row("P01", outcome = "TIMEOUT", calls = listOf(AttemptTrace(null, null, null, "TIMEOUT")), totalMs = 120_000),
            row("P01", outcome = "INVALID_RESPONSE"),
            row("P02", outcome = "INVALID_RESPONSE")
        )
        val s = summarizeEvaluation(rows)
        assertEquals(0.0, s.firstTryPassRate!!, 1e-9)
        assertEquals(0.0, s.finalPassRate!!, 1e-9)
        assertEquals(mapOf("INVALID_RESPONSE" to 2, "TIMEOUT" to 1), s.otherFailures)
        assertNull(s.remindersPerRoutineMean)
        assertTrue(s.toMarkdown("t", 3, null).contains("| Final pass rate (after at most one repair) | 0.0 % |"))
    }
}

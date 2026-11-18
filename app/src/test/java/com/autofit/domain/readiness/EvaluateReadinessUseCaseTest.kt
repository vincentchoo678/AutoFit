package com.autofit.domain.readiness

import com.autofit.domain.model.CheckIn
import com.autofit.domain.model.ReadinessInput
import com.autofit.domain.model.ReadinessLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EvaluateReadinessUseCaseTest {

    private val useCase = EvaluateReadinessUseCase()

    // ---------- Fallback path (no Health Connect data) ----------

    @Test
    fun `no baseline data falls back to RIR-only and does not crash`() {
        val input = ReadinessInput(
            sevenDayRhrBaseline = emptyList(),
            todayRhr = null,
            targetRir = 2f,
            actualRir = 2.5f
        )

        val result = useCase(input)

        assertTrue(result.usedFallback)
        assertEquals(null, result.rhrDeviationPercent)
        assertEquals(ReadinessLevel.GREEN, result.level)
    }

    @Test
    fun `todayRhr null but baseline present still falls back safely`() {
        val input = ReadinessInput(
            sevenDayRhrBaseline = listOf(60, 61, 59, 60, 62, 60, 61),
            todayRhr = null,
            targetRir = 2f,
            actualRir = 0f // significantly under target -> fatigued in fallback
        )

        val result = useCase(input)

        assertTrue(result.usedFallback)
        assertEquals(ReadinessLevel.RED, result.level)
    }

    // ---------- RIR-only scoring boundaries (used in both fallback and combined paths) ----------

    @Test
    fun `RIR met or exceeded target scores green in fallback`() {
        val input = ReadinessInput(emptyList(), null, targetRir = 2f, actualRir = 3f)
        assertEquals(ReadinessLevel.GREEN, useCase(input).level)
    }

    @Test
    fun `RIR one below target scores yellow in fallback`() {
        val input = ReadinessInput(emptyList(), null, targetRir = 2f, actualRir = 1f)
        assertEquals(ReadinessLevel.YELLOW, useCase(input).level)
    }

    @Test
    fun `RIR more than one below target scores red in fallback`() {
        val input = ReadinessInput(emptyList(), null, targetRir = 2f, actualRir = 0.5f)
        assertEquals(ReadinessLevel.RED, useCase(input).level)
    }

    // ---------- Combined RHR + RIR fusion (worst-signal-wins) ----------

    @Test
    fun `normal RHR and good RIR yields green`() {
        val input = ReadinessInput(
            sevenDayRhrBaseline = listOf(60, 60, 60, 60, 60, 60, 60),
            todayRhr = 61, // ~1.7% deviation -> normal
            targetRir = 2f,
            actualRir = 2.5f // surplus -> fresh
        )

        val result = useCase(input)

        assertEquals(ReadinessLevel.GREEN, result.level)
        assertEquals(false, result.usedFallback)
    }

    @Test
    fun `elevated RHR overrides good RIR to at least yellow`() {
        val input = ReadinessInput(
            sevenDayRhrBaseline = listOf(60, 60, 60, 60, 60, 60, 60),
            todayRhr = 65, // ~8.3% deviation -> high (score 2)
            targetRir = 2f,
            actualRir = 3f // fresh RIR (score 0)
        )

        val result = useCase(input)

        // Worst signal wins: RHR score(2) beats RIR score(0) -> RED
        assertEquals(ReadinessLevel.RED, result.level)
    }

    @Test
    fun `moderately elevated RHR with good RIR yields yellow`() {
        val input = ReadinessInput(
            sevenDayRhrBaseline = listOf(60, 60, 60, 60, 60, 60, 60),
            todayRhr = 63, // 5% deviation -> moderate (score 1)
            targetRir = 2f,
            actualRir = 3f // fresh RIR (score 0)
        )

        val result = useCase(input)

        assertEquals(ReadinessLevel.YELLOW, result.level)
    }

    @Test
    fun `poor RIR overrides normal RHR to red`() {
        val input = ReadinessInput(
            sevenDayRhrBaseline = listOf(60, 60, 60, 60, 60, 60, 60),
            todayRhr = 60, // 0% deviation -> normal (score 0)
            targetRir = 3f,
            actualRir = 0.5f // significantly under target (score 2)
        )

        val result = useCase(input)

        assertEquals(ReadinessLevel.RED, result.level)
    }

    @Test
    fun `rirDelta is always reported regardless of path`() {
        val input = ReadinessInput(
            sevenDayRhrBaseline = listOf(60, 60, 60, 60, 60, 60, 60),
            todayRhr = 60,
            targetRir = 2f,
            actualRir = 3.5f
        )

        val result = useCase(input)

        assertEquals(1.5f, result.rirDelta, 0.001f)
    }

    // ---------- Check-in (worst signal wins) ----------

    private val calm = listOf(60, 60, 60, 60, 60, 60, 60)

    private fun level(checkIn: CheckIn?, todayRhr: Int?, actualRir: Float) = useCase(
        ReadinessInput(if (todayRhr == null) emptyList() else calm, todayRhr, 0f, actualRir, checkIn)
    ).level

    @Test
    fun `check-in fusion table - worst signal wins`() {
        // no other signal (RIR delta 0 = Green)
        assertEquals(ReadinessLevel.GREEN, level(CheckIn.FRESH, null, 0f))
        assertEquals(ReadinessLevel.YELLOW, level(CheckIn.TIRED, null, 0f))
        assertEquals(ReadinessLevel.RED, level(CheckIn.RUN_DOWN, null, 0f))
        // RHR Green (61 vs 60)
        assertEquals(ReadinessLevel.GREEN, level(CheckIn.FRESH, 61, 0f))
        assertEquals(ReadinessLevel.RED, level(CheckIn.RUN_DOWN, 61, 0f))
        // RHR Red (65 vs 60): fresh does not rescue it
        assertEquals(ReadinessLevel.RED, level(CheckIn.FRESH, 65, 0f))
        assertEquals(ReadinessLevel.RED, level(CheckIn.TIRED, 65, 0f))
        // effort Yellow
        val yellowDelta = -0.5f
        assertEquals(ReadinessLevel.YELLOW, level(CheckIn.FRESH, null, yellowDelta))
        assertEquals(ReadinessLevel.RED, level(CheckIn.RUN_DOWN, null, yellowDelta))
    }

    @Test
    fun `skipped check-in gives the old result for every case`() {
        listOf(null to 0f, null to -0.5f, null to -2f, 61 to 0f, 63 to 0f, 65 to 0f, 65 to -2f).forEach { (rhr, rir) ->
            val old = useCase(ReadinessInput(if (rhr == null) emptyList() else calm, rhr, 0f, rir))
            assertEquals(old.level, level(null, rhr, rir))
            assertEquals(null, old.checkIn)
        }
    }
}

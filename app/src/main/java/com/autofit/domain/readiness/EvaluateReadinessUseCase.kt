package com.autofit.domain.readiness

import com.autofit.domain.model.CheckIn
import com.autofit.domain.model.ReadinessAssessment
import com.autofit.domain.model.ReadinessInput
import com.autofit.domain.model.ReadinessLevel
import com.autofit.domain.workout.classifyRhrDeviation
import com.autofit.domain.workout.classifyRirDelta
import java.util.Locale

/**
 * Pure Kotlin use case that evaluates same-day training readiness from
 * Health Connect RHR trends and logged RIR.
 *
 * This class has ZERO Android dependencies by design — it takes plain data
 * in, returns plain data out. Health Connect reads/permissions happen in
 * the data layer; this class only does the math, which keeps it trivially
 * unit-testable and reusable regardless of data source.
 *
 * Fusion strategy: both signals (RHR deviation, RIR delta) are scored on a
 * 0-2 scale (0 = fresh, 1 = moderate, 2 = fatigued) and the WORSE of the two
 * scores wins. This is a deliberately conservative, safety-first fusion —
 * a single strong fatigue signal is enough to hold back progression even
 * if the other signal looks fine.
 */
class EvaluateReadinessUseCase {

    operator fun invoke(input: ReadinessInput): ReadinessAssessment {
        val rirScore = scoreFromRir(input.actualRir, input.targetRir)
        val rirDelta = input.actualRir - input.targetRir
        // Check-in maps to the same 0-2 scale; null adds no signal (0 never raises the worst score).
        val checkInScore = when (input.checkIn) {
            null, CheckIn.FRESH -> 0
            CheckIn.TIRED -> 1
            CheckIn.RUN_DOWN -> 2
        }

        // Fallback path: no wearable/RHR data. Must not crash — degrade gracefully.
        if (input.sevenDayRhrBaseline.isEmpty() || input.todayRhr == null) {
            val level = levelFromScore(maxOf(rirScore, checkInScore))
            return ReadinessAssessment(
                level = level,
                rhrDeviationPercent = null,
                rirDelta = rirDelta,
                usedFallback = true,
                reasoning = "No Health Connect RHR data available. Readiness based on " +
                    "RIR only: logged ${input.actualRir} vs target ${input.targetRir} " +
                    "(delta ${"%.1f".format(Locale.US, rirDelta)}).",
                checkIn = input.checkIn
            )
        }

        val baselineAvg = input.sevenDayRhrBaseline.average().toFloat()
        val deviationPercent = ((input.todayRhr - baselineAvg) / baselineAvg) * 100f
        val rhrScore = scoreFromRhrDeviation(deviationPercent)

        val combinedScore = maxOf(rhrScore, rirScore, checkInScore)
        val level = levelFromScore(combinedScore)

        val drivingSignal = when {
            checkInScore > rhrScore && checkInScore > rirScore -> "check-in"
            rhrScore >= rirScore -> "RHR"
            else -> "RIR"
        }
        val reasoning = "RHR ${"%.1f".format(Locale.US, deviationPercent)}% vs 7-day baseline " +
            "(${"%.0f".format(Locale.US, baselineAvg)} bpm); RIR delta ${"%.1f".format(Locale.US, rirDelta)}. " +
            "Driving signal: $drivingSignal."

        return ReadinessAssessment(
            level = level,
            rhrDeviationPercent = deviationPercent,
            rirDelta = rirDelta,
            usedFallback = false,
            reasoning = reasoning,
            checkIn = input.checkIn
        )
    }

    /** 0 = met/exceeded target RIR (fresh), 1 = slightly under, 2 = significantly under (fatigued). */
    private fun scoreFromRir(actualRir: Float, targetRir: Float): Int {
        // Single source of truth for the RIR thresholds, shared with the workout summary.
        return when (classifyRirDelta(actualRir - targetRir)) {
            ReadinessLevel.GREEN -> 0
            ReadinessLevel.YELLOW -> 1
            ReadinessLevel.RED -> 2
        }
    }

    /** 0 = normal, 1 = moderate elevation, 2 = high elevation vs 7-day baseline. */
    private fun scoreFromRhrDeviation(deviationPercent: Float): Int {
        // Single source of truth for the RHR thresholds, shared with the Readiness screen.
        return when (classifyRhrDeviation(deviationPercent)) {
            ReadinessLevel.GREEN -> 0
            ReadinessLevel.YELLOW -> 1
            ReadinessLevel.RED -> 2
        }
    }

    private fun levelFromScore(score: Int): ReadinessLevel = when (score) {
        0 -> ReadinessLevel.GREEN
        1 -> ReadinessLevel.YELLOW
        else -> ReadinessLevel.RED
    }
}

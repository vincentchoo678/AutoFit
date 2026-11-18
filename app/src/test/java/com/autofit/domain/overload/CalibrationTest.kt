package com.autofit.domain.overload

import com.autofit.domain.history.SetOutcome.EASY
import com.autofit.domain.history.SetOutcome.HIT
import com.autofit.domain.history.SetOutcome.MISS
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.OverloadActionType
import com.autofit.domain.model.OverloadRecommendation
import com.autofit.domain.model.PerformanceLog
import com.autofit.domain.model.PreviousSet
import com.autofit.domain.model.ReadinessLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** prescription-accuracy spec, Part 3. Bench 100 kg x 8, range 6-10, target RIR 1.5. */
class CalibrationTest {

    private val use = PrescribeOverloadUseCase()

    private fun run(
        calibration: Calibration?,
        readiness: ReadinessLevel = ReadinessLevel.GREEN,
        rir: Float = 1.5f,
        level: ExperienceLevel = ExperienceLevel.CONSISTENT,
        days: Int? = null
    ): OverloadRecommendation {
        val sets = listOf(PreviousSet(1, 100f, 8, rir))
        val log = PerformanceLog("Bench", 100f, 8, rir, 1.5f, level, 0)
        return if (calibration == null) {
            use(log, sets, false, 6, 10, 1.5f, readiness, daysSinceLast = days)!!
        } else {
            use(log, sets, false, 6, 10, 1.5f, readiness, daysSinceLast = days, calibration = calibration)!!
        }
    }

    // ---- calibrationFor

    @Test fun twoAllEasySessions_push() =
        assertEquals(Calibration.PUSH, calibrationFor(listOf(listOf(EASY, EASY), listOf(EASY))))

    @Test fun oneEasySetBreaksPush() =
        assertEquals(Calibration.NORMAL, calibrationFor(listOf(listOf(EASY, HIT), listOf(EASY, EASY))))

    @Test fun halfMissInBothSessions_ease() =
        assertEquals(Calibration.EASE, calibrationFor(listOf(listOf(MISS, HIT), listOf(MISS, MISS, HIT))))

    @Test fun lessThanHalfMissInOneSession_normal() =
        assertEquals(Calibration.NORMAL, calibrationFor(listOf(listOf(MISS, HIT, HIT), listOf(MISS, MISS))))

    @Test fun fewerThanTwoScoredSessions_normal() {
        assertEquals(Calibration.NORMAL, calibrationFor(emptyList()))
        assertEquals(Calibration.NORMAL, calibrationFor(listOf(listOf(EASY, EASY))))
        assertEquals(Calibration.NORMAL, calibrationFor(listOf(listOf(EASY), emptyList())))
    }

    // ---- applied to the prescription

    @Test fun regression_normalEqualsNoCalibration() {
        for (r in ReadinessLevel.entries) assertEquals(run(null, r), run(Calibration.NORMAL, r))
    }

    @Test fun push_addsOnePercent_andSaysWhy() {
        val normal = run(Calibration.NORMAL)
        val push = run(Calibration.PUSH)
        assertEquals(2.5f, normal.percentChange, 0.001f)
        assertEquals(3.5f, push.percentChange, 0.001f)
        assertEquals(103.75f, push.recommendedWeightKg, 0.001f)
        assertTrue(push.rationale, push.rationale.endsWith("Recent sets were easy, so a slightly bigger step."))
    }

    @Test fun push_neverPassesTheCap_intermediateWithMaxSurplus() {
        // 2.5 base + 1.5 surplus bonus + 1.0 push = 5.0 = OVERLOAD_PERCENT_MAX, not above it.
        assertEquals(4.0f, run(Calibration.NORMAL, rir = 4.5f).percentChange, 0.001f)
        assertEquals(5.0f, run(Calibration.PUSH, rir = 4.5f).percentChange, 0.001f)
    }

    @Test fun push_beginnerTierClampsAtTheCap() =
        assertEquals(5.0f, run(Calibration.PUSH, level = ExperienceLevel.NEW).percentChange, 0.001f)

    @Test fun ease_holdsTheReferenceWeightAndReps() {
        val r = run(Calibration.EASE)
        assertEquals(OverloadActionType.MAINTAIN, r.actionType)
        assertEquals(100f, r.recommendedWeightKg, 0.001f)
        assertEquals(8, r.recommendedReps)
        assertEquals(0f, r.percentChange, 0f)
        assertEquals("Recent targets were missed, so the weight is held today.", r.rationale)
    }

    @Test fun overshootHold_winsOverBoth() {
        for (c in listOf(Calibration.PUSH, Calibration.EASE)) {
            val r = run(c, rir = 0f)
            assertEquals(OverloadActionType.MAINTAIN, r.actionType)
            assertEquals("Last time was harder than planned: same weight today.", r.rationale)
        }
    }

    @Test fun yellowAndRed_areNeverChanged() {
        for (c in listOf(Calibration.PUSH, Calibration.EASE)) {
            assertEquals(run(null, ReadinessLevel.YELLOW), run(c, ReadinessLevel.YELLOW))
            assertEquals(run(null, ReadinessLevel.RED), run(c, ReadinessLevel.RED))
        }
    }

    @Test fun longBreak_stillWinsOverCalibration() {
        for (c in listOf(Calibration.PUSH, Calibration.EASE)) {
            assertEquals(run(null, days = 20), run(c, days = 20))
            assertEquals("Back after 20 days: same as last time today.", run(c, days = 20).rationale)
        }
    }

    @Test fun pushIsGreenOnly_noSentenceOnYellow() {
        assertFalse(run(Calibration.PUSH, ReadinessLevel.YELLOW).rationale.contains("slightly bigger"))
    }
}

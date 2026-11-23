package com.autofit.domain.overload

import com.autofit.domain.model.CheckIn
import com.autofit.domain.model.EffortTap
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.OverloadActionType
import com.autofit.domain.model.OverloadBasis
import com.autofit.domain.model.OverloadRecommendation
import com.autofit.domain.model.PerformanceLog
import com.autofit.domain.model.PreviousSet
import com.autofit.domain.model.ReadinessLevel
import com.autofit.domain.model.RirSource
import com.autofit.domain.readiness.Assessment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** beginner-red-hold spec: a simplified beginner's Red with no Red heart rate holds weight and reps. */
class BeginnerRedHoldTest {

    private val use = PrescribeOverloadUseCase()
    private val good = EffortTap.GOOD.estimatedRir

    private fun sets(kg: Float, effort: EffortTap, vararg reps: Int) =
        reps.mapIndexed { i, r -> PreviousSet(i + 1, kg, r, effort.estimatedRir, RirSource.EFFORT_TAP) }

    private val chest = sets(40f, EffortTap.GOOD, 10, 10, 9)

    private fun assessment(
        level: ReadinessLevel, rhr: Float? = null, reds: Int = 1, demo: Boolean = false,
        rirDelta: Float? = null, checkIn: CheckIn? = null
    ) = Assessment(level, rhr, null, null, rirDelta, null, null, reds, reds >= 2, emptyList(), isDemo = demo, checkIn = checkIn)

    private val runDown = assessment(ReadinessLevel.RED, checkIn = CheckIn.RUN_DOWN)

    private fun run(
        a: Assessment,
        simplified: Boolean = true,
        days: Int? = 3,
        previous: List<PreviousSet> = chest,
        bodyweight: Boolean = false
    ): OverloadRecommendation {
        val last = previous.last()
        val log = PerformanceLog("X", last.weightKg, last.reps, last.rirAchieved ?: 1.5f, 1.5f, ExperienceLevel.SOME, a.consecutiveReds)
        return use(
            log, previous, bodyweight, 8, 12, 1.5f, a.level, simplified = simplified,
            hasRealSignal = a.hasData, daysSinceLast = days,
            holdOnRed = simplified && a.redFromSelfReportOnly
        )!!
    }

    private fun assertRec(r: OverloadRecommendation, type: OverloadActionType, kg: Float, reps: Int) {
        assertEquals(r.toString(), type, r.actionType)
        assertEquals(r.toString(), kg, r.recommendedWeightKg, 0.001f)
        assertEquals(r.toString(), reps, r.recommendedReps)
    }

    // The spec only states the weight for an unchanged cut; the reps are whatever the existing Red path gives.
    private fun assertCut(r: OverloadRecommendation) {
        assertEquals(r.toString(), OverloadActionType.REDUCE_LOAD, r.actionType)
        assertEquals(r.toString(), 33.75f, r.recommendedWeightKg, 0.001f)
    }

    @Test fun case1_noRhr_runDown_holds() {
        val r = run(runDown)
        assertRec(r, OverloadActionType.MAINTAIN, 40f, 9)
        assertEquals("You're not feeling your best today, so weight and reps stay the same.", r.rationale)
        assertFalse(r.rationale.contains("RIR"))
    }

    @Test fun case2_redRhr_stillCuts() =
        assertCut(run(assessment(ReadinessLevel.RED, rhr = 9f, checkIn = CheckIn.FRESH)))

    @Test fun case3_yellowRhr_redCheckIn_holds() =
        assertRec(run(assessment(ReadinessLevel.RED, rhr = 5f, checkIn = CheckIn.RUN_DOWN)), OverloadActionType.MAINTAIN, 40f, 9)

    @Test fun case4_hardTap_noRhr_holds() {
        val hard = sets(40f, EffortTap.HARD, 10, 10, 9)
        assertRec(run(assessment(ReadinessLevel.RED, rirDelta = -2f), previous = hard), OverloadActionType.MAINTAIN, 40f, 9)
    }

    @Test fun case5_savedStreak_holdsInsteadOfDeload() =
        assertRec(run(assessment(ReadinessLevel.RED, reds = 2, checkIn = CheckIn.RUN_DOWN)), OverloadActionType.MAINTAIN, 40f, 9)

    @Test fun case6_longBreak28_reducesTenPercent() =
        assertRec(run(runDown, days = 30), OverloadActionType.REDUCE_LOAD, 36.25f, 9)

    @Test fun case7_longBreak20_holds() =
        assertRec(run(runDown, days = 20), OverloadActionType.MAINTAIN, 40f, 9)

    // Cases 8 and 9 both reach the use case as "not simplified" (CONSISTENT, or SOME with Show RIR on).
    @Test fun case8_9_notSimplified_stillCuts() =
        assertCut(run(runDown, simplified = false))

    @Test fun case10_bodyweightReps_unchanged() {
        val push = sets(0f, EffortTap.GOOD, 10, 10, 10)
        val r = run(runDown, previous = push, bodyweight = true)
        assertEquals(OverloadBasis.REPS, r.basis)
        val without = use(
            PerformanceLog("X", 0f, 10, good, 1.5f, ExperienceLevel.SOME, 1), push, true, 8, 12, 1.5f,
            ReadinessLevel.RED, simplified = true, daysSinceLast = 3
        )!!
        assertEquals(without.recommendedReps, r.recommendedReps)
        assertTrue(r.recommendedReps < 10)
    }

    @Test fun case11_demoRed_stillCuts() =
        assertCut(run(assessment(ReadinessLevel.RED, demo = true)))

    @Test fun case12_noData_yellow_beginnerProgressionUnchanged() =
        assertRec(run(assessment(ReadinessLevel.YELLOW, reds = 0)), OverloadActionType.INCREASE_REPS, 40f, 10)

    // post-deload 2.5 (23 Nov) replaced "re-bases and cuts as today": the re-based set is now HELD, never cut.
    @Test fun case13_topSetBelowRange_rebasesAndHolds() {
        val low = sets(40f, EffortTap.GOOD, 6, 6, 5)
        val r = run(runDown, previous = low)
        // Re-based from 40 x 6: e1RM 48, for 8 reps at RIR 1.5 = 36.46, held at 36.25 (was cut 15 % to 31.25).
        assertRec(r, OverloadActionType.MAINTAIN, 36.25f, 8)
        assertEquals(com.autofit.domain.model.ReasonCode.BEGINNER_RED_HOLD, r.reason.code)
        assertNotNull(r.rebasedFrom)
        // Without the hold (heart rate Red) the existing cut still applies.
        val without = use(
            PerformanceLog("X", 40f, 5, good, 1.5f, ExperienceLevel.SOME, 1), low, false, 8, 12, 1.5f,
            ReadinessLevel.RED, simplified = true, daysSinceLast = 3
        )!!
        assertEquals(OverloadActionType.REDUCE_LOAD, without.actionType)
    }

    @Test fun redFromSelfReportOnly_truthTable() {
        assertTrue(assessment(ReadinessLevel.RED, rhr = null).redFromSelfReportOnly)
        assertTrue(assessment(ReadinessLevel.RED, rhr = 5f).redFromSelfReportOnly)
        assertFalse(assessment(ReadinessLevel.RED, rhr = 9f).redFromSelfReportOnly)
        assertFalse(assessment(ReadinessLevel.YELLOW, rhr = null).redFromSelfReportOnly)
        assertFalse(assessment(ReadinessLevel.RED, rhr = null, demo = true).redFromSelfReportOnly)
    }

    @Test fun holdOnRedFalse_keepsNull() {
        assertNull(prescribeBeginner(chest, 8, 12, ReadinessLevel.RED, true, null))
        assertNotNull(prescribeBeginner(chest, 8, 12, ReadinessLevel.RED, true, null, holdOnRed = true))
    }
}

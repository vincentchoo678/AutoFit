package com.autofit.domain.overload

import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.model.EffortTap
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.OverloadActionType
import com.autofit.domain.model.OverloadRecommendation
import com.autofit.domain.model.PerformanceLog
import com.autofit.domain.model.PreviousSet
import com.autofit.domain.model.ReadinessLevel
import com.autofit.domain.model.ReasonCode
import com.autofit.domain.model.ReasonModifier
import com.autofit.domain.model.RirSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * why-this-weight spec, section 3.1: one test per ReasonCode. Each drives the use case with the inputs of an existing
 * test for that branch and asserts the code AND that weight / reps / percent are what that existing test expects.
 */
class ReasonCodeTest {

    private val use = PrescribeOverloadUseCase()

    private fun set(n: Int, kg: Float, reps: Int, rir: Float? = 1.5f) = PreviousSet(n, kg, reps, rir)
    private fun sets(vararg s: Pair<Float, Int>) = s.mapIndexed { i, (kg, reps) -> set(i + 1, kg, reps) }

    private fun run(
        previous: List<PreviousSet>,
        readiness: ReadinessLevel,
        repMin: Int = 8,
        repMax: Int = 12,
        level: ExperienceLevel = ExperienceLevel.CONSISTENT,
        reds: Int = 0,
        loadable: LoadableSettings? = null,
        simplified: Boolean = false,
        bodyweight: Boolean = false,
        days: Int? = null,
        calibration: Calibration = Calibration.NORMAL,
        hasRealSignal: Boolean = true,
        holdOnRed: Boolean = false
    ): OverloadRecommendation {
        val last = previous.last()
        val log = PerformanceLog("X", last.weightKg, last.reps, last.rirAchieved ?: 1.5f, 1.5f, level, reds)
        return use(
            log, previous, bodyweight, repMin, repMax, 1.5f, readiness, loadable, simplified = simplified,
            hasRealSignal = hasRealSignal, daysSinceLast = days, calibration = calibration, holdOnRed = holdOnRed
        )!!
    }

    private fun check(r: OverloadRecommendation, code: ReasonCode, type: OverloadActionType, kg: Float, reps: Int) {
        assertEquals(r.toString(), code, r.reason.code)
        assertEquals(r.toString(), type, r.actionType)
        assertEquals(r.toString(), kg, r.recommendedWeightKg, 0.001f)
        assertEquals(r.toString(), reps, r.recommendedReps)
    }

    private val even = sets(40f to 10, 40f to 10, 40f to 10)

    // ---- weighted readiness rules (ProgressionFixTest a6)
    @Test fun greenIncrease() {
        val r = run(even, ReadinessLevel.GREEN)
        check(r, ReasonCode.GREEN_INCREASE, OverloadActionType.INCREASE_LOAD, 41.25f, 10)
        assertEquals(2.5f, r.reason.percent!!, 0.001f)
        assertEquals(0f, r.reason.rirSurplus!!, 0.001f)
        assertTrue(r.reason.modifiers.isEmpty())
    }

    @Test fun greenIncrease_surplusIsRecorded() {
        val r = run(listOf(set(1, 40f, 10, 2.5f)), ReadinessLevel.GREEN)
        assertEquals(ReasonCode.GREEN_INCREASE, r.reason.code)
        assertEquals(1f, r.reason.rirSurplus!!, 0.001f)
        assertEquals(r.percentChange, r.reason.percent!!, 0.001f)
    }

    @Test fun yellowAddRep() =
        check(run(even, ReadinessLevel.YELLOW), ReasonCode.YELLOW_ADD_REP, OverloadActionType.INCREASE_REPS, 40f, 11)

    // RIR logged below target (0.5 < 1.5): hold weight and reps.
    @Test fun yellowHold_rirMissed() =
        check(run(listOf(set(1, 40f, 10, 0.5f)), ReadinessLevel.YELLOW), ReasonCode.YELLOW_HOLD, OverloadActionType.MAINTAIN, 40f, 10)

    @Test fun yellowHoldTopOfRange() =
        check(run(sets(40f to 12, 40f to 12), ReadinessLevel.YELLOW), ReasonCode.YELLOW_HOLD_TOP_OF_RANGE, OverloadActionType.MAINTAIN, 40f, 12)

    @Test fun redReduce() {
        val r = run(even, ReadinessLevel.RED, reds = 1)
        check(r, ReasonCode.RED_REDUCE, OverloadActionType.REDUCE_LOAD, 33.75f, 10)
        assertEquals(-15f, r.reason.percent!!, 0.001f)
    }

    @Test fun deload() {
        val r = run(even, ReadinessLevel.RED, reds = 2)
        check(r, ReasonCode.DELOAD, OverloadActionType.DELOAD, 32.5f, 7)
        assertEquals(2, r.reason.redStreak)
        assertEquals(-20f, r.reason.percent!!, 0.001f)
    }

    // ---- overshoot, calibration (OvershootHoldTest, CalibrationTest)
    @Test fun overshootHold() =
        check(
            run(listOf(set(1, 87.5f, 6, 0f), set(2, 82.5f, 6, 1.5f), set(3, 82.5f, 6, 1.5f)), ReadinessLevel.GREEN, repMin = 6, repMax = 10),
            ReasonCode.OVERSHOOT_HOLD, OverloadActionType.MAINTAIN, 87.5f, 6
        )

    private val bench = listOf(set(1, 100f, 8, 1.5f))

    @Test fun calibrationHold() =
        check(run(bench, ReadinessLevel.GREEN, repMin = 6, repMax = 10, calibration = Calibration.EASE),
            ReasonCode.CALIBRATION_HOLD, OverloadActionType.MAINTAIN, 100f, 8)

    @Test fun calibrationPush_isAGreenIncreaseWithAModifier() {
        val r = run(bench, ReadinessLevel.GREEN, repMin = 6, repMax = 10, calibration = Calibration.PUSH)
        assertEquals(ReasonCode.GREEN_INCREASE, r.reason.code)
        assertTrue(r.reason.modifiers.toString(), ReasonModifier.CALIBRATION_PUSH in r.reason.modifiers)
        assertEquals(3.5f, r.percentChange, 0.001f)
        val normal = run(bench, ReadinessLevel.GREEN, repMin = 6, repMax = 10)
        assertFalse(ReasonModifier.CALIBRATION_PUSH in normal.reason.modifiers)
    }

    // ---- never stalls (ProgressionFixTest b1, b2)
    @Test fun greenRepStep() =
        check(run(sets(20f to 10, 20f to 10, 20f to 10), ReadinessLevel.GREEN), ReasonCode.GREEN_REP_STEP, OverloadActionType.INCREASE_REPS, 20f, 11)

    @Test fun greenWeightStep() {
        val r = run(sets(20f to 12, 20f to 12, 20f to 12), ReadinessLevel.GREEN)
        check(r, ReasonCode.GREEN_WEIGHT_STEP, OverloadActionType.INCREASE_LOAD, 21.25f, 8)
        assertEquals(8, r.reason.repMin)
    }

    // ---- long break (LongBreakTest)
    @Test fun longBreakHold() {
        val r = run(even, ReadinessLevel.GREEN, days = 16)
        check(r, ReasonCode.LONG_BREAK_HOLD, OverloadActionType.MAINTAIN, 40f, 10)
        assertEquals(16, r.reason.days)
    }

    @Test fun longBreakReduce() {
        val r = run(even, ReadinessLevel.GREEN, days = 35)
        assertEquals(r.toString(), ReasonCode.LONG_BREAK_REDUCE, r.reason.code)
        assertEquals(OverloadActionType.REDUCE_LOAD, r.actionType)
        assertEquals(35, r.reason.days)
        assertEquals(r.percentChange, r.reason.percent!!, 0.001f)
    }

    // ---- re-based (ProgressionFixTest a5)
    @Test fun rebased() {
        val r = run(sets(110f to 1), ReadinessLevel.GREEN, repMin = 6, repMax = 10)
        check(r, ReasonCode.REBASED, OverloadActionType.MAINTAIN, 87.5f, 6)
        assertEquals(6, r.reason.repMin)
        assertEquals(10, r.reason.repMax)
        assertEquals(110f, r.reason.rebasedFromKg!!, 0.001f)
        assertEquals(1, r.reason.rebasedFromReps)
    }

    @Test fun rebased_redKeepsTheRedCodeAndRemembersTheSet() {
        val r = run(sets(110f to 1), ReadinessLevel.RED, repMin = 6, repMax = 10, reds = 1)
        assertEquals(ReasonCode.RED_REDUCE, r.reason.code)
        assertEquals(110f, r.reason.rebasedFromKg!!, 0.001f)
    }

    // ---- barbell snap (ProgressionFixTest b6)
    @Test fun loadableSnap_modifier() {
        val plates = LoadableSettings(20.0, listOf(25.0, 20.0, 15.0, 10.0, 5.0, 2.5))
        val r = run(even, ReadinessLevel.GREEN, loadable = plates)
        check(r, ReasonCode.GREEN_INCREASE, OverloadActionType.INCREASE_LOAD, 45f, 10)
        assertTrue(ReasonModifier.LOADABLE_SNAP in r.reason.modifiers)
        // Not snapped: no modifier.
        assertFalse(ReasonModifier.LOADABLE_SNAP in run(even, ReadinessLevel.GREEN).reason.modifiers)
    }

    // ---- beginner (simplified)
    private fun tapSets(kg: Float, effort: EffortTap, vararg reps: Int) =
        reps.mapIndexed { i, r -> PreviousSet(i + 1, kg, r, effort.estimatedRir, RirSource.EFFORT_TAP) }

    private fun beginner(
        previous: List<PreviousSet>,
        readiness: ReadinessLevel = ReadinessLevel.GREEN,
        hasRealSignal: Boolean = true,
        holdOnRed: Boolean = false
    ) = run(previous, readiness, level = ExperienceLevel.SOME, simplified = true, hasRealSignal = hasRealSignal, holdOnRed = holdOnRed, days = 3)

    @Test fun beginnerLoadUp() {
        val r = beginner(tapSets(40f, EffortTap.GOOD, 12, 12, 12))
        check(r, ReasonCode.BEGINNER_LOAD_UP, OverloadActionType.INCREASE_LOAD, 42.5f, 8)
        assertEquals(12, r.reason.repMax)
        assertEquals(8, r.reason.repMin)
        assertEquals(AutoFitConstants.BEGINNER_LOAD_STEP_PCT, r.reason.percent!!, 0.001f)
    }

    @Test fun beginnerAddRep() {
        val r = beginner(tapSets(40f, EffortTap.GOOD, 10, 10, 9))
        check(r, ReasonCode.BEGINNER_ADD_REP, OverloadActionType.INCREASE_REPS, 40f, 10)
        assertEquals(10, r.reason.targetReps)
    }

    @Test fun beginnerHoldHard() {
        val r = beginner(tapSets(40f, EffortTap.HARD, 12, 12, 12))
        check(r, ReasonCode.BEGINNER_HOLD_HARD, OverloadActionType.MAINTAIN, 40f, 12)
    }

    @Test fun beginnerHoldHard_whenARepIsStillAdded() {
        val r = beginner(tapSets(40f, EffortTap.HARD, 10, 10, 10))
        check(r, ReasonCode.BEGINNER_HOLD_HARD, OverloadActionType.INCREASE_REPS, 40f, 11)
        assertEquals(11, r.reason.targetReps)
    }

    @Test fun beginnerHoldMissed() {
        val r = beginner(tapSets(40f, EffortTap.GOOD, 12, 12, 6))
        check(r, ReasonCode.BEGINNER_HOLD_MISSED, OverloadActionType.MAINTAIN, 40f, 8)
        assertEquals(8, r.reason.repMin)
    }

    @Test fun beginnerYellowHold() =
        check(beginner(tapSets(40f, EffortTap.GOOD, 10, 10, 9), ReadinessLevel.YELLOW), ReasonCode.BEGINNER_YELLOW_HOLD, OverloadActionType.MAINTAIN, 40f, 9)

    @Test fun beginnerRedHold() =
        check(beginner(tapSets(40f, EffortTap.GOOD, 10, 10, 9), ReadinessLevel.RED, holdOnRed = true), ReasonCode.BEGINNER_RED_HOLD, OverloadActionType.MAINTAIN, 40f, 9)

    // ---- bodyweight reps (BodyweightOverloadTest style: 0 added kg)
    private fun bw(reps: Int, readiness: ReadinessLevel, reds: Int = 0, days: Int? = null, rir: Float = 1.5f) =
        run(listOf(set(1, 0f, reps, rir)), readiness, repMin = 8, repMax = 12, reds = reds, bodyweight = true, days = days)

    @Test fun bwGreenReps() {
        val r = bw(8, ReadinessLevel.GREEN)
        assertEquals(ReasonCode.BW_GREEN_REPS, r.reason.code)
        assertEquals(8 + AutoFitConstants.BW_REP_STEP, r.recommendedReps)
        assertEquals(r.recommendedReps, r.reason.targetReps)
    }

    @Test fun bwYellow() {
        val r = bw(8, ReadinessLevel.YELLOW)
        assertEquals(ReasonCode.BW_YELLOW, r.reason.code)
        assertEquals(9, r.recommendedReps)
    }

    @Test fun bwRed() {
        val r = bw(20, ReadinessLevel.RED, reds = 1)
        assertEquals(ReasonCode.BW_RED, r.reason.code)
        assertEquals(17, r.recommendedReps)
        assertEquals(-15f, r.reason.percent!!, 0.001f)
    }

    @Test fun bwDeload() {
        val r = bw(20, ReadinessLevel.RED, reds = 2)
        assertEquals(ReasonCode.BW_DELOAD, r.reason.code)
        assertEquals(16, r.recommendedReps)
        assertEquals(2, r.reason.redStreak)
    }

    @Test fun bwTopOfRange() {
        val r = bw(12, ReadinessLevel.GREEN)
        assertEquals(ReasonCode.BW_TOP_OF_RANGE, r.reason.code)
        assertTrue(r.topOfRange)
        assertEquals(12, r.reason.repMax)
        assertEquals(12, r.recommendedReps)
    }

    @Test fun bwLongBreakHold() {
        val r = bw(8, ReadinessLevel.GREEN, days = 14)
        assertEquals(ReasonCode.BW_LONG_BREAK_HOLD, r.reason.code)
        assertEquals(8, r.recommendedReps)
        assertEquals(14, r.reason.days)
    }

    @Test fun cardioAndFirstTime_haveNoReason() {
        assertNull(use(null, emptyList(), false, 8, 12, 1.5f, ReadinessLevel.GREEN))
    }
}

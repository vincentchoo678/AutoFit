package com.autofit.domain.overload

import com.autofit.domain.model.ReadinessLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** set-adjust spec, section 4 (cases 1-11) plus guards. */
class SetAdjustmentTest {

    private fun suggest(
        kg: Float, reps: Int, rir: Float?,
        target: Float = 1.5f, repMin: Int = 8, repMax: Int = 12,
        readiness: ReadinessLevel = ReadinessLevel.GREEN, deload: Boolean = false,
        remaining: Int = 2, steps: Int = 0, loadable: LoadableSettings? = null
    ) = suggestSetAdjustment(kg, reps, rir, target, repMin, repMax, readiness, deload, remaining, steps, loadable)

    private fun assertAdj(a: SetAdjustment?, dir: AdjustDirection, kg: Float) {
        assertNotNull(a)
        assertEquals(dir, a!!.direction)
        assertEquals(kg, a.newKg, 0.001f)
    }

    @Test fun case1_rirTooLow_green_goesDownToTheStepBelowFivePercent() =
        assertAdj(suggest(87.5f, 6, 0f, repMin = 6, repMax = 10), AdjustDirection.DOWN, 82.5f)

    @Test fun case2_gapExactlyOne_isNotHardEnough() =
        assertNull(suggest(87.5f, 6, 0.5f, repMin = 6, repMax = 10))

    @Test fun case3_repsBelowRange_blankRir_yellow_goesDown() =
        assertAdj(suggest(40f, 6, null, readiness = ReadinessLevel.YELLOW), AdjustDirection.DOWN, 37.5f)

    @Test fun case4_rirFarAboveTarget_green_goesUp() =
        assertAdj(suggest(40f, 10, 4f), AdjustDirection.UP, 41.25f)

    @Test fun case5_gapExactlyTwo_isEasyEnough() =
        assertAdj(suggest(40f, 10, 3.5f), AdjustDirection.UP, 41.25f)

    @Test fun case6_up_needsGreenAndNoDeload() {
        assertNull(suggest(40f, 10, 4f, readiness = ReadinessLevel.YELLOW))
        assertNull(suggest(40f, 10, 4f, readiness = ReadinessLevel.RED))
        assertNull(suggest(40f, 10, 4f, readiness = ReadinessLevel.GREEN, deload = true))
    }

    @Test fun case7_up_isAtLeastOneStep() =
        assertAdj(suggest(20f, 10, 4f), AdjustDirection.UP, 21.25f)

    @Test fun case8_lightWeights_downIsOneStep_andNeverBelowZero() {
        assertAdj(suggest(2.5f, 6, 0f), AdjustDirection.DOWN, 1.25f)
        assertNull(suggest(1.25f, 6, 0f)) // cannot go lower
    }

    @Test fun case9_lastSetOfTheExercise_isNull() = assertNull(suggest(87.5f, 6, 0f, remaining = 0))

    @Test fun case10_afterTwoAppliedSteps_isNull() {
        assertNull(suggest(87.5f, 6, 0f, repMin = 6, repMax = 10, steps = 2))
        assertNotNull(suggest(87.5f, 6, 0f, repMin = 6, repMax = 10, steps = 1))
    }

    @Test fun case11_barbell_snapsDownToTheLargestLoadableNotAbove() {
        val plates = LoadableSettings(20.0, listOf(20.0, 10.0, 5.0, 2.5))
        // 83.125 target; loadable weights step 5 kg, so the largest not above it is 80.
        assertAdj(suggest(87.5f, 6, 0f, repMin = 6, repMax = 10, loadable = plates), AdjustDirection.DOWN, 80f)
    }

    @Test fun barbell_up_snapsUpToTheSmallestLoadableAbove() {
        val plates = LoadableSettings(20.0, listOf(20.0, 10.0, 5.0, 2.5))
        // 40 x 1.025 = 41; loadable steps are 5 kg, so the smallest not below 41 and above 40 is 45.
        assertAdj(suggest(40f, 10, 4f, loadable = plates), AdjustDirection.UP, 45f)
    }

    @Test fun noLoad_isNull() = assertNull(suggest(0f, 6, 0f))

    @Test fun downWins_whenBothCouldApply() {
        // Reps below range AND a very high RIR: the safer direction wins.
        assertEquals(AdjustDirection.DOWN, suggest(40f, 5, 4f)!!.direction)
    }

    @Test fun simplifiedMode_noTypedRir_onlyTheRepsRuleFires() {
        assertNull(suggest(40f, 10, null)) // no RIR: no UP, and reps are in range
        assertNotNull(suggest(40f, 5, null)) // reps below the range still fires
    }

    @Test fun reasonText_neverMentionsRir_andNothingChangesReps() {
        val down = suggest(87.5f, 6, 0f, repMin = 6, repMax = 10)!!
        val up = suggest(40f, 10, 4f)!!
        listOf(down, up).forEach { assertFalse(it.reason, it.reason.contains("RIR", ignoreCase = true)) }
        assertEquals("That set was harder than planned.", down.reason)
        assertEquals("That set was easier than planned.", up.reason)
    }
}

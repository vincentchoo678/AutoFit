package com.autofit.domain.overload

import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.OverloadActionType
import com.autofit.domain.model.OverloadBasis
import com.autofit.domain.model.PerformanceLog
import com.autofit.domain.model.PreviousSet
import com.autofit.domain.model.ReadinessLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BodyweightOverloadTest {

    private val targetRir = 2f
    private val repMin = 6
    private val repMax = 20

    /** Three sets of [reps] at [rir], with [kg] added. */
    private fun sets(reps: Int, rir: Float, kg: Float = 0f) =
        (1..3).map { PreviousSet(it, kg, reps, rir) }

    private fun rx(
        previous: List<PreviousSet>,
        readiness: ReadinessLevel,
        reds: Int = 0,
        max: Int = repMax
    ) = prescribeBodyweightReps(previous, repMin, max, targetRir, readiness, reds)!!

    @Test fun green_addsOneRep() {
        val r = rx(sets(10, 2.5f), ReadinessLevel.GREEN)
        assertEquals(11, r.recommendedReps)
        assertEquals(OverloadBasis.REPS, r.basis)
        assertEquals(OverloadActionType.INCREASE_REPS, r.actionType)
        assertFalse(r.topOfRange)
    }

    @Test fun green_addsTwoRepsAtSurplusTwo() {
        assertEquals(12, rx(sets(10, 4f), ReadinessLevel.GREEN).recommendedReps) // surplus exactly 2.0
        assertEquals(11, rx(sets(10, 3.5f), ReadinessLevel.GREEN).recommendedReps) // surplus 1.5
    }

    @Test fun green_isCappedAtRepMax() {
        val r = rx(sets(19, 4f), ReadinessLevel.GREEN) // wants 21
        assertEquals(20, r.recommendedReps)
        assertFalse(r.topOfRange) // 19 is still below the top
    }

    @Test fun yellow_metAddsOne_missedHolds() {
        assertEquals(11, rx(sets(10, 2f), ReadinessLevel.YELLOW).recommendedReps)
        val held = rx(sets(10, 1f), ReadinessLevel.YELLOW)
        assertEquals(10, held.recommendedReps)
        assertEquals(OverloadActionType.MAINTAIN, held.actionType)
    }

    @Test fun red_reducesBy15Percent_neverBelowOne() {
        val r = rx(sets(20, 2f), ReadinessLevel.RED, reds = 1)
        assertEquals(17, r.recommendedReps)
        assertEquals(OverloadActionType.REDUCE_LOAD, r.actionType)
        assertEquals(1, rx(sets(1, 2f), ReadinessLevel.RED, reds = 1).recommendedReps)
    }

    @Test fun deload_usesRepFactor_andTheWeightedVolumeRule() {
        val r = rx(sets(20, 2f), ReadinessLevel.RED, reds = 2)
        assertEquals(16, r.recommendedReps)
        assertEquals(OverloadActionType.DELOAD, r.actionType)
        // Only reps change (the set count is unchanged), so the text states the rep cut and promises no volume cut (review L7).
        assertTrue(r.rationale.contains("reps -20%"))
        assertFalse(r.rationale.contains("volume"))
        assertEquals(1, rx(sets(1, 2f), ReadinessLevel.RED, reds = 3).recommendedReps)
    }

    @Test fun topOfRange_onGreenAndYellow_keepsRepMax() {
        val green = rx(sets(20, 2f), ReadinessLevel.GREEN)
        assertEquals(20, green.recommendedReps)
        assertTrue(green.topOfRange)
        val yellow = rx(sets(12, 2f), ReadinessLevel.YELLOW, max = 12)
        assertEquals(12, yellow.recommendedReps)
        assertTrue(yellow.topOfRange)
    }

    @Test fun lastRepsAboveRange_areCappedToRepMax() {
        val r = rx(sets(25, 2f), ReadinessLevel.GREEN)
        assertEquals(20, r.recommendedReps)
        assertTrue(r.topOfRange)
    }

    @Test fun noHistory_noTarget() {
        assertNull(prescribeBodyweightReps(emptyList(), repMin, repMax, targetRir, ReadinessLevel.GREEN, 0))
    }

    // ---- entry point ----

    private val entry = PrescribeOverloadUseCase()

    private fun log(weight: Float, reps: Int, rir: Float) =
        PerformanceLog("X", weight, reps, rir, targetRir, ExperienceLevel.CONSISTENT, 0)

    @Test fun bodyweightWithAddedLoad_usesTheWeightedPath() {
        val previous = sets(10, 2f, kg = 5f)
        val log = log(5f, 10, 2f)
        val r = entry(log, previous, true, repMin, repMax, targetRir, ReadinessLevel.GREEN)!!
        assertEquals(OverloadBasis.WEIGHT, r.basis)
        // progression-fix rule B: 5 kg x 1.025 rounds back to 5 kg, so Green adds one rep instead of a fake "+2.5%".
        assertEquals(OverloadActionType.INCREASE_REPS, r.actionType)
        assertEquals(5f, r.recommendedWeightKg, 0f)
        assertEquals(11, r.recommendedReps)
        assertEquals(0f, r.percentChange, 0f)
        assertEquals("Fully recovered. The next weight step is too big a jump, so add one rep first.", r.rationale)
    }

    @Test fun bodyweightWithNoAddedLoad_usesReps() {
        val r = entry(log(0f, 10, 2f), sets(10, 2f), true, repMin, repMax, targetRir, ReadinessLevel.GREEN)!!
        assertEquals(OverloadBasis.REPS, r.basis)
        assertEquals(11, r.recommendedReps)
    }

    @Test fun weightedExercise_isIdenticalToTheOldPath() {
        val log = log(80f, 8, 2.5f)
        ReadinessLevel.entries.forEach { level ->
            val viaEntry = entry(log, sets(8, 2.5f, kg = 80f), false, repMin, repMax, targetRir, level)
            assertEquals(CalculateProgressiveOverloadUseCase()(log, level), viaEntry)
            assertEquals(OverloadBasis.WEIGHT, viaEntry!!.basis)
        }
    }

    @Test fun noHistory_entryPointReturnsNull() {
        assertNull(entry(null, emptyList(), true, repMin, repMax, targetRir, ReadinessLevel.GREEN))
        assertNull(entry(null, emptyList(), false, repMin, repMax, targetRir, ReadinessLevel.GREEN))
    }
}

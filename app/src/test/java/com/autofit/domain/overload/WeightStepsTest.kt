package com.autofit.domain.overload

import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.OverloadActionType
import com.autofit.domain.model.OverloadRecommendation
import com.autofit.domain.model.PerformanceLog
import com.autofit.domain.model.PreviousSet
import com.autofit.domain.model.ReadinessLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** weight-steps spec section 3: CONSISTENT, range 8-12, RIR on target (1.5), 3 equal sets. */
class WeightStepsTest {

    private val use = PrescribeOverloadUseCase()

    private fun run(kg: Float, reps: Int, readiness: ReadinessLevel, step: Float, reds: Int = 0): OverloadRecommendation {
        val sets = (1..3).map { PreviousSet(it, kg, reps, 1.5f) }
        val log = PerformanceLog("X", kg, reps, 1.5f, 1.5f, ExperienceLevel.CONSISTENT, reds)
        return use(log, sets, false, 8, 12, 1.5f, readiness, stepKg = step)!!
    }

    private fun assertRec(r: OverloadRecommendation, kg: Float, reps: Int) {
        assertEquals(r.toString(), kg, r.recommendedWeightKg, 0.001f)
        assertEquals(r.toString(), reps, r.recommendedReps)
    }

    // ---- dumbbell step 2 ----
    @Test fun dumbbell2_green_40x10_gives42x10() = assertRec(run(40f, 10, ReadinessLevel.GREEN, 2f), 42f, 10)
    @Test fun dumbbell2_green_20x10_stallGuard_20x11() = assertRec(run(20f, 10, ReadinessLevel.GREEN, 2f), 20f, 11)
    @Test fun dumbbell2_green_20x12_gives22x8() = assertRec(run(20f, 12, ReadinessLevel.GREEN, 2f), 22f, 8)
    @Test fun dumbbell2_red_40x10_gives34x10() = assertRec(run(40f, 10, ReadinessLevel.RED, 2f, reds = 1), 34f, 10)
    @Test fun dumbbell2_deload_40x10_gives32x7() {
        val r = run(40f, 10, ReadinessLevel.RED, 2f, reds = 2)
        assertEquals(OverloadActionType.DELOAD, r.actionType)
        assertRec(r, 32f, 7)
    }

    // ---- machine step 5 ----
    @Test fun machine5_green_60x10_stallGuard_60x11() = assertRec(run(60f, 10, ReadinessLevel.GREEN, 5f), 60f, 11)
    @Test fun machine5_green_60x12_gives65x8() = assertRec(run(60f, 12, ReadinessLevel.GREEN, 5f), 65f, 8)
    @Test fun machine5_red_60x10_gives50x10() = assertRec(run(60f, 10, ReadinessLevel.RED, 5f, reds = 1), 50f, 10)

    @Test fun cutsNeverLandAboveThePreviousWeight() {
        // 7.5 x 0.85 = 6.375, which a 10 kg step would round UP to 10.
        val r = run(7.5f, 10, ReadinessLevel.RED, 10f, reds = 1)
        assertTrue(r.toString(), r.recommendedWeightKg <= 7.5f)
    }

    // ---- defaults: omitting the step is identical to passing 1.25 ----
    @Test fun defaultStep_matchesTheOldBehaviour_acrossReadinessAndLoads() {
        for (readiness in ReadinessLevel.entries) for (kg in listOf(20f, 41.25f, 60f, 101f)) for (reps in listOf(8, 10, 12)) {
            val sets = (1..3).map { PreviousSet(it, kg, reps, 1.5f) }
            val log = PerformanceLog("X", kg, reps, 1.5f, 1.5f, ExperienceLevel.CONSISTENT, 1)
            val omitted = use(log, sets, false, 8, 12, 1.5f, readiness)
            val explicit = use(log, sets, false, 8, 12, 1.5f, readiness, stepKg = 1.25f)
            assertEquals(omitted, explicit)
        }
    }

    @Test fun defaultStep_green_100x10_staysAtTheOld102_5() = assertRec(run(100f, 10, ReadinessLevel.GREEN, 1.25f), 102.5f, 10)
}

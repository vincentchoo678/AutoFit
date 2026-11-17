package com.autofit.domain.overload

import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.OverloadActionType
import com.autofit.domain.model.PerformanceLog
import com.autofit.domain.model.PreviousSet
import com.autofit.domain.model.ReadinessLevel
import com.autofit.domain.model.RebasedFrom
import com.autofit.domain.workout.platesPerSide
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * rep-range-clamp spec: a last set whose reps are outside the routine's rep range is re-based into the range before
 * the weighted rule runs. A single uses the app's own e1RM helper (1 rep = the weight itself), so 110 kg x 1 for
 * 6 reps at RIR 1.5 is 110 / 1.25 = 88 kg.
 */
class RepRangeClampTest {

    private val use = PrescribeOverloadUseCase()
    private val plates = LoadableSettings(20.0, listOf(25.0, 20.0, 15.0, 10.0, 5.0, 2.5, 1.25))

    private fun log(kg: Float, reps: Int, targetRir: Float = 1.5f, reds: Int = 0, level: ExperienceLevel = ExperienceLevel.CONSISTENT) =
        PerformanceLog("Barbell Bench Press", kg, reps, lastRirAchieved = 0f, targetRir = targetRir, experienceLevel = level, consecutiveRedFlags = reds)

    private fun sets(kg: Float, reps: Int) = listOf(PreviousSet(1, kg, reps, 0f))

    private fun run(
        log: PerformanceLog, repMin: Int, repMax: Int, readiness: ReadinessLevel,
        loadable: LoadableSettings? = null, simplified: Boolean = false
    ) = use(
        log, sets(log.lastWeightKg, log.lastReps), false, repMin, repMax, log.targetRir, readiness, loadable,
        simplified = simplified
    )!!

    // ---- A-D: a heavy single in a 6-10 range ----

    @Test fun a_green_singleBelowTheRange_holdsTheRebasedWeight() {
        val r = run(log(110f, 1), 6, 10, ReadinessLevel.GREEN)
        assertEquals(OverloadActionType.MAINTAIN, r.actionType)
        assertEquals(87.5f, r.recommendedWeightKg, 0f)
        assertEquals(6, r.recommendedReps)
        assertEquals(0f, r.percentChange, 0f)
        assertNull(r.computedWeightKg)
        assertEquals(
            "Last time was 110 kg x 1, outside the 6-10 rep range. Weight re-estimated for 6 reps at RIR 1.5.",
            r.rationale
        )
    }

    @Test fun b_yellow_singleBelowTheRange_holdsTheRebasedWeight_noExtraRep() {
        val r = run(log(110f, 1), 6, 10, ReadinessLevel.YELLOW)
        assertEquals(OverloadActionType.MAINTAIN, r.actionType)
        assertEquals(87.5f, r.recommendedWeightKg, 0f)
        assertEquals(6, r.recommendedReps)
    }

    @Test fun c_red_reducesFromTheRebasedWeight() {
        val r = run(log(110f, 1, reds = 1), 6, 10, ReadinessLevel.RED)
        assertEquals(OverloadActionType.REDUCE_LOAD, r.actionType)
        assertEquals(75f, r.recommendedWeightKg, 0f)
        assertEquals(6, r.recommendedReps)
        assertEquals(AutoFitConstants.SINGLE_RED_REDUCTION_PERCENT, r.percentChange, 0f)
        assertTrue(r.rationale, r.rationale.startsWith("Last time was 110 kg x 1, outside the 6-10 rep range."))
        assertTrue(r.rationale, r.rationale.endsWith("Fatigued this session. Load reduced -15% to aid recovery."))
    }

    @Test fun d_deload_cutsLoadAndRepsFromTheRebasedSet() {
        val r = run(log(110f, 1, reds = AutoFitConstants.CONSECUTIVE_RED_FLAGS_FOR_DELOAD), 6, 10, ReadinessLevel.RED)
        assertEquals(OverloadActionType.DELOAD, r.actionType)
        assertEquals(70f, r.recommendedWeightKg, 0f)
        assertEquals(4, r.recommendedReps)
        assertTrue(r.rationale, r.rationale.contains("re-estimated for 6 reps"))
        assertTrue(r.rationale, r.rationale.contains("Full deload"))
    }

    // ---- E-F: a long set above the range ----

    @Test fun e_green_setAboveTheRange_isRebasedToTheTopOfTheRange() {
        val r = run(log(60f, 15, targetRir = 2f), 6, 10, ReadinessLevel.GREEN)
        assertEquals(OverloadActionType.MAINTAIN, r.actionType)
        assertEquals(63.75f, r.recommendedWeightKg, 0f)
        assertEquals(10, r.recommendedReps)
    }

    @Test fun f_green_veryLongSet_capsTheSourceRepsAtTheE1rmLimit() {
        // 25 reps counts as 15 (E1RM_MAX_REPS): e1RM 60 -> 60 / (1 + 14/30) = 40.9.
        val r = run(log(40f, 25, targetRir = 2f), 8, 12, ReadinessLevel.GREEN)
        assertEquals(OverloadActionType.MAINTAIN, r.actionType)
        assertEquals(41.25f, r.recommendedWeightKg, 0f)
        assertEquals(12, r.recommendedReps)
    }

    // ---- G-I: the rule does not fire ----

    @Test fun g_lastSetInsideTheRange_isUnchanged_forEveryReadiness() {
        for (reps in listOf(6, 8, 10)) for (level in ReadinessLevel.entries) {
            // overshoot-hold (owner-approved): logged RIR 0.5 = exactly 1.0 under the 1.5 target. The overshoot hold is strict
            // (a gap of exactly 1.0 does not hold), so Green still increases like the plain rule; and 0.5 < target keeps
            // Yellow on its "hold" branch, so the Yellow cap at the top of the range stays out of this comparison.
            val l = log(100f, reps).copy(lastRirAchieved = 0.5f)
            val onBoundary = listOf(PreviousSet(1, 100f, reps, 0.5f))
            assertEquals(
                CalculateProgressiveOverloadUseCase()(l, level),
                use(l, onBoundary, false, 6, 10, l.targetRir, level)!!
            )
        }
    }

    @Test fun h_zeroKg_skipsTheRule() {
        val l = log(0f, 1)
        assertEquals(CalculateProgressiveOverloadUseCase()(l, ReadinessLevel.GREEN), run(l, 6, 10, ReadinessLevel.GREEN))
    }

    // Follow-up: the beginner rule steps aside when no top set reached the range, so simplified mode re-bases too.
    @Test fun i_simplifiedMode_singleBelowTheRange_isRebased_withoutRirWording() {
        val l = log(110f, 1, level = ExperienceLevel.SOME)
        for (level in listOf(ReadinessLevel.GREEN, ReadinessLevel.YELLOW)) {
            val r = run(l, 6, 10, level, simplified = true)
            assertEquals(OverloadActionType.MAINTAIN, r.actionType)
            assertEquals(87.5f, r.recommendedWeightKg, 0f)
            assertEquals(6, r.recommendedReps)
            assertEquals(RebasedFrom(110f, 1), r.rebasedFrom)
            assertEquals("Last time was 110 kg x 1, outside the 6-10 rep range. Weight re-estimated for 6 reps.", r.rationale)
        }
    }

    // Top sets 60 kg x 4, x 4 (below 8-12), then a lighter back-off set that IS in the range and was logged last.
    private val backOff = listOf(PreviousSet(1, 60f, 4, null), PreviousSet(2, 60f, 4, null), PreviousSet(3, 50f, 10, null))

    @Test fun simplifiedMode_rebasesFromTheTopWeightSet_notFromALighterBackOffSet() {
        val l = log(50f, 10, targetRir = 2f, level = ExperienceLevel.SOME)
        val r = use(l, backOff, false, 8, 12, 2f, ReadinessLevel.GREEN, simplified = true)!!
        assertEquals(OverloadActionType.MAINTAIN, r.actionType)
        // e1RM of 60 x 4 = 68 -> 68 / (1 + 10/30) = 51 -> 51.25 on the 1.25 kg grid.
        assertEquals(51.25f, r.recommendedWeightKg, 0f)
        assertEquals(8, r.recommendedReps)
        assertEquals(RebasedFrom(60f, 4), r.rebasedFrom)
        assertTrue(r.rationale, r.rationale.startsWith("Last time was 60 kg x 4, outside the 8-12 rep range."))
    }

    @Test fun notSimplified_sameBackOffHistory_isUnchanged() {
        val l = log(50f, 10, targetRir = 2f)
        val r = use(l, backOff, false, 8, 12, 2f, ReadinessLevel.GREEN)!!
        assertEquals(CalculateProgressiveOverloadUseCase()(l, ReadinessLevel.GREEN), r)
        assertNull(r.rebasedFrom)
    }

    @Test fun rebasedFrom_isSetOnlyByTheRebasePath() {
        assertEquals(RebasedFrom(110f, 1), run(log(110f, 1), 6, 10, ReadinessLevel.GREEN).rebasedFrom)
        assertEquals(RebasedFrom(110f, 1), run(log(110f, 1, reds = 1), 6, 10, ReadinessLevel.RED).rebasedFrom)
        assertNull(run(log(100f, 8), 6, 10, ReadinessLevel.GREEN).rebasedFrom)
    }

    // ---- barbell snap and simplified wording ----

    @Test fun a_barbell_snapsDownFromTheRebasedWeight() {
        val r = run(log(110f, 1), 6, 10, ReadinessLevel.GREEN, plates)
        assertEquals(OverloadActionType.MAINTAIN, r.actionType)
        assertEquals(6, r.recommendedReps)
        // Re-based 88 kg is not loadable (2.5 kg steps): the hold goes down to 87.5, never up to 90.
        assertEquals(87.5f, r.recommendedWeightKg, 0f)
        assertTrue(platesPerSide(r.recommendedWeightKg.toDouble(), 20.0, plates.platesKg).exact)
        assertEquals(87.5f, r.computedWeightKg!!, 0f)
        // The percent refers to the re-based 88 kg, not to the original 110 kg.
        assertEquals(actualPercentChange(87.5f, 88f), r.percentChange, 0f)
    }

    @Test fun c_barbell_redSnapsBelowTheRebasedWeight() {
        val r = run(log(110f, 1, reds = 1), 6, 10, ReadinessLevel.RED, plates)
        assertEquals(OverloadActionType.REDUCE_LOAD, r.actionType)
        // 88 x 0.85 = 74.8 -> nearest loadable 75.
        assertEquals(75f, r.recommendedWeightKg, 0f)
        assertEquals(6, r.recommendedReps)
    }

    @Test fun simplifiedRed_rebasedSentence_hasNoRir() {
        val r = run(log(110f, 1, reds = 1, level = ExperienceLevel.SOME), 6, 10, ReadinessLevel.RED, simplified = true)
        assertEquals(75f, r.recommendedWeightKg, 0f)
        assertFalse(r.rationale, r.rationale.contains("rir", ignoreCase = true))
        assertTrue(r.rationale, r.rationale.contains("Weight re-estimated for 6 reps."))
    }
}

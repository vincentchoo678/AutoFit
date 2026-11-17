package com.autofit.domain.overload

import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.OverloadActionType
import com.autofit.domain.model.OverloadActionType.DELOAD
import com.autofit.domain.model.OverloadActionType.INCREASE_LOAD
import com.autofit.domain.model.OverloadActionType.INCREASE_REPS
import com.autofit.domain.model.OverloadActionType.MAINTAIN
import com.autofit.domain.model.OverloadActionType.REDUCE_LOAD
import com.autofit.domain.model.OverloadBasis
import com.autofit.domain.model.PerformanceLog
import com.autofit.domain.model.PreviousSet
import com.autofit.domain.model.ReadinessLevel
import com.autofit.presentation.workout.PrescriptionInfo
import com.autofit.presentation.workout.roundedNote
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LoadableWeightTest {

    private val defaults = LoadableSettings(20.0, listOf(25.0, 20.0, 15.0, 10.0, 5.0, 2.5, 1.25))
    private val bigPlates = LoadableSettings(20.0, listOf(20.0, 10.0, 5.0))

    private fun load(action: OverloadActionType, computed: Float, last: Float, s: LoadableSettings = defaults) =
        toLoadableBarbellWeight(action, computed, last, s)

    @Test fun loadableList_stepsOf2_5_withDefaultPlates() {
        val list = loadableWeights(20.0, defaults.platesKg, 30.0)
        assertEquals(listOf(20.0, 22.5, 25.0, 27.5, 30.0), list)
    }

    @Test fun loadableList_bigPlatesOnly_stepsOfTen() {
        assertEquals(listOf(20.0, 30.0, 40.0, 50.0), loadableWeights(20.0, bigPlates.platesKg, 50.0))
    }

    // 1. Increase
    @Test fun increase_computed84_last80_gives85() = assertEquals(85f, load(INCREASE_LOAD, 84f, 80f))
    @Test fun increase_computed81_25_last80_gives82_5() = assertEquals(82.5f, load(INCREASE_LOAD, 81.25f, 80f))
    @Test fun increase_nearestNotAboveLast_goesToNextAbove() = assertEquals(82.5f, load(INCREASE_LOAD, 80.5f, 80f))

    // 2. Maintain
    @Test fun maintain_loadableLastKept() = assertEquals(80f, load(MAINTAIN, 80f, 80f))
    @Test fun maintain_unloadableLast_tieGoesToTheLighter() = assertEquals(80f, load(MAINTAIN, 81.25f, 81.25f))
    @Test fun increaseReps_behavesLikeMaintain() = assertEquals(80f, load(INCREASE_REPS, 80f, 80f))

    // 2b. A hold never rounds up (bar 20, plates 20/10/5/2.5 -> loadable every 5 kg)
    private val noSmallPlates = LoadableSettings(20.0, listOf(20.0, 10.0, 5.0, 2.5))
    @Test fun hold_88_75_snapsDownTo85() = assertEquals(85f, load(MAINTAIN, 88.75f, 88.75f, noSmallPlates))
    @Test fun hold_87_5_snapsDownTo85() = assertEquals(85f, load(MAINTAIN, 87.5f, 87.5f, noSmallPlates))
    @Test fun hold_90_staysAt90() = assertEquals(90f, load(MAINTAIN, 90f, 90f, noSmallPlates))
    @Test fun increaseReps_88_75_snapsDownTo85() = assertEquals(85f, load(INCREASE_REPS, 88.75f, 88.75f, noSmallPlates))

    // 3. Reduce / deload
    @Test fun reduce_68_last80_gives67_5() = assertEquals(67.5f, load(REDUCE_LOAD, 68f, 80f))
    @Test fun deload_64_last80_gives65() = assertEquals(65f, load(DELOAD, 64f, 80f))
    @Test fun reduce_nearestNotBelowLast_goesToNextBelow() = assertEquals(77.5f, load(REDUCE_LOAD, 79f, 80f))

    // 4. Never below the bar
    @Test fun deload_neverBelowTheBar() = assertEquals(20f, load(DELOAD, 18f, 22.5f))

    // 5. Other plates
    @Test fun bigPlates_increaseFrom60Computed61_5_gives70() = assertEquals(70f, load(INCREASE_LOAD, 61.5f, 60f, bigPlates))

    @Test fun results_areAlwaysLoadable_andPlatesSheetCallsThemExact() {
        listOf(INCREASE_LOAD, MAINTAIN, REDUCE_LOAD, DELOAD).forEach { a ->
            listOf(63.75f, 81.25f, 97.5f, 43.75f).forEach { computed ->
                val kg = load(a, computed, 80f)
                assertTrue("$a $computed -> $kg", com.autofit.domain.workout.platesPerSide(kg.toDouble(), 20.0, defaults.platesKg).exact)
            }
        }
    }

    // 6-8. Through the single entry point
    private val entry = PrescribeOverloadUseCase()
    private fun log(weight: Float, rir: Float = 2f, reps: Int = 8, reds: Int = 0) =
        PerformanceLog("Bench", weight, reps, rir, 2f, ExperienceLevel.CONSISTENT, reds)
    private fun sets(kg: Float) = listOf(PreviousSet(1, kg, 8, 2f))
    private fun run(log: PerformanceLog, level: ReadinessLevel, loadable: LoadableSettings?) =
        entry(log, sets(log.lastWeightKg), false, 6, 10, 2f, level, loadable)

    @Test fun nonBarbell_isUnchanged_andKeeps1_25Rounding() {
        // RIR 2.0 matches the logged sets (sets() uses RIR 2): the rule now reads the sets' lowest RIR, so +2.5%.
        val l = log(80f, rir = 2f)
        val plain = com.autofit.domain.overload.CalculateProgressiveOverloadUseCase()(l, ReadinessLevel.GREEN)
        assertEquals(plain, run(l, ReadinessLevel.GREEN, null))
        assertNull(run(l, ReadinessLevel.GREEN, null)!!.computedWeightKg)
    }

    @Test fun firstTime_noHistory_staysNull() {
        assertNull(entry(null, emptyList(), false, 6, 10, 2f, ReadinessLevel.GREEN, defaults))
    }

    @Test fun bodyweightRepBased_isUnchanged() {
        val prev = listOf(PreviousSet(1, 0f, 10, 2f))
        val a = entry(log(0f, reps = 10), prev, true, 6, 20, 2f, ReadinessLevel.GREEN, null)!!
        val b = entry(log(0f, reps = 10), prev, true, 6, 20, 2f, ReadinessLevel.GREEN, defaults)!!
        assertEquals(OverloadBasis.REPS, b.basis)
        assertEquals(a, b)
    }

    @Test fun percentChange_reflectsTheLoadableWeight() {
        assertEquals(3.1f, actualPercentChange(82.5f, 80f), 0f)
        assertEquals(-18.8f, actualPercentChange(65f, 80f), 0f)
        assertEquals(0f, actualPercentChange(60f, 0f), 0f)
    }

    @Test fun barbellDeload_isRoundedAndKeepsActionAndRationale() {
        val l = log(80f, reds = 2)
        val plain = com.autofit.domain.overload.CalculateProgressiveOverloadUseCase()(l, ReadinessLevel.RED)
        val r = run(l, ReadinessLevel.RED, defaults)!!
        assertEquals(DELOAD, r.actionType)
        assertEquals(plain.rationale, r.rationale)
        assertEquals(plain.recommendedWeightKg, r.computedWeightKg)
        // The algorithm's deload for 80 kg shows as 63.75 (80 x 0.8 rounded to 1.25), but the snap starts from the
        // unrounded 64, which is nearer to 65 than to 62.5.
        assertEquals(63.75f, r.computedWeightKg!!, 0f)
        assertEquals(65f, r.recommendedWeightKg, 0f)
        assertEquals(actualPercentChange(65f, 80f), r.percentChange, 0f)
        assertEquals(-18.8f, r.percentChange, 0f)
        assertEquals(plain.recommendedReps, r.recommendedReps)
    }

    @Test fun rawValueExactlyBetweenTwoLoadableWeights_takesTheLighterOne() {
        // 63.75 is exactly between loadable 62.5 and 65 (a raw value, as the snap now receives it).
        assertEquals(62.5f, load(DELOAD, 63.75f, 80f))
        assertEquals(62.5f, load(REDUCE_LOAD, 63.75f, 80f))
        // Same for an increase: 83.75 sits between 82.5 and 85.
        assertEquals(82.5f, load(INCREASE_LOAD, 83.75f, 80f))
    }

    @Test fun barbellIncrease_moves_toALoadableStep() {
        val r = run(log(80f, rir = 3f), ReadinessLevel.GREEN, defaults)!!
        assertEquals(INCREASE_LOAD, r.actionType)
        assertTrue(r.recommendedWeightKg > 80f)
        assertNotEquals(null, r.computedWeightKg)
    }

    // ---- callout note ----
    private fun info(rec: Float, computed: Float?) = PrescriptionInfo(INCREASE_LOAD, 3.1f, 80f, rec, computedWeightKg = computed)

    @Test fun note_shownWhenRoundingMovedMoreThanHalfAKilo() {
        assertEquals("Rounded to 65.0 kg so it can be loaded with your plates.", roundedNote(info(65f, 63.75f)))
    }

    @Test fun note_hiddenForSmallOrNoRounding() {
        assertNull(roundedNote(info(82.5f, 82.0f)))
        assertNull(roundedNote(info(82.5f, null)))
    }
}

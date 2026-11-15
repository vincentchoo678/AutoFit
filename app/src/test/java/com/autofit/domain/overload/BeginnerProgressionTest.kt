package com.autofit.domain.overload

import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.model.EffortTap
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.OverloadActionType
import com.autofit.domain.model.PerformanceLog
import com.autofit.domain.model.PreviousSet
import com.autofit.domain.model.ReadinessLevel
import com.autofit.domain.model.RirSource
import com.autofit.domain.model.SIMPLIFIED_LEVELS
import com.autofit.domain.model.effortFromRir
import com.autofit.domain.model.isSimplifiedMode
import com.autofit.domain.model.mostlyEffort
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BeginnerProgressionTest {

    private fun sets(kg: Float, vararg reps: Int, source: RirSource? = null, rir: Float? = null) =
        reps.mapIndexed { i, r -> PreviousSet(i + 1, kg, r, rir, source) }

    private fun next(
        previous: List<PreviousSet>, readiness: ReadinessLevel = ReadinessLevel.GREEN,
        real: Boolean = false, effort: EffortTap? = null, low: Int = 10, high: Int = 12
    ) = prescribeBeginner(previous, low, high, readiness, real, effort)!!

    // ------------------------------------------------------------------ isSimplifiedMode

    @Test fun simplifiedMode_onlyForNewAndSome_whenTheSwitchIsOff() {
        assertTrue(isSimplifiedMode(ExperienceLevel.NEW, false))
        assertTrue(isSimplifiedMode(ExperienceLevel.SOME, false))
        assertFalse(isSimplifiedMode(ExperienceLevel.RETURNING, false))
        assertFalse(isSimplifiedMode(ExperienceLevel.CONSISTENT, false))
        assertEquals(setOf(ExperienceLevel.NEW, ExperienceLevel.SOME), SIMPLIFIED_LEVELS)
    }

    @Test fun simplifiedMode_theSettingsOverrideShowsRirForEveryone() {
        ExperienceLevel.entries.forEach { assertFalse(isSimplifiedMode(it, true)) }
    }

    // ------------------------------------------------------------------ the table

    @Test fun green_allSetsAtTheTop_notHard_addsFivePercent_andResetsRepsToTheBottom() {
        val r = next(sets(80f, 12, 12, 12))
        assertEquals(OverloadActionType.INCREASE_LOAD, r.actionType)
        assertEquals(83.75f, r.recommendedWeightKg, 0.001f) // 80 x 1.05 = 84, rounded to the 1.25 kg grid
        assertEquals(10, r.recommendedReps)
        assertEquals(AutoFitConstants.BEGINNER_LOAD_STEP_PCT, r.percentChange, 0.001f)
    }

    @Test fun green_allSetsReachedTheBottom_sameWeight_plusOneRep() {
        val r = next(sets(60f, 11, 10, 11))
        assertEquals(OverloadActionType.INCREASE_REPS, r.actionType)
        assertEquals(60f, r.recommendedWeightKg, 0f)
        assertEquals(11, r.recommendedReps) // lowest set reached 10, +1
    }

    @Test fun plusOneRep_isCappedAtTheTop() {
        val r = next(sets(60f, 12, 12, 11), low = 10, high = 12)
        assertEquals(60f, r.recommendedWeightKg, 0f)
        assertEquals(12, r.recommendedReps)
    }

    @Test fun green_aSetBelowTheBottom_holds() {
        val r = next(sets(60f, 10, 9, 10))
        assertEquals(OverloadActionType.MAINTAIN, r.actionType)
        assertEquals(60f, r.recommendedWeightKg, 0f)
        assertEquals(10, r.recommendedReps)
    }

    @Test fun yellowFromARealSignal_holdsWeightAndReps_evenAtTheTop() {
        val r = next(sets(80f, 12, 12, 12), readiness = ReadinessLevel.YELLOW, real = true)
        assertEquals(OverloadActionType.MAINTAIN, r.actionType)
        assertEquals(80f, r.recommendedWeightKg, 0f)
        assertEquals(12, r.recommendedReps)
    }

    @Test fun yellowOnlyBecauseThereIsNoData_progressesLikeGreen() {
        val green = next(sets(80f, 12, 12, 12), readiness = ReadinessLevel.GREEN)
        val noData = next(sets(80f, 12, 12, 12), readiness = ReadinessLevel.YELLOW, real = false)
        assertEquals(green, noData)
        assertEquals(OverloadActionType.INCREASE_LOAD, noData.actionType)
    }

    @Test fun hard_neverIncreasesLoad_evenWithEverySetAtTheTop() {
        val r = next(sets(80f, 12, 12, 12), effort = EffortTap.HARD)
        assertEquals(80f, r.recommendedWeightKg, 0f)
        assertTrue(r.actionType != OverloadActionType.INCREASE_LOAD)
        assertEquals(12, r.recommendedReps) // already at the cap
    }

    @Test fun hard_withAllSetsAtLeastTheBottom_stillGetsPlusOneRep() {
        val r = next(sets(60f, 10, 10, 11), effort = EffortTap.HARD)
        assertEquals(60f, r.recommendedWeightKg, 0f)
        assertEquals(OverloadActionType.INCREASE_REPS, r.actionType)
        assertEquals(11, r.recommendedReps)
    }

    @Test fun hard_withAMissedSet_holds() {
        val r = next(sets(60f, 10, 8, 10), effort = EffortTap.HARD)
        assertEquals(OverloadActionType.MAINTAIN, r.actionType)
        assertEquals(60f, r.recommendedWeightKg, 0f)
    }

    @Test fun easyAndGood_doNotBlockAnIncrease() {
        assertEquals(OverloadActionType.INCREASE_LOAD, next(sets(80f, 12, 12), effort = EffortTap.EASY).actionType)
        assertEquals(OverloadActionType.INCREASE_LOAD, next(sets(80f, 12, 12), effort = EffortTap.GOOD).actionType)
    }

    @Test fun red_isLeftToTheExistingDeloadRules() {
        assertNull(prescribeBeginner(sets(80f, 12, 12, 12), 10, 12, ReadinessLevel.RED, true, null))
    }

    @Test fun noHistory_orNoLoad_fallsThrough() {
        assertNull(prescribeBeginner(emptyList(), 10, 12, ReadinessLevel.GREEN, false, null))
        assertNull(prescribeBeginner(sets(0f, 12, 12), 10, 12, ReadinessLevel.GREEN, false, null))
    }

    // rep-range-clamp follow-up
    @Test fun everyTopSetBelowTheBottom_fallsThrough_soTheCallerCanRebase() {
        assertNull(prescribeBeginner(sets(110f, 1), 6, 10, ReadinessLevel.GREEN, false, null))
        assertNull(prescribeBeginner(sets(60f, 4, 4, 5), 6, 10, ReadinessLevel.YELLOW, true, null))
        assertEquals(4, topSetBelowRange(sets(60f, 4, 5, 4), 6)?.reps)
        // One top set inside the range is a near miss, not a fall-through.
        assertNull(topSetBelowRange(sets(60f, 10, 9, 10), 10))
    }

    @Test fun yellowFromARealSignal_aboveTheRange_isCappedAtTheTop() {
        val r = next(sets(60f, 14, 14, 15), readiness = ReadinessLevel.YELLOW, real = true, low = 8, high = 12)
        assertEquals(OverloadActionType.MAINTAIN, r.actionType)
        assertEquals(60f, r.recommendedWeightKg, 0f)
        assertEquals(12, r.recommendedReps)
    }

    @Test fun tinyLoads_stillGoUp() {
        val r = next(sets(0.5f, 12, 12))
        assertTrue(r.recommendedWeightKg > 0.5f)
    }

    @Test fun rationales_neverMentionRir() {
        val all = listOf(
            next(sets(80f, 12, 12)), next(sets(60f, 10, 11)), next(sets(60f, 12, 12, 11)), next(sets(60f, 9, 10)),
            next(sets(80f, 12, 12), readiness = ReadinessLevel.YELLOW, real = true),
            next(sets(80f, 12, 12), effort = EffortTap.HARD), next(sets(60f, 10, 11), effort = EffortTap.HARD)
        )
        all.forEach { assertFalse(it.rationale, it.rationale.contains("rir", ignoreCase = true)) }
    }

    // ------------------------------------------------------------------ effort helpers

    @Test fun effortFromRir_onlyReadsEffortTaps() {
        assertEquals(EffortTap.EASY, effortFromRir(3f, RirSource.EFFORT_TAP))
        assertEquals(EffortTap.GOOD, effortFromRir(2f, RirSource.EFFORT_TAP))
        assertEquals(EffortTap.HARD, effortFromRir(0f, RirSource.EFFORT_TAP))
        assertNull(effortFromRir(0f, RirSource.LOGGED)) // a typed RIR is not an effort tap
        assertNull(effortFromRir(null, RirSource.EFFORT_TAP))
        assertNull(effortFromRir(2f, null))
    }

    @Test fun estimatedRirConstants() {
        assertEquals(3f, EffortTap.EASY.estimatedRir, 0f)
        assertEquals(2f, EffortTap.GOOD.estimatedRir, 0f)
        assertEquals(0f, EffortTap.HARD.estimatedRir, 0f)
        assertEquals(2f, AutoFitConstants.BEGINNER_TARGET_RIR, 0f)
    }

    @Test fun lastEffortOf_readsTheTapFromThePreviousSets() {
        assertEquals(EffortTap.HARD, lastEffortOf(sets(60f, 10, 10, source = RirSource.EFFORT_TAP, rir = 0f)))
        assertNull(lastEffortOf(sets(60f, 10, 10)))
    }

    @Test fun mostlyEffort_picksTheMostCommon_tiesGoToTheHarder() {
        assertEquals(EffortTap.GOOD, mostlyEffort(listOf(EffortTap.GOOD, EffortTap.GOOD, EffortTap.EASY)))
        assertEquals(EffortTap.HARD, mostlyEffort(listOf(EffortTap.EASY, EffortTap.HARD)))
        assertNull(mostlyEffort(emptyList()))
    }

    // ------------------------------------------------------------------ routing in PrescribeOverloadUseCase

    private val use = PrescribeOverloadUseCase()
    private fun log(kg: Float, level: ExperienceLevel = ExperienceLevel.SOME) =
        PerformanceLog("Leg Press", kg, 12, 2f, 2f, level)

    @Test fun routing_simplified_usesRepCompletion_andLeavesTheDefaultPathAlone() {
        val prev = sets(80f, 12, 12, 12)
        val simplified = use(log(80f), prev, false, 10, 12, 2f, ReadinessLevel.GREEN, simplified = true, hasRealSignal = false)!!
        assertEquals(10, simplified.recommendedReps)
        assertEquals(OverloadActionType.INCREASE_LOAD, simplified.actionType)
        // Not simplified: the unchanged weighted maths (5% base + no surplus, reps unchanged).
        val classic = use(log(80f), prev, false, 10, 12, 2f, ReadinessLevel.GREEN)!!
        assertEquals(12, classic.recommendedReps)
    }

    @Test fun routing_simplified_red_usesTheExistingReduction() {
        val prev = sets(80f, 12, 12, 12)
        val simplified = use(log(80f), prev, false, 10, 12, 2f, ReadinessLevel.RED, simplified = true)!!
        val classic = use(log(80f), prev, false, 10, 12, 2f, ReadinessLevel.RED)!!
        assertEquals(classic, simplified)
        assertEquals(OverloadActionType.REDUCE_LOAD, simplified.actionType)
    }

    @Test fun routing_simplified_noHistory_isStillFirstTime() {
        assertNull(use(null, emptyList(), false, 10, 12, 2f, ReadinessLevel.GREEN, simplified = true))
    }

    @Test fun routing_simplified_bodyweightRepsKeepTheirOwnRules() {
        val prev = sets(0f, 15, 14)
        val a = use(log(0f), prev, true, 8, 20, 2f, ReadinessLevel.GREEN, simplified = true)
        val b = use(log(0f), prev, true, 8, 20, 2f, ReadinessLevel.GREEN)
        assertNotNull(a)
        assertEquals(b, a)
    }

    @Test fun routing_theBarbellSnapStillRunsAfterTheBeginnerRule() {
        val loadable = LoadableSettings(20.0, listOf(20.0, 10.0, 5.0, 2.5, 1.25))
        val r = use(log(80f), sets(80f, 12, 12, 12), false, 10, 12, 2f, ReadinessLevel.GREEN, loadable, simplified = true)!!
        assertNotNull(r.computedWeightKg) // the snap recorded the unsnapped number
        assertTrue(r.recommendedWeightKg > 80f)
    }

    // ---- simplified mode: no RIR in any prescription sentence ----

    @Test fun simplified_everyRoute_producesARationaleWithoutRir() {
        val sentences = mutableListOf<String>()
        for (readiness in ReadinessLevel.entries) for (real in listOf(true, false)) for (bw in listOf(true, false)) {
            val prev = if (bw) sets(0f, 14, 15) else sets(80f, 12, 12, 12)
            for (rir in listOf(0f, 1f, 3f)) {
                use(PerformanceLog("X", prev.maxOf { it.weightKg }, 12, rir, 2f, ExperienceLevel.SOME), prev, bw, 8, 20, 2f, readiness, simplified = true, hasRealSignal = real)
                    ?.let { sentences += it.rationale }
            }
        }
        assertTrue(sentences.isNotEmpty())
        sentences.forEach { assertFalse(it, it.contains("rir", ignoreCase = true)) }
    }

    @Test fun plainRationale_rewordsTheRirSentences() {
        assertEquals("Fully recovered. Load increased 5.0% (beginner baseline).", plainRationale("Fully recovered. Load increased 5.0% (beginner baseline + RIR surplus bonus)."))
        assertEquals("Moderate fatigue and last session felt hard. Weight and reps held flat.", plainRationale("Moderate fatigue and target RIR was missed. Weight and reps held flat."))
        assertEquals("Moderate fatigue, last session felt fine.", plainRationale("Moderate fatigue, target RIR met."))
    }

    @Test fun advanced_rationales_areUntouched() {
        val r = use(log(80f, ExperienceLevel.CONSISTENT), sets(80f, 10, 10, 10), false, 6, 10, 2f, ReadinessLevel.GREEN)!!
        assertTrue(r.rationale.contains("RIR"))
    }
}

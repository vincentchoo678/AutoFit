package com.autofit.domain.overload

import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.OverloadActionType
import com.autofit.domain.model.OverloadRecommendation
import com.autofit.domain.model.PerformanceLog
import com.autofit.domain.model.PreviousSet
import com.autofit.domain.model.ReadinessLevel
import com.autofit.domain.readiness.DemoScenario
import com.autofit.domain.readiness.PreviewExercise
import com.autofit.domain.readiness.buildScenarioPreview
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * progression-fix spec: the reference set (not the last logged set) drives progression, and Green never returns
 * "no progress" on a light load. Rows A1-A8 and B1-B7 of the spec's table. Range 8-12, target RIR 1.5, RIR logged 1.5.
 */
class ProgressionFixTest {

    private val use = PrescribeOverloadUseCase()

    private fun set(n: Int, kg: Float, reps: Int, rir: Float? = 1.5f) = PreviousSet(n, kg, reps, rir)

    /** (kg, reps) pairs in logged order, all at RIR 1.5. */
    private fun sets(vararg s: Pair<Float, Int>) = s.mapIndexed { i, (kg, reps) -> set(i + 1, kg, reps) }

    /** Mirrors what the app passes: the log is the most recent set, the list is the whole previous session. */
    private fun run(
        previous: List<PreviousSet>,
        readiness: ReadinessLevel,
        repMin: Int = 8,
        repMax: Int = 12,
        level: ExperienceLevel = ExperienceLevel.CONSISTENT,
        reds: Int = 0,
        loadable: LoadableSettings? = null,
        simplified: Boolean = false,
        isBodyweight: Boolean = false
    ): OverloadRecommendation {
        val last = previous.last()
        val log = PerformanceLog("Test", last.weightKg, last.reps, last.rirAchieved ?: 1.5f, 1.5f, level, reds)
        return use(log, previous, isBodyweight, repMin, repMax, 1.5f, readiness, loadable, simplified = simplified)!!
    }

    private fun assertRec(r: OverloadRecommendation, type: OverloadActionType, kg: Float, reps: Int) {
        assertEquals(r.toString(), type, r.actionType)
        assertEquals(r.toString(), kg, r.recommendedWeightKg, 0.001f)
        assertEquals(r.toString(), reps, r.recommendedReps)
    }

    // ---- A: the reference set ----

    @Test fun a1_backOffSetLast_green_progressesFromTheTopWeight() =
        assertRec(run(sets(40f to 10, 40f to 10, 30f to 12), ReadinessLevel.GREEN), OverloadActionType.INCREASE_LOAD, 41.25f, 10)

    @Test fun a2_fatigueDrop_green_usesTheLowerMedianOfTheTopSets() =
        assertRec(run(sets(40f to 10, 40f to 9, 40f to 7), ReadinessLevel.GREEN), OverloadActionType.INCREASE_LOAD, 41.25f, 9)

    @Test fun a3_fatigueDrop_yellow_addsOneRepToTheReference() =
        assertRec(run(sets(40f to 10, 40f to 9, 40f to 7), ReadinessLevel.YELLOW), OverloadActionType.INCREASE_REPS, 40f, 10)

    @Test fun a4_heavySingleThenInRangeWork_inRangeSetsWin() =
        assertRec(
            run(sets(110f to 1, 90f to 6, 90f to 6), ReadinessLevel.GREEN, repMin = 6, repMax = 10),
            OverloadActionType.INCREASE_LOAD, 92.5f, 6
        )

    @Test fun a5_onlyAHeavySingle_isStillRebased() =
        assertRec(
            run(sets(110f to 1), ReadinessLevel.GREEN, repMin = 6, repMax = 10),
            OverloadActionType.MAINTAIN, 87.5f, 6
        )

    @Test fun a6_threeEvenSets_allFourReadinessCasesUnchanged() {
        val s = sets(40f to 10, 40f to 10, 40f to 10)
        assertRec(run(s, ReadinessLevel.GREEN), OverloadActionType.INCREASE_LOAD, 41.25f, 10)
        assertRec(run(s, ReadinessLevel.YELLOW), OverloadActionType.INCREASE_REPS, 40f, 11)
        assertRec(run(s, ReadinessLevel.RED, reds = 1), OverloadActionType.REDUCE_LOAD, 33.75f, 10)
        assertRec(run(s, ReadinessLevel.RED, reds = 2), OverloadActionType.DELOAD, 32.5f, 7)
    }

    @Test fun a7_lowestRirOfTheTopSetsIsUsed_noSurplusBonus() {
        val s = listOf(set(1, 40f, 10, 3.5f), set(2, 40f, 10, 1.5f))
        assertRec(run(s, ReadinessLevel.GREEN), OverloadActionType.INCREASE_LOAD, 41.25f, 10)
        // Reversed order: the logged-last set had RIR 3.5, which would add a bonus (4%) if it were used.
        val reversed = listOf(set(1, 40f, 10, 1.5f), set(2, 40f, 10, 3.5f))
        assertEquals(2.5f, run(reversed, ReadinessLevel.GREEN).percentChange, 0.001f)
    }

    @Test fun a8_simplifiedRed_reducesFromTheTopWeightNotTheBackOffSet() =
        assertRec(
            run(sets(40f to 10, 30f to 12), ReadinessLevel.RED, reds = 1, simplified = true),
            OverloadActionType.REDUCE_LOAD, 33.75f, 10
        )

    // ---- B: Green never stalls ----

    @Test fun b1_light_belowTopOfRange_addsOneRep() {
        val r = run(sets(20f to 10, 20f to 10, 20f to 10), ReadinessLevel.GREEN)
        assertRec(r, OverloadActionType.INCREASE_REPS, 20f, 11)
        assertEquals(0f, r.percentChange, 0f)
    }

    @Test fun b2_light_atTopOfRange_oneWeightStepAndRepsBackToRepMin() {
        val r = run(sets(20f to 12, 20f to 12, 20f to 12), ReadinessLevel.GREEN)
        assertRec(r, OverloadActionType.INCREASE_LOAD, 21.25f, 8)
        assertEquals(6.3f, r.percentChange, 0.001f) // 6.25 rounded half away from zero, like every barbell percent
    }

    @Test fun b3_25kg_alreadyProgresses_unchanged() =
        assertRec(run(sets(25f to 10, 25f to 10, 25f to 10), ReadinessLevel.GREEN), OverloadActionType.INCREASE_LOAD, 26.25f, 10)

    @Test fun b4_returning_light_addsOneRep() =
        assertRec(
            run(sets(10f to 10, 10f to 10, 10f to 10), ReadinessLevel.GREEN, level = ExperienceLevel.RETURNING),
            OverloadActionType.INCREASE_REPS, 10f, 11
        )

    @Test fun b5_simplified_10kg_topOfRange_stillGoesUpOneIncrement() {
        val r = run(
            sets(10f to 12, 10f to 12, 10f to 12), ReadinessLevel.GREEN,
            level = ExperienceLevel.NEW, simplified = true
        )
        assertRec(r, OverloadActionType.INCREASE_LOAD, 11.25f, 8)
        assertFalse(r.rationale, r.rationale.contains("RIR"))
    }

    @Test fun b6_barbell_snapAlreadyMovesUp_unchanged() {
        val plates = LoadableSettings(20.0, listOf(25.0, 20.0, 15.0, 10.0, 5.0, 2.5))
        assertRec(
            run(sets(40f to 10, 40f to 10, 40f to 10), ReadinessLevel.GREEN, loadable = plates),
            OverloadActionType.INCREASE_LOAD, 45f, 10
        )
    }

    @Test fun b7_loadedBodyweight_light_addsOneRep() =
        assertRec(
            run(sets(5f to 6, 5f to 6, 5f to 6), ReadinessLevel.GREEN, repMin = 5, repMax = 8, isBodyweight = true),
            OverloadActionType.INCREASE_REPS, 5f, 7
        )

    // ---- the card and the demo preview use the same reference ----

    @Test fun referenceKg_isSetOnTheWeightedResult() {
        val r = run(sets(40f to 10, 40f to 10, 30f to 12), ReadinessLevel.GREEN)
        assertEquals(40f, r.referenceKg!!, 0f)
    }

    @Test fun scenarioPreview_greenCell_usesTheReferenceSet() {
        val history = sets(40f to 10, 40f to 10, 30f to 12)
        val last = history.last()
        val ex = PreviewExercise(
            name = "Curl", log = PerformanceLog("Curl", last.weightKg, last.reps, 1.5f, 1.5f, ExperienceLevel.CONSISTENT),
            previousSets = history, isBodyweight = false, repRangeLow = 8, repRangeHigh = 12, targetRir = 1.5f, loadable = null
        )
        val cell = buildScenarioPreview(listOf(ex), simplified = false).single().cells.getValue(DemoScenario.GREEN)
        assertEquals(41.25f, cell.weightKg!!, 0.001f)
        assertEquals(10, cell.reps)
    }

    // ---- referenceSet ----

    @Test fun referenceSet_empty_isNull() = assertNull(referenceSet(emptyList(), 8, 12))

    @Test fun referenceSet_allZeroWeightOrZeroReps_isNull() =
        assertNull(referenceSet(listOf(set(1, 0f, 10), set(2, 40f, 0)), 8, 12))

    @Test fun referenceSet_singleSet_isThatSet() {
        val r = referenceSet(listOf(set(1, 40f, 10, 2f)), 8, 12)!!
        assertEquals(40f, r.weightKg, 0f)
        assertEquals(10, r.reps)
        assertEquals(2f, r.rirAchieved!!, 0f)
    }

    @Test fun referenceSet_evenCount_usesTheLowerMedian() {
        val r = referenceSet(sets(40f to 12, 40f to 8, 40f to 10, 40f to 9), 8, 12)!!
        assertEquals(9, r.reps) // sorted 8, 9, 10, 12 -> index (4 - 1) / 2 = 1
    }

    @Test fun referenceSet_inRangeSetsBeatAHeavierOutOfRangeSet() {
        val r = referenceSet(sets(110f to 1, 90f to 6, 90f to 6), 6, 10)!!
        assertEquals(90f, r.weightKg, 0f)
    }

    @Test fun referenceSet_noneInRange_keepsAllAndUsesTheHeaviest() {
        val r = referenceSet(sets(110f to 1, 100f to 2), 6, 10)!!
        assertEquals(110f, r.weightKg, 0f)
        assertEquals(1, r.reps)
    }

    @Test fun referenceSet_lowestKnownRir_nullsIgnored_nullWhenNoneKnown() {
        val mixed = referenceSet(listOf(set(1, 40f, 10, null), set(2, 40f, 10, 2.5f), set(3, 40f, 10, 1f)), 8, 12)!!
        assertEquals(1f, mixed.rirAchieved!!, 0f)
        assertNull(referenceSet(listOf(set(1, 40f, 10, null), set(2, 40f, 10, null)), 8, 12)!!.rirAchieved)
    }

    @Test fun green_rationalesNameTheReason() {
        val reps = run(sets(20f to 10, 20f to 10, 20f to 10), ReadinessLevel.GREEN).rationale
        assertTrue(reps, reps.contains("add one rep first"))
        val load = run(sets(20f to 12, 20f to 12, 20f to 12), ReadinessLevel.GREEN).rationale
        assertTrue(load, load.contains("top of the rep range"))
    }
}

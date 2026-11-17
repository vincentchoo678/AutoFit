package com.autofit.domain.overload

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

/** overshoot-hold spec: a too-hard reference set never earns a load increase. Bench, range 6-10, target RIR 1.5, CONSISTENT. */
class OvershootHoldTest {

    private val use = PrescribeOverloadUseCase()
    private val plates = LoadableSettings(20.0, listOf(20.0, 10.0, 5.0, 2.5))

    private val adjustedDown = listOf(PreviousSet(1, 87.5f, 6, 0f), PreviousSet(2, 82.5f, 6, 1.5f), PreviousSet(3, 82.5f, 6, 1.5f))

    private fun run(
        sets: List<PreviousSet>,
        readiness: ReadinessLevel,
        repMin: Int = 6, repMax: Int = 10,
        days: Int? = null, loadable: LoadableSettings? = null, reds: Int = 0,
        simplified: Boolean = false, level: ExperienceLevel = ExperienceLevel.CONSISTENT
    ): OverloadRecommendation {
        val last = sets.last()
        val log = PerformanceLog("Bench", last.weightKg, last.reps, last.rirAchieved ?: 1.5f, 1.5f, level, reds)
        return use(log, sets, false, repMin, repMax, 1.5f, readiness, loadable, simplified = simplified, daysSinceLast = days)!!
    }

    private fun assertRec(r: OverloadRecommendation, type: OverloadActionType, kg: Float, reps: Int) {
        assertEquals(r.toString(), type, r.actionType)
        assertEquals(r.toString(), kg, r.recommendedWeightKg, 0.001f)
        assertEquals(r.toString(), reps, r.recommendedReps)
    }

    @Test fun case1_green_holdsTheReferenceWeight() {
        val r = run(adjustedDown, ReadinessLevel.GREEN)
        assertRec(r, OverloadActionType.MAINTAIN, 87.5f, 6)
        assertEquals(0f, r.percentChange, 0f)
        assertEquals("Last time was harder than planned: same weight today.", r.rationale)
    }

    @Test fun case2_yellow_unchanged() = assertRec(run(adjustedDown, ReadinessLevel.YELLOW), OverloadActionType.MAINTAIN, 87.5f, 6)

    @Test fun case3_red_unchanged() = assertRec(run(adjustedDown, ReadinessLevel.RED, reds = 1), OverloadActionType.REDUCE_LOAD, 75f, 6)

    @Test fun case4_gapExactlyOne_doesNotHold() =
        assertRec(run(listOf(PreviousSet(1, 87.5f, 6, 0.5f)), ReadinessLevel.GREEN), OverloadActionType.INCREASE_LOAD, 90f, 6)

    @Test fun case5_unknownRir_meansOnTarget_noHold() =
        assertRec(run(listOf(PreviousSet(1, 87.5f, 6, null)), ReadinessLevel.GREEN), OverloadActionType.INCREASE_LOAD, 90f, 6)

    @Test fun case6_light20kg_holds_notPlusOneRep() =
        assertRec(
            run(listOf(PreviousSet(1, 20f, 10, 0f)), ReadinessLevel.GREEN, repMin = 8, repMax = 12),
            OverloadActionType.MAINTAIN, 20f, 10
        )

    @Test fun case7_longBreak30Days_stillWins_fromTheReferenceWeight() =
        assertRec(run(adjustedDown, ReadinessLevel.GREEN, days = 30), OverloadActionType.REDUCE_LOAD, 78.75f, 6)

    @Test fun longBreak14to27Days_holdsWithTheBreakSentence() {
        val r = run(adjustedDown, ReadinessLevel.GREEN, days = 20)
        assertRec(r, OverloadActionType.MAINTAIN, 87.5f, 6)
        assertEquals("Back after 20 days: same as last time today.", r.rationale)
    }

    @Test fun case8_barbell_maintainIsLoadable() {
        // The spec lists plates 20/10/5/2.5, but with those 87.5 kg is NOT loadable (33.75 kg a side needs 1.25 plates), and a
        // MAINTAIN snaps to the nearest loadable (85). So 1.25 plates are added: 87.5 is then loadable and is kept as is.
        val withMicro = LoadableSettings(20.0, listOf(20.0, 10.0, 5.0, 2.5, 1.25))
        val r = run(adjustedDown, ReadinessLevel.GREEN, loadable = withMicro)
        assertRec(r, OverloadActionType.MAINTAIN, 87.5f, 6)
        // With the spec's plates the hold still snaps to a weight the bar can make (nearest loadable, ties lighter).
        assertRec(run(adjustedDown, ReadinessLevel.GREEN, loadable = plates), OverloadActionType.MAINTAIN, 85f, 6)
    }

    @Test fun case9_easySet_keepsTheSurplusBonus() {
        val r = run(listOf(PreviousSet(1, 40f, 10, 4f)), ReadinessLevel.GREEN, repMin = 8, repMax = 12)
        assertEquals(OverloadActionType.INCREASE_LOAD, r.actionType)
        assertEquals(3.75f, r.percentChange, 0.001f) // 2.5 base + (4 - 1.5) x 0.5 surplus bonus, exactly as before
    }

    @Test fun rebasedResult_isUntouched() {
        // 110 x 1 at RIR 0 in 6-10 is re-based (its RIR is set to target), so no overshoot hold: still the re-based hold text.
        val r = run(listOf(PreviousSet(1, 110f, 1, 0f)), ReadinessLevel.GREEN)
        assertTrue(r.rationale, r.rationale.startsWith("Last time was 110 kg x 1"))
    }

    @Test fun simplifiedMode_effortTapRir_canFire_withoutTheWordRir() {
        // "Hard" tap = estimated RIR 0 (EFFORT_TAP); every set at the top weight reached the range top, so the beginner
        // rule owns the result and the overshoot rule stays out of it. The text still never says RIR.
        val sets = (1..3).map { PreviousSet(it, 40f, 10, 0f, com.autofit.domain.model.RirSource.EFFORT_TAP) }
        val r = run(sets, ReadinessLevel.GREEN, level = ExperienceLevel.NEW, simplified = true)
        assertFalse(r.rationale, r.rationale.contains("RIR", ignoreCase = true))
        assertFalse("Hard never raises load", r.actionType == OverloadActionType.INCREASE_LOAD)
    }
}

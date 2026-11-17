package com.autofit.domain.overload

import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.OverloadActionType
import com.autofit.domain.model.OverloadBasis
import com.autofit.domain.model.OverloadRecommendation
import com.autofit.domain.model.PerformanceLog
import com.autofit.domain.model.PreviousSet
import com.autofit.domain.model.ReadinessLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

/** long-break spec: ease back in after days away from an exercise. CONSISTENT, 3 x 40 kg x 10, range 8-12, RIR on target. */
class LongBreakTest {

    private val use = PrescribeOverloadUseCase()
    private val curl = (1..3).map { PreviousSet(it, 40f, 10, 1.5f) }

    private fun run(
        readiness: ReadinessLevel,
        days: Int?,
        sets: List<PreviousSet> = curl,
        repMin: Int = 8,
        repMax: Int = 12,
        reds: Int = 0,
        loadable: LoadableSettings? = null,
        simplified: Boolean = false,
        level: ExperienceLevel = ExperienceLevel.CONSISTENT,
        bodyweight: Boolean = false
    ): OverloadRecommendation {
        val last = sets.last()
        val log = PerformanceLog("X", last.weightKg, last.reps, last.rirAchieved ?: 1.5f, 1.5f, level, reds)
        return use(log, sets, bodyweight, repMin, repMax, 1.5f, readiness, loadable, simplified = simplified, daysSinceLast = days)!!
    }

    private fun assertRec(r: OverloadRecommendation, type: OverloadActionType, kg: Float, reps: Int) {
        assertEquals(r.toString(), type, r.actionType)
        assertEquals(r.toString(), kg, r.recommendedWeightKg, 0.001f)
        assertEquals(r.toString(), reps, r.recommendedReps)
    }

    private fun assertRow(days: Int?, green: Triple<OverloadActionType, Float, Int>, yellow: Triple<OverloadActionType, Float, Int>) {
        assertRec(run(ReadinessLevel.GREEN, days), green.first, green.second, green.third)
        assertRec(run(ReadinessLevel.YELLOW, days), yellow.first, yellow.second, yellow.third)
        // Red and deload never change, whatever the gap.
        assertRec(run(ReadinessLevel.RED, days, reds = 1), OverloadActionType.REDUCE_LOAD, 33.75f, 10)
        assertRec(run(ReadinessLevel.RED, days, reds = 2), OverloadActionType.DELOAD, 32.5f, 7)
    }

    private val up = Triple(OverloadActionType.INCREASE_LOAD, 41.25f, 10)
    private val yellowNormal = Triple(OverloadActionType.INCREASE_REPS, 40f, 11)
    private val hold = Triple(OverloadActionType.MAINTAIN, 40f, 10)

    @Test fun days13_unchanged() = assertRow(13, up, yellowNormal)
    @Test fun days14_holds() = assertRow(14, hold, hold)
    @Test fun days27_holds() = assertRow(27, hold, hold)
    @Test fun daysNull_ruleOff() = assertRow(null, up, yellowNormal)

    @Test fun days28_reduces10Percent_roundedToTheNearestStep() {
        // 40 x 0.9 = 36.0; the shared 1.25 rounding (round half up on 28.8 steps) gives 36.25, not 35.
        val expected = Triple(OverloadActionType.REDUCE_LOAD, 36.25f, 10)
        assertRow(28, expected, expected)
        // The percent is the real change after rounding (40 -> 36.25), as on the barbell path, not the nominal -10.
        assertEquals(-9.4f, run(ReadinessLevel.GREEN, 28).percentChange, 0f)
    }

    @Test fun rationales_nameTheDays() {
        assertEquals("Back after 15 days: same as last time today.", run(ReadinessLevel.GREEN, 15).rationale)
        assertEquals("Back after 30 days: load reduced 10% to ease back in.", run(ReadinessLevel.YELLOW, 30).rationale)
    }

    @Test fun bench_singleBelowRange_30days_takesTenPercentOffTheRebasedWeight() {
        // 110 x 1 in 6-10 re-bases to 88 kg; 10% off = 79.2, which the 1.25 rounding makes 78.75 (no plates configured).
        val r = run(ReadinessLevel.GREEN, 30, sets = listOf(PreviousSet(1, 110f, 1, 1.5f)), repMin = 6, repMax = 10)
        assertRec(r, OverloadActionType.REDUCE_LOAD, 78.75f, 6)
        assertTrue(r.rationale, r.rationale.contains("load reduced 10% to ease back in."))
        assertTrue("keeps the re-based note", r.rebasedFrom != null)
    }

    @Test fun rebased_14to27days_staysTheRebasedHold() {
        val r = run(ReadinessLevel.GREEN, 20, sets = listOf(PreviousSet(1, 110f, 1, 1.5f)), repMin = 6, repMax = 10)
        assertRec(r, OverloadActionType.MAINTAIN, 87.5f, 6)
    }

    @Test fun pullUp_noAddedLoad_20days_holdsReps_neverReduces() {
        val sets = (1..3).map { PreviousSet(it, 0f, 6, 1.5f) }
        val r = run(ReadinessLevel.GREEN, 20, sets = sets, repMin = 5, repMax = 8, bodyweight = true)
        assertEquals(OverloadBasis.REPS, r.basis)
        assertRec(r, OverloadActionType.MAINTAIN, 0f, 6)
        // Even after a long gap, reps are held, never cut.
        assertRec(run(ReadinessLevel.GREEN, 90, sets = sets, repMin = 5, repMax = 8, bodyweight = true), OverloadActionType.MAINTAIN, 0f, 6)
        // Under 14 days the normal rep progression still applies.
        assertEquals(7, run(ReadinessLevel.GREEN, 13, sets = sets, repMin = 5, repMax = 8, bodyweight = true).recommendedReps)
    }

    @Test fun simplifiedMode_sameTable_noRirInTheWords() {
        val sets = (1..3).map { PreviousSet(it, 40f, 12, null) } // every set at the top of the range
        val normal = run(ReadinessLevel.GREEN, 13, sets = sets, level = ExperienceLevel.NEW, simplified = true)
        assertEquals(OverloadActionType.INCREASE_LOAD, normal.actionType)
        val hold = run(ReadinessLevel.GREEN, 20, sets = sets, level = ExperienceLevel.NEW, simplified = true)
        assertRec(hold, OverloadActionType.MAINTAIN, 40f, 12)
        val cut = run(ReadinessLevel.GREEN, 40, sets = sets, level = ExperienceLevel.NEW, simplified = true)
        assertRec(cut, OverloadActionType.REDUCE_LOAD, 36.25f, 12)
        listOf(hold, cut).forEach { assertFalse(it.rationale, it.rationale.contains("RIR", ignoreCase = true)) }
    }

    @Test fun barbell_reductionSnapsDownToALoadableWeight() {
        val plates = LoadableSettings(20.0, listOf(25.0, 20.0, 15.0, 10.0, 5.0, 2.5))
        val r = run(ReadinessLevel.GREEN, 30, loadable = plates)
        assertEquals(OverloadActionType.REDUCE_LOAD, r.actionType)
        // 36 kg is not loadable with 2.5 kg plates (5 kg steps over the bar): the nearest loadable below 40 is 35.
        assertEquals(35f, r.recommendedWeightKg, 0f)
        assertTrue(r.recommendedWeightKg < 40f)
    }

    @Test fun readinessLevelAndStreakAreNotTouched() {
        // The rule only changes the prescription; the inputs (level, streak) are the caller's and stay as given.
        val r = run(ReadinessLevel.RED, 60, reds = 1)
        assertRec(r, OverloadActionType.REDUCE_LOAD, 33.75f, 10) // the Red cut, not Red + 10%
    }

    // ---- daysBetween ----
    private val utc = ZoneId.of("UTC")
    private fun at(day: Int, hour: Int) = ZonedDateTime.of(2026, 11, day, hour, 0, 0, 0, utc).toInstant().toEpochMilli()

    @Test fun daysBetween_countsCalendarDays() {
        assertEquals(0, daysBetween(at(1, 8), at(1, 20), utc))
        assertEquals(1, daysBetween(at(1, 23), at(2, 7), utc)) // 8 hours apart, but the next calendar day
        assertEquals(14, daysBetween(at(1, 12), at(15, 12), utc))
        assertEquals(28, daysBetween(at(1, 12), at(29, 3), utc))
    }

    @Test fun daysBetween_neverNegative_andUsesTheGivenZone() {
        assertEquals(0, daysBetween(at(5, 12), at(3, 12), utc))
        val tokyo = ZoneId.of("Asia/Tokyo") // UTC+9: 20:00 UTC on day 1 is already day 2 there
        assertEquals(1, daysBetween(at(1, 12), at(2, 12), tokyo))
        assertEquals(0, daysBetween(at(1, 20), at(2, 0), tokyo)) // both are 2 Nov in Tokyo (05:00 and 09:00)
    }
}

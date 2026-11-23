package com.autofit.presentation.workout

import com.autofit.domain.model.CheckIn
import com.autofit.domain.model.EffortTap
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.PerformanceLog
import com.autofit.domain.model.PrescriptionReason
import com.autofit.domain.model.PreviousSet
import com.autofit.domain.model.ReadinessLevel
import com.autofit.domain.model.ReasonCode
import com.autofit.domain.model.ReasonModifier
import com.autofit.domain.overload.LoadableSettings
import com.autofit.domain.overload.PrescribeOverloadUseCase
import com.autofit.domain.readiness.Assessment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** why-this-weight spec, sections 3.2 to 3.4: the sentence table, the grid coverage and the simplified wording rule. */
class ReasonTextTest {

    private val use = PrescribeOverloadUseCase()
    private val M = "−"

    // The default formatter shows "110.0"; the spec's table says "110 kg", so tests pass the trimming one.
    private val kg: (Float) -> String = { "%.2f".format(java.util.Locale.US, it).trimEnd('0').trimEnd('.') }

    private fun text(
        reason: PrescriptionReason,
        cause: ReadinessCause = ReadinessCause.None,
        simplified: Boolean = false,
        roundedToKg: Float? = null
    ) = reasonText(reason, cause, simplified, kg, roundedToKg)

    private fun r(code: ReasonCode, mods: Set<ReasonModifier> = emptySet(), percent: Float? = null, days: Int? = null,
                  repMin: Int? = null, repMax: Int? = null, target: Int? = null, surplus: Float? = null, streak: Int? = null,
                  fromKg: Float? = null, fromReps: Int? = null) =
        PrescriptionReason(code, percent, days, repMin, repMax, target, surplus, streak, fromKg, fromReps, mods)

    // ---- the 2.2 table, row by row
    @Test fun greenIncrease_surplus() =
        assertEquals("Up 3%: you're recovered and last time had a rep to spare.", text(r(ReasonCode.GREEN_INCREASE, percent = 3f, surplus = 1f)))

    @Test fun greenIncrease_noSurplus() =
        assertEquals("Up 2.5%: you're recovered and hit your target last time.", text(r(ReasonCode.GREEN_INCREASE, percent = 2.5f, surplus = 0f)))

    @Test fun greenIncrease_calibrationPush() =
        assertEquals(
            "Up 3.5%: you're recovered and hit your target last time. Your recent sets were easy, so a slightly bigger step.",
            text(r(ReasonCode.GREEN_INCREASE, setOf(ReasonModifier.CALIBRATION_PUSH), percent = 3.5f, surplus = 0f))
        )

    @Test fun redReduce_rhr() =
        assertEquals("Lighter today (${M}15%): your resting heart rate is 8% above your normal.",
            text(r(ReasonCode.RED_REDUCE, percent = -15f), ReadinessCause.Rhr(8.2f)))

    @Test fun redReduce_checkIn() =
        assertEquals("Lighter today (${M}15%): you said you're run down.",
            text(r(ReasonCode.RED_REDUCE, percent = -15f), ReadinessCause.CheckInAnswer(CheckIn.RUN_DOWN)))

    @Test fun deload() =
        assertEquals("Recovery session: 2 fatigued days in a row, so ${M}20% and fewer reps.",
            text(r(ReasonCode.DELOAD, percent = -20f, streak = 2), ReadinessCause.Rhr(9f)))

    @Test fun yellowAddRep_tired() =
        assertEquals("Same weight, one more rep: you're a bit tired, so no weight jump today.",
            text(r(ReasonCode.YELLOW_ADD_REP), ReadinessCause.CheckInAnswer(CheckIn.TIRED)))

    @Test fun yellowHold_rhr() =
        assertEquals("Same weight and reps: your resting heart rate is up 5% and last time was below target.",
            text(r(ReasonCode.YELLOW_HOLD), ReadinessCause.Rhr(5f)))

    @Test fun yellowHold_rhr_simplified() =
        assertEquals("Same weight and reps: your resting heart rate is up 5% and last time felt hard.",
            text(r(ReasonCode.YELLOW_HOLD), ReadinessCause.Rhr(5f), simplified = true))

    @Test fun overshootHold() =
        assertEquals("Same weight: last time was harder than planned.", text(r(ReasonCode.OVERSHOOT_HOLD)))

    @Test fun longBreakHold() =
        assertEquals("Same as last time: it's been 16 days, easing you back in.", text(r(ReasonCode.LONG_BREAK_HOLD, days = 16)))

    @Test fun longBreakReduce() =
        assertEquals("A bit lighter (${M}10%): it's been 35 days since you last did this.",
            text(r(ReasonCode.LONG_BREAK_REDUCE, percent = -10f, days = 35)))

    @Test fun greenRepStep() =
        assertEquals("Same weight, one more rep: the next weight step would be too big a jump.", text(r(ReasonCode.GREEN_REP_STEP)))

    @Test fun rebased() =
        assertEquals("Set for 6–10 reps: last time was 110 kg × 1, outside that range.",
            text(r(ReasonCode.REBASED, repMin = 6, repMax = 10, fromKg = 110f, fromReps = 1)))

    @Test fun beginnerLoadUp() =
        assertEquals("Heavier: you hit 12 reps on every set, so the weight goes up and you start at 10.",
            text(r(ReasonCode.BEGINNER_LOAD_UP, percent = 5f, repMin = 10, repMax = 12), simplified = true))

    @Test fun beginnerAddRep() =
        assertEquals("Same weight, aim for 9 reps: every set reached your minimum.",
            text(r(ReasonCode.BEGINNER_ADD_REP, target = 9), simplified = true))

    @Test fun beginnerHoldHard() =
        assertEquals("Same weight: that felt hard last time.", text(r(ReasonCode.BEGINNER_HOLD_HARD), simplified = true))

    @Test fun beginnerRedHold() =
        assertEquals("Same weight and reps: you're not feeling your best today.", text(r(ReasonCode.BEGINNER_RED_HOLD), simplified = true))

    @Test fun loadableSnap_secondSentence() =
        assertEquals(
            "Up 3%: you're recovered and last time had a rep to spare. Rounded to 82.5 kg so your plates can make it.",
            text(r(ReasonCode.GREEN_INCREASE, setOf(ReasonModifier.LOADABLE_SNAP), percent = 3f, surplus = 1f), roundedToKg = 82.5f)
        )

    @Test fun demo_prefix() =
        assertEquals("Demo: Same weight: last time was harder than planned.",
            text(r(ReasonCode.OVERSHOOT_HOLD, setOf(ReasonModifier.DEMO))))

    @Test fun rebasedThenRed_keepsTheEstimateSentence() {
        val t = text(r(ReasonCode.RED_REDUCE, percent = -15f, repMin = 6, repMax = 10, fromKg = 110f, fromReps = 1), ReadinessCause.Rhr(8f))
        assertTrue(t, t.startsWith("Lighter today") && t.contains("last time was 110 kg × 1"))
    }

    // ---- readiness cause (same order as EvaluateReadinessUseCase)
    private fun assessment(level: ReadinessLevel, rhr: Float? = null, rirDelta: Float? = null, checkIn: CheckIn? = null) =
        Assessment(level, rhr, null, null, rirDelta, null, null, 1, false, emptyList(), checkIn = checkIn)

    @Test fun cause_green_none() = assertEquals(ReadinessCause.None, readinessCauseOf(assessment(ReadinessLevel.GREEN, rhr = 0f, rirDelta = 0f)))

    @Test fun cause_noData() = assertEquals(ReadinessCause.NoData, readinessCauseOf(assessment(ReadinessLevel.YELLOW)))

    @Test fun cause_rhrWins_overEffort() =
        assertEquals(ReadinessCause.Rhr(8.2f), readinessCauseOf(assessment(ReadinessLevel.RED, rhr = 8.2f, rirDelta = -1.5f)))

    @Test fun cause_checkInMustBeStrictlyWorse() {
        // Run down (2) beats a Yellow heart rate (1) ...
        assertEquals(ReadinessCause.CheckInAnswer(CheckIn.RUN_DOWN), readinessCauseOf(assessment(ReadinessLevel.RED, rhr = 6f, checkIn = CheckIn.RUN_DOWN)))
        // ... but a tie goes to the heart rate, like the evaluator's drivingSignal.
        assertEquals(ReadinessCause.Rhr(8.2f), readinessCauseOf(assessment(ReadinessLevel.RED, rhr = 8.2f, checkIn = CheckIn.RUN_DOWN)))
    }

    @Test fun cause_effortOnly() =
        assertEquals(ReadinessCause.Effort, readinessCauseOf(assessment(ReadinessLevel.RED, rirDelta = -2f)))

    // ---- basedOnText
    @Test fun basedOn_normal() =
        assertEquals(
            "Based on: last session 60 kg × 8 (1 rep to spare) · today: resting HR +8% (Red)",
            basedOnText(LastSessionFacts(60f, 8, rir = 1f), ReadinessCause.Rhr(8.2f), ReadinessLevel.RED, simplified = false, kg = kg)
        )

    @Test fun basedOn_simplified_feltGood_noRir() {
        val t = basedOnText(LastSessionFacts(60f, 8, effort = EffortTap.GOOD), ReadinessCause.None, ReadinessLevel.GREEN, simplified = true, kg = kg)
        assertEquals("Based on: last session 60 kg × 8 (felt Good) · today: you're recovered (Green)", t)
        assertFalse(t.contains("RIR"))
    }

    @Test fun basedOn_noHistory_stillSaysToday() =
        assertEquals("Based on: today: you said run down (Red, demo)",
            basedOnText(null, ReadinessCause.CheckInAnswer(CheckIn.RUN_DOWN), ReadinessLevel.RED, simplified = false, demo = true, kg = kg))

    // ---- coverage grid (spec 3.2) and simplified wording (spec 3.4)
    private val forbidden = listOf("RIR", "e1RM", "tier", "baseline", "surplus")

    private val causes = listOf(
        ReadinessCause.None, ReadinessCause.NoData, ReadinessCause.Effort,
        ReadinessCause.Rhr(5f), ReadinessCause.Rhr(9f),
        ReadinessCause.CheckInAnswer(CheckIn.TIRED), ReadinessCause.CheckInAnswer(CheckIn.RUN_DOWN)
    )

    @Test fun grid_everyResultHasAReasonAndNonEmptyText_simplifiedWordingIsClean() {
        val barbell = LoadableSettings(20.0, listOf(25.0, 20.0, 15.0, 10.0, 5.0, 2.5))
        var cases = 0
        for (level in ExperienceLevel.entries) for (simplified in listOf(false, true)) {
            for ((readiness, streak) in listOf(
                ReadinessLevel.GREEN to 0, ReadinessLevel.YELLOW to 0, ReadinessLevel.RED to 1, ReadinessLevel.RED to 2
            )) for (days in listOf(3, 20, 35)) for (kind in listOf("weighted", "bodyweight", "barbell")) {
                for (inRange in listOf(true, false)) {
                    val reps = if (inRange) 10 else 1
                    val kgLoad = if (kind == "bodyweight") 0f else if (inRange) 40f else 110f
                    val prev = (1..3).map { PreviousSet(it, kgLoad, reps, 1.5f) }
                    val log = PerformanceLog("X", kgLoad, reps, 1.5f, 1.5f, level, streak)
                    val rec = use(
                        log, prev, kind == "bodyweight", 8, 12, 1.5f, readiness,
                        loadable = if (kind == "barbell") barbell else null,
                        simplified = simplified, daysSinceLast = days
                    ) ?: continue
                    for (cause in causes) {
                        val t = reasonText(rec.reason, cause, simplified, kg, rec.recommendedWeightKg)
                        cases++
                        assertTrue("empty text for $rec / $cause", t.isNotBlank())
                        if (simplified) for (word in forbidden) {
                            assertFalse("'$word' in simplified text: $t  (${rec.reason})", t.contains(word))
                        }
                    }
                }
            }
        }
        assertTrue("grid ran $cases cases", cases > 1000)
    }

    @Test fun everyCode_hasNonEmptyText_andSimplifiedIsClean() {
        for (code in ReasonCode.entries) for (cause in causes) for (simplified in listOf(false, true)) {
            val t = reasonText(PrescriptionReason(code, percent = -10f, days = 20, repMin = 8, repMax = 12, targetReps = 9, redStreak = 2), cause, simplified, kg)
            assertTrue("$code / $cause", t.isNotBlank())
            if (simplified) for (word in forbidden) assertFalse("'$word' in $code / $cause: $t", t.contains(word))
        }
    }
}

package com.autofit.presentation.workout

import com.autofit.domain.model.OverloadActionType
import com.autofit.domain.model.OverloadBasis
import com.autofit.domain.model.ReadinessLevel
import org.junit.Assert.assertEquals
import org.junit.Test

class PrescriptionCalloutTest {

    private val reason = "Some reason from the existing result."

    private fun info(type: OverloadActionType, pct: Float, previous: Float, recommended: Float) =
        PrescriptionInfo(type, pct, previous, recommended)

    private fun callout(info: PrescriptionInfo?, firstTime: Boolean = false, bodyweight: Boolean = false) =
        buildPrescriptionCallout(info, reason, firstTime, bodyweight)

    @Test fun green_increase() {
        assertEquals(
            PrescriptionCallout.Flagged("Up 5.0% from 80.0 kg", reason),
            callout(info(OverloadActionType.INCREASE_LOAD, 5f, 80f, 84f))
        )
    }

    @Test fun progressionFix_b1_greenOnLightWeight_saysAddOneRep() {
        assertEquals(
            PrescriptionCallout.Flagged("Same as last time: 20.0 kg, add one rep", reason),
            callout(info(OverloadActionType.INCREASE_REPS, 0f, 20f, 20f))
        )
    }

    @Test fun progressionFix_b2_greenAtTopOfRange_showsTheRealPercent() {
        assertEquals(
            PrescriptionCallout.Flagged("Up 6.3% from 20.0 kg", reason),
            callout(info(OverloadActionType.INCREASE_LOAD, 6.25f, 20f, 21.25f))
        )
    }

    @Test fun overshootHold_titleIsSameAsLastTime_reasonLineCarriesTheNewSentence() {
        val why = "Last time was harder than planned: same weight today."
        assertEquals(
            PrescriptionCallout.Flagged("Same as last time: 87.5 kg", why),
            buildPrescriptionCallout(info(OverloadActionType.MAINTAIN, 0f, 87.5f, 87.5f), why, false, false)
        )
    }

    @Test fun yellow_targetMet_addsOneRep() {
        assertEquals(
            PrescriptionCallout.Flagged("Same as last time: 80.0 kg, add one rep", reason),
            callout(info(OverloadActionType.INCREASE_REPS, 0f, 80f, 80f))
        )
    }

    @Test fun yellow_targetMissed_holdsFlat() {
        assertEquals(
            PrescriptionCallout.Flagged("Same as last time: 80.0 kg", reason),
            callout(info(OverloadActionType.MAINTAIN, 0f, 80f, 80f))
        )
    }

    @Test fun red_singleReduction() {
        assertEquals(
            PrescriptionCallout.Flagged("Down 15% from 80.0 kg", reason),
            callout(info(OverloadActionType.REDUCE_LOAD, -15f, 80f, 68.75f))
        )
    }

    @Test fun red_deload_usesVolumeConstant() {
        assertEquals(
            PrescriptionCallout.Flagged("Deload: 64.0 kg, 70% volume", reason),
            callout(info(OverloadActionType.DELOAD, -20f, 80f, 64f))
        )
    }

    // ---- rep-range-clamp follow-up: a re-based prescription never compares itself with the pre-re-base weight ----

    private fun rebased(type: OverloadActionType, pct: Float, recommended: Float) =
        PrescriptionInfo(type, pct, previousWeightKg = 110f, recommendedWeightKg = recommended, rebasedRange = 6..10)

    @Test fun rebased_green_red_deload_showTheRangeTitle_andKeepTheReason() {
        val cases = listOf(
            rebased(OverloadActionType.MAINTAIN, 0f, 87.5f),
            rebased(OverloadActionType.REDUCE_LOAD, -15f, 75f),
            rebased(OverloadActionType.DELOAD, -20f, 70f)
        )
        cases.forEach { info ->
            val c = callout(info)
            assertEquals(PrescriptionCallout.Flagged("Adjusted to the 6-10 rep range", reason), c)
            assertEquals(false, (c as PrescriptionCallout.Flagged).title.contains("110"))
        }
    }

    @Test fun notRebased_hold_isUnchanged() {
        assertEquals(
            PrescriptionCallout.Flagged("Same as last time: 80.0 kg", reason),
            callout(PrescriptionInfo(OverloadActionType.MAINTAIN, 0f, 80f, 80f, rebasedRange = null))
        )
    }

    // starting-weight: the old text "First time: enter a starting weight" is replaced on purpose (owner decision).
    @Test fun firstTime_isNeutral() {
        assertEquals(
            PrescriptionCallout.Neutral("First time: pick a weight you could lift for about 14 reps."),
            callout(null, firstTime = true)
        )
    }

    @Test fun firstTime_withoutSuggestion_usesRepMaxPlusTwo() {
        assertEquals(
            PrescriptionCallout.Neutral("First time: pick a weight you could lift for about 10 reps."),
            buildPrescriptionCallout(null, reason, isFirstTime = true, isBodyweight = false, repMax = 8)
        )
    }

    @Test fun firstTime_withSuggestion_saysEstimate_andOffersUse() {
        val s = com.autofit.domain.overload.StartingSuggestion(30f, 8, "Dumbbell Curl")
        assertEquals(
            PrescriptionCallout.Neutral("First time. Suggested start: 30 kg x 8, estimated from your Dumbbell Curl.", hasSuggestion = true),
            buildPrescriptionCallout(null, reason, isFirstTime = true, isBodyweight = false, suggestion = s, repMax = 12)
        )
        val decimal = com.autofit.domain.overload.StartingSuggestion(27.5f, 10, "Cable Curl")
        assertEquals(
            "First time. Suggested start: 27.5 kg x 10, estimated from your Cable Curl.",
            (buildPrescriptionCallout(null, reason, true, false, decimal) as PrescriptionCallout.Neutral).text
        )
    }

    @Test fun suggestion_isIgnoredForBodyweight_andForExercisesWithHistory() {
        val s = com.autofit.domain.overload.StartingSuggestion(30f, 8, "Dumbbell Curl")
        assertEquals(
            PrescriptionCallout.Neutral("Bodyweight: log reps, +kg optional"),
            buildPrescriptionCallout(null, reason, isFirstTime = true, isBodyweight = true, suggestion = s)
        )
        assertEquals(
            PrescriptionCallout.Flagged("Same as last time: 80.0 kg", reason),
            buildPrescriptionCallout(info(OverloadActionType.MAINTAIN, 0f, 80f, 80f), reason, false, false, suggestion = s)
        )
    }

    @Test fun bodyweight_isNeutral() {
        assertEquals(
            PrescriptionCallout.Neutral("Bodyweight: log reps, +kg optional"),
            callout(null, firstTime = true, bodyweight = true)
        )
        // History exists but no added weight was ever used.
        assertEquals(
            PrescriptionCallout.Neutral("Bodyweight: log reps, +kg optional"),
            callout(info(OverloadActionType.MAINTAIN, 0f, 0f, 0f), bodyweight = true)
        )
    }

    @Test fun decimalWeightsUseTwoDecimalsOnlyWhenNeeded() {
        assertEquals(
            PrescriptionCallout.Flagged("Up 2.5% from 28.75 kg", reason),
            callout(info(OverloadActionType.INCREASE_LOAD, 2.5f, 28.75f, 30f))
        )
    }

    // ---- rep-based (bodyweight) callouts ----

    private fun reps(type: OverloadActionType, previous: Int, target: Int, pct: Float = 0f, top: Boolean = false) =
        PrescriptionInfo(type, pct, 0f, 0f, OverloadBasis.REPS, previous, target, repMax = 20, topOfRange = top)

    @Test fun reps_upOneAndTwo() {
        assertEquals(
            PrescriptionCallout.Flagged("Up 1 rep: aim for 13 reps", reason),
            callout(reps(OverloadActionType.INCREASE_REPS, 12, 13), bodyweight = true)
        )
        assertEquals(
            PrescriptionCallout.Flagged("Up 2 reps: aim for 14 reps", reason),
            callout(reps(OverloadActionType.INCREASE_REPS, 12, 14), bodyweight = true)
        )
    }

    @Test fun reps_hold() {
        assertEquals(
            PrescriptionCallout.Flagged("Same as last time: 12 reps", reason),
            callout(reps(OverloadActionType.MAINTAIN, 12, 12), bodyweight = true)
        )
    }

    @Test fun reps_redAndDeload() {
        assertEquals(
            PrescriptionCallout.Flagged("Down to 10 reps (-15%)", reason),
            callout(reps(OverloadActionType.REDUCE_LOAD, 12, 10, pct = -15f), bodyweight = true)
        )
        assertEquals(
            PrescriptionCallout.Flagged("Deload: 10 reps (-20%)", reason),
            callout(reps(OverloadActionType.DELOAD, 12, 10, pct = -20f), bodyweight = true)
        )
    }

    @Test fun reps_topOfRange() {
        assertEquals(
            PrescriptionCallout.Flagged("Top of your rep range: add 2.5 kg or keep at 20 reps", reason),
            callout(reps(OverloadActionType.MAINTAIN, 20, 20, top = true), bodyweight = true)
        )
    }

    @Test fun readinessLine_perFlagAndDefault() {
        assertEquals("Green, increase load", readinessLine(ReadinessLevel.GREEN, true))
        assertEquals("Yellow, hold loads", readinessLine(ReadinessLevel.YELLOW, true))
        assertEquals("Red, reduce load", readinessLine(ReadinessLevel.RED, true))
        assertEquals("Yellow, not enough data yet, holding loads", readinessLine(ReadinessLevel.YELLOW, false))
    }

    @Test fun readinessLine_redDeload_saysDeload_otherwiseUnchanged() {
        assertEquals("Red, deload", readinessLine(ReadinessLevel.RED, true, isDeload = true))
        assertEquals("Red, reduce load", readinessLine(ReadinessLevel.RED, true, isDeload = false))
        // isDeload never changes the other flags.
        assertEquals("Green, increase load", readinessLine(ReadinessLevel.GREEN, true, isDeload = true))
        assertEquals("Yellow, hold loads", readinessLine(ReadinessLevel.YELLOW, true, isDeload = true))
    }

    @Test fun progress_isTickedOverTotal() {
        assertEquals(0f, workoutProgress(0, 0), 0f)
        assertEquals(0.25f, workoutProgress(2, 8), 0f)
        assertEquals(1f, workoutProgress(8, 8), 0f)
    }

    @Test fun targetSummary_text() {
        assertEquals("3 sets of 6-10 reps at RIR 2.0", targetSummary(3, 6, 10, 2f))
        assertEquals("1 set of 8-12 reps at RIR 1.5", targetSummary(1, 8, 12, 1.5f))
    }

    @Test fun readinessLine_beginnerHold_saysHolding_whateverIsDeload() {
        assertEquals("Red, holding weights today", readinessLine(ReadinessLevel.RED, true, isDeload = true, beginnerHold = true))
        assertEquals("Red, holding weights today", readinessLine(ReadinessLevel.RED, true, isDeload = false, beginnerHold = true))
        // Only Red is affected.
        assertEquals("Green, increase load", readinessLine(ReadinessLevel.GREEN, true, beginnerHold = true))
        assertEquals("Yellow, hold loads", readinessLine(ReadinessLevel.YELLOW, true, beginnerHold = true))
    }
}

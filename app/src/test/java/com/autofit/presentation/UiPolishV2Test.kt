package com.autofit.presentation

import com.autofit.domain.dashboard.Insight
import com.autofit.domain.model.CheckIn
import com.autofit.domain.model.OverloadActionType
import com.autofit.domain.model.PrescriptionReason
import com.autofit.domain.model.ReadinessLevel
import com.autofit.domain.model.ReasonCode
import com.autofit.domain.model.ReasonModifier
import com.autofit.domain.model.RirSource
import com.autofit.domain.readiness.Assessment
import com.autofit.presentation.common.EffortWording
import com.autofit.presentation.history.detailRirLabel
import com.autofit.presentation.profile.PROFILE_EDIT_TOP_BAR
import com.autofit.presentation.profile.profileHeaderTitle
import com.autofit.presentation.readiness.deloadExplanation
import com.autofit.presentation.readiness.prescriptionHeadline
import com.autofit.presentation.readiness.rirBasedOnText
import com.autofit.presentation.readiness.stateHeadline
import com.autofit.presentation.readiness.streakPillText
import com.autofit.presentation.today.insightText
import com.autofit.presentation.today.readinessSignalsCaption
import com.autofit.presentation.today.weekCountText
import com.autofit.presentation.workout.PrescriptionCallout
import com.autofit.presentation.workout.PrescriptionInfo
import com.autofit.presentation.workout.ReadinessCause
import com.autofit.presentation.workout.buildPrescriptionCallout
import com.autofit.presentation.workout.keepTrainingFirst
import com.autofit.presentation.workout.reasonText
import com.autofit.presentation.workout.restAdjustDescription
import com.autofit.presentation.workout.restAdjustLabel
import com.autofit.presentation.workout.targetSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** ui-polish-v2 spec §3: one test per expected text (rules 1-10, 12, 14). */
class UiPolishV2Test {

    private fun assessment(
        level: ReadinessLevel, rhr: Float? = null, rir: Float? = null, checkIn: CheckIn? = null, reds: Int = 0,
        lastDate: LocalDate? = null
    ) = Assessment(level, rhr, rhr?.let { 60 }, null, rir, lastDate, lastDate?.let { "Push A" }, reds, reds >= 2, emptyList(), checkIn = checkIn)

    // ---- rule 1: Today caption names the check-in when it is the only signal
    @Test fun r1_checkInOnly_namesTheAnswer() {
        val a = assessment(ReadinessLevel.RED, checkIn = CheckIn.RUN_DOWN)
        assertEquals("You said: run down, heart rate not connected", readinessSignalsCaption(a))
    }

    @Test fun r1b_nothingKnown_unchanged() {
        assertEquals("Not enough data yet, loads held", readinessSignalsCaption(assessment(ReadinessLevel.YELLOW)))
    }

    @Test fun r1c_checkInOnly_simplified_namesItWithoutRir() {
        val text = readinessSignalsCaption(assessment(ReadinessLevel.RED, checkIn = CheckIn.RUN_DOWN), simplified = true)
        assertTrue(text, text.contains("You said: run down"))
        assertFalse(text.contains("RIR"))
        assertFalse(text.contains("Not enough data"))
    }

    // ---- rule 2: Readiness "Based on" for a recent session without typed effort
    @Test fun r2_recentSessionNoTypedEffort() {
        val day = LocalDate.of(2026, 11, 22)
        assertEquals("Last session: no effort typed (done as planned)", rirBasedOnText(null, day, "Push A"))
        assertEquals("Last session: no effort typed (done as planned)", EffortWording.lastSessionEffort(null, null, day, "Push A"))
    }

    @Test fun r2b_noSession_unchanged() {
        assertEquals("No session in the last 7 days", rirBasedOnText(null, null, null))
    }

    // ---- rule 3: one percentage in a snapped callout
    @Test fun r3_snappedIncrease_onePercentage() {
        val info = PrescriptionInfo(OverloadActionType.INCREASE_LOAD, 3.125f, 80f, 82.5f, computedWeightKg = 81.25f)
        val reason = PrescriptionReason(ReasonCode.GREEN_INCREASE, percent = 2.5f, modifiers = setOf(ReasonModifier.LOADABLE_SNAP))
        val detail = reasonText(reason, ReadinessCause.None, simplified = false, roundedToKg = 82.5f, percentInTitle = true)
        val callout = buildPrescriptionCallout(info, "", false, false, reasonDetail = detail, reasonPercent = 2.5f) as PrescriptionCallout.Flagged
        assertEquals("Up 2.5%, rounded to 82.5 kg for your plates", callout.title)
        val all = listOfNotNull(callout.title, callout.detail, callout.note).joinToString(" ")
        assertFalse(all, all.contains("3.1%"))
        assertEquals(all, 1, Regex("%").findAll(all).count())
    }

    @Test fun r3_snappedLongBreakReduce_onePercentage() {
        // Review r1 #1: a long-break reduce is REDUCE_LOAD too, so its reason line must not repeat the percent.
        val info = PrescriptionInfo(OverloadActionType.REDUCE_LOAD, -12.5f, 80f, 70f, computedWeightKg = 72.5f)
        val reason = PrescriptionReason(ReasonCode.LONG_BREAK_REDUCE, percent = -9.4f, days = 30, modifiers = setOf(ReasonModifier.LOADABLE_SNAP))
        val detail = reasonText(reason, ReadinessCause.None, simplified = false, roundedToKg = 70f, percentInTitle = true)
        val callout = buildPrescriptionCallout(info, "", false, false, reasonDetail = detail, reasonPercent = -9.4f) as PrescriptionCallout.Flagged
        assertEquals("Down 9%, rounded to 70.0 kg for your plates", callout.title)
        val all = listOfNotNull(callout.title, callout.detail, callout.note).joinToString(" ")
        assertEquals(all, 1, Regex("%").findAll(all).count())
    }

    @Test fun r3_notSnapped_titleUnchanged() {
        val info = PrescriptionInfo(OverloadActionType.INCREASE_LOAD, 2.5f, 80f, 82f)
        assertEquals("Up 2.5% from 80.0 kg", (buildPrescriptionCallout(info, "r", false, false, reasonPercent = 2.5f) as PrescriptionCallout.Flagged).title)
    }

    // ---- rule 4: deload reps in the exercise header
    @Test fun r4_deloadHeader() {
        assertTrue(targetSummary(3, 6, 10, 2f, deloadReps = 4).contains("today: 4 reps (deload)"))
        assertEquals("3 sets of 6-10 reps at RIR 2.0", targetSummary(3, 6, 10, 2f))
    }

    // ---- rule 5: rest timer controls
    @Test fun r5_restControls() {
        assertEquals("-5 s", restAdjustLabel(-5))
        assertEquals("+5 s", restAdjustLabel(5))
        assertEquals("Remove 5 seconds", restAdjustDescription(-5))
        assertEquals("Add 5 seconds", restAdjustDescription(5))
    }

    // ---- rules 6 + 7: one streak phrase, one number
    private fun deload(code: ReasonCode, streak: Int?) =
        reasonText(PrescriptionReason(code, percent = -20f, redStreak = streak), ReadinessCause.None, simplified = false)

    @Test fun r6_streakWording_isOnePhraseEverywhere() {
        val texts = listOf(
            streakPillText(3), deloadExplanation(), insightText(Insight.DeloadDue),
            deload(ReasonCode.DELOAD, 3), deload(ReasonCode.BW_DELOAD, 3)
        )
        texts.forEach { t ->
            assertTrue(t, t.contains("fatigued days in a row"))
            assertFalse(t, t.contains("tough days"))
            assertFalse(t, t.contains("fatigued sessions"))
            assertFalse(t, t.contains("red days") || t.contains("red flags"))
        }
    }

    @Test fun r7_oneStreakNumber() {
        assertTrue(streakPillText(28).startsWith("28 "))
        assertTrue(deload(ReasonCode.DELOAD, 28).contains("28 fatigued days in a row"))
        // Only the saved streak known: the phrase without a number.
        val noNumber = deload(ReasonCode.DELOAD, null)
        assertTrue(noNumber, noNumber.startsWith("Recovery session after fatigued days in a row"))
        assertFalse(noNumber, noNumber.contains(Regex("\\d+ fatigued")))
    }

    // ---- rule 8: no-data headline
    @Test fun r8_noDataHeadline() {
        assertEquals("No data yet: holding steady", stateHeadline(ReadinessLevel.YELLOW, hasData = false))
        assertEquals("Holding loads", prescriptionHeadline(ReadinessLevel.YELLOW, 0, hasData = false))
        assertFalse(stateHeadline(ReadinessLevel.YELLOW, hasData = false).contains("fatigue", ignoreCase = true))
        // With data, unchanged.
        assertEquals("Moderate fatigue", stateHeadline(ReadinessLevel.YELLOW, hasData = true))
        assertEquals("Hold load, add one rep", prescriptionHeadline(ReadinessLevel.YELLOW, 0, hasData = true))
    }

    // ---- rule 9: session detail
    @Test fun r9_plannedSet_showsAsPlanned() {
        assertEquals("as planned", detailRirLabel(2f, RirSource.PLANNED, simplified = false))
        assertEquals("RIR 1.5", detailRirLabel(1.5f, RirSource.LOGGED, simplified = false))
        assertEquals("RIR 2", detailRirLabel(2f, null, simplified = false))
        assertNull(detailRirLabel(2f, RirSource.EFFORT_TAP, simplified = false))
        assertNull(detailRirLabel(2f, RirSource.LOGGED, simplified = true))
        assertNull(detailRirLabel(null, null, simplified = false))
    }

    // ---- rule 10: This week past the goal
    @Test fun r10_weekCount() {
        assertEquals("16 workouts (goal 3)", weekCountText(16, 3))
        assertEquals("2 of 3", weekCountText(2, 3))
        assertEquals("3 of 3", weekCountText(3, 3))
    }

    // ---- rule 12: finish sheet primary action
    @Test fun r12_mostSetsUnticked_keepTrainingFirst() {
        assertTrue(keepTrainingFirst(unticked = 10, total = 11))
        assertFalse(keepTrainingFirst(unticked = 5, total = 10))
        assertFalse(keepTrainingFirst(unticked = 0, total = 0))
    }

    // ---- rule 14: profile edit has one title
    @Test fun r14_profileEdit_oneTitle() {
        assertEquals("Edit profile", PROFILE_EDIT_TOP_BAR)
        assertNull(profileHeaderTitle(isEditing = true, hasTopBar = true))
        assertEquals("Set up your profile", profileHeaderTitle(isEditing = false, hasTopBar = false))
    }
}

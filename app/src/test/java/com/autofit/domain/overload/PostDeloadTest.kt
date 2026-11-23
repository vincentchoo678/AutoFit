package com.autofit.domain.overload

import com.autofit.domain.model.DailyReadinessRecord
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.OverloadActionType
import com.autofit.domain.model.OverloadRecommendation
import com.autofit.domain.model.PerformanceLog
import com.autofit.domain.model.PreviousSet
import com.autofit.domain.model.ReadinessAssessment
import com.autofit.domain.model.ReadinessLevel
import com.autofit.domain.model.ReasonCode
import com.autofit.domain.model.RebasedFrom
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * post-deload spec §3: the session after a deload works from the last NON-deload session of the exercise.
 * Machine chest press, range 6-10, target RIR 1.5, step 2.5 kg, CONSISTENT unless stated.
 * Session A (5 days ago, Green day): 80 x 8, 8, 7. Session B (2 days ago, deload day: RED, streak 2): 65 x 4, 4, 4.
 */
class PostDeloadTest {

    private val today = LocalDate.of(2026, 11, 23)
    private val repMin = 6
    private val repMax = 10
    private val targetRir = 1.5f
    private val step = 2.5f
    private val prescribe = PrescribeOverloadUseCase()

    private val setsA = listOf(PreviousSet(1, 80f, 8, 1.5f), PreviousSet(2, 80f, 8, 1.5f), PreviousSet(3, 80f, 7, 1.5f))
    private val setsB = (1..3).map { PreviousSet(it, 65f, 4, 1.5f) }

    private fun record(date: LocalDate, level: ReadinessLevel, streak: Int) =
        DailyReadinessRecord(date, ReadinessAssessment(level, null, 0f, true, ""), streak)

    /** One completed session of the exercise as the repository sees it, newest first in a list. */
    private class Session(val ref: SessionRef, val sets: List<PreviousSet>, val row: DailyReadinessRecord?)

    private fun sessionA(daysAgo: Long = 5) = today.minusDays(daysAgo).let { Session(SessionRef(1, it), setsA, record(it, ReadinessLevel.GREEN, 0)) }
    private fun sessionB(daysAgo: Long = 2, row: Boolean = true) =
        today.minusDays(daysAgo).let { Session(SessionRef(2, it), setsB, if (row) record(it, ReadinessLevel.RED, 2) else null) }

    /** The sets the prescription works from, chosen by the real rule over [history] (newest first). */
    private suspend fun referenceSets(history: List<Session>): List<PreviousSet> {
        val chosen = selectReferenceSession(history.map { it.ref }) { date -> history.firstOrNull { it.ref.date == date }?.row }
        return history.first { it.ref == chosen }.sets
    }

    /** PerformanceLog the repository builds: the last set of the reference session (unknown RIR = on target). */
    private fun logOf(sets: List<PreviousSet>, streak: Int, level: ExperienceLevel) = sets.maxBy { it.setNumber }.let {
        PerformanceLog("Machine Chest Press", it.weightKg, it.reps, it.rirAchieved ?: targetRir, targetRir, level, streak)
    }

    private fun rx(
        sets: List<PreviousSet>,
        readiness: ReadinessLevel,
        streak: Int = 0,
        daysSince: Int? = 2,
        level: ExperienceLevel = ExperienceLevel.CONSISTENT,
        simplified: Boolean = false,
        holdOnRed: Boolean = false,
        isBodyweight: Boolean = false,
        min: Int = repMin,
        max: Int = repMax
    ): OverloadRecommendation? = prescribe(
        logOf(sets, streak, level), sets, isBodyweight, min, max, targetRir, readiness,
        simplified = simplified, hasRealSignal = true, daysSinceLast = daysSince, stepKg = step, holdOnRed = holdOnRed
    )

    // ---------------------------------------------------------------- 2.1 isDeloadSession

    @Test fun isDeloadSession_truthTable() {
        assertTrue(isDeloadSession(record(today, ReadinessLevel.RED, 2)))
        assertTrue(isDeloadSession(record(today, ReadinessLevel.RED, 5)))
        assertFalse(isDeloadSession(record(today, ReadinessLevel.RED, 1)))
        assertFalse(isDeloadSession(record(today, ReadinessLevel.YELLOW, 2)))
        assertFalse(isDeloadSession(null))
    }

    // ---------------------------------------------------------------- 2.2 reference selection

    @Test fun select_skipsTheDeloadSession() = runTest {
        assertEquals(setsA, referenceSets(listOf(sessionB(), sessionA())))
    }

    @Test fun select_twoDeloadsInARow_bothSkipped() = runTest {
        val older = today.minusDays(4).let { Session(SessionRef(3, it), (1..3).map { n -> PreviousSet(n, 65f, 5, 1.5f) }, record(it, ReadinessLevel.RED, 2)) }
        assertEquals(setsA, referenceSets(listOf(sessionB(), older, sessionA(9))))
    }

    @Test fun select_noRowForTheSession_isNotADeload() = runTest {
        assertEquals(setsB, referenceSets(listOf(sessionB(row = false), sessionA())))
    }

    @Test fun select_onlyDeloadSessions_keepsTheNewest() = runTest {
        assertEquals(setsB, referenceSets(listOf(sessionB())))
        assertNull(selectReferenceSession(emptyList()) { null })
    }

    // ---------------------------------------------------------------- §3 expected numbers

    @Test fun n1_green_sameAsWithoutTheDeload_noRebase() = runTest {
        val after = rx(referenceSets(listOf(sessionB(), sessionA())), ReadinessLevel.GREEN)!!
        val withoutB = rx(setsA, ReadinessLevel.GREEN)!!
        assertEquals(withoutB, after)
        assertNull(after.rebasedFrom)
        assertNotEquals(ReasonCode.REBASED, after.reason.code)
        assertEquals(OverloadActionType.INCREASE_LOAD, after.actionType)
        assertTrue(after.recommendedWeightKg > 80f)
        // Before the fix the deload set was the reference and the card said "Adjusted to the 6-10 rep range".
        assertEquals(RebasedFrom(65f, 4), rx(setsB, ReadinessLevel.GREEN)!!.rebasedFrom)
    }

    @Test fun n2_yellow_sameAsWithoutTheDeload() = runTest {
        val after = rx(referenceSets(listOf(sessionB(), sessionA())), ReadinessLevel.YELLOW)!!
        assertEquals(rx(setsA, ReadinessLevel.YELLOW), after)
        assertNull(after.rebasedFrom)
        assertEquals(80f, after.recommendedWeightKg, 0f)
    }

    @Test fun n3_secondDeload_isComputedFromSessionA_notStacked() = runTest {
        val after = rx(referenceSets(listOf(sessionB(), sessionA())), ReadinessLevel.RED, streak = 2)!!
        assertEquals(OverloadActionType.DELOAD, after.actionType)
        // 80 x 0.8 = 64, rounded to the 2.5 kg step = 65; reps 8 x 0.7 = 6. From B it would be about 47.5 kg.
        assertEquals(65f, after.recommendedWeightKg, 0f)
        assertEquals(6, after.recommendedReps)
        assertNull(after.rebasedFrom)
    }

    @Test fun n4_beginnerGreen_progressesFromSessionA() = runTest {
        val after = rx(referenceSets(listOf(sessionB(), sessionA())), ReadinessLevel.GREEN, level = ExperienceLevel.SOME, simplified = true)!!
        assertEquals(ReasonCode.BEGINNER_ADD_REP, after.reason.code)
        assertEquals(80f, after.recommendedWeightKg, 0f)
        assertEquals(8, after.recommendedReps)
        assertNull(after.rebasedFrom)
    }

    @Test fun n5_beginnerRedFromCheckInOnly_holds80() = runTest {
        val after = rx(
            referenceSets(listOf(sessionB(), sessionA())), ReadinessLevel.RED, streak = 2,
            level = ExperienceLevel.SOME, simplified = true, holdOnRed = true
        )!!
        assertEquals(OverloadActionType.MAINTAIN, after.actionType)
        assertEquals(ReasonCode.BEGINNER_RED_HOLD, after.reason.code)
        assertEquals(80f, after.recommendedWeightKg, 0f)
    }

    @Test fun rule2_5_rebasedPath_beginnerRedHold_holdsInsteadOfCutting() {
        // B is the only session (or has no row): the re-base path runs. With holdOnRed it must hold, never cut.
        val held = rx(setsB, ReadinessLevel.RED, streak = 2, level = ExperienceLevel.SOME, simplified = true, holdOnRed = true)!!
        assertEquals(OverloadActionType.MAINTAIN, held.actionType)
        assertEquals(ReasonCode.BEGINNER_RED_HOLD, held.reason.code)
        // Re-based: e1RM(65 x 4) = 73.67; for 6 reps at RIR 1.5 = 58.9, rounded to the 2.5 kg step = 60.
        assertEquals(60f, held.recommendedWeightKg, 0f)
        assertEquals(6, held.recommendedReps)
        // Without holdOnRed the deload still cuts (existing rule unchanged).
        val cut = rx(setsB, ReadinessLevel.RED, streak = 2, level = ExperienceLevel.SOME, simplified = true, holdOnRed = false)!!
        assertEquals(OverloadActionType.DELOAD, cut.actionType)
    }

    @Test fun n6_noRowForB_todaysBehaviour() = runTest {
        val after = rx(referenceSets(listOf(sessionB(row = false), sessionA())), ReadinessLevel.GREEN)!!
        assertEquals(rx(setsB, ReadinessLevel.GREEN), after)
        assertEquals(RebasedFrom(65f, 4), after.rebasedFrom)
    }

    @Test fun n7_onlyB_todaysBehaviour() = runTest {
        val after = rx(referenceSets(listOf(sessionB())), ReadinessLevel.GREEN)!!
        assertEquals(rx(setsB, ReadinessLevel.GREEN), after)
    }

    @Test fun n8_longBreak_referenceA_breakMeasuredFromB() = runTest {
        // A 40 days ago, B 30 days ago: days since = 30 (B counts, the user trained that day) -> -10 % off A's weight.
        val after = rx(referenceSets(listOf(sessionB(30), sessionA(40))), ReadinessLevel.GREEN, daysSince = 30)!!
        assertEquals(OverloadActionType.REDUCE_LOAD, after.actionType)
        assertEquals(ReasonCode.LONG_BREAK_REDUCE, after.reason.code)
        assertEquals(72.5f, after.recommendedWeightKg, 0f)
        assertEquals(8, after.recommendedReps)
    }

    @Test fun n12_bodyweight_repsRuleFromA() = runTest {
        val a = (1..3).map { PreviousSet(it, 0f, 15, 1.5f) }
        val b = (1..3).map { PreviousSet(it, 0f, 12, 1.5f) }
        val d = today.minusDays(2)
        val history = listOf(
            Session(SessionRef(2, d), b, record(d, ReadinessLevel.RED, 2)),
            Session(SessionRef(1, today.minusDays(5)), a, record(today.minusDays(5), ReadinessLevel.GREEN, 0))
        )
        val after = rx(referenceSets(history), ReadinessLevel.GREEN, isBodyweight = true, min = 8, max = 20)!!
        assertEquals(16, after.recommendedReps)
        assertEquals(rx(a, ReadinessLevel.GREEN, isBodyweight = true, min = 8, max = 20), after)
    }

    // ---------------------------------------------------------------- 2.6 set adjustment

    private fun adjust(kg: Float, reps: Int, isDeload: Boolean, prescribedReps: Int?, readiness: ReadinessLevel = ReadinessLevel.RED) =
        suggestSetAdjustment(
            loggedKg = kg, loggedReps = reps, loggedRir = null, targetRir = targetRir, repMin = repMin, repMax = repMax,
            readiness = readiness, isDeload = isDeload, remainingSets = 2, stepsAlreadyApplied = 0, loadable = null,
            stepKg = step, prescribedReps = prescribedReps
        )

    @Test fun n9_deloadSetDoneAsPrescribed_noPrompt() {
        assertNull(adjust(65f, 4, isDeload = true, prescribedReps = 4))
    }

    @Test fun n10_deloadSetShortOfThePrescription_down() {
        val a = adjust(65f, 3, isDeload = true, prescribedReps = 4)
        assertNotNull(a)
        assertEquals(AdjustDirection.DOWN, a!!.direction)
        assertEquals(60f, a.newKg, 0f)
    }

    @Test fun n11_normalDay_belowRepMin_stillDown() {
        val a = adjust(80f, 5, isDeload = false, prescribedReps = 8, readiness = ReadinessLevel.GREEN)
        assertEquals(AdjustDirection.DOWN, a!!.direction)
        assertEquals(75f, a.newKg, 0f)
    }

    @Test fun deloadDay_noPrescribedReps_keepsTheRepMinTest() {
        assertEquals(AdjustDirection.DOWN, adjust(65f, 4, isDeload = true, prescribedReps = null)!!.direction)
    }
}

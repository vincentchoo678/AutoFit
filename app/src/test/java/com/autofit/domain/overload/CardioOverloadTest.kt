package com.autofit.domain.overload

import com.autofit.domain.model.CardioEffort
import com.autofit.domain.model.CardioResult
import com.autofit.domain.model.ReadinessLevel
import com.autofit.domain.model.RoutineExercise
import com.autofit.domain.model.TrackingType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CardioOverloadTest {

    private fun item(minutes: Int = 20, effort: CardioEffort = CardioEffort.EASY) =
        RoutineExercise("Stationary Bike", 1, 0, 0, 0f, TrackingType.CARDIO, minutes, effort)

    private fun log(minutes: Int, effort: CardioEffort? = CardioEffort.EASY, meters: Int? = null) =
        CardioResult(minutes * 60, meters, effort)

    private fun rx(
        last: CardioResult?, routine: RoutineExercise = item(),
        readiness: ReadinessLevel = ReadinessLevel.GREEN, deload: Boolean = false
    ) = prescribeCardio(last, routine, readiness, deload)

    @Test fun noLog_isTheRoutineItem_withNoCallout() {
        val p = rx(null)
        assertEquals(20, p.minutes)
        assertEquals(CardioEffort.EASY, p.effort)
        assertEquals(CardioChange.START, p.change)
        assertNull(p.callout)
    }

    @Test fun lastEasyAtTarget_goesUpTenPercent_roundedToMinutes() {
        val p = rx(log(20))
        assertEquals(22, p.minutes)
        assertEquals("Up 2 min: 22 min easy", p.callout)
        assertEquals(24, rx(log(22)).minutes) // 2.2 -> 2
    }

    @Test fun lastModerateAtTarget_alsoProgresses_andEffortFollowsTheRoutine() {
        val p = rx(log(20, CardioEffort.MODERATE))
        assertEquals(22, p.minutes)
        assertEquals(CardioEffort.EASY, p.effort)
    }

    @Test fun importedLogWithoutEffort_canProgress() {
        assertEquals(22, rx(log(20, effort = null)).minutes)
    }

    @Test fun smallLogsStillGoUpAtLeastOneMinute() {
        // 10 % of 5 = 0.5 rounds to 1; 10 % of 4 = 0.4 rounds to 0, but the step is at least one minute.
        assertEquals(6, rx(log(5), routine = item(5)).minutes)
        assertEquals(5, rx(log(4), routine = item(4)).minutes)
    }

    @Test fun growthIsCapped_atOnePointFiveTimesTheRoutine() {
        assertEquals(30, rx(log(30), routine = item(20)).minutes) // 20 x 1.5 = 30: held at the cap
        assertEquals(CardioChange.HOLD, rx(log(30), routine = item(20)).change)
        assertEquals(30, rx(log(29), routine = item(20)).minutes) // 29 + 3 = 32 -> 30
        assertEquals("Up 1 min: 30 min easy", rx(log(29), routine = item(20)).callout)
    }

    @Test fun growthIsCapped_atFortyFiveMinutes() {
        assertEquals(45, rx(log(44), routine = item(40)).minutes)
        assertEquals(45, rx(log(45), routine = item(40)).minutes)
    }

    @Test fun theCapNeverGoesBelowTheRoutinesOwnMinutes() {
        // A 60-minute routine item is above the 45 cap: it is held, not cut.
        val p = rx(log(60), routine = item(60))
        assertEquals(60, p.minutes)
        assertEquals(CardioChange.HOLD, p.change)
    }

    @Test fun lastHard_holds() {
        val p = rx(log(22, CardioEffort.HARD))
        assertEquals(22, p.minutes)
        assertEquals(CardioChange.HOLD, p.change)
        assertEquals("Hold: 22 min easy", p.callout)
    }

    @Test fun belowTarget_holdsAtTheTarget() {
        val p = rx(log(15))
        assertEquals(20, p.minutes)
        assertEquals(CardioChange.HOLD, p.change)
    }

    @Test fun distanceNeverMatters() {
        assertEquals(rx(log(20)).minutes, rx(log(20, meters = 9_000)).minutes)
    }

    @Test fun red_isSeventyPercent_andOneLevelEasier() {
        val p = rx(null, readiness = ReadinessLevel.RED)
        assertEquals(14, p.minutes)
        assertEquals(CardioEffort.EASY, p.effort)
        assertEquals(CardioChange.RED, p.change)
        assertEquals("Red: 14 min easy", p.callout)
        assertEquals(CardioEffort.EASY, rx(null, item(effort = CardioEffort.MODERATE), ReadinessLevel.RED).effort)
        assertEquals(CardioEffort.MODERATE, rx(null, item(effort = CardioEffort.HARD), ReadinessLevel.RED).effort)
    }

    @Test fun red_appliesToTheProgressedMinutes() {
        assertEquals(15, rx(log(20), readiness = ReadinessLevel.RED).minutes) // 22 x 0.7 = 15.4
    }

    @Test fun red_neverGoesBelowTheMinimum() {
        assertEquals(5, rx(null, item(5), ReadinessLevel.RED).minutes)
    }

    @Test fun deload_hardBecomesEasy() {
        val p = rx(null, item(effort = CardioEffort.HARD), ReadinessLevel.RED, deload = true)
        assertEquals(CardioEffort.EASY, p.effort)
        assertEquals(14, p.minutes)
        assertEquals(CardioChange.DELOAD, p.change)
        assertEquals("Deload: 14 min easy", p.callout)
    }

    @Test fun yellow_behavesLikeGreen_onlyRedAndDeloadChangeCardio() {
        assertEquals(22, rx(log(20), readiness = ReadinessLevel.YELLOW).minutes)
    }
}

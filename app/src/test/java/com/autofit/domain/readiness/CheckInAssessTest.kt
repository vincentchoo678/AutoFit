package com.autofit.domain.readiness

import com.autofit.domain.model.CheckIn
import com.autofit.domain.model.ReadinessLevel
import com.autofit.testing.FakeCheckInStore
import com.autofit.testing.FakeReadiness
import com.autofit.testing.FakeRhr
import com.autofit.testing.FakeWorkoutRepo
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CheckInAssessTest {

    private fun assess(store: FakeCheckInStore, streak: Int = 0, override: ReadinessSignalOverride = ReadinessSignalOverride.None) =
        runBlocking {
            AssessReadinessUseCase(FakeRhr(), FakeWorkoutRepo(), FakeReadiness(streak), override = override, checkInStore = store)()
        }

    @Test fun noAnswer_isTodaysBehaviour_yellowNoData() {
        val a = assess(FakeCheckInStore())
        assertEquals(ReadinessLevel.YELLOW, a.level)
        assertFalse(a.hasData)
        assertEquals(listOf("Not enough data yet"), a.reasons)
    }

    @Test fun freshOnly_isGreen_andCountsAsRealData() {
        val a = assess(FakeCheckInStore(CheckIn.FRESH, asked = true))
        assertEquals(ReadinessLevel.GREEN, a.level)
        assertTrue(a.hasData)
    }

    @Test fun runDown_isRed_withReason() {
        val a = assess(FakeCheckInStore(CheckIn.RUN_DOWN, asked = true))
        assertEquals(ReadinessLevel.RED, a.level)
        assertTrue("You said: run down" in a.reasons)
        assertEquals(CheckIn.RUN_DOWN, a.toReadinessAssessment().checkIn)
        assertEquals(CheckIn.RUN_DOWN, a.toReadinessInput().checkIn)
    }

    @Test fun runDownTwiceInARow_isDeload() {
        val first = assess(FakeCheckInStore(CheckIn.RUN_DOWN, asked = true), streak = 0)
        assertFalse(first.isDeload)
        val second = assess(FakeCheckInStore(CheckIn.RUN_DOWN, asked = true), streak = 1)
        assertEquals(2, second.consecutiveReds)
        assertTrue(second.isDeload)
    }

    @Test fun demoScenario_ignoresTheCheckIn() {
        val demo = object : ReadinessSignalOverride {
            override fun current() = demoSignalsFor(DemoScenario.GREEN)
        }
        val a = assess(FakeCheckInStore(CheckIn.RUN_DOWN, asked = true), override = demo)
        assertEquals(ReadinessLevel.GREEN, a.level)
        assertEquals(null, a.checkIn)
    }
}

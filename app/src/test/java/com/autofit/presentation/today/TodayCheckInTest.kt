package com.autofit.presentation.today

import com.autofit.domain.model.CheckIn
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.ReadinessAssessment
import com.autofit.domain.model.ReadinessLevel
import com.autofit.domain.model.TrainingGoal
import com.autofit.domain.model.TrainingLocation
import com.autofit.domain.model.UserProfile
import com.autofit.domain.model.DailyReadinessRecord
import com.autofit.domain.readiness.AssessReadinessUseCase
import com.autofit.domain.readiness.DemoScenario
import com.autofit.domain.readiness.ReadinessSignalOverride
import com.autofit.domain.readiness.demoSignalsFor
import com.autofit.domain.workout.ResolveUnfinishedWorkoutUseCase
import com.autofit.domain.workout.SaveUnfinishedWorkoutUseCase
import com.autofit.presentation.readiness.prescriptionHeadline
import com.autofit.testing.FakeCheckInStore
import com.autofit.testing.FakeHistory
import com.autofit.testing.FakeLibrary
import com.autofit.testing.FakeMeasurements
import com.autofit.testing.FakeProfile
import com.autofit.testing.FakeReadiness
import com.autofit.testing.FakeRhr
import com.autofit.testing.FakeWorkoutRepo
import com.autofit.testing.MainDispatcherRule
import com.autofit.testing.StatefulRoutines
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

/** The check-in chips on the Today readiness card (check-in-access spec 2.1). Fakes only. */
@OptIn(ExperimentalCoroutinesApi::class)
class TodayCheckInTest {

    @get:Rule val main = MainDispatcherRule()

    private val profile = UserProfile(ExperienceLevel.CONSISTENT, TrainingGoal.entries.first(), 4, TrainingLocation.GYM, emptySet())

    private fun vm(
        store: FakeCheckInStore?,
        readiness: FakeReadiness = FakeReadiness(),
        override: ReadinessSignalOverride = ReadinessSignalOverride.None
    ): TodayViewModel {
        val workouts = FakeWorkoutRepo()
        val rhr = FakeRhr()
        val assess = AssessReadinessUseCase(rhr, workouts, readiness, override = override, checkInStore = store ?: com.autofit.domain.readiness.NoCheckInStore)
        return TodayViewModel(
            assess, rhr, FakeHistory(), StatefulRoutines(), FakeProfile(profile), FakeMeasurements(), FakeLibrary(), workouts,
            ResolveUnfinishedWorkoutUseCase(workouts), SaveUnfinishedWorkoutUseCase(workouts, readiness, assess),
            checkInStore = store, readinessRepository = readiness
        )
    }

    @Test fun chipTap_storesTodaysAnswer_andReassesses() = runTest(main.dispatcher) {
        val store = FakeCheckInStore()
        val vm = vm(store)
        assertTrue(vm.state.value.canEditCheckIn)
        val before = vm.state.value.assessment!!
        assertEquals(ReadinessLevel.YELLOW, before.level)

        vm.onCheckIn(CheckIn.RUN_DOWN)

        assertEquals(CheckIn.RUN_DOWN, store.answer)
        val after = vm.state.value.assessment!!
        assertEquals(ReadinessLevel.RED, after.level)
        assertEquals(CheckIn.RUN_DOWN, after.checkIn)
        assertTrue(prescriptionHeadline(before.level, before.consecutiveReds) != prescriptionHeadline(after.level, after.consecutiveReds))
    }

    @Test fun notEditableInDemo_andTapIsIgnored() = runTest(main.dispatcher) {
        val store = FakeCheckInStore()
        val demo = ReadinessSignalOverride { demoSignalsFor(DemoScenario.GREEN) }
        val vm = vm(store, override = demo)
        assertFalse(vm.state.value.canEditCheckIn)
        vm.onCheckIn(CheckIn.TIRED)
        assertEquals(0, store.sets)
    }

    @Test fun notEditableOnceTodaysRowExists() = runTest(main.dispatcher) {
        val store = FakeCheckInStore()
        val readiness = FakeReadiness().also {
            it.rowToday = DailyReadinessRecord(LocalDate.now(), ReadinessAssessment(ReadinessLevel.GREEN, null, 0f, true, "x"), 0)
        }
        val vm = vm(store, readiness)
        assertFalse(vm.state.value.canEditCheckIn)
        vm.onCheckIn(CheckIn.TIRED)
        assertEquals(0, store.sets)
    }

    @Test fun notEditableWithoutAStore() = runTest(main.dispatcher) {
        assertFalse(vm(null).state.value.canEditCheckIn)
    }

    @Test fun tappingTheSelectedAnswerAgain_doesNotWriteAgain() = runTest(main.dispatcher) {
        val store = FakeCheckInStore()
        val vm = vm(store)
        vm.onCheckIn(CheckIn.TIRED)
        vm.onCheckIn(CheckIn.TIRED)
        assertEquals(1, store.sets)
        vm.onCheckIn(CheckIn.FRESH) // a different answer still changes it
        assertEquals(2, store.sets)
    }
}

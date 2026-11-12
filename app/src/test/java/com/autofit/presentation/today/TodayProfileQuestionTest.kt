package com.autofit.presentation.today

import com.autofit.domain.model.DailyActivity
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.Gender
import com.autofit.domain.model.TrainingGoal
import com.autofit.domain.model.TrainingLocation
import com.autofit.domain.model.UserProfile
import com.autofit.domain.readiness.AssessReadinessUseCase
import com.autofit.domain.workout.ResolveUnfinishedWorkoutUseCase
import com.autofit.domain.workout.SaveUnfinishedWorkoutUseCase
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The one-time "One new question" card for profiles saved before profile-v2. */
@OptIn(ExperimentalCoroutinesApi::class)
class TodayProfileQuestionTest {

    @get:Rule val main = MainDispatcherRule()

    private val old = UserProfile(ExperienceLevel.SOME, TrainingGoal.STRENGTH, 3, TrainingLocation.GYM, emptySet())

    private fun vm(repo: FakeProfile): TodayViewModel {
        val workouts = FakeWorkoutRepo()
        val readiness = FakeReadiness()
        val rhr = FakeRhr()
        val assess = AssessReadinessUseCase(rhr, workouts, readiness)
        return TodayViewModel(
            assess, rhr, FakeHistory(), StatefulRoutines(), repo, FakeMeasurements(), FakeLibrary(), workouts,
            ResolveUnfinishedWorkoutUseCase(workouts), SaveUnfinishedWorkoutUseCase(workouts, readiness, assess)
        )
    }

    @Test fun existingUser_withoutAgeAndActivity_seesTheCard_askingForBoth() = runTest(main.dispatcher) {
        val s = vm(FakeProfile(old)).state.value
        assertTrue(s.profileNeedsInfo)
        assertTrue(s.missingAge)
        assertTrue(s.missingActivity)
    }

    @Test fun onlyTheMissingFieldIsAsked() = runTest(main.dispatcher) {
        val s = vm(FakeProfile(old.copy(age = 30))).state.value
        assertTrue(s.profileNeedsInfo)
        assertFalse(s.missingAge)
        assertTrue(s.missingActivity)
    }

    @Test fun aCompleteProfile_showsNoCard() = runTest(main.dispatcher) {
        val s = vm(FakeProfile(old.copy(age = 30, dailyActivity = DailyActivity.ON_FEET))).state.value
        assertFalse(s.profileNeedsInfo)
    }

    @Test fun noProfileAtAll_showsNoCard() = runTest(main.dispatcher) {
        assertFalse(vm(FakeProfile(null)).state.value.profileNeedsInfo)
    }

    @Test fun answering_savesBothAnswers_andTheCardGoesAway() = runTest(main.dispatcher) {
        val repo = FakeProfile(old)
        val vm = vm(repo)
        vm.saveMissingProfile(28, DailyActivity.PHYSICAL)
        val saved = repo.observeProfile().first()!!
        assertEquals(28, saved.age)
        assertEquals(DailyActivity.PHYSICAL, saved.dailyActivity)
        assertEquals(old.experienceLevel, saved.experienceLevel) // nothing else changes
        assertEquals(old.daysPerWeek, saved.daysPerWeek)
        assertFalse(vm.state.value.profileNeedsInfo)
    }

    @Test fun answering_neverOverwritesAnExistingAnswer() = runTest(main.dispatcher) {
        val repo = FakeProfile(old.copy(age = 45, gender = Gender.MALE))
        vm(repo).saveMissingProfile(20, DailyActivity.ON_FEET)
        val saved = repo.observeProfile().first()!!
        assertEquals(45, saved.age) // already known: kept
        assertEquals(DailyActivity.ON_FEET, saved.dailyActivity)
        assertEquals(Gender.MALE, saved.gender)
    }
}

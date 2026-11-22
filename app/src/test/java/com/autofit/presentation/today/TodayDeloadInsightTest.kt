package com.autofit.presentation.today

import com.autofit.domain.dashboard.Insight
import com.autofit.domain.model.CheckIn
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.TrainingGoal
import com.autofit.domain.model.TrainingLocation
import com.autofit.domain.model.UserProfile
import com.autofit.domain.readiness.AssessReadinessUseCase
import com.autofit.domain.workout.ResolveUnfinishedWorkoutUseCase
import com.autofit.domain.workout.SaveUnfinishedWorkoutUseCase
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

/** beginner-red-hold-ui: a simplified beginner's held Red must not show the "next session is a deload" insight. */
@OptIn(ExperimentalCoroutinesApi::class)
class TodayDeloadInsightTest {

    @get:Rule val main = MainDispatcherRule()

    // Saved Red streak 1 + today's Red (check-in "Run down", no heart rate) = would be a deload.
    private fun vm(level: ExperienceLevel): TodayViewModel {
        val profile = UserProfile(level, TrainingGoal.entries.first(), 4, TrainingLocation.GYM, emptySet())
        val store = FakeCheckInStore(answer = CheckIn.RUN_DOWN, asked = true)
        val readiness = FakeReadiness(streak = 1)
        val workouts = FakeWorkoutRepo()
        val rhr = FakeRhr()
        val assess = AssessReadinessUseCase(rhr, workouts, readiness, checkInStore = store)
        return TodayViewModel(
            assess, rhr, FakeHistory(), StatefulRoutines(), FakeProfile(profile), FakeMeasurements(), FakeLibrary(), workouts,
            ResolveUnfinishedWorkoutUseCase(workouts), SaveUnfinishedWorkoutUseCase(workouts, readiness, assess),
            checkInStore = store, readinessRepository = readiness
        )
    }

    @Test fun simplifiedBeginner_selfReportRed_noDeloadInsight() = runTest(main.dispatcher) {
        val state = vm(ExperienceLevel.SOME).state.value
        assertTrue(state.assessment!!.isDeload)
        assertTrue(state.assessment!!.redFromSelfReportOnly)
        assertFalse(state.insights.contains(Insight.DeloadDue))
    }

    @Test fun consistentUser_sameAssessment_stillGetsDeloadInsight() = runTest(main.dispatcher) {
        val state = vm(ExperienceLevel.CONSISTENT).state.value
        assertTrue(state.assessment!!.isDeload)
        assertEquals(true, state.insights.contains(Insight.DeloadDue))
    }
}

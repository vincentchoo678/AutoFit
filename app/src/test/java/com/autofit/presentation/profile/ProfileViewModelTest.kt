package com.autofit.presentation.profile

import com.autofit.domain.model.AGE_RANGE_MESSAGE
import com.autofit.domain.model.DailyActivity
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.Gender
import com.autofit.domain.model.TrainingGoal
import com.autofit.domain.model.TrainingLocation
import com.autofit.domain.model.UserProfile
import com.autofit.testing.FakeProfile
import com.autofit.testing.MainDispatcherRule
import com.autofit.testing.StatefulRoutines
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileViewModelTest {

    @get:Rule val main = MainDispatcherRule()

    private fun vm(repo: FakeProfile) = ProfileViewModel(repo, StatefulRoutines())

    private val ProfileViewModel.s get() = uiState.value

    @Test fun firstLaunch_save_isBlockedWithoutAnAge_andShowsTheMessage() = runTest(main.dispatcher) {
        val repo = FakeProfile(null)
        val vm = vm(repo)
        vm.selectDailyActivity(DailyActivity.ON_FEET)
        vm.save()
        assertEquals(AGE_RANGE_MESSAGE, vm.s.ageError)
        assertNull(repo.observeProfile().first())
        assertNull(vm.s.saveResult)
    }

    @Test fun firstLaunch_save_isBlockedWithoutDailyActivity() = runTest(main.dispatcher) {
        val repo = FakeProfile(null)
        val vm = vm(repo)
        vm.onAgeChange("25")
        vm.save()
        assertTrue(vm.s.activityError)
        assertNull(repo.observeProfile().first())
        vm.selectDailyActivity(DailyActivity.SEDENTARY)
        assertFalse(vm.s.activityError)
    }

    @Test fun age15_showsTheMessageWhileTyping_andBlocksSave() = runTest(main.dispatcher) {
        val repo = FakeProfile(null)
        val vm = vm(repo)
        vm.onAgeChange("15")
        assertEquals("AutoFit is designed for ages 16 to 90.", vm.s.ageError)
        vm.selectDailyActivity(DailyActivity.PHYSICAL)
        vm.save()
        assertNull(repo.observeProfile().first())
    }

    @Test fun anEmptyAgeField_isQuietUntilSave_andNonDigitsAreDropped() = runTest(main.dispatcher) {
        val vm = vm(FakeProfile(null))
        assertNull(vm.s.ageError)
        vm.onAgeChange("2a5")
        assertEquals("25", vm.s.ageText)
        assertNull(vm.s.ageError)
        vm.onAgeChange("")
        assertNull(vm.s.ageError)
    }

    @Test fun save_withValidAnswers_storesThem_andGenderDefaultsToPreferNotToSay() = runTest(main.dispatcher) {
        val repo = FakeProfile(null)
        val vm = vm(repo)
        vm.selectExperience(ExperienceLevel.NEW)
        vm.onAgeChange("16")
        vm.selectDailyActivity(DailyActivity.PHYSICAL)
        vm.save()
        val saved = repo.observeProfile().first()!!
        assertEquals(ExperienceLevel.NEW, saved.experienceLevel)
        assertEquals(16, saved.age)
        assertEquals(DailyActivity.PHYSICAL, saved.dailyActivity)
        assertEquals(Gender.PREFER_NOT_TO_SAY, saved.gender)
        assertNotNull(vm.s.saveResult)
    }

    @Test fun save_keepsAnExplicitGender() = runTest(main.dispatcher) {
        val repo = FakeProfile(null)
        val vm = vm(repo)
        vm.onAgeChange("90")
        vm.selectGender(Gender.FEMALE)
        vm.selectDailyActivity(DailyActivity.ON_FEET)
        vm.save()
        assertEquals(Gender.FEMALE, repo.observeProfile().first()!!.gender)
        assertEquals(90, repo.observeProfile().first()!!.age)
    }

    @Test fun editing_prefillsTheStoredAnswers() = runTest(main.dispatcher) {
        val existing = UserProfile(
            ExperienceLevel.RETURNING, TrainingGoal.STRENGTH, 3, TrainingLocation.GYM, emptySet(),
            age = 41, gender = Gender.MALE, dailyActivity = DailyActivity.ON_FEET
        )
        val vm = vm(FakeProfile(existing))
        assertEquals("41", vm.s.ageText)
        assertEquals(Gender.MALE, vm.s.gender)
        assertEquals(DailyActivity.ON_FEET, vm.s.dailyActivity)
        assertEquals(ExperienceLevel.RETURNING, vm.s.experienceLevel)
    }

    @Test fun anExistingUserWithoutAgeOrActivity_mustAnswerBeforeSavingAnEdit() = runTest(main.dispatcher) {
        val old = UserProfile(ExperienceLevel.SOME, TrainingGoal.STRENGTH, 3, TrainingLocation.GYM, emptySet())
        val repo = FakeProfile(old)
        val vm = vm(repo)
        vm.save()
        assertEquals(old, repo.observeProfile().first()) // unchanged: blocked
        assertNotNull(vm.s.ageError)
    }
}

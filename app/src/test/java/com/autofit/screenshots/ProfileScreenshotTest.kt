package com.autofit.screenshots

import com.autofit.domain.auth.AuthUser
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.TrainingGoal
import com.autofit.domain.model.TrainingLocation
import com.autofit.domain.model.UserProfile
import com.autofit.presentation.auth.AccountContent
import com.autofit.presentation.auth.AccountUiState
import com.autofit.presentation.profile.HowAiContent
import com.autofit.presentation.profile.ProfileHubContent
import com.autofit.presentation.profile.ProfileHubUiState
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = ScreenshotTest.PHONE)
class ProfileScreenshotTest(night: Boolean) : ScreenshotTest(night) {

    @Test fun howAi() = snap("profile_how_ai") { HowAiContent() }

    // profile-today-polish: the reorganised hub and the new Account screen (fake state, debug test user).
    private val user = AuthUser("uid", "Test user", "test.user@autofit.debug")

    @Test fun hub() = snap("profile_hub") {
        ProfileHubContent(
            ProfileHubUiState(UserProfile(ExperienceLevel.CONSISTENT, TrainingGoal.STRENGTH, 3, TrainingLocation.GYM, emptySet()), "Connected"),
            "1.0.0", {}, {}, {}, {}, user = user
        )
    }

    @Test fun account() = snap("profile_account") { AccountContent(AccountUiState(user = user), onSignOut = {}, onDelete = {}) }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "night={0}")
        fun params() = themes()
    }
}

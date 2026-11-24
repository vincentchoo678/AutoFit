package com.autofit.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Dp
import com.autofit.domain.auth.AuthUser
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.TrainingGoal
import com.autofit.domain.model.TrainingLocation
import com.autofit.domain.model.UserProfile
import com.autofit.presentation.auth.AccountContent
import com.autofit.presentation.auth.AccountUiState
import com.autofit.presentation.common.TestTags
import com.autofit.presentation.profile.ProfileHubContent
import com.autofit.presentation.profile.ProfileHubUiState
import com.autofit.presentation.theme.AutoFitTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** profile-today-polish spec §4: the hub's order, no Delete account on it, and the header opening the Account screen. */
class ProfileHubLayoutTest {

    @get:Rule val compose = createComposeRule()

    private val user = AuthUser("uid", "Test user", "test.user@autofit.debug")
    private val profile = UserProfile(ExperienceLevel.CONSISTENT, TrainingGoal.STRENGTH, 3, TrainingLocation.GYM, emptySet())
    private var editOpened = 0

    private fun launch() {
        compose.setContent {
            AutoFitTheme {
                var onAccount by remember { mutableStateOf(false) }
                if (!onAccount) {
                    ProfileHubContent(
                        ProfileHubUiState(profile, "Connected"), "1.0.0",
                        onEditProfile = { editOpened++ }, onOpenHealthConnect = {}, onOpenMeasurements = {}, onOpenHowAi = {},
                        user = user, onOpenAccount = { onAccount = true }
                    )
                } else {
                    AccountContent(AccountUiState(user = user), onSignOut = {}, onDelete = {})
                }
            }
        }
    }

    private fun top(text: String): Dp = compose.onNodeWithText(text, useUnmergedTree = true).getBoundsInRoot().top

    @Test fun header_showsNameAndEmail_atTheTop() {
        launch()
        compose.onNodeWithText("Test user").assertIsDisplayed()
        compose.onNodeWithTag(TestTags.ACCOUNT_EMAIL, useUnmergedTree = true).assertTextEquals("test.user@autofit.debug")
        assertTrue("header above TRAINING", top("Test user") < top("TRAINING"))
    }

    @Test fun sections_inOrder_signOutBelowApp_noDeleteOnTheHub() {
        launch()
        val training = top("TRAINING")
        val data = top("DATA")
        val app = top("APP")
        assertTrue("TRAINING < DATA < APP", training < data && data < app)
        assertTrue("Sign out below the last APP row", top("How AutoFit uses AI") < top("Sign out"))
        assertTrue("Delete account is not on the hub", compose.onAllNodesWithTextCount("Delete account") == 0)
        compose.onNodeWithText("Consistent · 3 days · Full gym", useUnmergedTree = true).assertExists()
    }

    @Test fun trainingProfileRow_opensEditProfile() {
        launch()
        compose.onNodeWithTag(TestTags.PROFILE_EDIT).performClick()
        assertTrue(editOpened == 1)
    }

    @Test fun tappingTheHeader_opensAccount_withDeleteAccount() {
        launch()
        compose.onNodeWithTag(TestTags.PROFILE_HEADER).performClick()
        compose.onNodeWithTag(TestTags.ACCOUNT_DELETE).assertExists()
        compose.onNodeWithText("Signed in with Google").assertExists()
    }

    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onAllNodesWithTextCount(text: String): Int =
        onAllNodes(androidx.compose.ui.test.hasText(text), useUnmergedTree = true).fetchSemanticsNodes().size
}

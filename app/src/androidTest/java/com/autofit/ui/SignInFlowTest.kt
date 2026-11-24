package com.autofit.ui

import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.autofit.data.auth.DebugSwitchingAuthRepository
import com.autofit.data.auth.InMemoryFakeAuthSwitch
import com.autofit.domain.auth.AuthError
import com.autofit.domain.auth.AuthRepository
import com.autofit.domain.auth.AuthResult
import com.autofit.domain.auth.AuthState
import com.autofit.domain.auth.AuthUser
import com.autofit.presentation.auth.AuthGateHost
import com.autofit.presentation.auth.PASSWORD_RULE_TEXT
import com.autofit.presentation.common.TestTags
import com.autofit.presentation.theme.AutoFitTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * google-signin spec §4 + addendum A2/A4: the sign-in gate on a device, with no Google or Firebase call. The "real"
 * repository is a signed-out stand-in that records calls; the debug switch provides the fake test user.
 */
class SignInFlowTest {

    @get:Rule val compose = createComposeRule()

    /** Stands in for Firebase: always signed out, and any network call is recorded (and must not happen here). */
    private class SignedOutRepository : AuthRepository {
        val calls = mutableListOf<String>()
        private val state = MutableStateFlow<AuthState>(AuthState.SignedOut)
        override fun observe(): Flow<AuthState> = state
        override fun currentUser(): AuthUser? = null
        override suspend fun idToken(forceRefresh: Boolean) = fail<String>("idToken")
        override suspend fun signInWithGoogle(googleIdToken: String) = fail<AuthUser>("google")
        override suspend fun signInWithEmail(email: String, password: String) = fail<AuthUser>("signIn")
        override suspend fun createAccount(email: String, password: String) = fail<AuthUser>("create")
        override suspend fun sendPasswordReset(email: String) = fail<Unit>("reset")
        override suspend fun sendEmailVerification() = fail<Unit>("sendVerification")
        override suspend fun reloadUser() = fail<AuthUser>("reload")
        override suspend fun reauthenticateWithPassword(password: String) = fail<Unit>("reauth")
        override suspend fun reauthenticateWithGoogle(googleIdToken: String) = fail<Unit>("reauth")
        override suspend fun signOut() { calls += "signOut" }
        override suspend fun deleteAccount() = fail<Unit>("delete")
        private fun <T> fail(call: String): AuthResult<T> {
            calls += call
            return AuthResult.Failure(AuthError.UNKNOWN)
        }
    }

    private val real = SignedOutRepository()
    private var googleLaunches = 0

    private fun launch(switch: InMemoryFakeAuthSwitch) {
        val repo = DebugSwitchingAuthRepository(real, switch)
        compose.setContent {
            AutoFitTheme {
                AuthGateHost(
                    authRepository = repo,
                    googleIdToken = { googleLaunches++; AuthResult.Failure(AuthError.CANCELLED) },
                    fakeSignIn = { switch.setEmailVerified(true); switch.setEnabled(true) }
                ) {
                    Text(APP_TEXT)
                }
            }
        }
    }

    @Test fun signedOut_showsSignInWithGoogleButtonAndEmailFields() {
        launch(InMemoryFakeAuthSwitch(enabled = false))
        compose.onNodeWithText("Sign in to save your account and use AI features").assertIsDisplayed()
        compose.onNodeWithTag(TestTags.SIGNIN_GOOGLE).assertIsDisplayed()
        compose.onNodeWithTag(TestTags.SIGNIN_EMAIL).assertIsDisplayed()
        compose.onNodeWithTag(TestTags.SIGNIN_PASSWORD).assertIsDisplayed()
        compose.onNodeWithTag(TestTags.SIGNIN_CREATE).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag(TestTags.SIGNIN_PRIVACY).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(APP_TEXT).assertDoesNotExist()
        // A cancelled Google picker stays on the screen with no message.
        compose.onNodeWithTag(TestTags.SIGNIN_GOOGLE).performClick()
        compose.waitForIdle()
        assertTrue(googleLaunches == 1)
        compose.onNodeWithTag(TestTags.AUTH_ERROR).assertDoesNotExist()
        compose.onNodeWithTag(TestTags.SIGNIN_GOOGLE).assertIsDisplayed()
    }

    @Test fun createAccount_showsThePasswordRule_andAWeakPasswordNeverReachesFirebase() {
        launch(InMemoryFakeAuthSwitch(enabled = false))
        compose.onNodeWithTag(TestTags.SIGNIN_CREATE).performScrollTo().performClick()
        compose.onNodeWithTag(TestTags.CREATE_PASSWORD_RULE).assertIsDisplayed().assertTextContains(PASSWORD_RULE_TEXT)
        compose.onNodeWithTag(TestTags.CREATE_EMAIL).performTextInput("sam@example.com")
        compose.onNodeWithTag(TestTags.CREATE_PASSWORD).performTextInput("abcdefgh")
        compose.onNodeWithTag(TestTags.CREATE_SUBMIT).performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(TestTags.CREATE_PASSWORD_RULE).assertIsDisplayed()
        assertTrue("no network call for a weak password: ${real.calls}", real.calls.isEmpty())
    }

    @Test fun fakeSignedIn_opensTheApp() {
        launch(InMemoryFakeAuthSwitch(enabled = true))
        compose.onNodeWithText(APP_TEXT).assertIsDisplayed()
        compose.onNodeWithTag(TestTags.SIGNIN_GOOGLE).assertDoesNotExist()
    }

    @Test fun debugButton_signsInAsTheTestUser() {
        launch(InMemoryFakeAuthSwitch(enabled = false))
        compose.onNodeWithTag(TestTags.SIGNIN_DEBUG_FAKE_USER).performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText(APP_TEXT).assertIsDisplayed()
    }

    @Test fun unverifiedEmail_staysOnVerify_untilVerified_andSignOutLeaves() {
        val switch = InMemoryFakeAuthSwitch(enabled = true, emailVerified = false)
        launch(switch)
        compose.onNodeWithText("Verify your email").assertIsDisplayed()
        compose.onNodeWithTag(TestTags.VERIFY_EMAIL_ADDRESS).assertTextContains(DebugSwitchingAuthRepository.FAKE_EMAIL)
        compose.onNodeWithTag(TestTags.VERIFY_RESEND).assertIsNotEnabled() // 60 s cooldown
        compose.onNodeWithText(APP_TEXT).assertDoesNotExist()

        // "I've verified" while still unverified: stays here and says so.
        compose.onNodeWithTag(TestTags.VERIFY_CHECK).performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(TestTags.VERIFY_MESSAGE).assertIsDisplayed()
        compose.onNodeWithText(APP_TEXT).assertDoesNotExist()

        // Verified (the debug switch stands in for clicking the link): the gate opens the app as soon as the state says so.
        // (The reload behind "I've verified" is Firebase's; the view model side is in VerifyEmailViewModelTest.)
        switch.setEmailVerified(true)
        compose.waitForIdle()
        compose.onNodeWithText(APP_TEXT).assertIsDisplayed()

        // Back to unverified, then Sign out: lands on Sign in.
        switch.setEmailVerified(false)
        compose.waitForIdle()
        compose.onNodeWithTag(TestTags.VERIFY_SIGN_OUT).performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(TestTags.SIGNIN_GOOGLE).assertIsDisplayed()
    }

    private companion object {
        const val APP_TEXT = "APP SHELL"
    }
}

package com.autofit.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.autofit.data.auth.DebugSwitchingAuthRepository
import com.autofit.data.auth.InMemoryFakeAuthSwitch
import com.autofit.domain.auth.AuthError
import com.autofit.domain.auth.AuthRepository
import com.autofit.domain.auth.AuthResult
import com.autofit.domain.auth.AuthState
import com.autofit.domain.auth.AuthUser
import com.autofit.domain.auth.LocalDataEraser
import com.autofit.presentation.auth.AccountScreen
import com.autofit.presentation.auth.AccountViewModel
import com.autofit.presentation.common.TestTags
import com.autofit.presentation.theme.AutoFitTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test

/** Profile > Account screen on a device (google-signin spec §2; profile-today-polish §2.2 moved it to its own screen): Delete account dialog, erase unchecked by default, with the debug fake user. */
class AccountSectionTest {

    @get:Rule val compose = createComposeRule()

    /** Signed out, no network: the fake user covers everything this test does. */
    private object NoAccount : AuthRepository {
        override fun observe(): Flow<AuthState> = flowOf(AuthState.SignedOut)
        override fun currentUser(): AuthUser? = null
        private fun <T> no(): AuthResult<T> = AuthResult.Failure(AuthError.UNKNOWN)
        override suspend fun idToken(forceRefresh: Boolean) = no<String>()
        override suspend fun signInWithGoogle(googleIdToken: String) = no<AuthUser>()
        override suspend fun signInWithEmail(email: String, password: String) = no<AuthUser>()
        override suspend fun createAccount(email: String, password: String) = no<AuthUser>()
        override suspend fun sendPasswordReset(email: String) = no<Unit>()
        override suspend fun sendEmailVerification() = no<Unit>()
        override suspend fun reloadUser() = no<AuthUser>()
        override suspend fun reauthenticateWithPassword(password: String) = no<Unit>()
        override suspend fun reauthenticateWithGoogle(googleIdToken: String) = no<Unit>()
        override suspend fun signOut() {}
        override suspend fun deleteAccount() = no<Unit>()
    }

    private var erased = 0
    private val switch = InMemoryFakeAuthSwitch(enabled = true)

    private fun launch() {
        val vm = AccountViewModel(DebugSwitchingAuthRepository(NoAccount, switch), LocalDataEraser { erased++ })
        compose.setContent {
            AutoFitTheme { AccountScreen(vm, googleIdToken = { AuthResult.Failure(AuthError.CANCELLED) }, onBack = {}) }
        }
    }

    @Test fun deleteDialog_eraseUncheckedByDefault_deleteKeepsLocalData() {
        launch()
        compose.onNodeWithTag(TestTags.ACCOUNT_EMAIL).assertTextContains(DebugSwitchingAuthRepository.FAKE_EMAIL)
        compose.onNodeWithTag(TestTags.ACCOUNT_DELETE).performClick()
        compose.onNodeWithText("Delete account?").assertIsDisplayed()
        compose.onNodeWithTag(TestTags.ACCOUNT_DELETE_ERASE).assertIsOff()
        compose.onNodeWithTag(TestTags.ACCOUNT_DELETE_CONFIRM).performClick()
        compose.waitForIdle()
        assertFalse("the fake account is deleted", switch.enabled.value)
        assertEquals("local data stays when erase is not ticked", 0, erased)
    }

    @Test fun deleteDialog_eraseTicked_erasesAfterDelete() {
        launch()
        compose.onNodeWithTag(TestTags.ACCOUNT_DELETE).performClick()
        compose.onNodeWithTag(TestTags.ACCOUNT_DELETE_ERASE).performClick().assertIsOn()
        compose.onNodeWithTag(TestTags.ACCOUNT_DELETE_CONFIRM).performClick()
        compose.waitForIdle()
        assertFalse(switch.enabled.value)
        assertEquals(1, erased)
    }

    @Test fun signOut_asksFirst() {
        launch()
        compose.onNodeWithTag(TestTags.ACCOUNT_SIGN_OUT).performClick()
        compose.onNodeWithText("Your workouts stay on this phone. AI features and circles need you to sign in again.").assertIsDisplayed()
        compose.onNodeWithTag(TestTags.ACCOUNT_SIGN_OUT_CONFIRM).performClick()
        compose.waitForIdle()
        assertFalse(switch.enabled.value)
        assertEquals(0, erased)
    }
}

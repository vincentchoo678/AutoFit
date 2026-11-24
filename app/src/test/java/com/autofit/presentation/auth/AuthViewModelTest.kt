package com.autofit.presentation.auth

import com.autofit.domain.auth.AuthError
import com.autofit.domain.auth.AuthResult
import com.autofit.domain.auth.AuthState
import com.autofit.testing.FakeAuthRepository
import com.autofit.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AuthViewModelTest {

    @get:Rule val main = MainDispatcherRule()

    private val repo = FakeAuthRepository()
    private var fakeSignIns = 0
    private val vm = AuthViewModel(repo, fakeSignIn = { fakeSignIns++ })
    private val s get() = vm.state.value

    private fun fill(email: String, password: String) {
        vm.onEmailChange(email)
        vm.onPasswordChange(password)
    }

    // ---------------------------------------------------------------- Create account

    @Test fun createAccount_weakPassword_showsTheRule_andNeverCallsFirebase() {
        vm.showCreateAccount()
        fill("sam@example.com", "abcdefgh")
        vm.createAccount()
        assertTrue(s.passwordRuleError)
        assertTrue(repo.calls.isEmpty())
    }

    @Test fun createAccount_ok_sendsTheVerificationEmail() {
        vm.showCreateAccount()
        fill(" sam@example.com ", "abcdefg1")
        vm.createAccount()
        assertEquals(listOf("create:sam@example.com", "sendVerification"), repo.calls)
        assertFalse(s.passwordRuleError)
        assertNull(s.error)
        assertFalse(s.busy)
    }

    @Test fun createAccount_ok_evenIfTheFirstVerificationEmailFails_showsNoError() {
        // The Verify screen has Resend, so a failed first send is not an error on Create account.
        repo.verificationResult = AuthResult.Failure(AuthError.UNKNOWN)
        vm.showCreateAccount()
        fill("sam@example.com", "abcdefg1")
        vm.createAccount()
        assertNull(s.error)
        assertTrue(repo.state.value is AuthState.SignedIn)
    }

    @Test fun passwordIsClearedAfterSuccess() {
        fill("sam@example.com", "abcdefg1")
        vm.signIn()
        assertEquals("", s.password)
        vm.showCreateAccount()
        fill("new@example.com", "abcdefg1")
        vm.createAccount()
        assertEquals("", s.password)
    }

    @Test fun google_unavailable_saysUseEmail() {
        vm.onGoogleResult(AuthResult.Failure(AuthError.GOOGLE_UNAVAILABLE))
        assertEquals("Google sign-in isn't available on this phone. Use your email instead.", s.error)
        assertFalse(s.busy)
    }

    @Test fun createAccount_firebasePolicyError_mapsToThePlainMessage() {
        repo.createResult = AuthResult.Failure(AuthError.WEAK_PASSWORD)
        vm.showCreateAccount()
        fill("sam@example.com", "abcdefg1")
        vm.createAccount()
        assertEquals("Use at least 8 characters, including a number.", s.error)
        assertTrue(s.passwordRuleError)
        assertFalse("no verification email for a failed sign-up", "sendVerification" in repo.calls)
    }

    @Test fun createAccount_emailInUse() {
        repo.createResult = AuthResult.Failure(AuthError.EMAIL_IN_USE)
        vm.showCreateAccount()
        fill("sam@example.com", "abcdefg1")
        vm.createAccount()
        assertEquals("An account with this email already exists. Sign in instead.", s.error)
    }

    @Test fun createAccount_badEmail_isCaughtLocally() {
        vm.showCreateAccount()
        fill("sam", "abcdefg1")
        vm.createAccount()
        assertEquals("Enter a valid email address.", s.error)
        assertTrue(repo.calls.isEmpty())
    }

    @Test fun switchingScreens_clearsTheError() {
        vm.showCreateAccount()
        fill("sam", "abcdefg1")
        vm.createAccount()
        vm.showSignIn()
        assertNull(s.error)
        assertFalse(s.passwordRuleError)
        assertEquals(AuthMode.SIGN_IN, s.mode)
    }

    // ---------------------------------------------------------------- Sign in

    @Test fun signIn_wrongPassword() {
        repo.emailSignInResult = AuthResult.Failure(AuthError.INVALID_CREDENTIALS)
        fill("sam@example.com", "wrong")
        vm.signIn()
        assertEquals("Email or password is wrong.", s.error)
    }

    @Test fun signIn_offline() {
        repo.emailSignInResult = AuthResult.Failure(AuthError.OFFLINE)
        fill("sam@example.com", "abcdefg1")
        vm.signIn()
        assertEquals("You're offline. Connect once to sign in.", s.error)
    }

    @Test fun signIn_ok_signsIn() {
        fill("sam@example.com", "abcdefg1")
        vm.signIn()
        assertTrue(repo.state.value is AuthState.SignedIn)
        assertNull(s.error)
    }

    @Test fun signIn_emptyPassword_isCaughtLocally() {
        fill("sam@example.com", "")
        vm.signIn()
        assertEquals("Email or password is wrong.", s.error)
        assertTrue(repo.calls.isEmpty())
    }

    // ---------------------------------------------------------------- Forgot password

    @Test fun forgotPassword_neverSaysWhetherTheEmailExists() {
        fill("nobody@example.com", "")
        vm.forgotPassword()
        assertEquals(RESET_SENT_TEXT, s.info)
        repo.resetResult = AuthResult.Failure(AuthError.INVALID_CREDENTIALS)
        vm.forgotPassword()
        assertEquals(RESET_SENT_TEXT, s.info)
        assertNull(s.error)
    }

    @Test fun forgotPassword_offline_saysOffline() {
        repo.resetResult = AuthResult.Failure(AuthError.OFFLINE)
        fill("sam@example.com", "")
        vm.forgotPassword()
        assertEquals("You're offline. Connect once to sign in.", s.error)
        assertNull(s.info)
    }

    @Test fun forgotPassword_needsAnEmail() {
        vm.forgotPassword()
        assertEquals("Enter a valid email address.", s.error)
        assertTrue(repo.calls.isEmpty())
    }

    // ---------------------------------------------------------------- Google

    @Test fun google_cancelled_showsNothing() {
        vm.onGoogleResult(AuthResult.Failure(AuthError.CANCELLED))
        assertNull(s.error)
        assertFalse(s.busy)
        assertTrue(repo.calls.isEmpty())
    }

    @Test fun google_offline() {
        vm.onGoogleResult(AuthResult.Failure(AuthError.OFFLINE))
        assertEquals("You're offline. Connect once to sign in.", s.error)
    }

    @Test fun google_token_goesToFirebase() {
        vm.onGoogleResult(AuthResult.Success("token-1"))
        assertEquals(listOf("google:token-1"), repo.calls)
        assertTrue(repo.state.value is AuthState.SignedIn)
    }

    @Test fun google_firebaseFails_genericMessage() {
        repo.googleResult = AuthResult.Failure(AuthError.UNKNOWN)
        vm.onGoogleResult(AuthResult.Success("token-1"))
        assertEquals("Sign-in didn't work. Try again.", s.error)
    }

    // ---------------------------------------------------------------- Debug fake user

    @Test fun debugButton_onlyWhenAFakeSignInIsWired() {
        assertTrue(s.showDebugFakeUser)
        vm.continueAsTestUser()
        assertEquals(1, fakeSignIns)
        val release = AuthViewModel(repo, fakeSignIn = null)
        assertFalse(release.state.value.showDebugFakeUser)
        release.continueAsTestUser() // no-op, no crash
    }
}

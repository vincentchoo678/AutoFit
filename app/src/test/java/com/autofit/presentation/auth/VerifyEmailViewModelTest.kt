package com.autofit.presentation.auth

import com.autofit.domain.auth.AuthError
import com.autofit.domain.auth.AuthGate
import com.autofit.domain.auth.AuthResult
import com.autofit.domain.auth.AuthState
import com.autofit.domain.auth.authGate
import com.autofit.testing.FakeAuthRepository
import com.autofit.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Spec addendum A2: Resend has a 60 s cooldown, "I've verified" reloads the user, Sign out leaves. */
@OptIn(ExperimentalCoroutinesApi::class)
class VerifyEmailViewModelTest {

    @get:Rule val main = MainDispatcherRule(StandardTestDispatcher())

    private val unverified = FakeAuthRepository.PASSWORD_USER.copy(emailVerified = false)
    private val repo = FakeAuthRepository(unverified)

    @Test fun showsTheAddress_andStartsTheCooldown() = runTest(main.dispatcher) {
        val vm = VerifyEmailViewModel(repo)
        runCurrent()
        assertEquals("sam@example.com", vm.state.value.email)
        assertEquals(60, vm.state.value.resendSecondsLeft)
        assertFalse(vm.state.value.canResend)
    }

    @Test fun resend_isBlockedDuringTheCooldown() = runTest(main.dispatcher) {
        val vm = VerifyEmailViewModel(repo)
        runCurrent()
        vm.resend()
        runCurrent()
        assertFalse("sendVerification" in repo.calls)
    }

    @Test fun cooldownCountsDown_thenResendWorks_andRestartsIt() = runTest(main.dispatcher) {
        val vm = VerifyEmailViewModel(repo)
        runCurrent()
        advanceTimeBy(30_000); runCurrent()
        assertEquals(30, vm.state.value.resendSecondsLeft)
        advanceTimeBy(30_000); runCurrent()
        assertEquals(0, vm.state.value.resendSecondsLeft)
        assertTrue(vm.state.value.canResend)

        vm.resend()
        runCurrent()
        assertEquals(listOf("sendVerification"), repo.calls)
        assertEquals("Sent again. Check your inbox.", vm.state.value.message)
        assertEquals(60, vm.state.value.resendSecondsLeft)
    }

    @Test fun resend_failure_showsTheMessage_andKeepsResendAvailable() = runTest(main.dispatcher) {
        repo.verificationResult = AuthResult.Failure(AuthError.TOO_MANY_ATTEMPTS)
        val vm = VerifyEmailViewModel(repo)
        advanceTimeBy(61_000); runCurrent()
        vm.resend()
        runCurrent()
        assertEquals("Too many tries. Wait a minute and try again.", vm.state.value.message)
        assertTrue(vm.state.value.canResend)
    }

    @Test fun iveVerified_stillUnverified_saysSo() = runTest(main.dispatcher) {
        val vm = VerifyEmailViewModel(repo)
        vm.checkVerified()
        runCurrent()
        assertEquals(listOf("reload"), repo.calls)
        assertEquals(NOT_VERIFIED_YET_TEXT, vm.state.value.message)
        assertEquals(AuthGate.VERIFY_EMAIL, authGate(repo.state.value))
    }

    @Test fun iveVerified_verified_opensTheApp() = runTest(main.dispatcher) {
        repo.reloadResult = AuthResult.Success(unverified.copy(emailVerified = true))
        val vm = VerifyEmailViewModel(repo)
        vm.checkVerified()
        runCurrent()
        assertEquals(AuthGate.OPEN, authGate(repo.state.value))
    }

    @Test fun iveVerified_offline() = runTest(main.dispatcher) {
        repo.reloadResult = AuthResult.Failure(AuthError.OFFLINE)
        val vm = VerifyEmailViewModel(repo)
        vm.checkVerified()
        runCurrent()
        assertEquals("You're offline. Try again when you're connected.", vm.state.value.message)
    }

    @Test fun signOut_returnsToSignIn() = runTest(main.dispatcher) {
        val vm = VerifyEmailViewModel(repo)
        vm.signOut()
        runCurrent()
        assertEquals(AuthState.SignedOut, repo.state.value)
    }
}

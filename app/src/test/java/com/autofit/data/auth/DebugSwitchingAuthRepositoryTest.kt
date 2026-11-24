package com.autofit.data.auth

import com.autofit.domain.auth.AuthError
import com.autofit.domain.auth.AuthGate
import com.autofit.domain.auth.AuthResult
import com.autofit.domain.auth.AuthState
import com.autofit.domain.auth.authGate
import com.autofit.testing.FakeAuthRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Debug-only fake user (addendum A4): while it is on, nothing may reach the real (Firebase) account. */
class DebugSwitchingAuthRepositoryTest {

    private val real = FakeAuthRepository(FakeAuthRepository.GOOGLE_USER)

    @Test fun fakeOn_deleteSignOutAndReauth_neverReachTheRealAccount() = runTest {
        val switch = InMemoryFakeAuthSwitch(enabled = true)
        val repo = DebugSwitchingAuthRepository(real, switch)
        repo.reauthenticateWithPassword("x")
        repo.reauthenticateWithGoogle("t")
        repo.sendEmailVerification()
        repo.reloadUser()
        assertEquals(AuthResult.Success(Unit), repo.deleteAccount())
        assertTrue("real calls: ${real.calls}", real.calls.isEmpty())
        assertFalse("deleting the fake user turns the switch off", switch.enabled.value)

        switch.setEnabled(true)
        repo.signOut()
        assertTrue(real.calls.isEmpty())
        assertFalse(switch.enabled.value)
        assertTrue("the real account is untouched", real.state.value is AuthState.SignedIn)
    }

    @Test fun fakeUser_hasNoToken_soAiCallsFailClosed() = runTest {
        val repo = DebugSwitchingAuthRepository(real, InMemoryFakeAuthSwitch(enabled = true))
        assertEquals(AuthResult.Failure(AuthError.UNKNOWN), repo.idToken(forceRefresh = false))
    }

    @Test fun observe_followsTheVerifiedSwitch() = runTest {
        val switch = InMemoryFakeAuthSwitch(enabled = true, emailVerified = true)
        val repo = DebugSwitchingAuthRepository(real, switch)
        assertEquals(AuthGate.OPEN, authGate(repo.observe().first()))
        switch.setEmailVerified(false)
        assertEquals(AuthGate.VERIFY_EMAIL, authGate(repo.observe().first()))
        assertEquals(DebugSwitchingAuthRepository.FAKE_EMAIL, repo.currentUser()?.email)
    }

    @Test fun fakeOff_everythingGoesToTheRealRepository() = runTest {
        val repo = DebugSwitchingAuthRepository(real, InMemoryFakeAuthSwitch(enabled = false))
        assertEquals(FakeAuthRepository.GOOGLE_USER, repo.currentUser())
        repo.deleteAccount()
        repo.signOut()
        assertEquals(listOf("delete", "signOut"), real.calls)
        assertEquals(AuthState.SignedOut, repo.observe().first())
    }
}

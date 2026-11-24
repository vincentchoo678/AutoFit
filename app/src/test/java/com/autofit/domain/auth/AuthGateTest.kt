package com.autofit.domain.auth

import org.junit.Assert.assertEquals
import org.junit.Test

class AuthGateTest {

    private val google = AuthUser("g1", "Alex", "alex@gmail.com", emailVerified = true, isPasswordAccount = false)
    private val verifiedPassword = AuthUser("p1", null, "sam@example.com", emailVerified = true, isPasswordAccount = true)
    private val unverifiedPassword = verifiedPassword.copy(emailVerified = false)

    @Test fun signedOut_goesToSignIn() {
        assertEquals(AuthGate.SIGN_IN, authGate(AuthState.SignedOut))
        assertEquals(StartDestination.SIGN_IN, decideStart(AuthState.SignedOut, hasProfile = true))
        assertEquals(StartDestination.SIGN_IN, decideStart(AuthState.SignedOut, hasProfile = false))
    }

    @Test fun signedIn_withProfile_goesToToday() {
        assertEquals(AuthGate.OPEN, authGate(AuthState.SignedIn(google)))
        assertEquals(StartDestination.TODAY, decideStart(AuthState.SignedIn(google), hasProfile = true))
    }

    @Test fun firstRun_stillReachesProfileSetupAfterSignIn() {
        assertEquals(StartDestination.PROFILE, decideStart(AuthState.SignedIn(google), hasProfile = false))
        assertEquals(StartDestination.PROFILE, decideStart(AuthState.SignedIn(verifiedPassword), hasProfile = false))
    }

    @Test fun unverifiedPasswordAccount_goesToVerifyEmail_beforeProfileOrToday() {
        assertEquals(AuthGate.VERIFY_EMAIL, authGate(AuthState.SignedIn(unverifiedPassword)))
        assertEquals(StartDestination.VERIFY_EMAIL, decideStart(AuthState.SignedIn(unverifiedPassword), hasProfile = true))
        assertEquals(StartDestination.VERIFY_EMAIL, decideStart(AuthState.SignedIn(unverifiedPassword), hasProfile = false))
    }

    @Test fun verifiedPasswordAccount_opens() {
        assertEquals(AuthGate.OPEN, authGate(AuthState.SignedIn(verifiedPassword)))
        assertEquals(StartDestination.TODAY, decideStart(AuthState.SignedIn(verifiedPassword), hasProfile = true))
    }

    @Test fun googleAccount_skipsVerification_evenIfFlagIsFalse() {
        val oddGoogle = google.copy(emailVerified = false)
        assertEquals(AuthGate.OPEN, authGate(AuthState.SignedIn(oddGoogle)))
    }
}

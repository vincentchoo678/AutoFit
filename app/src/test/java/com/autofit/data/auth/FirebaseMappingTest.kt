package com.autofit.data.auth

import com.autofit.domain.auth.AuthError
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The Firebase exception TYPE mapping and the provider rule (the parts of FirebaseAuthRepository that need no network).
 * Robolectric only because Firebase's exception constructors call android.text.TextUtils.
 */
@RunWith(RobolectricTestRunner::class)
class FirebaseMappingTest {

    @Test fun exceptionTypes() {
        assertEquals(AuthError.OFFLINE, FirebaseNetworkException("x").toAuthError())
        assertEquals(AuthError.TOO_MANY_ATTEMPTS, FirebaseTooManyRequestsException("x").toAuthError())
        assertEquals(AuthError.RECENT_LOGIN_REQUIRED, FirebaseAuthRecentLoginRequiredException("ERROR_REQUIRES_RECENT_LOGIN", "x").toAuthError())
        assertEquals(AuthError.EMAIL_IN_USE, FirebaseAuthUserCollisionException("ERROR_EMAIL_ALREADY_IN_USE", "x").toAuthError())
        assertEquals(AuthError.INVALID_CREDENTIALS, FirebaseAuthInvalidUserException("ERROR_USER_NOT_FOUND", "x").toAuthError())
        assertEquals(AuthError.INVALID_CREDENTIALS, FirebaseAuthInvalidCredentialsException("ERROR_INVALID_CREDENTIAL", "x").toAuthError())
        assertEquals(AuthError.INVALID_EMAIL, FirebaseAuthInvalidCredentialsException("ERROR_INVALID_EMAIL", "x").toAuthError())
        assertEquals(AuthError.UNKNOWN, IllegalStateException("Firebase task cancelled").toAuthError())
    }

    @Test fun weakPassword_isNotMistakenForWrongCredentials() {
        // FirebaseAuthWeakPasswordException is a subclass of FirebaseAuthInvalidCredentialsException: order matters.
        assertEquals(AuthError.WEAK_PASSWORD, FirebaseAuthWeakPasswordException("ERROR_WEAK_PASSWORD", "x", "too short").toAuthError())
    }

    @Test fun passwordPolicyInTheMessage_ofAGenericAuthException() {
        assertEquals(AuthError.WEAK_PASSWORD, FirebaseAuthException("ERROR_INTERNAL_ERROR", "PASSWORD_DOES_NOT_MEET_REQUIREMENTS").toAuthError())
    }

    @Test fun userMismatch_isWrongAccount_whateverItsType() {
        assertEquals(AuthError.WRONG_ACCOUNT, FirebaseAuthInvalidUserException("ERROR_USER_MISMATCH", "x").toAuthError())
        assertEquals(AuthError.WRONG_ACCOUNT, FirebaseAuthInvalidCredentialsException("ERROR_USER_MISMATCH", "x").toAuthError())
    }

    @Test fun passwordAccount_rule() {
        assertTrue(isPasswordAccount(listOf("firebase", PASSWORD_PROVIDER)))
        assertFalse(isPasswordAccount(listOf("firebase", GOOGLE_PROVIDER)))
        assertFalse("linked to Google: Google verified the email", isPasswordAccount(listOf(PASSWORD_PROVIDER, GOOGLE_PROVIDER)))
        assertFalse(isPasswordAccount(emptyList()))
    }

    @Test fun providerIds_matchFirebase() {
        assertEquals(com.google.firebase.auth.EmailAuthProvider.PROVIDER_ID, PASSWORD_PROVIDER)
        assertEquals(com.google.firebase.auth.GoogleAuthProvider.PROVIDER_ID, GOOGLE_PROVIDER)
    }
}

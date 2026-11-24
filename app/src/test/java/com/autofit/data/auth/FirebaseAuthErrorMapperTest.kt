package com.autofit.data.auth

import com.autofit.domain.auth.AuthError
import org.junit.Assert.assertEquals
import org.junit.Test

class FirebaseAuthErrorMapperTest {

    private fun check(expected: AuthError, vararg codes: String?) =
        codes.forEach { assertEquals("code $it", expected, mapFirebaseAuthErrorCode(it)) }

    @Test fun passwordPolicy() =
        check(AuthError.WEAK_PASSWORD, "ERROR_WEAK_PASSWORD", "ERROR_PASSWORD_DOES_NOT_MEET_REQUIREMENTS", "PASSWORD_DOES_NOT_MEET_REQUIREMENTS")

    @Test fun emailInUse() = check(AuthError.EMAIL_IN_USE, "ERROR_EMAIL_ALREADY_IN_USE", "ERROR_CREDENTIAL_ALREADY_IN_USE")

    @Test fun wrongEmailOrPassword() = check(
        AuthError.INVALID_CREDENTIALS,
        "ERROR_INVALID_CREDENTIAL", "INVALID_LOGIN_CREDENTIALS", "ERROR_INVALID_LOGIN_CREDENTIALS", "ERROR_WRONG_PASSWORD", "ERROR_USER_NOT_FOUND"
    )

    @Test fun badEmail() = check(AuthError.INVALID_EMAIL, "ERROR_INVALID_EMAIL")
    @Test fun tooMany() = check(AuthError.TOO_MANY_ATTEMPTS, "ERROR_TOO_MANY_REQUESTS")
    @Test fun recentLogin() = check(AuthError.RECENT_LOGIN_REQUIRED, "ERROR_REQUIRES_RECENT_LOGIN")
    @Test fun network() = check(AuthError.OFFLINE, "ERROR_NETWORK_REQUEST_FAILED")
    @Test fun passwordPolicyNamedOnlyInTheMessage() {
        assertEquals(AuthError.WEAK_PASSWORD, mapFirebaseAuthErrorCode("ERROR_INTERNAL_ERROR", "PASSWORD_DOES_NOT_MEET_REQUIREMENTS : Missing password requirements: [Password must contain a numeric character]"))
        assertEquals(AuthError.WEAK_PASSWORD, mapFirebaseAuthErrorCode(null, "An internal error has occurred. [ PASSWORD_DOES_NOT_MEET_REQUIREMENTS ]"))
        // A known code wins over the message.
        assertEquals(AuthError.OFFLINE, mapFirebaseAuthErrorCode("ERROR_NETWORK_REQUEST_FAILED", "PASSWORD_DOES_NOT_MEET_REQUIREMENTS"))
        assertEquals(AuthError.UNKNOWN, mapFirebaseAuthErrorCode("ERROR_INTERNAL_ERROR", "something else"))
    }

    @Test fun unknown() = check(AuthError.UNKNOWN, "ERROR_INTERNAL_ERROR", "ERROR_USER_DISABLED", "", null, "something new")
}

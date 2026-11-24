package com.autofit.presentation.auth

import com.autofit.domain.auth.AuthError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** Exact wording from google-signin spec §2 and addendum A1. */
class AuthErrorTextTest {

    @Test fun table() {
        assertEquals("Use at least 8 characters, including a number.", authErrorText(AuthError.WEAK_PASSWORD))
        assertEquals("An account with this email already exists. Sign in instead.", authErrorText(AuthError.EMAIL_IN_USE))
        assertEquals("Email or password is wrong.", authErrorText(AuthError.INVALID_CREDENTIALS))
        assertEquals("Enter a valid email address.", authErrorText(AuthError.INVALID_EMAIL))
        assertEquals("Too many tries. Wait a minute and try again.", authErrorText(AuthError.TOO_MANY_ATTEMPTS))
        assertEquals("You're offline. Connect once to sign in.", authErrorText(AuthError.OFFLINE))
        assertEquals("Sign-in didn't work. Try again.", authErrorText(AuthError.UNKNOWN))
    }

    @Test fun cancelled_showsNothing() = assertNull(authErrorText(AuthError.CANCELLED))

    @Test fun recentLogin_isHandledByTheReauthStep_notText() = assertNull(authErrorText(AuthError.RECENT_LOGIN_REQUIRED))

    @Test fun everyOtherErrorHasText() {
        AuthError.entries.filter { it != AuthError.CANCELLED && it != AuthError.RECENT_LOGIN_REQUIRED }
            .forEach { assertNotNull(it.name, authErrorText(it)) }
    }

    @Test fun passwordRuleMatchesThePolicyMessage() {
        assertEquals("At least 8 characters, including a number.", PASSWORD_RULE_TEXT)
    }
}

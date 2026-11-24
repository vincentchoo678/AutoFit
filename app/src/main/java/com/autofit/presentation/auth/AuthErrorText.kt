package com.autofit.presentation.auth

import com.autofit.domain.auth.AuthError
import com.autofit.domain.common.AutoFitConstants

/** The password policy in words, built from the same constants the local check uses. */
private val POLICY_WORDS = "${AutoFitConstants.PASSWORD_MIN_LENGTH} characters" +
    if (AutoFitConstants.PASSWORD_REQUIRES_DIGIT) ", including a number." else "."

/** Shown under the password field on Create account, always (addendum A1). */
val PASSWORD_RULE_TEXT = "At least $POLICY_WORDS"

/** Sign in, Create account and Forgot password wording (google-signin spec §2 + addendum A1). Null = show nothing. */
fun authErrorText(error: AuthError): String? = when (error) {
    AuthError.CANCELLED -> null
    AuthError.RECENT_LOGIN_REQUIRED -> null // the screen asks the user to confirm who they are instead
    AuthError.OFFLINE -> "You're offline. Connect once to sign in."
    AuthError.WEAK_PASSWORD -> "Use at least $POLICY_WORDS"
    AuthError.EMAIL_IN_USE -> "An account with this email already exists. Sign in instead."
    AuthError.INVALID_CREDENTIALS -> "Email or password is wrong."
    AuthError.INVALID_EMAIL -> "Enter a valid email address."
    AuthError.TOO_MANY_ATTEMPTS -> "Too many tries. Wait a minute and try again."
    AuthError.WRONG_ACCOUNT -> WRONG_ACCOUNT_TEXT
    AuthError.GOOGLE_UNAVAILABLE -> "Google sign-in isn't available on this phone. Use your email instead."
    AuthError.UNKNOWN -> "Sign-in didn't work. Try again."
}

/**
 * Wording once signed in (Verify your email, Profile > Account), where "sign in" phrases would be wrong. Delete account's
 * own failure text is DELETE_FAILED_TEXT in AccountViewModel.
 */
fun accountErrorText(error: AuthError): String? = when (error) {
    AuthError.OFFLINE -> "You're offline. Try again when you're connected."
    AuthError.INVALID_CREDENTIALS -> "That password is wrong."
    AuthError.UNKNOWN -> "That didn't work. Try again."
    // Delete's Google re-auth: the account may have no password, so "use your email" would be wrong advice here.
    AuthError.GOOGLE_UNAVAILABLE -> "Google sign-in isn't available on this phone, so the account can't be confirmed. Try again later."
    else -> authErrorText(error)
}

const val WRONG_ACCOUNT_TEXT = "That's a different Google account. Pick the one you signed in with."

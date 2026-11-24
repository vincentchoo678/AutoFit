package com.autofit.presentation.auth

import com.autofit.domain.auth.AuthError

/** Plain wording for every [AuthError] (google-signin spec §2 + addendum A1). Null = show nothing. */
fun authErrorText(error: AuthError): String? = when (error) {
    AuthError.CANCELLED -> null
    AuthError.RECENT_LOGIN_REQUIRED -> null // the screen asks the user to confirm who they are instead
    AuthError.OFFLINE -> "You're offline. Connect once to sign in."
    AuthError.WEAK_PASSWORD -> "Use at least 8 characters, including a number."
    AuthError.EMAIL_IN_USE -> "An account with this email already exists. Sign in instead."
    AuthError.INVALID_CREDENTIALS -> "Email or password is wrong."
    AuthError.INVALID_EMAIL -> "Enter a valid email address."
    AuthError.TOO_MANY_ATTEMPTS -> "Too many tries. Wait a minute and try again."
    AuthError.UNKNOWN -> "Sign-in didn't work. Try again."
}

/** Shown under the password field on Create account, always (addendum A1). */
const val PASSWORD_RULE_TEXT = "At least 8 characters, including a number."

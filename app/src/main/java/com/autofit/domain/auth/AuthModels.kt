package com.autofit.domain.auth

/**
 * The signed-in account (google-signin spec §3). Firebase holds only this; no training data is ever uploaded.
 * [isPasswordAccount] is true for Email/Password accounts, which must verify their email (spec addendum A2).
 */
data class AuthUser(
    val uid: String,
    val displayName: String?,
    val email: String?,
    val photoUrl: String? = null,
    val emailVerified: Boolean = true,
    val isPasswordAccount: Boolean = false
) {
    /** Google accounts skip verification (Google emails are verified); only password accounts are held back. */
    val needsEmailVerification: Boolean get() = isPasswordAccount && !emailVerified
}

sealed interface AuthState {
    data object SignedOut : AuthState
    data class SignedIn(val user: AuthUser) : AuthState
}

/** Why an account call failed. Wording lives in presentation/auth/AuthErrorText.kt. */
enum class AuthError {
    CANCELLED,
    OFFLINE,
    WEAK_PASSWORD,
    EMAIL_IN_USE,
    INVALID_CREDENTIALS,
    INVALID_EMAIL,
    TOO_MANY_ATTEMPTS,
    RECENT_LOGIN_REQUIRED,
    /** Re-auth picked a different Google account than the signed-in one. */
    WRONG_ACCOUNT,
    /** No Google sign-in on this phone (no Play services provider, no account): retrying cannot help. */
    GOOGLE_UNAVAILABLE,
    UNKNOWN
}

sealed interface AuthResult<out T> {
    data class Success<T>(val value: T) : AuthResult<T>
    data class Failure(val error: AuthError) : AuthResult<Nothing>
}

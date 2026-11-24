package com.autofit.data.auth

import com.autofit.domain.auth.AuthError

/**
 * Firebase Auth error code -> [AuthError]. Kept as plain strings so it is testable on the JVM without Firebase classes;
 * FirebaseAuthRepository maps exception TYPES first (network, too many requests, password policy) and falls back to this.
 * With email enumeration protection ON, a wrong password and an unknown email both arrive as INVALID_LOGIN_CREDENTIALS.
 * firebase-auth 24.2.0 has no code for the server's password policy error (PASSWORD_DOES_NOT_MEET_REQUIREMENTS), so an
 * otherwise unknown error whose [message] names it is still a password-policy error.
 */
fun mapFirebaseAuthErrorCode(errorCode: String?, message: String? = null): AuthError =
    codeToError(errorCode).let { mapped ->
        if (mapped == AuthError.UNKNOWN && message?.contains(POLICY_MARKER) == true) AuthError.WEAK_PASSWORD else mapped
    }

private const val POLICY_MARKER = "PASSWORD_DOES_NOT_MEET_REQUIREMENTS"

private fun codeToError(errorCode: String?): AuthError = when (errorCode) {
    "ERROR_WEAK_PASSWORD", "ERROR_PASSWORD_DOES_NOT_MEET_REQUIREMENTS", "PASSWORD_DOES_NOT_MEET_REQUIREMENTS" -> AuthError.WEAK_PASSWORD
    "ERROR_EMAIL_ALREADY_IN_USE", "ERROR_CREDENTIAL_ALREADY_IN_USE" -> AuthError.EMAIL_IN_USE
    "ERROR_INVALID_CREDENTIAL", "INVALID_LOGIN_CREDENTIALS", "ERROR_INVALID_LOGIN_CREDENTIALS",
    "ERROR_WRONG_PASSWORD", "ERROR_USER_NOT_FOUND" -> AuthError.INVALID_CREDENTIALS
    "ERROR_INVALID_EMAIL" -> AuthError.INVALID_EMAIL
    "ERROR_TOO_MANY_REQUESTS" -> AuthError.TOO_MANY_ATTEMPTS
    "ERROR_REQUIRES_RECENT_LOGIN" -> AuthError.RECENT_LOGIN_REQUIRED
    "ERROR_NETWORK_REQUEST_FAILED" -> AuthError.OFFLINE
    "ERROR_USER_MISMATCH" -> AuthError.WRONG_ACCOUNT
    else -> AuthError.UNKNOWN
}

package com.autofit.data.auth

import com.autofit.domain.auth.AuthError

/**
 * Firebase Auth error code -> [AuthError]. Kept as plain strings so it is testable on the JVM without Firebase classes;
 * FirebaseAuthRepository maps exception TYPES first (network, too many requests, password policy) and falls back to this.
 * With email enumeration protection ON, a wrong password and an unknown email both arrive as INVALID_LOGIN_CREDENTIALS.
 */
fun mapFirebaseAuthErrorCode(errorCode: String?): AuthError = TODO()

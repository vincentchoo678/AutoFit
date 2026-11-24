package com.autofit.domain.auth

import kotlinx.coroutines.flow.Flow

/**
 * Account port (google-signin spec §3 + addendum). Firebase and Credential Manager live behind it in data/auth; the Google
 * account picker needs an Activity, so data/auth/GoogleSignInLauncher gets the Google ID token and hands it to
 * [signInWithGoogle]. Tokens are never stored or logged.
 */
interface AuthRepository {
    fun observe(): Flow<AuthState>
    fun currentUser(): AuthUser?

    /** For the API proxy and circles. Always fetched from Firebase (it refreshes itself), never cached here. */
    suspend fun idToken(forceRefresh: Boolean): AuthResult<String>

    suspend fun signInWithGoogle(googleIdToken: String): AuthResult<AuthUser>
    suspend fun signInWithEmail(email: String, password: String): AuthResult<AuthUser>
    suspend fun createAccount(email: String, password: String): AuthResult<AuthUser>
    suspend fun sendPasswordReset(email: String): AuthResult<Unit>
    suspend fun sendEmailVerification(): AuthResult<Unit>

    /** Re-reads the user from Firebase (email verified?) and updates [observe]. */
    suspend fun reloadUser(): AuthResult<AuthUser>

    suspend fun reauthenticateWithPassword(password: String): AuthResult<Unit>
    suspend fun reauthenticateWithGoogle(googleIdToken: String): AuthResult<Unit>

    suspend fun signOut()

    /** May fail with [AuthError.RECENT_LOGIN_REQUIRED]: re-authenticate, then call again. */
    suspend fun deleteAccount(): AuthResult<Unit>
}

/** "Erase data on this phone" in the Delete account dialog. Separate from the account so it is never implied. */
fun interface LocalDataEraser {
    suspend fun eraseAll()
}

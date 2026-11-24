package com.autofit.testing

import com.autofit.domain.auth.AuthError
import com.autofit.domain.auth.AuthRepository
import com.autofit.domain.auth.AuthResult
import com.autofit.domain.auth.AuthState
import com.autofit.domain.auth.AuthUser
import com.autofit.domain.auth.LocalDataEraser
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** Records every call; each result is set per test. No network, no Firebase. */
class FakeAuthRepository(user: AuthUser? = null) : AuthRepository {
    val state = MutableStateFlow<AuthState>(user?.let { AuthState.SignedIn(it) } ?: AuthState.SignedOut)
    val calls = mutableListOf<String>()

    var googleResult: AuthResult<AuthUser> = AuthResult.Success(GOOGLE_USER)
    var emailSignInResult: AuthResult<AuthUser> = AuthResult.Success(PASSWORD_USER)
    var createResult: AuthResult<AuthUser> = AuthResult.Success(PASSWORD_USER.copy(emailVerified = false))
    var resetResult: AuthResult<Unit> = AuthResult.Success(Unit)
    var verificationResult: AuthResult<Unit> = AuthResult.Success(Unit)
    /** Null = reload returns the current user unchanged. */
    var reloadResult: AuthResult<AuthUser>? = null
    var reauthResult: AuthResult<Unit> = AuthResult.Success(Unit)
    /** Consumed one per call, then Success. */
    val deleteResults = ArrayDeque<AuthResult<Unit>>()

    override fun observe(): Flow<AuthState> = state
    override fun currentUser(): AuthUser? = (state.value as? AuthState.SignedIn)?.user
    override suspend fun idToken(forceRefresh: Boolean): AuthResult<String> = AuthResult.Failure(AuthError.UNKNOWN)

    override suspend fun signInWithGoogle(googleIdToken: String): AuthResult<AuthUser> {
        calls += "google:$googleIdToken"
        return googleResult.also { signInOn(it) }
    }

    override suspend fun signInWithEmail(email: String, password: String): AuthResult<AuthUser> {
        calls += "signIn:$email"
        return emailSignInResult.also { signInOn(it) }
    }

    override suspend fun createAccount(email: String, password: String): AuthResult<AuthUser> {
        calls += "create:$email"
        return createResult.also { signInOn(it) }
    }

    override suspend fun sendPasswordReset(email: String): AuthResult<Unit> {
        calls += "reset:$email"
        return resetResult
    }

    override suspend fun sendEmailVerification(): AuthResult<Unit> {
        calls += "sendVerification"
        return verificationResult
    }

    override suspend fun reloadUser(): AuthResult<AuthUser> {
        calls += "reload"
        val result = reloadResult ?: currentUser()?.let { AuthResult.Success(it) } ?: AuthResult.Failure(AuthError.UNKNOWN)
        signInOn(result)
        return result
    }

    override suspend fun reauthenticateWithPassword(password: String): AuthResult<Unit> {
        calls += "reauthPassword"
        return reauthResult
    }

    override suspend fun reauthenticateWithGoogle(googleIdToken: String): AuthResult<Unit> {
        calls += "reauthGoogle:$googleIdToken"
        return reauthResult
    }

    override suspend fun signOut() {
        calls += "signOut"
        state.value = AuthState.SignedOut
    }

    override suspend fun deleteAccount(): AuthResult<Unit> {
        calls += "delete"
        val result = deleteResults.removeFirstOrNull() ?: AuthResult.Success(Unit)
        if (result is AuthResult.Success) state.value = AuthState.SignedOut
        return result
    }

    private fun signInOn(result: AuthResult<AuthUser>) {
        if (result is AuthResult.Success) state.value = AuthState.SignedIn(result.value)
    }

    companion object {
        val GOOGLE_USER = AuthUser("g1", "Alex", "alex@gmail.com", emailVerified = true, isPasswordAccount = false)
        val PASSWORD_USER = AuthUser("p1", null, "sam@example.com", emailVerified = true, isPasswordAccount = true)
    }
}

class FakeEraser : LocalDataEraser {
    var erased = 0
    override suspend fun eraseAll() { erased++ }
}

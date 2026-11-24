package com.autofit.data.auth

import android.util.Log
import com.autofit.BuildConfig
import com.autofit.domain.auth.AuthError
import com.autofit.domain.auth.AuthRepository
import com.autofit.domain.auth.AuthResult
import com.autofit.domain.auth.AuthState
import com.autofit.domain.auth.AuthUser
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Firebase Auth behind the domain port. Holds only the account (uid, email, name, photo, provider); no training data
 * is ever sent. Tokens are never stored or logged: debug logs carry the exception class only.
 */
class FirebaseAuthRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    /** Clears Credential Manager's remembered Google account on sign-out, so the next sign-in can pick another account. */
    private val clearGoogleCredentialState: suspend () -> Unit = {}
) : AuthRepository {

    // A StateFlow, not just the listener: reload() changes emailVerified without firing the auth-state listener.
    private val state = MutableStateFlow(toState(auth.currentUser))

    init {
        auth.addAuthStateListener { state.value = toState(it.currentUser) }
    }

    override fun observe(): Flow<AuthState> = state.asStateFlow()

    override fun currentUser(): AuthUser? = auth.currentUser?.toAuthUser()

    override suspend fun idToken(forceRefresh: Boolean): AuthResult<String> {
        val user = auth.currentUser ?: return AuthResult.Failure(AuthError.UNKNOWN)
        return call { user.getIdToken(forceRefresh).await().token ?: throw IllegalStateException("no token") }
    }

    override suspend fun signInWithGoogle(googleIdToken: String): AuthResult<AuthUser> = call {
        auth.signInWithCredential(GoogleAuthProvider.getCredential(googleIdToken, null)).await()
        refreshed()
    }

    override suspend fun signInWithEmail(email: String, password: String): AuthResult<AuthUser> = call {
        auth.signInWithEmailAndPassword(email.trim(), password).await()
        refreshed()
    }

    override suspend fun createAccount(email: String, password: String): AuthResult<AuthUser> = call {
        auth.createUserWithEmailAndPassword(email.trim(), password).await()
        refreshed()
    }

    override suspend fun sendPasswordReset(email: String): AuthResult<Unit> = call {
        auth.sendPasswordResetEmail(email.trim()).await()
        Unit
    }

    override suspend fun sendEmailVerification(): AuthResult<Unit> {
        val user = auth.currentUser ?: return AuthResult.Failure(AuthError.UNKNOWN)
        return call { user.sendEmailVerification().await(); Unit }
    }

    override suspend fun reloadUser(): AuthResult<AuthUser> {
        val user = auth.currentUser ?: return AuthResult.Failure(AuthError.UNKNOWN)
        return call {
            user.reload().await()
            refreshed()
        }
    }

    override suspend fun reauthenticateWithPassword(password: String): AuthResult<Unit> {
        val user = auth.currentUser ?: return AuthResult.Failure(AuthError.UNKNOWN)
        val email = user.email ?: return AuthResult.Failure(AuthError.UNKNOWN)
        return call { user.reauthenticate(EmailAuthProvider.getCredential(email, password)).await(); Unit }
    }

    override suspend fun reauthenticateWithGoogle(googleIdToken: String): AuthResult<Unit> {
        val user = auth.currentUser ?: return AuthResult.Failure(AuthError.UNKNOWN)
        return call { user.reauthenticate(GoogleAuthProvider.getCredential(googleIdToken, null)).await(); Unit }
    }

    override suspend fun signOut() {
        auth.signOut()
        state.value = AuthState.SignedOut
        clearGoogleCredentialState()
    }

    override suspend fun deleteAccount(): AuthResult<Unit> {
        val user = auth.currentUser ?: return AuthResult.Failure(AuthError.UNKNOWN)
        return call {
            user.delete().await()
            state.value = AuthState.SignedOut
        }.also { if (it is AuthResult.Success) clearGoogleCredentialState() }
    }

    /** Re-reads the current user into [state] and returns it. */
    private fun refreshed(): AuthUser {
        val user = auth.currentUser ?: throw IllegalStateException("signed out during the call")
        state.value = toState(user)
        return user.toAuthUser()
    }

    private suspend fun <T> call(block: suspend () -> T): AuthResult<T> = try {
        AuthResult.Success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        if (BuildConfig.DEBUG) Log.d(TAG, "auth call failed: ${e.javaClass.simpleName}")
        AuthResult.Failure(e.toAuthError())
    }

    private companion object {
        const val TAG = "AutoFitAuth"
    }
}

private fun toState(user: FirebaseUser?): AuthState = if (user == null) AuthState.SignedOut else AuthState.SignedIn(user.toAuthUser())

private fun FirebaseUser.toAuthUser() = AuthUser(
    uid = uid,
    displayName = displayName,
    email = email,
    photoUrl = photoUrl?.toString(),
    emailVerified = isEmailVerified,
    isPasswordAccount = isPasswordAccount(providerData.map { it.providerId })
)

/**
 * Email/Password accounts must verify their email; Google accounts skip it (addendum A2). An account linked to Google as
 * well counts as Google: its email is verified by Google.
 */
internal fun isPasswordAccount(providerIds: List<String>): Boolean =
    PASSWORD_PROVIDER in providerIds && GOOGLE_PROVIDER !in providerIds

// Same values as EmailAuthProvider.PROVIDER_ID / GoogleAuthProvider.PROVIDER_ID, as plain strings so the rule is JVM-testable.
internal const val PASSWORD_PROVIDER = "password"
internal const val GOOGLE_PROVIDER = "google.com"

/** Exception TYPES first (they are the documented contract), then the error code (and message) for the rest. */
internal fun Exception.toAuthError(): AuthError {
    // Checked first: Firebase reports a re-auth with another account as an invalid-user/credential exception type.
    if (this is FirebaseAuthException && errorCode == "ERROR_USER_MISMATCH") return AuthError.WRONG_ACCOUNT
    return toAuthErrorByType()
}

// Order matters: FirebaseAuthWeakPasswordException is a subclass of FirebaseAuthInvalidCredentialsException.
private fun Exception.toAuthErrorByType(): AuthError = when (this) {
    is FirebaseNetworkException -> AuthError.OFFLINE
    is FirebaseTooManyRequestsException -> AuthError.TOO_MANY_ATTEMPTS
    is FirebaseAuthWeakPasswordException -> AuthError.WEAK_PASSWORD
    is FirebaseAuthRecentLoginRequiredException -> AuthError.RECENT_LOGIN_REQUIRED
    is FirebaseAuthUserCollisionException -> AuthError.EMAIL_IN_USE
    is FirebaseAuthInvalidUserException -> AuthError.INVALID_CREDENTIALS
    is FirebaseAuthInvalidCredentialsException ->
        if (errorCode == "ERROR_INVALID_EMAIL") AuthError.INVALID_EMAIL else AuthError.INVALID_CREDENTIALS
    is FirebaseAuthException -> mapFirebaseAuthErrorCode(errorCode, message)
    else -> mapFirebaseAuthErrorCode(null, message)
}

/** Task -> suspend without the extra kotlinx-coroutines-play-services dependency (not on the spec's allowed list). */
private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { cont ->
    addOnCompleteListener { task ->
        val error = task.exception
        when {
            error != null -> cont.resumeWithException(error)
            // A cancelled Firebase task is a failed call, not coroutine cancellation: it must reach call() and map to
            // UNKNOWN, or the screen would stay busy.
            task.isCanceled -> cont.resumeWithException(IllegalStateException("Firebase task cancelled"))
            else -> cont.resume(task.result)
        }
    }
}

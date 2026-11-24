package com.autofit.data.auth

import android.app.Activity
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CredentialOption
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import com.autofit.BuildConfig
import com.autofit.R
import com.autofit.domain.auth.AuthError
import com.autofit.domain.auth.AuthResult
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlinx.coroutines.CancellationException

/**
 * Gets a Google ID token through Credential Manager (spec §2): accounts already used with AutoFit first, then any account
 * on the phone, then the "Sign in with Google" button flow. Needs an Activity for the account picker. The token goes
 * straight to Firebase; it is never stored or logged. No auto-select (not in the spec): the user always sees the picker.
 */
class GoogleSignInLauncher {

    suspend fun getIdToken(activity: Activity): AuthResult<String> {
        if (!isOnline(activity)) return AuthResult.Failure(AuthError.OFFLINE)
        val serverClientId = activity.getString(R.string.default_web_client_id)
        val manager = CredentialManager.create(activity)
        val options: List<CredentialOption> = listOf(
            GetGoogleIdOption.Builder().setServerClientId(serverClientId).setFilterByAuthorizedAccounts(true).build(),
            GetGoogleIdOption.Builder().setServerClientId(serverClientId).setFilterByAuthorizedAccounts(false).build(),
            GetSignInWithGoogleOption.Builder(serverClientId).build()
        )
        return firstGoogleIdToken(options, ::log) { option ->
            val credential = manager.getCredential(activity, GetCredentialRequest.Builder().addCredentialOption(option).build()).credential
            if (credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                GoogleIdTokenCredential.createFrom(credential.data).idToken
            } else {
                null
            }
        }
    }

    /** After sign-out or delete, forget the chosen Google account so the next sign-in can pick another one. */
    suspend fun clearState(context: Context) {
        try {
            CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log("clear state: ${e.javaClass.simpleName}") // sign-out has already happened; this is best effort
        }
    }

    private fun isOnline(context: Context): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return true
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun log(what: String) {
        if (BuildConfig.DEBUG) Log.d("AutoFitAuth", "google sign-in: $what")
    }
}

/**
 * The fallback order, kept apart from Credential Manager so it is JVM-testable. [fetch] returns the ID token, null for an
 * unexpected credential type, or throws Credential Manager's exceptions.
 * No credential for an option -> try the next one; none left -> Google sign-in is not available here.
 */
internal suspend fun <O> firstGoogleIdToken(
    options: List<O>,
    log: (String) -> Unit,
    fetch: suspend (O) -> String?
): AuthResult<String> {
    for (option in options) {
        try {
            val token = fetch(option)
            if (token != null) return AuthResult.Success(token)
            log("unexpected credential type")
            return AuthResult.Failure(AuthError.UNKNOWN)
        } catch (e: CancellationException) {
            throw e
        } catch (e: GetCredentialCancellationException) {
            return AuthResult.Failure(AuthError.CANCELLED)
        } catch (e: NoCredentialException) {
            continue
        } catch (e: GetCredentialProviderConfigurationException) {
            log(e.javaClass.simpleName)
            return AuthResult.Failure(AuthError.GOOGLE_UNAVAILABLE) // no Play services provider: retrying cannot help
        } catch (e: GetCredentialUnsupportedException) {
            log(e.javaClass.simpleName)
            return AuthResult.Failure(AuthError.GOOGLE_UNAVAILABLE)
        } catch (e: GetCredentialException) {
            log(e.javaClass.simpleName)
            return AuthResult.Failure(AuthError.UNKNOWN)
        } catch (e: Exception) {
            // GoogleIdTokenParsingException and anything else unexpected: one failure message, never a crash.
            log(e.javaClass.simpleName)
            return AuthResult.Failure(AuthError.UNKNOWN)
        }
    }
    log("no credential for any option")
    return AuthResult.Failure(AuthError.GOOGLE_UNAVAILABLE)
}

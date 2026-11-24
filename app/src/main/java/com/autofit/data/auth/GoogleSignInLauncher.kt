package com.autofit.data.auth

import android.app.Activity
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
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
 * straight to Firebase; it is never stored or logged.
 */
class GoogleSignInLauncher {

    suspend fun getIdToken(activity: Activity): AuthResult<String> {
        if (!isOnline(activity)) return AuthResult.Failure(AuthError.OFFLINE)
        val serverClientId = activity.getString(R.string.default_web_client_id)
        val manager = CredentialManager.create(activity)
        val attempts = listOf(
            GetGoogleIdOption.Builder().setServerClientId(serverClientId).setFilterByAuthorizedAccounts(true).setAutoSelectEnabled(true).build(),
            GetGoogleIdOption.Builder().setServerClientId(serverClientId).setFilterByAuthorizedAccounts(false).build(),
            GetSignInWithGoogleOption.Builder(serverClientId).build()
        )
        for (option in attempts) {
            try {
                val result = manager.getCredential(activity, GetCredentialRequest.Builder().addCredentialOption(option).build())
                val credential = result.credential
                if (credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    return AuthResult.Success(GoogleIdTokenCredential.createFrom(credential.data).idToken)
                }
                log("unexpected credential type")
                return AuthResult.Failure(AuthError.UNKNOWN)
            } catch (e: CancellationException) {
                throw e
            } catch (e: GetCredentialCancellationException) {
                return AuthResult.Failure(AuthError.CANCELLED)
            } catch (e: NoCredentialException) {
                continue // try the next, wider option
            } catch (e: GetCredentialException) {
                log(e.javaClass.simpleName)
                return AuthResult.Failure(AuthError.UNKNOWN)
            } catch (e: Exception) {
                // GoogleIdTokenParsingException and anything else unexpected: one failure message, never a crash.
                log(e.javaClass.simpleName)
                return AuthResult.Failure(AuthError.UNKNOWN)
            }
        }
        return AuthResult.Failure(AuthError.UNKNOWN)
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

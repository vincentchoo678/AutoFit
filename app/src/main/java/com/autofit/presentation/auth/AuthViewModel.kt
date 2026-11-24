package com.autofit.presentation.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.autofit.domain.auth.AuthError
import com.autofit.domain.auth.AuthRepository
import com.autofit.domain.auth.AuthResult
import com.autofit.domain.auth.looksLikeEmail
import com.autofit.domain.auth.meetsPasswordPolicy
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AuthMode { SIGN_IN, CREATE_ACCOUNT }

data class AuthUiState(
    val mode: AuthMode = AuthMode.SIGN_IN,
    val email: String = "",
    val password: String = "",
    val busy: Boolean = false,
    val error: String? = null,
    /** Create account: the rule under the password field turns to the error colour. */
    val passwordRuleError: Boolean = false,
    /** Neutral note, e.g. after Forgot password. */
    val info: String? = null,
    val showDebugFakeUser: Boolean = false
)

/** Never says whether the email has an account (email enumeration protection, addendum A1). */
const val RESET_SENT_TEXT = "If an account exists for that email, we sent a reset link."

/**
 * Sign in and Create account (spec §2 + addendum A1). Leaving this screen is driven by the auth state, not by this
 * ViewModel: a successful sign-in changes [AuthRepository.observe] and the gate moves on.
 * [fakeSignIn] is the debug-only "continue as test user" (null in release builds).
 */
class AuthViewModel(
    private val repo: AuthRepository,
    private val fakeSignIn: (() -> Unit)?
) : ViewModel() {

    private val _state = MutableStateFlow(AuthUiState(showDebugFakeUser = fakeSignIn != null))
    val state: StateFlow<AuthUiState> = _state.asStateFlow()

    fun onEmailChange(value: String) = _state.update { it.copy(email = value, error = null, info = null) }
    fun onPasswordChange(value: String) = _state.update { it.copy(password = value, error = null, passwordRuleError = false) }

    fun showCreateAccount() = switchTo(AuthMode.CREATE_ACCOUNT)
    fun showSignIn() = switchTo(AuthMode.SIGN_IN)

    private fun switchTo(mode: AuthMode) =
        _state.update { it.copy(mode = mode, error = null, info = null, passwordRuleError = false, password = "") }

    fun signIn() {
        val s = _state.value
        val email = s.email.trim()
        when {
            !looksLikeEmail(email) -> fail(AuthError.INVALID_EMAIL)
            s.password.isEmpty() -> fail(AuthError.INVALID_CREDENTIALS)
            else -> launchBusy {
                when (val result = repo.signInWithEmail(email, s.password)) {
                    is AuthResult.Success -> clearPassword()
                    is AuthResult.Failure -> fail(result.error)
                }
            }
        }
    }

    fun createAccount() {
        val s = _state.value
        val email = s.email.trim()
        when {
            !looksLikeEmail(email) -> fail(AuthError.INVALID_EMAIL)
            // Local copy of the Firebase policy: explain the rule before any network call.
            !meetsPasswordPolicy(s.password) -> _state.update { it.copy(passwordRuleError = true, error = null) }
            else -> launchBusy {
                when (val result = repo.createAccount(email, s.password)) {
                    // The gate now shows Verify your email; send the link straight away (Resend is there if this fails).
                    is AuthResult.Success -> {
                        clearPassword()
                        repo.sendEmailVerification()
                    }
                    is AuthResult.Failure -> fail(result.error)
                }
            }
        }
    }

    fun forgotPassword() {
        val email = _state.value.email.trim()
        if (!looksLikeEmail(email)) return fail(AuthError.INVALID_EMAIL)
        launchBusy {
            val result = repo.sendPasswordReset(email)
            val error = (result as? AuthResult.Failure)?.error
            if (error == AuthError.OFFLINE || error == AuthError.TOO_MANY_ATTEMPTS) fail(error)
            else _state.update { it.copy(info = RESET_SENT_TEXT, error = null) }
        }
    }

    fun onGoogleStarted() = _state.update { it.copy(busy = true, error = null, info = null) }

    /** The Google ID token from data/auth/GoogleSignInLauncher (or why there is none). */
    fun onGoogleResult(result: AuthResult<String>) {
        when (result) {
            is AuthResult.Failure -> {
                _state.update { it.copy(busy = false) }
                fail(result.error)
            }
            is AuthResult.Success -> launchBusy {
                (repo.signInWithGoogle(result.value) as? AuthResult.Failure)?.let { fail(it.error) }
            }
        }
    }

    fun continueAsTestUser() {
        fakeSignIn?.invoke()
    }

    // Double taps are prevented by the screen (buttons are disabled while busy), not here: the Google flow is already
    // busy when its token arrives.
    private fun launchBusy(block: suspend () -> Unit) {
        _state.update { it.copy(busy = true, error = null, info = null) }
        viewModelScope.launch {
            try {
                block()
            } finally {
                _state.update { it.copy(busy = false) }
            }
        }
    }

    // The password is not kept in memory once it has been used successfully.
    private fun clearPassword() = _state.update { it.copy(password = "") }

    private fun fail(error: AuthError) = _state.update {
        it.copy(error = authErrorText(error), passwordRuleError = it.passwordRuleError || error == AuthError.WEAK_PASSWORD)
    }

    class Factory(private val repo: AuthRepository, private val fakeSignIn: (() -> Unit)?) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = AuthViewModel(repo, fakeSignIn) as T
    }
}

package com.autofit.presentation.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.autofit.domain.auth.AuthRepository
import com.autofit.domain.auth.AuthResult
import com.autofit.domain.common.AutoFitConstants
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class VerifyEmailUiState(
    val email: String = "",
    val resendSecondsLeft: Int = 0,
    val busy: Boolean = false,
    val message: String? = null
) {
    val canResend: Boolean get() = resendSecondsLeft == 0 && !busy
}

const val NOT_VERIFIED_YET_TEXT = "Not verified yet. Open the link in the email, then tap I've verified."
const val RESENT_TEXT = "Sent again. Check your inbox."

/**
 * Verify your email (spec addendum A2). The app stays here until the email is verified: "I've verified" reloads the user,
 * and the gate opens the app as soon as the reloaded user is verified. The cooldown starts when the screen opens, because
 * an email was just sent by Create account (or earlier); this also keeps Firebase's own rate limit from being hit.
 */
class VerifyEmailViewModel(private val repo: AuthRepository) : ViewModel() {

    private val _state = MutableStateFlow(VerifyEmailUiState(email = repo.currentUser()?.email.orEmpty()))
    val state: StateFlow<VerifyEmailUiState> = _state.asStateFlow()

    private var cooldown: Job? = null

    init {
        startCooldown()
    }

    fun resend() {
        if (!_state.value.canResend) return
        _state.update { it.copy(busy = true, message = null) }
        viewModelScope.launch {
            when (val result = repo.sendEmailVerification()) {
                is AuthResult.Success -> {
                    _state.update { it.copy(busy = false, message = RESENT_TEXT) }
                    startCooldown()
                }
                is AuthResult.Failure -> _state.update { it.copy(busy = false, message = accountErrorText(result.error)) }
            }
        }
    }

    fun checkVerified() {
        _state.update { it.copy(busy = true, message = null) }
        viewModelScope.launch {
            val message = when (val result = repo.reloadUser()) {
                is AuthResult.Success -> if (result.value.emailVerified) null else NOT_VERIFIED_YET_TEXT
                is AuthResult.Failure -> accountErrorText(result.error)
            }
            _state.update { it.copy(busy = false, message = message) }
        }
    }

    fun signOut() {
        viewModelScope.launch { repo.signOut() }
    }

    private fun startCooldown() {
        cooldown?.cancel()
        _state.update { it.copy(resendSecondsLeft = AutoFitConstants.EMAIL_VERIFY_RESEND_COOLDOWN_SECONDS) }
        cooldown = viewModelScope.launch {
            while (_state.value.resendSecondsLeft > 0) {
                delay(1_000)
                _state.update { it.copy(resendSecondsLeft = it.resendSecondsLeft - 1) }
            }
        }
    }

    class Factory(private val repo: AuthRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = VerifyEmailViewModel(repo) as T
    }
}

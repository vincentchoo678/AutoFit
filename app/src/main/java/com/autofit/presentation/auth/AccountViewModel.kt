package com.autofit.presentation.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.autofit.domain.auth.AuthError
import com.autofit.domain.auth.AuthRepository
import com.autofit.domain.auth.AuthResult
import com.autofit.domain.auth.AuthState
import com.autofit.domain.auth.AuthUser
import com.autofit.domain.auth.LocalDataEraser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** "Erase data on this phone" is unchecked by default (spec §2). */
data class DeleteDialogState(val eraseLocalData: Boolean = false)

enum class ReauthKind { PASSWORD, GOOGLE }

data class AccountUiState(
    val user: AuthUser? = null,
    val confirmSignOut: Boolean = false,
    val deleteDialog: DeleteDialogState? = null,
    /** Firebase asked for a recent login before deleting: confirm the password, or re-run Google (addendum A5). */
    val reauth: ReauthKind? = null,
    val busy: Boolean = false,
    val error: String? = null
)

const val DELETE_FAILED_TEXT = "Couldn't delete the account. Try again."

/** Profile hub > Account: name, email, Sign out, Delete account. Local training data stays unless the user ticks erase. */
class AccountViewModel(
    private val repo: AuthRepository,
    private val eraser: LocalDataEraser
) : ViewModel() {

    private val _state = MutableStateFlow(AccountUiState(user = repo.currentUser()))
    val state: StateFlow<AccountUiState> = _state.asStateFlow()

    /** Kept while re-authenticating, so the erase choice survives the extra step. */
    private var pendingErase = false

    init {
        viewModelScope.launch {
            repo.observe().collect { auth -> _state.update { it.copy(user = (auth as? AuthState.SignedIn)?.user) } }
        }
    }

    fun askSignOut() = _state.update { it.copy(confirmSignOut = true) }

    fun confirmSignOut() {
        _state.update { it.copy(confirmSignOut = false) }
        viewModelScope.launch { repo.signOut() }
    }

    // Resets any earlier re-auth step, so a retry after a failed Google re-auth opens the account picker again.
    fun askDelete() = _state.update { it.copy(deleteDialog = DeleteDialogState(), reauth = null, error = null) }

    fun setEraseLocalData(erase: Boolean) = _state.update { s -> s.copy(deleteDialog = s.deleteDialog?.copy(eraseLocalData = erase)) }

    fun dismiss() = _state.update { it.copy(confirmSignOut = false, deleteDialog = null, reauth = null, error = null) }

    fun confirmDelete() {
        pendingErase = _state.value.deleteDialog?.eraseLocalData == true
        _state.update { it.copy(deleteDialog = null) }
        delete()
    }

    fun reauthWithPassword(password: String) {
        busy()
        viewModelScope.launch {
            when (val result = repo.reauthenticateWithPassword(password)) {
                is AuthResult.Success -> deleteNow()
                // Stays on the password step so the user can try again.
                is AuthResult.Failure -> _state.update { it.copy(busy = false, error = accountErrorText(result.error)) }
            }
        }
    }

    fun onGoogleReauthResult(result: AuthResult<String>) {
        when (result) {
            is AuthResult.Failure ->
                if (result.error == AuthError.CANCELLED) dismiss() else googleReauthFailed(result.error)
            is AuthResult.Success -> {
                busy()
                viewModelScope.launch {
                    when (val r = repo.reauthenticateWithGoogle(result.value)) {
                        is AuthResult.Success -> deleteNow()
                        is AuthResult.Failure -> googleReauthFailed(r.error)
                    }
                }
            }
        }
    }

    // There is no dialog for the Google step, so leave it (reauth = null): the card shows the message and the next
    // Delete tap starts the Google flow again.
    private fun googleReauthFailed(error: AuthError) = _state.update { it.copy(busy = false, reauth = null, error = accountErrorText(error)) }

    private fun delete() {
        busy()
        viewModelScope.launch { deleteNow() }
    }

    private suspend fun deleteNow() {
        when (val result = repo.deleteAccount()) {
            is AuthResult.Success -> {
                _state.update { it.copy(busy = false, reauth = null, error = null) }
                // Only after the account is really gone; the system wipe also closes the app.
                if (pendingErase) eraser.eraseAll()
            }
            is AuthResult.Failure -> when (result.error) {
                AuthError.RECENT_LOGIN_REQUIRED -> _state.update { s ->
                    s.copy(busy = false, error = null, reauth = if (s.user?.isPasswordAccount == true) ReauthKind.PASSWORD else ReauthKind.GOOGLE)
                }
                AuthError.OFFLINE, AuthError.TOO_MANY_ATTEMPTS -> _state.update { it.copy(busy = false, reauth = null, error = accountErrorText(result.error)) }
                // Anything else (expired session, disabled user, unknown): one plain delete message.
                else -> _state.update { it.copy(busy = false, reauth = null, error = DELETE_FAILED_TEXT) }
            }
        }
    }

    private fun busy() = _state.update { it.copy(busy = true, error = null) }

    class Factory(private val repo: AuthRepository, private val eraser: LocalDataEraser) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = AccountViewModel(repo, eraser) as T
    }
}

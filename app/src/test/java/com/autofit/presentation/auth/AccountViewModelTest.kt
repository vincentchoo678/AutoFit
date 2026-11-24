package com.autofit.presentation.auth

import com.autofit.domain.auth.AuthError
import com.autofit.domain.auth.AuthResult
import com.autofit.domain.auth.AuthState
import com.autofit.testing.FakeAuthRepository
import com.autofit.testing.FakeEraser
import com.autofit.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Profile hub > Account (spec §2 + addendum A5). */
@OptIn(ExperimentalCoroutinesApi::class)
class AccountViewModelTest {

    @get:Rule val main = MainDispatcherRule()

    private val eraser = FakeEraser()

    private fun vm(repo: FakeAuthRepository) = AccountViewModel(repo, eraser)

    @Test fun showsNameAndEmail() {
        val v = vm(FakeAuthRepository(FakeAuthRepository.GOOGLE_USER))
        assertEquals("Alex", v.state.value.user?.displayName)
        assertEquals("alex@gmail.com", v.state.value.user?.email)
    }

    @Test fun signOut_needsConfirm_andKeepsLocalData() {
        val repo = FakeAuthRepository(FakeAuthRepository.GOOGLE_USER)
        val v = vm(repo)
        v.askSignOut()
        assertTrue(v.state.value.confirmSignOut)
        assertTrue(repo.calls.isEmpty())
        v.confirmSignOut()
        assertEquals(listOf("signOut"), repo.calls)
        assertEquals(0, eraser.erased)
    }

    @Test fun deleteDialog_eraseIsOffByDefault() {
        val v = vm(FakeAuthRepository(FakeAuthRepository.GOOGLE_USER))
        v.askDelete()
        assertEquals(false, v.state.value.deleteDialog?.eraseLocalData)
    }

    @Test fun delete_withoutErase_keepsLocalData() {
        val repo = FakeAuthRepository(FakeAuthRepository.GOOGLE_USER)
        val v = vm(repo)
        v.askDelete()
        v.confirmDelete()
        assertEquals(listOf("delete"), repo.calls)
        assertEquals(0, eraser.erased)
        assertEquals(AuthState.SignedOut, repo.state.value)
    }

    @Test fun delete_withErase_erasesAfterTheAccountIsGone() {
        val repo = FakeAuthRepository(FakeAuthRepository.GOOGLE_USER)
        val v = vm(repo)
        v.askDelete()
        v.setEraseLocalData(true)
        v.confirmDelete()
        assertEquals(1, eraser.erased)
    }

    @Test fun delete_failed_neverErases() {
        val repo = FakeAuthRepository(FakeAuthRepository.GOOGLE_USER)
        repo.deleteResults += AuthResult.Failure(AuthError.OFFLINE)
        val v = vm(repo)
        v.askDelete()
        v.setEraseLocalData(true)
        v.confirmDelete()
        assertEquals(0, eraser.erased)
        assertEquals("You're offline. Try again when you're connected.", v.state.value.error)
    }

    @Test fun delete_unknownFailure_saysDeleteDidNotWork() {
        val repo = FakeAuthRepository(FakeAuthRepository.GOOGLE_USER)
        repo.deleteResults += AuthResult.Failure(AuthError.UNKNOWN)
        val v = vm(repo)
        v.askDelete()
        v.confirmDelete()
        assertEquals(DELETE_FAILED_TEXT, v.state.value.error)
    }

    @Test fun recentLogin_passwordAccount_asksForThePassword_thenDeletes_keepingTheEraseChoice() {
        val repo = FakeAuthRepository(FakeAuthRepository.PASSWORD_USER)
        repo.deleteResults += AuthResult.Failure(AuthError.RECENT_LOGIN_REQUIRED)
        val v = vm(repo)
        v.askDelete()
        v.setEraseLocalData(true)
        v.confirmDelete()
        assertEquals(ReauthKind.PASSWORD, v.state.value.reauth)
        assertNull(v.state.value.error)

        v.reauthWithPassword("abcdefg1")
        assertEquals(listOf("delete", "reauthPassword", "delete"), repo.calls)
        assertNull(v.state.value.reauth)
        assertEquals(1, eraser.erased)
    }

    @Test fun recentLogin_wrongPassword_staysOnTheReauthStep() {
        val repo = FakeAuthRepository(FakeAuthRepository.PASSWORD_USER)
        repo.deleteResults += AuthResult.Failure(AuthError.RECENT_LOGIN_REQUIRED)
        repo.reauthResult = AuthResult.Failure(AuthError.INVALID_CREDENTIALS)
        val v = vm(repo)
        v.askDelete()
        v.confirmDelete()
        v.reauthWithPassword("nope")
        assertEquals(ReauthKind.PASSWORD, v.state.value.reauth)
        assertEquals("That password is wrong.", v.state.value.error)
        assertEquals(listOf("delete", "reauthPassword"), repo.calls)
    }

    @Test fun recentLogin_googleAccount_reRunsGoogle_thenDeletes() {
        val repo = FakeAuthRepository(FakeAuthRepository.GOOGLE_USER)
        repo.deleteResults += AuthResult.Failure(AuthError.RECENT_LOGIN_REQUIRED)
        val v = vm(repo)
        v.askDelete()
        v.confirmDelete()
        assertEquals(ReauthKind.GOOGLE, v.state.value.reauth)
        v.onGoogleReauthResult(AuthResult.Success("token-2"))
        assertEquals(listOf("delete", "reauthGoogle:token-2", "delete"), repo.calls)
        assertFalse(repo.state.value is AuthState.SignedIn)
    }

    @Test fun recentLogin_googleFails_showsTheMessage_andTheNextDeleteStartsGoogleAgain() {
        val repo = FakeAuthRepository(FakeAuthRepository.GOOGLE_USER)
        repo.deleteResults += AuthResult.Failure(AuthError.RECENT_LOGIN_REQUIRED)
        repo.deleteResults += AuthResult.Failure(AuthError.RECENT_LOGIN_REQUIRED)
        val v = vm(repo)
        v.askDelete()
        v.setEraseLocalData(true)
        v.confirmDelete()
        v.onGoogleReauthResult(AuthResult.Failure(AuthError.OFFLINE))
        assertNull("the Google step is left so the card can show the message", v.state.value.reauth)
        assertEquals("You're offline. Try again when you're connected.", v.state.value.error)
        assertEquals(0, eraser.erased)

        v.askDelete()
        assertNull(v.state.value.error)
        v.confirmDelete()
        assertEquals(ReauthKind.GOOGLE, v.state.value.reauth)
    }

    @Test fun recentLogin_googleUnavailable_noEmailAdvice() {
        val repo = FakeAuthRepository(FakeAuthRepository.GOOGLE_USER)
        repo.deleteResults += AuthResult.Failure(AuthError.RECENT_LOGIN_REQUIRED)
        val v = vm(repo)
        v.askDelete()
        v.confirmDelete()
        v.onGoogleReauthResult(AuthResult.Failure(AuthError.GOOGLE_UNAVAILABLE))
        assertEquals("Google sign-in isn't available on this phone, so the account can't be confirmed. Try again later.", v.state.value.error)
        assertNull(v.state.value.reauth)
        assertEquals(0, eraser.erased)
    }

    @Test fun recentLogin_wrongGoogleAccount() {
        val repo = FakeAuthRepository(FakeAuthRepository.GOOGLE_USER)
        repo.deleteResults += AuthResult.Failure(AuthError.RECENT_LOGIN_REQUIRED)
        repo.reauthResult = AuthResult.Failure(AuthError.WRONG_ACCOUNT)
        val v = vm(repo)
        v.askDelete()
        v.confirmDelete()
        v.onGoogleReauthResult(AuthResult.Success("other-account"))
        assertEquals(WRONG_ACCOUNT_TEXT, v.state.value.error)
        assertNull(v.state.value.reauth)
        assertEquals(listOf("delete", "reauthGoogle:other-account"), repo.calls)
    }

    @Test fun recentLogin_google_keepsTheEraseChoice() {
        val repo = FakeAuthRepository(FakeAuthRepository.GOOGLE_USER)
        repo.deleteResults += AuthResult.Failure(AuthError.RECENT_LOGIN_REQUIRED)
        val v = vm(repo)
        v.askDelete()
        v.setEraseLocalData(true)
        v.confirmDelete()
        v.onGoogleReauthResult(AuthResult.Success("token-2"))
        assertEquals(1, eraser.erased)
    }

    @Test fun reauthOk_butSecondDeleteFails_neverErases() {
        val repo = FakeAuthRepository(FakeAuthRepository.PASSWORD_USER)
        repo.deleteResults += AuthResult.Failure(AuthError.RECENT_LOGIN_REQUIRED)
        repo.deleteResults += AuthResult.Failure(AuthError.UNKNOWN)
        val v = vm(repo)
        v.askDelete()
        v.setEraseLocalData(true)
        v.confirmDelete()
        v.reauthWithPassword("abcdefg1")
        assertEquals(0, eraser.erased)
        assertEquals(DELETE_FAILED_TEXT, v.state.value.error)
        assertNull(v.state.value.reauth)
    }

    @Test fun recentLogin_googleCancelled_cancelsQuietly() {
        val repo = FakeAuthRepository(FakeAuthRepository.GOOGLE_USER)
        repo.deleteResults += AuthResult.Failure(AuthError.RECENT_LOGIN_REQUIRED)
        val v = vm(repo)
        v.askDelete()
        v.confirmDelete()
        v.onGoogleReauthResult(AuthResult.Failure(AuthError.CANCELLED))
        assertNull(v.state.value.reauth)
        assertNull(v.state.value.error)
        assertEquals(listOf("delete"), repo.calls)
    }
}

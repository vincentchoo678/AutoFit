package com.autofit.data.auth

import android.content.Context
import com.autofit.domain.auth.AuthError
import com.autofit.domain.auth.AuthRepository
import com.autofit.domain.auth.AuthResult
import com.autofit.domain.auth.AuthState
import com.autofit.domain.auth.AuthUser
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * DEBUG ONLY (spec §2 "AuthGate: fake signed-in user", addendum A4): lets instrumented tests, Maestro and demo mode get past
 * the gate without Google or Firebase. [enabled] = a fake test user is signed in; [emailVerified] = false shows Verify your
 * email. AutoFitApplication creates it only when BuildConfig.DEBUG, so release builds have no way to turn it on.
 */
interface FakeAuthSwitch {
    val enabled: StateFlow<Boolean>
    val emailVerified: StateFlow<Boolean>
    fun setEnabled(on: Boolean)
    fun setEmailVerified(verified: Boolean)
}

class InMemoryFakeAuthSwitch(enabled: Boolean = false, emailVerified: Boolean = true) : FakeAuthSwitch {
    private val on = MutableStateFlow(enabled)
    private val verified = MutableStateFlow(emailVerified)
    override val enabled: StateFlow<Boolean> = on.asStateFlow()
    override val emailVerified: StateFlow<Boolean> = verified.asStateFlow()
    override fun setEnabled(on: Boolean) { this.on.value = on }
    override fun setEmailVerified(verified: Boolean) { this.verified.value = verified }
}

/** Saved in its own prefs file (excluded from cloud backup with every other sharedpref, see backup rules). */
class SharedPreferencesFakeAuthSwitch(context: Context) : FakeAuthSwitch {
    private val prefs = context.getSharedPreferences("debug_fake_auth", Context.MODE_PRIVATE)
    private val on = MutableStateFlow(prefs.getBoolean(KEY_ENABLED, false))
    private val verified = MutableStateFlow(prefs.getBoolean(KEY_VERIFIED, true))
    override val enabled: StateFlow<Boolean> = on.asStateFlow()
    override val emailVerified: StateFlow<Boolean> = verified.asStateFlow()

    override fun setEnabled(on: Boolean) {
        prefs.edit().putBoolean(KEY_ENABLED, on).apply()
        this.on.value = on
    }

    override fun setEmailVerified(verified: Boolean) {
        prefs.edit().putBoolean(KEY_VERIFIED, verified).apply()
        this.verified.value = verified
    }

    private companion object {
        const val KEY_ENABLED = "fake_user_enabled"
        const val KEY_VERIFIED = "fake_user_email_verified"
    }
}

/**
 * Debug wiring: while the switch is on, every call goes to a fake test user; otherwise to [real] (Firebase).
 * Signing out of (or deleting) the fake user turns the switch off, which lands on the real (signed-out) state.
 */
class DebugSwitchingAuthRepository(
    private val real: AuthRepository,
    private val switch: FakeAuthSwitch
) : AuthRepository {

    private val fakeOn get() = switch.enabled.value

    private fun fakeUser() = AuthUser(
        uid = "debug-fake-user",
        displayName = "Test user",
        email = FAKE_EMAIL,
        emailVerified = switch.emailVerified.value,
        isPasswordAccount = true
    )

    override fun observe(): Flow<AuthState> =
        combine(switch.enabled, switch.emailVerified, real.observe()) { on, _, realState ->
            if (on) AuthState.SignedIn(fakeUser()) else realState
        }.distinctUntilChanged()

    override fun currentUser(): AuthUser? = if (fakeOn) fakeUser() else real.currentUser()

    // The fake user has no Firebase token: AI and circles calls fail closed for it.
    override suspend fun idToken(forceRefresh: Boolean): AuthResult<String> =
        if (fakeOn) AuthResult.Failure(AuthError.UNKNOWN) else real.idToken(forceRefresh)

    override suspend fun signInWithGoogle(googleIdToken: String) = real.signInWithGoogle(googleIdToken)
    override suspend fun signInWithEmail(email: String, password: String) = real.signInWithEmail(email, password)
    override suspend fun createAccount(email: String, password: String) = real.createAccount(email, password)
    override suspend fun sendPasswordReset(email: String) = real.sendPasswordReset(email)

    override suspend fun sendEmailVerification(): AuthResult<Unit> =
        if (fakeOn) AuthResult.Success(Unit) else real.sendEmailVerification()

    override suspend fun reloadUser(): AuthResult<AuthUser> = if (fakeOn) AuthResult.Success(fakeUser()) else real.reloadUser()

    override suspend fun reauthenticateWithPassword(password: String): AuthResult<Unit> =
        if (fakeOn) AuthResult.Success(Unit) else real.reauthenticateWithPassword(password)

    override suspend fun reauthenticateWithGoogle(googleIdToken: String): AuthResult<Unit> =
        if (fakeOn) AuthResult.Success(Unit) else real.reauthenticateWithGoogle(googleIdToken)

    override suspend fun signOut() {
        if (fakeOn) switch.setEnabled(false) else real.signOut()
    }

    override suspend fun deleteAccount(): AuthResult<Unit> {
        if (!fakeOn) return real.deleteAccount()
        switch.setEnabled(false)
        return AuthResult.Success(Unit)
    }

    companion object {
        const val FAKE_EMAIL = "test.user@autofit.debug"
    }
}

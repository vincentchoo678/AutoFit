package com.autofit.domain.auth

/** What the app shows before (or instead of) its normal screens. */
enum class AuthGate { SIGN_IN, VERIFY_EMAIL, OPEN }

/** Where the app starts (spec addendum A2). */
enum class StartDestination { SIGN_IN, VERIFY_EMAIL, PROFILE, TODAY }

/** Signed out -> Sign-in; a password account with an unverified email -> Verify your email; otherwise the app opens. */
fun authGate(state: AuthState): AuthGate = when (state) {
    AuthState.SignedOut -> AuthGate.SIGN_IN
    is AuthState.SignedIn -> if (state.user.needsEmailVerification) AuthGate.VERIFY_EMAIL else AuthGate.OPEN
}

/** The full start decision: the auth gate first, then the existing first-run rule (no profile -> profile setup). */
fun decideStart(state: AuthState, hasProfile: Boolean): StartDestination = when (authGate(state)) {
    AuthGate.SIGN_IN -> StartDestination.SIGN_IN
    AuthGate.VERIFY_EMAIL -> StartDestination.VERIFY_EMAIL
    AuthGate.OPEN -> if (hasProfile) StartDestination.TODAY else StartDestination.PROFILE
}

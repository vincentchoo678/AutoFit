package com.autofit.domain.auth

/** What the app shows before (or instead of) its normal screens. */
enum class AuthGate { SIGN_IN, VERIFY_EMAIL, OPEN }

/** Where the app starts (spec addendum A2). */
enum class StartDestination { SIGN_IN, VERIFY_EMAIL, PROFILE, TODAY }

/** Signed out -> Sign-in; a password account with an unverified email -> Verify your email; otherwise the app opens. */
fun authGate(state: AuthState): AuthGate = TODO()

/** The full start decision: the auth gate first, then the existing first-run rule (no profile -> profile setup). */
fun decideStart(state: AuthState, hasProfile: Boolean): StartDestination = TODO()

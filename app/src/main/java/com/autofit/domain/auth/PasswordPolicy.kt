package com.autofit.domain.auth

import com.autofit.domain.common.AutoFitConstants

/**
 * Local copy of the Firebase password policy (min length + at least one number), checked before any network call so the
 * Create account screen can explain the rule at once. Firebase stays the authority.
 */
fun meetsPasswordPolicy(password: String): Boolean =
    password.length >= AutoFitConstants.PASSWORD_MIN_LENGTH &&
        // ASCII digits only: Firebase's "numeric character" rule may not accept other scripts' digits.
        (!AutoFitConstants.PASSWORD_REQUIRES_DIGIT || password.any { it in '0'..'9' })

/** Basic shape check only (something@something.something, no spaces); Firebase decides the rest. */
fun looksLikeEmail(email: String): Boolean = EMAIL_SHAPE.matches(email.trim())

private val EMAIL_SHAPE = Regex("""[^@\s]+@[^@\s]+\.[^@\s]+""")

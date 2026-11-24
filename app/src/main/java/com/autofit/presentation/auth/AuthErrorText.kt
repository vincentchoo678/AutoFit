package com.autofit.presentation.auth

import com.autofit.domain.auth.AuthError

/** Plain wording for every [AuthError] (google-signin spec §2 + addendum A1). Null = show nothing. */
fun authErrorText(error: AuthError): String? = TODO()

/** Shown under the password field on Create account, always (addendum A1). */
const val PASSWORD_RULE_TEXT = "At least 8 characters, including a number."

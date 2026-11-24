package com.autofit.presentation.profile

import com.autofit.domain.auth.AuthUser
import com.autofit.domain.model.UserProfile
import com.autofit.presentation.common.format.plural

/**
 * Identity header initials (profile-today-polish §2.1): the first letters of the first two words of the name; with no name,
 * the first letter of the email; "?" when there is neither. Upper case.
 */
fun initials(displayName: String?, email: String?): String {
    val words = displayName.orEmpty().trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (words.isNotEmpty()) return words.take(2).joinToString("") { it.first().uppercase() }
    val e = email.orEmpty().trim()
    return if (e.isNotEmpty()) e.first().uppercase() else "?"
}

/** The header's main line: the display name, or the email when there is no name. */
fun identityTitle(displayName: String?, email: String?): String =
    displayName?.trim()?.takeIf { it.isNotEmpty() } ?: email.orEmpty()

/** Training profile row summary: "Consistent · 3 days · Full gym". */
fun trainingSummary(profile: UserProfile): String =
    "${profile.experienceLevel.label} · ${plural(profile.daysPerWeek, "day", "days")} · ${equipmentText(profile)}"

/** Account screen provider line. Password accounts signed in with email; every other account here is Google. */
fun providerLine(user: AuthUser): String = if (user.isPasswordAccount) "Signed in with email" else "Signed in with Google"

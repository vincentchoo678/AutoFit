package com.autofit.domain.settings

/** The user's appearance choice. SYSTEM follows the phone's dark-mode switch. */
enum class ThemeChoice { SYSTEM, LIGHT, DARK }

/** Whether the app should draw dark, given the system's current dark flag. */
fun ThemeChoice.resolveDark(systemIsDark: Boolean): Boolean = when (this) {
    ThemeChoice.SYSTEM -> systemIsDark
    ThemeChoice.LIGHT -> false
    ThemeChoice.DARK -> true
}

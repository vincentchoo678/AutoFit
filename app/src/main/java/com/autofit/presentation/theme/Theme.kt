package com.autofit.presentation.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import com.autofit.domain.settings.ThemeChoice
import com.autofit.domain.settings.resolveDark

/** `AutoFitTheme.colors.Ink` etc.: the palette of the active theme. */
object AutoFitTheme {
    val colors: AutoFitPalette
        @Composable
        @ReadOnlyComposable
        get() = LocalAutoFitPalette.current
}

/** Maps the palette onto the Material scheme so M3 components (dialogs, pickers, switches) follow the theme. */
fun AutoFitPalette.toColorScheme(): ColorScheme {
    val base: ColorScheme = if (isDark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = Ink,
        onPrimary = OnInk,
        primaryContainer = Fill,
        onPrimaryContainer = Ink,
        secondary = Ink,
        onSecondary = OnInk,
        secondaryContainer = Fill,
        onSecondaryContainer = Ink,
        tertiary = Ink,
        onTertiary = OnInk,
        background = Surface,
        onBackground = Ink,
        surface = Surface,
        onSurface = Ink,
        surfaceVariant = Fill,
        onSurfaceVariant = TextSecondary,
        surfaceTint = Surface,
        surfaceContainerLowest = Surface,
        surfaceContainerLow = Fill,
        surfaceContainer = Fill,
        surfaceContainerHigh = Fill,
        surfaceContainerHighest = Fill,
        outline = Outline,
        outlineVariant = Divider,
        error = Fatigued,
        scrim = Color.Black
    )
}

/**
 * No dynamic colour (the design is monochrome). [choice] SYSTEM follows the phone's dark-mode flag.
 * Previews and tests that pass nothing get SYSTEM, so a night-mode preview renders dark.
 */
@Composable
fun AutoFitTheme(choice: ThemeChoice = ThemeChoice.SYSTEM, content: @Composable () -> Unit) {
    val dark = choice.resolveDark(isSystemInDarkTheme())
    val palette = if (dark) DarkPalette else LightPalette
    val typography = remember(palette) { autoFitTypography(palette.TextSecondary) }
    CompositionLocalProvider(LocalAutoFitPalette provides palette) {
        MaterialTheme(
            colorScheme = palette.toColorScheme(),
            typography = typography,
            content = content
        )
    }
}

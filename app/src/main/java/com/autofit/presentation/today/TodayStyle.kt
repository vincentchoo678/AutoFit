package com.autofit.presentation.today

import androidx.compose.ui.graphics.Color
import com.autofit.domain.dashboard.Insight
import com.autofit.presentation.theme.AutoFitPalette

/** Leading icon of an insight card (profile-today-polish §2.3). Mapped to an ImageVector in the screen. */
enum class InsightIconKind { TREND_UP, GOAL, TIP }

fun insightIconKind(insight: Insight): InsightIconKind = TODO("profile-today-polish")

data class UpNextColors(
    val card: Color,
    val border: Color,
    val title: Color,
    val secondary: Color,
    val caption: Color,
    val button: Color,
    val onButton: Color
)

/**
 * Up next card colours. Light: the existing card surface (Fill) with dark text and the Ink button, so it no longer outweighs
 * the readiness card above it. Dark: the previous InkCard colours, unchanged. Every text colour keeps 4.5:1 (ThemeTest).
 */
fun upNextColors(p: AutoFitPalette): UpNextColors = TODO("profile-today-polish ${Color.Transparent}")

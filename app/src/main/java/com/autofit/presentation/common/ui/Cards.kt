package com.autofit.presentation.common.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.autofit.domain.model.ReadinessLevel
import com.autofit.presentation.common.flagColor
import com.autofit.presentation.theme.AutoFitTheme

val CardShape = RoundedCornerShape(14.dp)

@Composable
private fun CardBox(
    background: Color,
    modifier: Modifier,
    content: @Composable ColumnScope.() -> Unit,
    border: Color = Color.Transparent
) {
    Column(
        modifier = modifier.fillMaxWidth().clip(CardShape).background(background)
            // Drawn over the edge (no layout change); transparent in light mode.
            .border(1.dp, border, CardShape)
            .padding(16.dp),
        content = content
    )
}

/** Fill card, 14 dp radius, 16 dp padding. With [onClick] it darkens slightly while pressed. */
@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    if (onClick == null) {
        CardBox(AutoFitTheme.colors.Fill, modifier, content)
        return
    }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    CardBox(
        if (pressed) AutoFitTheme.colors.FillPressed else AutoFitTheme.colors.Fill,
        modifier.clip(CardShape).clickable(interactionSource = interaction, indication = null, onClick = onClick),
        content
    )
}

/** Card tinted with the flag colour at 6%. */
@Composable
fun FlagCard(level: ReadinessLevel, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    CardBox(level.flagColor().copy(alpha = AutoFitTheme.colors.CardTintAlpha), modifier, content)

/**
 * The prominent block ("Today's prescription"): solid black in light mode; in dark mode a Fill card with a 1 dp
 * Outline border (a white card would glare). Text inside uses OnInkCard / OnInkCardSecondary / InkCardCaption.
 */
@Composable
fun InkCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    CardBox(AutoFitTheme.colors.InkCard, modifier, content, AutoFitTheme.colors.InkCardBorder)

/** Same shape and padding as the other cards, in the caller's colours (Today's Up next card, profile-today-polish §2.3). */
@Composable
fun TintCard(background: Color, border: Color, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    CardBox(background, modifier, content, border)

@Preview(showBackground = true)
@Composable
private fun CardsPreview() {
    AutoFitTheme {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            AppCard { Text("App card") }
            FlagCard(ReadinessLevel.GREEN) { Text("Green card") }
            FlagCard(ReadinessLevel.RED) { Text("Red card") }
            InkCard { Text("Ink card", color = AutoFitTheme.colors.OnInkCard) }
        }
    }
}

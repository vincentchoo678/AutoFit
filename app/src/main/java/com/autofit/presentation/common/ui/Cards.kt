package com.autofit.presentation.common.ui

import androidx.compose.foundation.background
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
import com.autofit.presentation.theme.AutoFitColors
import com.autofit.presentation.theme.AutoFitTheme

val CardShape = RoundedCornerShape(14.dp)

@Composable
private fun CardBox(
    background: Color,
    modifier: Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier.fillMaxWidth().clip(CardShape).background(background).padding(16.dp),
        content = content
    )
}

/** Pressed-state Fill: a slight darkening, no coloured ripple. */
private val FillPressed = Color(0xFFE9E9E9)

/** Fill card, 14 dp radius, 16 dp padding. With [onClick] it darkens slightly while pressed. */
@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    if (onClick == null) {
        CardBox(AutoFitColors.Fill, modifier, content)
        return
    }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    CardBox(
        if (pressed) FillPressed else AutoFitColors.Fill,
        modifier.clip(CardShape).clickable(interactionSource = interaction, indication = null, onClick = onClick),
        content
    )
}

/** Card tinted with the flag colour at 6%. */
@Composable
fun FlagCard(level: ReadinessLevel, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    CardBox(level.flagColor().copy(alpha = AutoFitColors.CARD_TINT_ALPHA), modifier, content)

/** Solid Ink card (the "Today's prescription" block). */
@Composable
fun InkCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    CardBox(AutoFitColors.Ink, modifier, content)

@Preview(showBackground = true)
@Composable
private fun CardsPreview() {
    AutoFitTheme {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            AppCard { Text("App card") }
            FlagCard(ReadinessLevel.GREEN) { Text("Green card") }
            FlagCard(ReadinessLevel.RED) { Text("Red card") }
            InkCard { Text("Ink card", color = AutoFitColors.OnInk) }
        }
    }
}

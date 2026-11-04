package com.autofit.presentation.common.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.autofit.domain.model.ReadinessLevel
import com.autofit.presentation.common.flagColor
import com.autofit.presentation.common.flagDarkColor
import com.autofit.presentation.common.flagLabel
import com.autofit.presentation.common.pillTintAlpha
import com.autofit.presentation.theme.AutoFitTheme

/** Selected = Ink/OnInk, unselected = Fill/TextBody. [large] = 46 dp choice chip, else 34 dp. */
@Composable
fun ChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    large: Boolean = false,
    enabled: Boolean = true
) {
    val height = if (large) 46.dp else 34.dp
    val shape = RoundedCornerShape(height / 2)
    Box(
        modifier = modifier
            .height(height)
            .clip(shape)
            .background(if (selected) AutoFitTheme.colors.Ink else AutoFitTheme.colors.Fill)
            .clickable(enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = if (large) 22.dp else 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            color = if (selected) AutoFitTheme.colors.OnInk else AutoFitTheme.colors.TextBody
        )
    }
}

/** Read-only Fill pill. */
@Composable
fun InfoChip(label: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .height(34.dp)
            .clip(RoundedCornerShape(17.dp))
            .background(AutoFitTheme.colors.Fill)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = AutoFitTheme.colors.TextBody)
    }
}

/** 24 dp status pill tinted with the flag colour. */
@Composable
fun FlagPill(level: ReadinessLevel, modifier: Modifier = Modifier, label: String = level.flagLabel()) {
    Box(
        modifier = modifier
            .height(24.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(level.flagColor().copy(alpha = level.pillTintAlpha()))
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = level.flagDarkColor()
        )
    }
}

/** 24 dp neutral outlined pill (e.g. "RIR-only mode"). */
@Composable
fun OutlinedPill(label: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .height(24.dp)
            .clip(RoundedCornerShape(12.dp))
            .border(BorderStroke(1.4.dp, AutoFitTheme.colors.Outline), RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = AutoFitTheme.colors.TextBody
        )
    }
}

/** 8 dp dot + caption. [textColor]/[bold] let a failure title reuse the same layout. */
@Composable
fun StatusDotLine(
    text: String,
    dotColor: Color,
    modifier: Modifier = Modifier,
    textColor: Color = AutoFitTheme.colors.TextSecondary,
    bold: Boolean = false
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(dotColor))
        Spacer(Modifier.width(10.dp))
        Text(
            text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal
            ),
            color = textColor
        )
    }
}

/** Dims a chip row (loading state). */
fun Modifier.dimmed(): Modifier = this.alpha(0.4f)

@OptIn(ExperimentalLayoutApi::class)
@Preview(showBackground = true)
@Composable
private fun ChipsPreview() {
    AutoFitTheme {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ChoiceChip("Beginner", selected = true, onClick = {}, large = true)
                ChoiceChip("Intermediate", selected = false, onClick = {}, large = true)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ChoiceChip("Strength", selected = true, onClick = {})
                ChoiceChip("Hypertrophy", selected = false, onClick = {})
                InfoChip("4 days a week")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FlagPill(ReadinessLevel.GREEN)
                FlagPill(ReadinessLevel.YELLOW)
                FlagPill(ReadinessLevel.RED)
                OutlinedPill("RIR-only mode")
            }
            StatusDotLine("Health Connect syncing resting heart rate", AutoFitTheme.colors.Recovered)
        }
    }
}

package com.autofit.presentation.common.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.autofit.domain.model.ReadinessLevel
import com.autofit.presentation.common.flagColor
import com.autofit.presentation.theme.AutoFitTheme
import com.autofit.presentation.theme.HeroUnitSize

/** Value (state-headline style) over a label. A null value shows "--" in TextDisabled. */
@Composable
fun StatBlock(
    value: String?,
    label: String,
    modifier: Modifier = Modifier,
    valueColor: Color = AutoFitTheme.colors.Ink
) {
    Column(modifier) {
        Text(
            value ?: "--",
            style = MaterialTheme.typography.headlineMedium,
            color = if (value == null) AutoFitTheme.colors.TextDisabled else valueColor
        )
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}

/** Label on the left; minus / value / plus on the right. */
@Composable
fun StepperRow(
    label: String,
    valueText: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    modifier: Modifier = Modifier,
    minusEnabled: Boolean = true,
    plusEnabled: Boolean = true
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        Row(verticalAlignment = Alignment.CenterVertically) {
            StepperButton("−", "Decrease $label", onMinus, minusEnabled)
            Text(
                valueText,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(56.dp)
            )
            StepperButton("+", "Increase $label", onPlus, plusEnabled)
        }
    }
}

/** 34 dp circle on Fill; public so a screen can pair it with its own big number (profile days). */
@Composable
fun StepperButton(
    symbol: String,
    description: String,
    onClick: () -> Unit,
    enabled: Boolean,
    container: Color = AutoFitTheme.colors.Fill
) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(container)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = description, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            symbol,
            style = MaterialTheme.typography.titleMedium,
            color = if (enabled) AutoFitTheme.colors.Ink else AutoFitTheme.colors.TextDisabled
        )
    }
}

/** Overline / title / subtitle block at the top of a screen. */
@Composable
fun ScreenHeader(
    title: String,
    modifier: Modifier = Modifier,
    overline: String? = null,
    subtitle: String? = null
) {
    Column(modifier.fillMaxWidth()) {
        overline?.let { Text(it, style = MaterialTheme.typography.labelSmall) }
        Text(title, style = MaterialTheme.typography.headlineLarge)
        subtitle?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodyMedium,
                color = AutoFitTheme.colors.TextBody,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
}

/** Three segments (green / yellow / red order); only the active one takes the flag colour. */
@Composable
fun SegmentedFlagBar(level: ReadinessLevel, modifier: Modifier = Modifier) {
    val active = when (level) {
        ReadinessLevel.GREEN -> 0
        ReadinessLevel.YELLOW -> 1
        ReadinessLevel.RED -> 2
    }
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(3) { index ->
            Box(
                Modifier
                    .weight(1f)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(
                        if (index == active) level.flagColor()
                        else AutoFitTheme.colors.Ink.copy(alpha = AutoFitTheme.colors.InactiveSegmentAlpha)
                    )
            )
        }
    }
}

/** Big number with a baseline-aligned unit ("84.0 kg"). */
@Composable
fun HeroNumber(number: String, unit: String, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.Bottom) {
        Text(number, style = MaterialTheme.typography.displayLarge)
        Text(
            unit,
            style = MaterialTheme.typography.labelMedium.copy(fontSize = HeroUnitSize),
            modifier = Modifier.padding(start = 6.dp, bottom = 10.dp)
        )
    }
}

/** Thin horizontal rule between sections. */
@Composable
fun SectionDivider(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp).background(AutoFitTheme.colors.Divider))
}

@Preview(showBackground = true)
@Composable
private fun StatsPreview() {
    AutoFitTheme {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            ScreenHeader("Readiness", overline = "Thursday, 17 September", subtitle = "Subtitle")
            Row(horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                StatBlock("+1.7%", "Resting HR")
                StatBlock("-1.5", "RIR delta", valueColor = AutoFitTheme.colors.Moderate)
                StatBlock(null, "Baseline bpm")
            }
            SegmentedFlagBar(ReadinessLevel.YELLOW)
            StepperRow("Target", "2.0", {}, {})
            HeroNumber("2,340", "kg")
        }
    }
}

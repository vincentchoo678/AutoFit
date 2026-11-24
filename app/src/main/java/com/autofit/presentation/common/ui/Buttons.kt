package com.autofit.presentation.common.ui

import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.autofit.presentation.theme.AutoFitTheme

private val ButtonShape = RoundedCornerShape(25.dp)

/** Full-width 50 dp pill. [compact] = small wrap-content pill (e.g. "Connect" on a card). */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    compact: Boolean = false
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = ButtonShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = AutoFitTheme.colors.Ink,
            contentColor = AutoFitTheme.colors.OnInk,
            disabledContainerColor = AutoFitTheme.colors.Fill,
            disabledContentColor = AutoFitTheme.colors.TextDisabled
        ),
        contentPadding = if (compact) PaddingValues(horizontal = 20.dp) else ButtonDefaults.ContentPadding,
        modifier = if (compact) modifier.height(38.dp) else modifier.fillMaxWidth().height(50.dp)
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

/** Outlined 50 dp pill, 1.4 dp Outline stroke. */
@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = ButtonShape,
        border = BorderStroke(1.4.dp, AutoFitTheme.colors.Outline),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = AutoFitTheme.colors.Ink,
            disabledContentColor = AutoFitTheme.colors.TextDisabled
        ),
        modifier = modifier.fillMaxWidth().height(50.dp)
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

/** Test tag of the optional TextAction chevron (profile-today-polish §2.3). */
const val TEXT_ACTION_CHEVRON = "text_action_chevron"

/** Bold Ink text button. */
@Composable
fun TextAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    color: Color = AutoFitTheme.colors.Ink,
    showChevron: Boolean = false
) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        // With the chevron it reads as a link-style button, so it also gets the full 48 dp touch height.
        modifier = modifier.heightIn(min = if (showChevron) 48.dp else 36.dp),
        colors = ButtonDefaults.textButtonColors(
            contentColor = color,
            disabledContentColor = AutoFitTheme.colors.TextDisabled
        )
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge)
        if (showChevron) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                modifier = Modifier.size(18.dp).testTag(TEXT_ACTION_CHEVRON)
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun ButtonsPreview() {
    AutoFitTheme {
        Column(Modifier.padding(20.dp)) {
            PrimaryButton("Choose today's workout", {})
            SecondaryButton("Add exercises", {}, Modifier.padding(top = 8.dp))
            PrimaryButton("Disabled", {}, Modifier.padding(top = 8.dp), enabled = false)
            PrimaryButton("Connect", {}, Modifier.padding(top = 8.dp), compact = true)
            TextAction("Skip for now", {})
        }
    }
}

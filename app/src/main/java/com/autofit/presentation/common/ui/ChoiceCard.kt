package com.autofit.presentation.common.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.autofit.presentation.theme.AutoFitTheme

private val ChoiceCardShape = RoundedCornerShape(14.dp)

/** A full-width single-choice card: bold label, optional description, a 2 dp Ink border when selected. */
@Composable
fun ChoiceCard(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null
) {
    val colors = AutoFitTheme.colors
    Column(
        modifier
            .fillMaxWidth()
            .clip(ChoiceCardShape)
            .background(colors.Fill)
            .border(if (selected) 2.dp else 1.dp, if (selected) colors.Ink else colors.Divider, ChoiceCardShape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(label, style = MaterialTheme.typography.titleSmall)
        if (description != null) Text(description, style = MaterialTheme.typography.bodySmall, color = colors.TextSecondary)
    }
}

/** Whole-number age input (digits only, validated by the caller); shows [error] under the field. */
@Composable
fun AgeField(value: String, onValueChange: (String) -> Unit, error: String?, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text("Age") },
            singleLine = true,
            isError = error != null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = AutoFitTheme.colors.Ink,
                unfocusedBorderColor = AutoFitTheme.colors.Outline,
                errorBorderColor = AutoFitTheme.colors.Fatigued
            ),
            modifier = Modifier.fillMaxWidth()
        )
        if (error != null) Text(error, style = MaterialTheme.typography.labelSmall, color = AutoFitTheme.colors.Fatigued)
    }
}

@Preview(showBackground = true)
@Composable
private fun ChoiceCardPreview() {
    AutoFitTheme {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ChoiceCard("Some experience", selected = true, onClick = {}, description = "I've played sports or tried the gym, but never consistently.")
            ChoiceCard("Returning", selected = false, onClick = {}, description = "I trained consistently before, but not recently.")
            AgeField("15", {}, "AutoFit is designed for ages 16 to 90.", Modifier.fillMaxWidth())
        }
    }
}

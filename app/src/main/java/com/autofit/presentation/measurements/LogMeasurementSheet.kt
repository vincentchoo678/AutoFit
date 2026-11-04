package com.autofit.presentation.measurements

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.autofit.domain.measurements.MeasurementInput
import com.autofit.domain.measurements.MeasurementType
import com.autofit.domain.measurements.parseMeasurement
import com.autofit.presentation.common.ui.AutoFitSheet
import com.autofit.presentation.common.ui.PrimaryButton
import com.autofit.presentation.theme.AutoFitColors
import com.autofit.presentation.theme.AutoFitTheme
import java.util.Locale

/** Log sheet used by Today and the Measurements screen. The date is always "now" (no backdating yet). */
@Composable
fun LogMeasurementSheet(
    type: MeasurementType,
    latest: Double?,
    onSave: (Double) -> Unit,
    onDismiss: () -> Unit
) {
    AutoFitSheet(onDismiss = onDismiss) {
        LogMeasurementContent(type, latest, onSave)
    }
}

@Composable
fun LogMeasurementContent(type: MeasurementType, latest: Double?, onSave: (Double) -> Unit) {
    // Prefilled with the latest value so a small change is a quick edit.
    var text by rememberSaveable(type) { mutableStateOf(latest?.let { String.format(Locale.US, "%.1f", it) }.orEmpty()) }
    var error by rememberSaveable(type) { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Log ${type.label.lowercase()}", style = MaterialTheme.typography.titleLarge)
        OutlinedTextField(
            value = text,
            onValueChange = {
                text = it
                error = null
            },
            singleLine = true,
            isError = error != null,
            suffix = { Text(type.unit) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = AutoFitColors.Ink,
                unfocusedBorderColor = AutoFitColors.Outline,
                errorBorderColor = AutoFitColors.Fatigued
            ),
            modifier = Modifier.fillMaxWidth()
        )
        error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = AutoFitColors.Fatigued) }
        PrimaryButton(
            "Save",
            onClick = {
                when (val result = parseMeasurement(type, text)) {
                    is MeasurementInput.Valid -> onSave(result.value)
                    is MeasurementInput.Invalid -> error = result.message
                }
            },
            modifier = Modifier.padding(top = 4.dp)
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun LogMeasurementPreview() {
    AutoFitTheme {
        Column(Modifier.padding(20.dp)) { LogMeasurementContent(MeasurementType.WEIGHT, 78.4, {}) }
    }
}

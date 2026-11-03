package com.autofit.presentation.readiness

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.autofit.presentation.common.flagColor
import com.autofit.data.healthconnect.HealthConnectManager
import com.autofit.domain.model.HealthConnectAvailability
import com.autofit.domain.model.ReadinessLevel

@Composable
fun ReadinessScreen(
    viewModel: ReadinessViewModel,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // Keyed on the suggestions so a late-arriving value is applied; edits made afterwards are kept
    // because the key only changes when the suggestion itself changes (e.g. after a new workout).
    var targetRir by remember(uiState.suggestedTargetRir) { mutableStateOf(uiState.suggestedTargetRir ?: 2f) }
    var actualRir by remember(uiState.suggestedActualRir) { mutableStateOf(uiState.suggestedActualRir ?: 2f) }

    // The Readiness ViewModel outlives a workout, so re-read the last session whenever we come back.
    LifecycleResumeEffect(Unit) {
        viewModel.refreshSuggestion()
        onPauseOrDispose { }
    }

    // The system permission dialog only ever fires from here, on explicit
    // user tap — never on screen load. This IS the lazy-request behavior.
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = HealthConnectManager.createPermissionRequestContract()
    ) { _ -> viewModel.onPermissionRequestHandled() }

    Column(
        modifier = modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            "Today's Readiness",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )

        if (uiState.showPermissionRequestBanner) {
            HealthConnectPermissionBanner(
                availability = uiState.healthConnectAvailability,
                onConnectClick = { permissionLauncher.launch(HealthConnectManager.REQUIRED_PERMISSIONS) },
                onUseFallbackClick = { viewModel.enableFallbackMode(true) }
            )
        }

        if (uiState.isLoading) {
            Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else {
            uiState.readinessLevel?.let { level ->
                ReadinessStatusCard(
                    level = level,
                    rhrDeviationPercent = uiState.rhrDeviationPercent,
                    rirDelta = uiState.rirDelta,
                    usedFallback = uiState.usedFallback,
                    reasoning = uiState.reasoning,
                    consecutiveRedFlags = uiState.consecutiveRedFlags
                )
            }

            RirInputSection(
                targetRir = targetRir,
                actualRir = actualRir,
                suggestionLabel = uiState.suggestionLabel ?: "No recent workout data: adjust manually.",
                onTargetRirChange = { targetRir = it },
                onActualRirChange = { actualRir = it },
                onEvaluateClick = { viewModel.evaluateTodayReadiness(targetRir, actualRir) },
                buttonLabel = if (uiState.hasEvaluatedToday) "Re-evaluate" else "Evaluate Readiness"
            )

            if (uiState.isFallbackModeEnabled) {
                FilterChip(
                    selected = true,
                    onClick = { viewModel.enableFallbackMode(false) },
                    label = { Text("RIR-only mode active — tap to re-enable Health Connect") }
                )
            }

            uiState.errorMessage?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun HealthConnectPermissionBanner(
    availability: HealthConnectAvailability,
    onConnectClick: () -> Unit,
    onUseFallbackClick: () -> Unit
) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val message = when (availability) {
                HealthConnectAvailability.NotInstalled ->
                    "Install Health Connect to enable smarter, RHR-based readiness tracking."
                HealthConnectAvailability.UpdateRequired ->
                    "Update Health Connect to enable RHR-based readiness tracking."
                HealthConnectAvailability.PermissionsNotGranted ->
                    "Connect Health Connect to read your resting heart rate for smarter readiness tracking."
                HealthConnectAvailability.Available -> null
            }

            message?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (availability == HealthConnectAvailability.PermissionsNotGranted) {
                    Button(onClick = onConnectClick) { Text("Connect") }
                }
                TextButton(onClick = onUseFallbackClick) { Text("Use RIR-only mode") }
            }
        }
    }
}

@Composable
private fun ReadinessStatusCard(
    level: ReadinessLevel,
    rhrDeviationPercent: Float?,
    rirDelta: Float?,
    usedFallback: Boolean,
    reasoning: String,
    consecutiveRedFlags: Int
) {
    val color = level.flagColor()
    val (label, icon) = when (level) {
        ReadinessLevel.GREEN -> "Fully Recovered" to Icons.Filled.CheckCircle
        ReadinessLevel.YELLOW -> "Moderate Fatigue" to Icons.Filled.Warning
        ReadinessLevel.RED -> "Fatigued" to Icons.Filled.Error
    }

    Card(colors = CardDefaults.cardColors(containerColor = color.copy(alpha = 0.12f))) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(icon, contentDescription = label, tint = color)
                Text(label, style = MaterialTheme.typography.titleLarge, color = color, fontWeight = FontWeight.Bold)
            }

            if (usedFallback) {
                Text("RIR-only mode (no wearable data)", style = MaterialTheme.typography.labelMedium)
            } else if (rhrDeviationPercent != null) {
                Text(
                    "RHR deviation: ${"%.1f".format(rhrDeviationPercent)}% vs 7-day baseline",
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            rirDelta?.let {
                Text("RIR delta: ${"%.1f".format(it)}", style = MaterialTheme.typography.bodyMedium)
            }

            Text(reasoning, style = MaterialTheme.typography.bodySmall)

            if (consecutiveRedFlags >= 2) {
                Text(
                    "⚠ $consecutiveRedFlags consecutive fatigued sessions — deload recommended",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun RirInputSection(
    targetRir: Float,
    actualRir: Float,
    suggestionLabel: String,
    onTargetRirChange: (Float) -> Unit,
    onActualRirChange: (Float) -> Unit,
    onEvaluateClick: () -> Unit,
    buttonLabel: String
) {
    Card {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column {
                Text("Session RIR", style = MaterialTheme.typography.titleMedium)
                Text(
                    suggestionLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            RirStepper(label = "Target RIR", value = targetRir, onValueChange = onTargetRirChange)
            RirStepper(label = "Actual RIR achieved", value = actualRir, onValueChange = onActualRirChange)
            Button(onClick = onEvaluateClick, modifier = Modifier.fillMaxWidth()) {
                Text(buttonLabel)
            }
        }
    }
}

@Composable
private fun RirStepper(label: String, value: Float, onValueChange: (Float) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { onValueChange((value - 0.5f).coerceAtLeast(0f)) }) { Text("−") }
            Text("%.1f".format(value), modifier = Modifier.padding(horizontal = 8.dp))
            IconButton(onClick = { onValueChange((value + 0.5f).coerceAtMost(5f)) }) { Text("+") }
        }
    }
}

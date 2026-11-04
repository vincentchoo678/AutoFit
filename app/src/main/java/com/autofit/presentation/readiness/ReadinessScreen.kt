package com.autofit.presentation.readiness

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.autofit.AutoFitApplication
import com.autofit.BuildConfig
import com.autofit.data.healthconnect.DebugRhrSeeder
import com.autofit.data.healthconnect.HealthConnectManager
import com.autofit.data.healthconnect.SeedResult
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
import com.autofit.domain.model.HealthConnectAvailability
import com.autofit.domain.model.ReadinessLevel
import com.autofit.domain.workout.classifyRhrDeviation
import com.autofit.domain.workout.classifyRirDelta
import com.autofit.presentation.common.flagColor
import com.autofit.presentation.common.format.formatSignedDelta
import com.autofit.presentation.common.format.formatSignedPercent
import com.autofit.presentation.common.ui.AppCard
import com.autofit.presentation.common.ui.FlagCard
import com.autofit.presentation.common.ui.FlagPill
import com.autofit.presentation.common.ui.InkCard
import com.autofit.presentation.common.ui.OutlinedPill
import com.autofit.presentation.common.ui.PrimaryButton
import com.autofit.presentation.common.ui.ScreenHeader
import com.autofit.presentation.common.ui.SecondaryButton
import com.autofit.presentation.common.ui.SegmentedFlagBar
import com.autofit.presentation.common.ui.StatBlock
import com.autofit.presentation.common.ui.StatusDotLine
import com.autofit.presentation.common.ui.StepperRow
import com.autofit.presentation.common.ui.TextAction
import com.autofit.presentation.theme.AutoFitColors
import com.autofit.presentation.theme.AutoFitTheme
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val OverlineFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH)

@Composable
fun ReadinessScreen(
    viewModel: ReadinessViewModel,
    onOpenProfile: () -> Unit,
    onChooseWorkout: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // Keyed on the suggestions so a late-arriving value is applied; edits made afterwards are kept
    // because the key only changes when the suggestion itself changes (e.g. after a new workout).
    // rememberSaveable (not remember) so a rotation does not reset what the user typed in.
    var targetRir by rememberSaveable(uiState.suggestedTargetRir) { mutableFloatStateOf(uiState.suggestedTargetRir ?: 2f) }
    var actualRir by rememberSaveable(uiState.suggestedActualRir) { mutableFloatStateOf(uiState.suggestedActualRir ?: 2f) }

    // The Readiness ViewModel outlives a workout, so re-read the last session whenever we come back.
    LifecycleResumeEffect(Unit) {
        viewModel.refreshSuggestion()
        onPauseOrDispose { }
    }

    // The system permission dialog only ever fires from here, on explicit
    // user tap, never on screen load. This IS the lazy-request behavior.
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = HealthConnectManager.createPermissionRequestContract()
    ) { _ -> viewModel.onPermissionRequestHandled() }

    ReadinessContent(
        state = uiState,
        targetRir = targetRir,
        actualRir = actualRir,
        today = LocalDate.now(),
        onTargetRirChange = { targetRir = it },
        onActualRirChange = { actualRir = it },
        onConnectClick = { permissionLauncher.launch(HealthConnectManager.REQUIRED_PERMISSIONS) },
        onSkipHealthConnect = { viewModel.enableFallbackMode(true) },
        onUseHealthConnectAgain = { viewModel.enableFallbackMode(false) },
        onEvaluate = { viewModel.evaluateTodayReadiness(targetRir, actualRir) },
        onOpenProfile = onOpenProfile,
        onChooseWorkout = onChooseWorkout,
        // Debug builds only: the Health Connect test-data card. Null in release, so nothing is composed.
        debugContent = if (BuildConfig.DEBUG) {
            { DebugSeederHost(availability = uiState.healthConnectAvailability, onChanged = viewModel::onPermissionRequestHandled) }
        } else {
            null
        },
        modifier = modifier
    )
}

/** Stateless: everything comes from [state] and the callbacks, so previews can drive every mockup state. */
@Composable
fun ReadinessContent(
    state: ReadinessUiState,
    targetRir: Float,
    actualRir: Float,
    today: LocalDate,
    onTargetRirChange: (Float) -> Unit,
    onActualRirChange: (Float) -> Unit,
    onConnectClick: () -> Unit,
    onSkipHealthConnect: () -> Unit,
    onUseHealthConnectAgain: () -> Unit,
    onEvaluate: () -> Unit,
    onOpenProfile: () -> Unit,
    onChooseWorkout: () -> Unit,
    modifier: Modifier = Modifier,
    debugContent: (@Composable () -> Unit)? = null
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        Row(verticalAlignment = Alignment.Top) {
            ScreenHeader(
                title = "Readiness",
                overline = today.format(OverlineFormat),
                modifier = Modifier.weight(1f)
            )
            TextAction("Profile", onClick = onOpenProfile)
        }

        if (state.showPermissionRequestBanner) {
            HealthConnectCard(
                availability = state.healthConnectAvailability,
                onConnectClick = onConnectClick,
                onSkip = onSkipHealthConnect
            )
        }

        if (state.isLoading) {
            Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = AutoFitColors.Ink, trackColor = AutoFitColors.Divider)
            }
        } else {
            val level = state.readinessLevel
            if (level == null) {
                AppCard {
                    Text("Not evaluated yet", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Until you evaluate, today's workout holds your loads (Yellow).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = AutoFitColors.TextBody,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            } else {
                val deload = isDeload(level, state.consecutiveRedFlags)
                StateCard(level, state)
                StatsRow(state, level)
                PrescriptionCard(level, state.consecutiveRedFlags)
                if (deload) {
                    AppCard {
                        Text(deloadVolumeTitle(), style = MaterialTheme.typography.titleMedium)
                        Text(
                            deloadExplanation(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = AutoFitColors.TextBody,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
            }

            RirSection(
                targetRir = targetRir,
                actualRir = actualRir,
                suggestionLabel = state.suggestionLabel ?: "No recent workout data: adjust manually.",
                onTargetRirChange = onTargetRirChange,
                onActualRirChange = onActualRirChange
            )

            state.errorMessage?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (level == null) {
                    PrimaryButton("Evaluate readiness", onClick = onEvaluate)
                } else {
                    SecondaryButton("Re-evaluate", onClick = onEvaluate)
                    PrimaryButton(
                        if (isDeload(level, state.consecutiveRedFlags)) "Start deload session" else "Choose today's workout",
                        onClick = onChooseWorkout
                    )
                }
                // Before evaluation the workout is still reachable (it holds loads at Yellow), as before.
                if (level == null) {
                    SecondaryButton("Choose today's workout", onClick = onChooseWorkout)
                }
            }

            if (state.isFallbackModeEnabled) {
                TextAction("RIR-only mode on. Use Health Connect again", onClick = onUseHealthConnectAgain)
            } else if (state.healthConnectAvailability == HealthConnectAvailability.Available) {
                StatusDotLine("Health Connect syncing resting heart rate", AutoFitColors.Recovered)
            }

            debugContent?.invoke()
        }
    }
}

@Composable
private fun HealthConnectCard(
    availability: HealthConnectAvailability,
    onConnectClick: () -> Unit,
    onSkip: () -> Unit
) {
    AppCard {
        when (availability) {
            HealthConnectAvailability.NotInstalled ->
                Text("Install Health Connect to enable smarter, RHR-based readiness tracking.", style = MaterialTheme.typography.bodyMedium)
            HealthConnectAvailability.UpdateRequired ->
                Text("Update Health Connect to enable RHR-based readiness tracking.", style = MaterialTheme.typography.bodyMedium)
            else -> {
                Text("Connect your heart rate data", style = MaterialTheme.typography.titleMedium)
                Text(
                    "AutoFit spots fatigue earlier with resting heart rate. Without it, readiness uses the reps you leave in reserve.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AutoFitColors.TextBody,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
        Row(
            modifier = Modifier.padding(top = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (availability == HealthConnectAvailability.PermissionsNotGranted) {
                PrimaryButton("Connect", onClick = onConnectClick, compact = true)
            }
            TextAction("Skip for now", onClick = onSkip)
        }
    }
}

@Composable
private fun StateCard(level: ReadinessLevel, state: ReadinessUiState) {
    FlagCard(level) {
        SegmentedFlagBar(level)
        Text(
            stateHeadline(level),
            style = MaterialTheme.typography.headlineMedium,
            color = level.flagColor(),
            modifier = Modifier.padding(top = 16.dp)
        )
        Text(
            stateBody(level),
            style = MaterialTheme.typography.bodyMedium,
            color = AutoFitColors.TextBody,
            modifier = Modifier.padding(top = 4.dp)
        )
        Row(
            modifier = Modifier.padding(top = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FlagPill(level)
            if (level == ReadinessLevel.RED && state.consecutiveRedFlags >= 2) {
                Text(
                    "${state.consecutiveRedFlags} fatigued sessions in a row",
                    style = MaterialTheme.typography.labelSmall
                )
            }
            // No green streak caption: the app does not track one.
            if (state.usedFallback) OutlinedPill("RIR-only mode")
        }
    }
}

@Composable
private fun StatsRow(state: ReadinessUiState, level: ReadinessLevel) {
    // A value only takes a flag colour when that signal's OWN classification is Yellow/Red.
    fun tint(signal: ReadinessLevel): Color =
        if (signal == ReadinessLevel.GREEN) AutoFitColors.Ink else signal.flagColor()

    val rhr = state.rhrDeviationPercent
    val rir = state.rirDelta
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
        StatBlock(
            value = rhr?.let { formatSignedPercent(it.toDouble()) },
            label = "Resting HR",
            valueColor = rhr?.let { tint(classifyRhrDeviation(it)) } ?: AutoFitColors.Ink
        )
        StatBlock(
            value = rir?.let { formatSignedDelta(it.toDouble()) },
            label = "RIR delta",
            valueColor = rir?.let { tint(classifyRirDelta(it)) } ?: AutoFitColors.Ink
        )
        // Baseline is only known right after an evaluation (it is not stored), so it may be "--".
        StatBlock(value = state.baselineBpm?.toString(), label = "Baseline bpm")
    }
}

@Composable
private fun PrescriptionCard(level: ReadinessLevel, consecutiveRedFlags: Int) {
    InkCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Today's prescription", style = MaterialTheme.typography.labelSmall, color = AutoFitColors.TextDisabled)
                Text(
                    prescriptionHeadline(level, consecutiveRedFlags),
                    style = MaterialTheme.typography.titleLarge.copy(fontSize = 21.sp),
                    color = AutoFitColors.OnInk,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            Box(Modifier.size(8.dp).clip(CircleShape).background(level.flagColor()))
        }
    }
}

@Composable
private fun RirSection(
    targetRir: Float,
    actualRir: Float,
    suggestionLabel: String,
    onTargetRirChange: (Float) -> Unit,
    onActualRirChange: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column {
            Text("Session RIR", style = MaterialTheme.typography.titleMedium)
            Text(suggestionLabel, style = MaterialTheme.typography.labelSmall)
        }
        StepperRow(
            label = "Target",
            valueText = String.format(Locale.US, "%.1f", targetRir),
            onMinus = { onTargetRirChange((targetRir - 0.5f).coerceAtLeast(0f)) },
            onPlus = { onTargetRirChange((targetRir + 0.5f).coerceAtMost(5f)) },
            minusEnabled = targetRir > 0f,
            plusEnabled = targetRir < 5f
        )
        StepperRow(
            label = "Achieved",
            valueText = String.format(Locale.US, "%.1f", actualRir),
            onMinus = { onActualRirChange((actualRir - 0.5f).coerceAtLeast(0f)) },
            onPlus = { onActualRirChange((actualRir + 0.5f).coerceAtMost(5f)) },
            minusEnabled = actualRir > 0f,
            plusEnabled = actualRir < 5f
        )
    }
}

// ---- Previews: one per mockup state, fake UiState values ----

private val PreviewDay: LocalDate = LocalDate.of(2026, 9, 17)

@Composable
private fun PreviewHost(state: ReadinessUiState) {
    AutoFitTheme {
        ReadinessContent(
            state = state, targetRir = 2f, actualRir = 2.5f, today = PreviewDay,
            onTargetRirChange = {}, onActualRirChange = {}, onConnectClick = {}, onSkipHealthConnect = {},
            onUseHealthConnectAgain = {}, onEvaluate = {}, onOpenProfile = {}, onChooseWorkout = {}
        )
    }
}

private val PreviewBase = ReadinessUiState(
    isLoading = false,
    healthConnectAvailability = HealthConnectAvailability.Available,
    suggestionLabel = "Based on your last workout: Push A, 15 Sep 2026"
)

@Preview(showBackground = true, heightDp = 900)
@Composable
private fun ReadinessGreenPreview() = PreviewHost(
    PreviewBase.copy(
        hasEvaluatedToday = true, readinessLevel = ReadinessLevel.GREEN,
        rhrDeviationPercent = 1.7f, rirDelta = 0.5f, baselineBpm = 60
    )
)

@Preview(showBackground = true, heightDp = 1000)
@Composable
private fun ReadinessRedDeloadPreview() = PreviewHost(
    PreviewBase.copy(
        hasEvaluatedToday = true, readinessLevel = ReadinessLevel.RED, consecutiveRedFlags = 2,
        rhrDeviationPercent = 8.4f, rirDelta = -1.5f, baselineBpm = 58
    )
)

@Preview(showBackground = true, heightDp = 1000)
@Composable
private fun ReadinessRirOnlyYellowPreview() = PreviewHost(
    PreviewBase.copy(
        healthConnectAvailability = HealthConnectAvailability.PermissionsNotGranted,
        showPermissionRequestBanner = true, hasEvaluatedToday = true, readinessLevel = ReadinessLevel.YELLOW,
        usedFallback = true, rirDelta = -0.5f
    )
)

@Preview(showBackground = true, heightDp = 800)
@Composable
private fun ReadinessNotEvaluatedPreview() = PreviewHost(PreviewBase)

// ---- Debug-only Health Connect test-data card (only composed when BuildConfig.DEBUG) ----

/** A tapped preset waiting for the write permission; null bpm = "Clear". */
private data class PendingSeed(val bpm: Long?)

/**
 * Stateful host: lives outside the ViewModel on purpose (test tooling, no UiState pollution). It takes the
 * seeder from the Application, requests write access through the same Health Connect permission contract
 * as the Connect button, and runs the pending action once the write permission is granted.
 */
@Composable
private fun DebugSeederHost(availability: HealthConnectAvailability, onChanged: () -> Unit) {
    val context = LocalContext.current
    val seeder = remember { (context.applicationContext as AutoFitApplication).debugRhrSeeder }
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    var pending by remember { mutableStateOf<PendingSeed?>(null) }

    suspend fun run(action: PendingSeed) {
        busy = true
        val outcome: SeedResult = if (action.bpm == null) seeder.clear() else seeder.seed(action.bpm)
        result = outcome.message
        busy = false
        onChanged() // refresh Health Connect availability; the user then taps Evaluate as normal
    }

    val launcher = rememberLauncherForActivityResult(
        contract = HealthConnectManager.createPermissionRequestContract()
    ) { granted ->
        val action = pending
        pending = null
        if (action != null) {
            if (DebugRhrSeeder.WRITE_PERMISSION in granted) scope.launch { run(action) }
            else result = "Write permission not granted."
        }
    }

    fun request(action: PendingSeed) {
        scope.launch {
            if (seeder.hasWritePermission()) {
                run(action)
            } else {
                pending = action
                launcher.launch(HealthConnectManager.REQUIRED_PERMISSIONS + DebugRhrSeeder.WRITE_PERMISSION)
            }
        }
    }

    val unavailable = availability == HealthConnectAvailability.NotInstalled ||
        availability == HealthConnectAvailability.UpdateRequired
    DebugSeederCard(
        enabled = !unavailable && !busy,
        caption = if (unavailable) "Health Connect isn't available on this device." else null,
        resultLine = result,
        onGreen = { request(PendingSeed(61)) },
        onYellow = { request(PendingSeed(63)) },
        onRed = { request(PendingSeed(65)) },
        onClear = { request(PendingSeed(null)) }
    )
}

/** Stateless card. The baseline is 7 days at 60 bpm, so 61/63/65 bpm = +1.7% / +5% / +8.3%. */
@Composable
private fun DebugSeederCard(
    enabled: Boolean,
    caption: String?,
    resultLine: String?,
    onGreen: () -> Unit,
    onYellow: () -> Unit,
    onRed: () -> Unit,
    onClear: () -> Unit
) {
    AppCard {
        Text("Test data (debug)", style = MaterialTheme.typography.titleMedium)
        Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryButton("Green: today 61 bpm (+1.7%)", onClick = onGreen, enabled = enabled)
            SecondaryButton("Yellow: today 63 bpm (+5%)", onClick = onYellow, enabled = enabled)
            SecondaryButton("Red: today 65 bpm (+8.3%)", onClick = onRed, enabled = enabled)
            SecondaryButton("Clear", onClick = onClear, enabled = enabled)
        }
        (caption ?: resultLine)?.let {
            Text(it, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 10.dp))
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun DebugSeederCardPreview() {
    AutoFitTheme {
        Column(Modifier.padding(20.dp)) {
            DebugSeederCard(true, null, "Seeded 8 readings", {}, {}, {}, {})
        }
    }
}

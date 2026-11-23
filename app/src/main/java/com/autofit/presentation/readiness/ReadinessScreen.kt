package com.autofit.presentation.readiness

import android.content.res.Configuration
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.autofit.presentation.common.TestTags
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import com.autofit.domain.model.HealthConnectAvailability
import com.autofit.domain.model.ReadinessLevel
import com.autofit.domain.readiness.Assessment
import com.autofit.domain.workout.classifyRhrDeviation
import com.autofit.domain.workout.classifyRirDelta
import com.autofit.presentation.common.BackTopAppBar
import com.autofit.presentation.common.EffortWording
import com.autofit.presentation.common.LocalDemoLabel
import com.autofit.presentation.common.LocalSimplifiedMode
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
import com.autofit.presentation.common.ui.TextAction
import com.autofit.presentation.theme.AutoFitTheme
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val OverlineFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH)

@Composable
fun ReadinessScreen(
    viewModel: ReadinessViewModel,
    onBack: () -> Unit,
    onChooseWorkout: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    // Assessing is free (it saves nothing), so re-read whenever the screen comes back, e.g. after a workout.
    LifecycleResumeEffect(Unit) {
        viewModel.refresh()
        onPauseOrDispose { }
    }

    // The system permission dialog only ever fires from here, on explicit
    // user tap, never on screen load. This IS the lazy-request behavior.
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = HealthConnectManager.createPermissionRequestContract()
    ) { _ -> viewModel.onPermissionRequestHandled() }

    ReadinessContent(
        state = uiState,
        today = LocalDate.now(),
        onConnectClick = { permissionLauncher.launch(HealthConnectManager.REQUIRED_PERMISSIONS) },
        onSkipHealthConnect = { viewModel.enableFallbackMode(true) },
        onUseHealthConnectAgain = { viewModel.enableFallbackMode(false) },
        onBack = onBack,
        onChooseWorkout = onChooseWorkout,
        onCheckIn = viewModel::onCheckIn,
        // Debug builds only: the Health Connect test-data card. Null in release, so nothing is composed.
        debugContent = if (BuildConfig.DEBUG) {
            { DebugSeederHost(availability = uiState.healthConnectAvailability, onChanged = viewModel::onPermissionRequestHandled) }
        } else {
            null
        },
        modifier = modifier
    )
}

/** Stateless read-only "why" page: everything comes from [state], so previews can drive every state. */
@Composable
fun ReadinessContent(
    state: ReadinessUiState,
    today: LocalDate,
    onConnectClick: () -> Unit,
    onSkipHealthConnect: () -> Unit,
    onUseHealthConnectAgain: () -> Unit,
    onBack: () -> Unit,
    onChooseWorkout: () -> Unit,
    modifier: Modifier = Modifier,
    onCheckIn: (com.autofit.domain.model.CheckIn) -> Unit = {},
    debugContent: (@Composable () -> Unit)? = null
) {
    Column(modifier.fillMaxSize()) {
    BackTopAppBar(title = "Readiness", onBack = onBack)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        com.autofit.presentation.common.DemoBanner()
        // The date sits under the bar as a small caption (the old header's overline).
        Text(today.format(OverlineFormat), style = MaterialTheme.typography.labelMedium)

        if (state.showPermissionRequestBanner) {
            HealthConnectCard(
                availability = state.healthConnectAvailability,
                onConnectClick = onConnectClick,
                onSkip = onSkipHealthConnect
            )
        }

        val assessment = state.assessment
        if (state.isLoading || assessment == null) {
            Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = AutoFitTheme.colors.Ink, trackColor = AutoFitTheme.colors.Divider)
            }
        } else {
            val level = assessment.level
            StateCard(level, assessment)
            if (assessment.isDeload && !(LocalSimplifiedMode.current && assessment.redFromSelfReportOnly)) {
                AppCard(Modifier.testTag(TestTags.READINESS_DELOAD_CARD)) {
                    Text(deloadVolumeTitle(), style = MaterialTheme.typography.titleMedium)
                    Text(
                        deloadExplanation(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = AutoFitTheme.colors.TextBody,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }

            BasedOnCard(state, assessment)

            // Today's answer; changeable until today's workout is finished.
            if (state.canEditCheckIn || assessment.checkIn != null) {
                AppCard {
                    Text("How you feel today", style = MaterialTheme.typography.titleMedium)
                    Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        assessment.checkIn?.let {
                            Text(
                                "You said: ${com.autofit.domain.readiness.checkInWording(it)}",
                                style = MaterialTheme.typography.bodyMedium, color = AutoFitTheme.colors.TextBody
                            )
                        }
                        if (state.canEditCheckIn) {
                            com.autofit.presentation.common.ui.CheckInChips(selected = assessment.checkIn, onSelect = onCheckIn)
                        }
                    }
                }
            }

            PrimaryButton(
                if (assessment.isDeload && !(LocalSimplifiedMode.current && assessment.redFromSelfReportOnly)) "Start deload session" else "Choose today's workout",
                onClick = onChooseWorkout,
                modifier = Modifier.testTag(TestTags.READINESS_PRIMARY)
            )

            if (state.isFallbackModeEnabled) {
                TextAction(
                    if (LocalSimplifiedMode.current) EffortWording.EFFORT_ONLY_ACTION else "RIR-only mode on. Use Health Connect again",
                    onClick = onUseHealthConnectAgain
                )
            } else if (state.healthConnectAvailability == HealthConnectAvailability.Available) {
                StatusDotLine("Health Connect syncing resting heart rate", AutoFitTheme.colors.Recovered)
            }

            RecentReadinessSection(state.history, today)

            debugContent?.invoke()
        }
    }
    }
}

/** The saved days, newest first. Read only; one merged TalkBack description per row. */
@Composable
private fun RecentReadinessSection(history: List<com.autofit.domain.model.DailyReadinessRecord>, today: LocalDate) {
    val simplified = LocalSimplifiedMode.current
    val rows = remember(history, today, simplified) { readinessHistoryRows(history, today, simplified) }
    // The same flag DemoBanner reads: demo results are never saved, so say that instead of "after your first workout".
    val emptyText = readinessHistoryEmptyText(demoActive = LocalDemoLabel.current != null, hasRows = rows.isNotEmpty())
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Recent readiness", style = MaterialTheme.typography.titleMedium)
        if (emptyText != null) {
            Text(emptyText, style = MaterialTheme.typography.bodyMedium, color = AutoFitTheme.colors.TextBody)
        } else {
            rows.forEach { row -> RecentReadinessRow(row) }
        }
    }
}

@Composable
private fun RecentReadinessRow(row: ReadinessHistoryRow) {
    Column(
        Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) { contentDescription = row.talkBackText() },
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(row.level.flagColor()))
            Text(row.dateLabel, style = MaterialTheme.typography.titleSmall)
            Text(row.levelWord, style = MaterialTheme.typography.bodyMedium, color = row.level.flagColor())
            if (row.isDeload) OutlinedPill("Deload")
        }
        Text(
            "${row.reason}. ${row.effect}",
            style = MaterialTheme.typography.bodySmall,
            color = AutoFitTheme.colors.TextBody,
            modifier = Modifier.padding(start = 18.dp)
        )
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
                    color = AutoFitTheme.colors.TextBody,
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
private fun StateCard(level: ReadinessLevel, assessment: Assessment) {
    FlagCard(level) {
        SegmentedFlagBar(level)
        Text(
            stateHeadline(level, assessment.hasData),
            style = MaterialTheme.typography.headlineMedium,
            color = level.flagColor(),
            modifier = Modifier.padding(top = 16.dp).testTag(TestTags.READINESS_HEADLINE)
        )
        // What it means for loads today: the same line Today shows (replaces the separate prescription card).
        Text(
            prescriptionHeadline(
                level, assessment.consecutiveReds, LocalSimplifiedMode.current && assessment.redFromSelfReportOnly,
                // Rule 8 (no-data wording); simplified beginners still progress on a no-data Yellow.
                hasData = assessment.hasData || LocalSimplifiedMode.current
            ),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(top = 4.dp)
        )
        Text(
            stateBody(level),
            style = MaterialTheme.typography.bodyMedium,
            color = AutoFitTheme.colors.TextBody,
            modifier = Modifier.padding(top = 4.dp)
        )
        Row(
            modifier = Modifier.padding(top = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FlagPill(level)
            if (level == ReadinessLevel.RED && assessment.consecutiveReds >= 2) {
                Text(
                    streakPillText(assessment.consecutiveReds),
                    style = MaterialTheme.typography.labelSmall
                )
            }
            // No green streak caption: the app does not track one.
            if (assessment.rhrDeviationPct == null && assessment.rirDelta != null) OutlinedPill(if (LocalSimplifiedMode.current) EffortWording.EFFORT_ONLY_PILL else "RIR-only mode")
        }
    }
}

/** "Based on": which signals produced the flag. Each row has a dot in that signal's own flag colour. */
@Composable
private fun BasedOnCard(state: ReadinessUiState, assessment: Assessment) {
    val rhr = assessment.rhrDeviationPct
    val rir = assessment.rirDelta
    val hcReading = state.healthConnectAvailability == HealthConnectAvailability.Available && !state.isFallbackModeEnabled
    AppCard {
        Text("Based on", style = MaterialTheme.typography.titleMedium)
        Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            StatusDotLine(
                text = rhrBasedOnText(rhr, assessment.baselineBpm, hcReading),
                dotColor = rhr?.let { classifyRhrDeviation(it).flagColor() } ?: AutoFitTheme.colors.TextDisabled,
                textColor = AutoFitTheme.colors.TextBody
            )
            StatusDotLine(
                text = if (LocalSimplifiedMode.current) {
                    EffortWording.lastSessionEffort(assessment.lastEffort, rir, assessment.lastSessionDate, assessment.lastSessionName)
                } else {
                    rirBasedOnText(rir, assessment.lastSessionDate, assessment.lastSessionName)
                },
                dotColor = rir?.let { classifyRirDelta(it).flagColor() } ?: AutoFitTheme.colors.TextDisabled,
                textColor = AutoFitTheme.colors.TextBody
            )
            if (!assessment.hasData) {
                Text(NOT_ENOUGH_DATA_TEXT, style = MaterialTheme.typography.bodyMedium, color = AutoFitTheme.colors.TextBody)
            }
        }
    }
}

// ---- Previews: one per state, fake UiState values ----

private val PreviewDay: LocalDate = LocalDate.of(2026, 9, 17)

@Composable
private fun PreviewHost(state: ReadinessUiState) {
    AutoFitTheme {
        ReadinessContent(
            state = state, today = PreviewDay, onConnectClick = {}, onSkipHealthConnect = {},
            onUseHealthConnectAgain = {}, onBack = {}, onChooseWorkout = {}
        )
    }
}

private fun assessment(
    level: ReadinessLevel,
    rhr: Float? = null,
    baseline: Int? = null,
    rir: Float? = null,
    reds: Int = 0
) = Assessment(
    level = level, rhrDeviationPct = rhr, baselineBpm = baseline, todayBpm = null, rirDelta = rir,
    lastSessionDate = rir?.let { PreviewDay.minusDays(2) }, lastSessionName = rir?.let { "Push A" },
    consecutiveReds = reds, isDeload = reds >= 2, reasons = emptyList()
)

private val PreviewBase = ReadinessUiState(isLoading = false, healthConnectAvailability = HealthConnectAvailability.Available)

@Preview(name = "Dark", showBackground = true, backgroundColor = 0xFF0B0B0B, uiMode = Configuration.UI_MODE_NIGHT_YES, heightDp = 1000)
@Preview(showBackground = true, heightDp = 1000)
@Composable
private fun ReadinessGreenPreview() = PreviewHost(
    PreviewBase.copy(assessment = assessment(ReadinessLevel.GREEN, rhr = 1.7f, baseline = 60, rir = 0.5f))
)

@Preview(name = "Dark", showBackground = true, backgroundColor = 0xFF0B0B0B, uiMode = Configuration.UI_MODE_NIGHT_YES, heightDp = 1100)
@Preview(showBackground = true, heightDp = 1100)
@Composable
private fun ReadinessRedDeloadPreview() = PreviewHost(
    PreviewBase.copy(assessment = assessment(ReadinessLevel.RED, rhr = 8.4f, baseline = 58, rir = -1.5f, reds = 2))
)

@Preview(showBackground = true, heightDp = 1100)
@Composable
private fun ReadinessRirOnlyYellowPreview() = PreviewHost(
    PreviewBase.copy(
        healthConnectAvailability = HealthConnectAvailability.PermissionsNotGranted,
        showPermissionRequestBanner = true,
        assessment = assessment(ReadinessLevel.YELLOW, rir = -0.5f)
    )
)

@Preview(showBackground = true, heightDp = 900)
@Composable
private fun ReadinessNotEnoughDataPreview() = PreviewHost(
    PreviewBase.copy(assessment = assessment(ReadinessLevel.YELLOW))
)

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
        onChanged() // refresh Health Connect availability; the screen re-assesses by itself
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

/** Shown under the demo buttons. Debug builds only; the release build is not used for the demo. */
internal const val DEMO_TOOLS_HELP =
    "Seeds 7 days of resting heart rate at 60 bpm plus today's value. Readiness updates automatically. " +
        "A deload needs two finished workouts on Red days."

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
        Text("Demo tools (debug build)", style = MaterialTheme.typography.titleMedium)
        Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryButton("Green: today 61 bpm (+1.7%)", onClick = onGreen, enabled = enabled)
            SecondaryButton("Yellow: today 63 bpm (+5%)", onClick = onYellow, enabled = enabled)
            SecondaryButton("Red: today 65 bpm (+8.3%)", onClick = onRed, enabled = enabled)
            SecondaryButton("Clear", onClick = onClear, enabled = enabled)
        }
        (caption ?: resultLine)?.let {
            Text(it, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 10.dp))
        }
        Text(DEMO_TOOLS_HELP, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 10.dp))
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

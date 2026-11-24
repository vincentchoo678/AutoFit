package com.autofit.presentation.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import android.content.Intent
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.autofit.presentation.common.ui.TextAction
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.autofit.presentation.common.TestTags
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.settings.AppSettings
import com.autofit.domain.settings.SettingsRepository
import com.autofit.domain.settings.ThemeChoice
import com.autofit.domain.settings.togglePlate
import com.autofit.presentation.common.BackTopAppBar
import com.autofit.presentation.common.ui.ChoiceChip
import com.autofit.presentation.common.ui.ScreenHeader
import com.autofit.presentation.common.ui.SectionDivider
import com.autofit.presentation.common.ui.StepperRow
import com.autofit.domain.workout.formatClock
import com.autofit.presentation.theme.AutoFitTheme
import com.autofit.presentation.workout.formatPlate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Debug-only AI evaluation row. [message] is the last result ("Saved ai_eval_... (n OK of 36)"). */
data class AiEvalUi(val planned: Int, val running: Boolean = false, val generation: Int = 0, val message: String? = null)

class SettingsViewModel(
    private val repository: SettingsRepository,
    /** Debug builds only; null in release (no Demo mode section). */
    private val demoController: com.autofit.domain.readiness.DemoScenarioController? = null,
    private val loadPreview: com.autofit.domain.readiness.LoadScenarioPreviewUseCase? = null,
    /** Debug builds only; both null in release (no "Run AI evaluation" row). */
    private val evaluation: com.autofit.domain.evaluation.RunAiEvaluationUseCase? = null,
    private val evaluationWriter: com.autofit.domain.evaluation.EvaluationReportWriter? = null
) : ViewModel() {
    private val _aiEval = MutableStateFlow(
        if (evaluation != null && evaluationWriter != null) AiEvalUi(planned = evaluation.plannedGenerations) else null
    )
    val aiEval: StateFlow<AiEvalUi?> = _aiEval.asStateFlow()
    private var evalJob: kotlinx.coroutines.Job? = null

    /** Runs the debug evaluation. It never saves a routine or changes user data; only the two report files are written. */
    fun startEvaluation() {
        val run = evaluation ?: return
        val writer = evaluationWriter ?: return
        if (evalJob?.isActive == true) return
        val rows = mutableListOf<com.autofit.domain.evaluation.EvalRow>()
        _aiEval.value = AiEvalUi(planned = run.plannedGenerations, running = true)
        evalJob = viewModelScope.launch {
            val result = try {
                run(
                    onProgress = { g, t -> _aiEval.value = AiEvalUi(planned = t, running = true, generation = g) },
                    onRow = { rows += it }
                )
            } catch (e: kotlinx.coroutines.CancellationException) {
                // Cancel (or leaving Settings): keep what was measured so far, then let the cancellation through.
                kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                    finishEvaluation(writer, com.autofit.domain.evaluation.EvalResult(rows.toList(), run.plannedGenerations, "CANCELLED"))
                }
                throw e
            }
            finishEvaluation(writer, result)
        }
    }

    fun cancelEvaluation() {
        evalJob?.cancel()
    }

    private suspend fun finishEvaluation(
        writer: com.autofit.domain.evaluation.EvaluationReportWriter,
        result: com.autofit.domain.evaluation.EvalResult
    ) {
        val message = if (result.rows.isEmpty()) {
            "Cancelled before the first generation; nothing saved."
        } else {
            try {
                val name = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { writer.write(result) }
                "Saved $name (${result.rows.count { it.ok }} OK of ${result.plannedGenerations})" +
                    (result.stoppedReason?.let { ", stopped early: $it" } ?: "")
            } catch (e: Exception) {
                "Could not save the evaluation files (${e.javaClass.simpleName})."
            }
        }
        _aiEval.value = AiEvalUi(planned = result.plannedGenerations, message = message)
    }
    private val _settings = MutableStateFlow(AppSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private val _preview = MutableStateFlow<com.autofit.domain.readiness.ScenarioPreviewResult?>(null)

    /** Null in release builds; otherwise the chosen scenario + the preview table. */
    val demo: StateFlow<DemoModeUi?> = if (demoController == null) {
        MutableStateFlow(null)
    } else {
        kotlinx.coroutines.flow.combine(demoController.scenario, _preview) { s, p -> DemoModeUi(s, p, demoController::set) }
            .stateIn(viewModelScope, kotlinx.coroutines.flow.SharingStarted.Eagerly, null)
    }

    init {
        viewModelScope.launch { repository.observe().collect { _settings.value = it } }
        // The preview does not depend on the chosen scenario (it shows all four), so one read per screen open is enough.
        if (loadPreview != null) viewModelScope.launch { _preview.value = loadPreview() }
    }

    fun setAutoWarmups(enabled: Boolean) {
        viewModelScope.launch { repository.setAutoWarmups(enabled) }
    }

    fun setAskCheckIn(enabled: Boolean) {
        viewModelScope.launch { repository.setAskCheckIn(enabled) }
    }

    fun setShowRirAdvanced(enabled: Boolean) {
        viewModelScope.launch { repository.setShowRirAdvanced(enabled) }
    }

    fun setBarWeight(kg: Double) {
        viewModelScope.launch { repository.setBarWeightKg(kg) }
    }

    fun setDumbbellStep(kg: Float) {
        viewModelScope.launch { repository.setDumbbellStepKg(kg) }
    }

    fun setMachineStep(kg: Float) {
        viewModelScope.launch { repository.setMachineStepKg(kg) }
    }

    fun setTheme(choice: ThemeChoice) {
        viewModelScope.launch { repository.setTheme(choice) }
    }

    fun setRestNotifications(enabled: Boolean) {
        viewModelScope.launch { repository.setRestNotifications(enabled) }
    }

    fun setDefaultRestCompound(seconds: Int) {
        viewModelScope.launch { repository.setDefaultRestCompoundSec(seconds) }
    }

    fun setDefaultRestIsolation(seconds: Int) {
        viewModelScope.launch { repository.setDefaultRestIsolationSec(seconds) }
    }

    /** At least one plate must stay selected: [togglePlate] ignores removing the last one. */
    fun togglePlateSelected(plate: Double) {
        viewModelScope.launch { repository.setAvailablePlatesKg(togglePlate(_settings.value.availablePlatesKg, plate)) }
    }

    class Factory(
        private val repository: SettingsRepository,
        private val demoController: com.autofit.domain.readiness.DemoScenarioController? = null,
        private val loadPreview: com.autofit.domain.readiness.LoadScenarioPreviewUseCase? = null,
        private val evaluation: com.autofit.domain.evaluation.RunAiEvaluationUseCase? = null,
        private val evaluationWriter: com.autofit.domain.evaluation.EvaluationReportWriter? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            SettingsViewModel(repository, demoController, loadPreview, evaluation, evaluationWriter) as T
    }
}

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    /** Debug builds only (null in release): the fake test-user switches, see DebugAccountSection. */
    debugAccount: (@Composable () -> Unit)? = null
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val demo by viewModel.demo.collectAsStateWithLifecycle()
    val aiEval by viewModel.aiEval.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    // Re-checked every time the screen comes back (the user may change it in system settings).
    var notificationsBlocked by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        notificationsBlocked = !NotificationManagerCompat.from(context).areNotificationsEnabled()
        onPauseOrDispose { }
    }
    Column(modifier.fillMaxSize()) {
        BackTopAppBar(title = "Settings", onBack = onBack)
        SettingsContent(
            settings, viewModel::setAutoWarmups, viewModel::setBarWeight, viewModel::togglePlateSelected,
            viewModel::setDefaultRestCompound, viewModel::setDefaultRestIsolation,
            onRestNotifications = viewModel::setRestNotifications,
            onTheme = viewModel::setTheme,
            onShowRirAdvanced = viewModel::setShowRirAdvanced,
            onAskCheckIn = viewModel::setAskCheckIn,
            onDumbbellStep = viewModel::setDumbbellStep,
            onMachineStep = viewModel::setMachineStep,
            notificationsBlocked = notificationsBlocked,
            demo = demo,
            debugAccount = debugAccount,
            // Debug builds only: the log exists only there.
            onExportAiUsage = (context.applicationContext as? com.autofit.AutoFitApplication)?.aiUsageLog
                ?.takeIf { com.autofit.BuildConfig.DEBUG }
                ?.let { log -> { shareAiUsage(context, log.file) } },
            // Debug only. Built from local History on tap; exercise ids only, no names.
            onExportAccuracy = (context.applicationContext as? com.autofit.AutoFitApplication)
                ?.takeIf { com.autofit.BuildConfig.DEBUG }
                ?.let { app ->
                    {
                        scope.launch {
                            val workouts = app.historyRepository.observeCompletedWorkouts().first()
                            val file = java.io.File(app.filesDir, "prescription_accuracy.csv")
                            withContext(Dispatchers.IO) {
                                file.writeText(com.autofit.domain.history.prescriptionAccuracyCsv(workouts, java.time.ZoneId.systemDefault()))
                            }
                            shareAiUsage(context, file, "Export prescription accuracy")
                        }
                        Unit
                    }
                },
            aiEval = aiEval,
            onRunAiEval = viewModel::startEvaluation,
            onCancelAiEval = viewModel::cancelEvaluation,
            onOpenNotificationSettings = {
                context.startActivity(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsContent(
    settings: AppSettings,
    onAutoWarmups: (Boolean) -> Unit,
    onBarWeight: (Double) -> Unit,
    onTogglePlate: (Double) -> Unit,
    onRestCompound: (Int) -> Unit,
    onRestIsolation: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onRestNotifications: (Boolean) -> Unit = {},
    onTheme: (ThemeChoice) -> Unit = {},
    onShowRirAdvanced: (Boolean) -> Unit = {},
    onAskCheckIn: (Boolean) -> Unit = {},
    onDumbbellStep: (Float) -> Unit = {},
    onMachineStep: (Float) -> Unit = {},
    notificationsBlocked: Boolean = false,
    onOpenNotificationSettings: () -> Unit = {},
    /** Non-null only in debug builds: shares the AI token log. */
    onExportAiUsage: (() -> Unit)? = null,
    /** Non-null only in debug builds: the fake test-user switches. */
    debugAccount: (@Composable () -> Unit)? = null,
    /** Non-null only in debug builds: shares the prescription accuracy CSV. */
    onExportAccuracy: (() -> Unit)? = null,
    /** Non-null only in debug builds: the Demo mode section. */
    demo: DemoModeUi? = null,
    /** Non-null only in debug builds: the "Run AI evaluation" row. */
    aiEval: AiEvalUi? = null,
    onRunAiEval: () -> Unit = {},
    onCancelAiEval: () -> Unit = {}
) {
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        ScreenHeader(title = "Settings")
        Text("Appearance", style = MaterialTheme.typography.labelMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ChoiceChip("System", selected = settings.theme == ThemeChoice.SYSTEM, onClick = { onTheme(ThemeChoice.SYSTEM) })
            ChoiceChip("Light", selected = settings.theme == ThemeChoice.LIGHT, onClick = { onTheme(ThemeChoice.LIGHT) })
            ChoiceChip("Dark", selected = settings.theme == ThemeChoice.DARK, onClick = { onTheme(ThemeChoice.DARK) })
        }
        SectionDivider()
        Text("Workout", style = MaterialTheme.typography.labelMedium)

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text("Automatic warm-up sets", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Added before your first heavy lift for each muscle. They never count toward progress.",
                    style = MaterialTheme.typography.labelMedium
                )
            }
            Switch(
                checked = settings.autoWarmups,
                onCheckedChange = onAutoWarmups,
                colors = SwitchDefaults.colors(
                    checkedTrackColor = AutoFitTheme.colors.Ink, checkedThumbColor = AutoFitTheme.colors.OnInk,
                    uncheckedTrackColor = AutoFitTheme.colors.Fill, uncheckedThumbColor = AutoFitTheme.colors.TextDisabled,
                    uncheckedBorderColor = AutoFitTheme.colors.Outline
                )
            )
        }
        SectionDivider()

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text("Ask how I feel before workouts", style = MaterialTheme.typography.titleMedium)
                Text(
                    "A quick tap before you start. Turn off to skip it. You can still answer from Today or Readiness.",
                    style = MaterialTheme.typography.labelMedium
                )
            }
            Switch(
                checked = settings.askCheckIn,
                onCheckedChange = onAskCheckIn,
                modifier = Modifier.testTag(TestTags.SETTINGS_ASK_CHECKIN),
                colors = SwitchDefaults.colors(
                    checkedTrackColor = AutoFitTheme.colors.Ink, checkedThumbColor = AutoFitTheme.colors.OnInk,
                    uncheckedTrackColor = AutoFitTheme.colors.Fill, uncheckedThumbColor = AutoFitTheme.colors.TextDisabled,
                    uncheckedBorderColor = AutoFitTheme.colors.Outline
                )
            )
        }
        SectionDivider()

        // Beginners (New / Some experience) never see RIR unless they switch this on; everyone else always does.
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text("Show RIR (advanced)", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Reps in reserve: how many more reps you could have done",
                    style = MaterialTheme.typography.labelMedium
                )
            }
            Switch(
                checked = settings.showRirAdvanced,
                onCheckedChange = onShowRirAdvanced,
                modifier = Modifier.testTag(TestTags.SETTINGS_SHOW_RIR),
                colors = SwitchDefaults.colors(
                    checkedTrackColor = AutoFitTheme.colors.Ink, checkedThumbColor = AutoFitTheme.colors.OnInk,
                    uncheckedTrackColor = AutoFitTheme.colors.Fill, uncheckedThumbColor = AutoFitTheme.colors.TextDisabled,
                    uncheckedBorderColor = AutoFitTheme.colors.Outline
                )
            )
        }
        SectionDivider()

        val restStep = AutoFitConstants.REST_SETTING_STEP_SEC
        val restMin = AutoFitConstants.REST_SETTING_MIN_SEC
        val restMax = AutoFitConstants.REST_SETTING_MAX_SEC
        StepperRow(
            label = "Default rest, compound",
            valueText = formatClock(settings.defaultRestCompoundSec.toLong()),
            onMinus = { onRestCompound(settings.defaultRestCompoundSec - restStep) },
            onPlus = { onRestCompound(settings.defaultRestCompoundSec + restStep) },
            minusEnabled = settings.defaultRestCompoundSec > restMin,
            plusEnabled = settings.defaultRestCompoundSec < restMax
        )
        StepperRow(
            label = "Default rest, isolation",
            valueText = formatClock(settings.defaultRestIsolationSec.toLong()),
            onMinus = { onRestIsolation(settings.defaultRestIsolationSec - restStep) },
            onPlus = { onRestIsolation(settings.defaultRestIsolationSec + restStep) },
            minusEnabled = settings.defaultRestIsolationSec > restMin,
            plusEnabled = settings.defaultRestIsolationSec < restMax
        )
        Text("Used for new sets in your next workout.", style = MaterialTheme.typography.labelMedium)
        SectionDivider()

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text("Rest timer notifications", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Shows the countdown on the lock screen and in other apps, and alerts you when the rest is over.",
                    style = MaterialTheme.typography.labelMedium
                )
                if (settings.restNotifications && notificationsBlocked) {
                    Text("Notifications off", style = MaterialTheme.typography.titleSmall, color = AutoFitTheme.colors.Fatigued)
                    TextAction("Open notification settings", onClick = onOpenNotificationSettings)
                }
            }
            Switch(
                checked = settings.restNotifications,
                onCheckedChange = onRestNotifications,
                colors = SwitchDefaults.colors(
                    checkedTrackColor = AutoFitTheme.colors.Ink, checkedThumbColor = AutoFitTheme.colors.OnInk,
                    uncheckedTrackColor = AutoFitTheme.colors.Fill, uncheckedThumbColor = AutoFitTheme.colors.TextDisabled,
                    uncheckedBorderColor = AutoFitTheme.colors.Outline
                )
            )
        }
        SectionDivider()

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Bar weight", style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AutoFitConstants.BAR_WEIGHT_OPTIONS_KG.forEach { kg ->
                    ChoiceChip("${formatPlate(kg)} kg", selected = settings.barWeightKg == kg, onClick = { onBarWeight(kg) })
                }
            }
        }
        SectionDivider()

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Plates you have", style = MaterialTheme.typography.titleMedium)
            Text("At least one plate stays selected.", style = MaterialTheme.typography.labelMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AutoFitConstants.DEFAULT_PLATES_KG.forEach { plate ->
                    ChoiceChip("${formatPlate(plate)} kg", selected = plate in settings.availablePlatesKg, onClick = { onTogglePlate(plate) })
                }
            }
        }
        SectionDivider()

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Dumbbell step", style = MaterialTheme.typography.titleMedium)
            Text("Smallest weight jump on your dumbbells.", style = MaterialTheme.typography.labelMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AutoFitConstants.DUMBBELL_STEP_OPTIONS_KG.sorted().forEach { kg ->
                    ChoiceChip("${formatPlate(kg.toDouble())} kg", selected = settings.dumbbellStepKg == kg, onClick = { onDumbbellStep(kg) })
                }
            }
        }
        SectionDivider()

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Machine and cable step", style = MaterialTheme.typography.titleMedium)
            Text("Smallest weight jump on a machine stack or cable.", style = MaterialTheme.typography.labelMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AutoFitConstants.MACHINE_STEP_OPTIONS_KG.forEach { kg ->
                    ChoiceChip("${formatPlate(kg.toDouble())} kg", selected = settings.machineStepKg == kg, onClick = { onMachineStep(kg) })
                }
            }
        }
        if (onExportAiUsage != null || onExportAccuracy != null || aiEval != null) {
            SectionDivider()
            Text("Debug", style = MaterialTheme.typography.labelMedium)
            if (onExportAiUsage != null) TextAction("Export AI usage", onClick = onExportAiUsage)
            if (onExportAccuracy != null) TextAction("Export prescription accuracy", onClick = onExportAccuracy)
            if (aiEval != null) AiEvaluationRow(aiEval, onRunAiEval, onCancelAiEval)
        }
        if (demo != null) {
            SectionDivider()
            DemoModeSection(demo)
        }
        if (debugAccount != null) {
            SectionDivider()
            debugAccount()
        }
    }
}

/** Debug only: confirm first (the run is billed), then a progress row with Cancel, then the saved file name. */
@Composable
private fun AiEvaluationRow(state: AiEvalUi, onRun: () -> Unit, onCancel: () -> Unit) {
    var confirming by remember { mutableStateOf(false) }
    if (state.running) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (state.generation == 0) "Starting AI evaluation" else "Generation ${state.generation} of ${state.planned}",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f)
            )
            TextAction("Cancel", onClick = onCancel)
        }
    } else {
        TextAction("Run AI evaluation", onClick = { confirming = true })
        state.message?.let { Text(it, style = MaterialTheme.typography.labelMedium) }
    }
    if (confirming) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirming = false },
            containerColor = AutoFitTheme.colors.Surface,
            title = { Text("Run AI evaluation?") },
            text = { Text("This makes about ${state.planned} paid API calls (a few minutes). Your routines and data are not changed.") },
            confirmButton = { TextAction("Run", onClick = { confirming = false; onRun() }) },
            dismissButton = { TextAction("Cancel", onClick = { confirming = false }) }
        )
    }
}

@Preview(showBackground = true, heightDp = 640)
@Composable
private fun SettingsPreview() {
    AutoFitTheme { SettingsContent(AppSettings(availablePlatesKg = listOf(25.0, 20.0, 10.0, 5.0)), {}, {}, {}, {}, {}) }
}

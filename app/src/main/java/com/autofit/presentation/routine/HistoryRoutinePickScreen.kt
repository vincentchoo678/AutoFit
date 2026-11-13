package com.autofit.presentation.routine

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.model.GeneratedRoutine
import com.autofit.domain.model.HistorySession
import com.autofit.domain.repository.MasterExerciseRepository
import com.autofit.domain.repository.WorkoutRepository
import com.autofit.domain.routine.HistoryPick
import com.autofit.domain.routine.buildHistoryPickList
import com.autofit.domain.routine.buildRoutineFromHistory
import com.autofit.domain.routine.historyWindowStartMillis
import com.autofit.presentation.common.BackTopAppBar
import com.autofit.presentation.common.format.plural
import com.autofit.presentation.common.ui.PrimaryButton
import com.autofit.presentation.common.ui.ScreenHeader
import com.autofit.presentation.theme.AutoFitTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class HistoryPickUiState(
    val isLoading: Boolean = true,
    val picks: List<HistoryPick> = emptyList(),
    /** Ticked names in tick order: that order becomes the day order. */
    val ticked: List<String> = emptyList(),
    /** One-shot: the draft built from the ticked names; the screen hands it to the editor and clears it. */
    val draft: GeneratedRoutine? = null
) {
    val canBuild: Boolean get() = ticked.size in AutoFitConstants.HISTORY_ROUTINE_MIN_DAYS..AutoFitConstants.HISTORY_ROUTINE_MAX_DAYS
}

/**
 * "Build from your history" (LOCAL, no AI). Reads only the sessions of the window, via the UI-only repository method,
 * and builds the draft with the pure [buildRoutineFromHistory]. Nothing is saved here: the editor shows the draft first.
 */
class HistoryRoutineViewModel(
    private val workoutRepository: WorkoutRepository,
    private val masterExerciseRepository: MasterExerciseRepository,
    nowMillis: () -> Long = { System.currentTimeMillis() }
) : ViewModel() {
    private val _uiState = MutableStateFlow(HistoryPickUiState())
    val uiState: StateFlow<HistoryPickUiState> = _uiState.asStateFlow()
    private var sessions: List<HistorySession> = emptyList()

    init {
        viewModelScope.launch {
            sessions = workoutRepository.getCompletedSessionsSince(historyWindowStartMillis(nowMillis()))
            _uiState.update { it.copy(isLoading = false, picks = buildHistoryPickList(sessions)) }
        }
    }

    fun toggle(name: String) = _uiState.update { state ->
        val next = when {
            name in state.ticked -> state.ticked - name
            state.ticked.size >= AutoFitConstants.HISTORY_ROUTINE_MAX_DAYS -> state.ticked
            else -> state.ticked + name
        }
        state.copy(ticked = next)
    }

    fun build() {
        val state = _uiState.value
        if (!state.canBuild) return
        viewModelScope.launch {
            val info = masterExerciseRepository.getAll().associateBy { it.name.lowercase() }
            _uiState.update { it.copy(draft = buildRoutineFromHistory(sessions, state.ticked, info)) }
        }
    }

    fun onDraftHandled() = _uiState.update { it.copy(draft = null) }

    class Factory(
        private val workoutRepository: WorkoutRepository,
        private val masterExerciseRepository: MasterExerciseRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            HistoryRoutineViewModel(workoutRepository, masterExerciseRepository) as T
    }
}

@Composable
fun HistoryRoutinePickScreen(
    viewModel: HistoryRoutineViewModel,
    onBack: () -> Unit,
    /** The built draft, to be opened in the routine editor. */
    onDraft: (GeneratedRoutine) -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(state.draft) {
        state.draft?.let {
            viewModel.onDraftHandled()
            onDraft(it)
        }
    }
    Column(modifier.fillMaxSize()) {
        BackTopAppBar(title = "Routine", onBack = onBack)
        HistoryRoutinePickContent(state, viewModel::toggle, viewModel::build, Modifier.weight(1f))
    }
}

private val LastDoneFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())

/** Stateless: the checkbox list, the 1, 2, 3 order badges and the Build button. */
@Composable
fun HistoryRoutinePickContent(
    state: HistoryPickUiState,
    onToggle: (String) -> Unit,
    onBuild: () -> Unit,
    modifier: Modifier = Modifier,
    zone: ZoneId = ZoneId.systemDefault()
) {
    Column(modifier.fillMaxSize().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScreenHeader(
            title = "Build from your history",
            subtitle = "Pick the workouts to turn into days, in the order you want them. " +
                "${AutoFitConstants.HISTORY_ROUTINE_MIN_DAYS} to ${AutoFitConstants.HISTORY_ROUTINE_MAX_DAYS} workouts."
        )
        when {
            state.isLoading -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = AutoFitTheme.colors.Ink, trackColor = AutoFitTheme.colors.Divider)
            }

            state.picks.isEmpty() -> Text(
                "No workouts finished in the last ${AutoFitConstants.HISTORY_ROUTINE_WINDOW_DAYS} days.",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f)
            )

            else -> LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(state.picks, key = { it.name.lowercase() }) { pick ->
                    val order = state.ticked.indexOf(pick.name) // -1 = not ticked
                    val full = state.ticked.size >= AutoFitConstants.HISTORY_ROUTINE_MAX_DAYS
                    PickRow(pick, order, enabled = order >= 0 || !full, zone = zone) { onToggle(pick.name) }
                }
            }
        }
        PrimaryButton(
            text = "Build routine (${plural(state.ticked.size, "day", "days")})",
            onClick = onBuild,
            enabled = state.canBuild,
            modifier = Modifier.padding(bottom = 16.dp)
        )
    }
}

@Composable
private fun PickRow(pick: HistoryPick, order: Int, enabled: Boolean, zone: ZoneId, onClick: () -> Unit) {
    val ticked = order >= 0
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick)) {
        Checkbox(
            checked = ticked,
            onCheckedChange = null, // the whole row is the click target
            enabled = enabled,
            colors = CheckboxDefaults.colors(checkedColor = AutoFitTheme.colors.Ink, checkmarkColor = AutoFitTheme.colors.OnInk)
        )
        Column(Modifier.weight(1f)) {
            Text(pick.name, style = MaterialTheme.typography.titleMedium)
            val last = Instant.ofEpochMilli(pick.lastMillis).atZone(zone).toLocalDate().format(LastDoneFormat)
            Text("${plural(pick.count, "time", "times")}, last $last", style = MaterialTheme.typography.labelMedium)
        }
        if (ticked) {
            // The tick order is the day order.
            Box(
                Modifier.size(24.dp).clip(CircleShape).background(AutoFitTheme.colors.Ink),
                contentAlignment = Alignment.Center
            ) {
                Text("${order + 1}", style = MaterialTheme.typography.labelSmall, color = AutoFitTheme.colors.OnInk)
            }
        }
    }
}

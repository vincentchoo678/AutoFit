package com.autofit.presentation.routine

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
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
    HistoryRoutinePickScreenContent(state, onBack, viewModel::toggle, viewModel::build, modifier)
}

/** Stateless whole screen: back arrow + the ONE title, then the content. */
@Composable
fun HistoryRoutinePickScreenContent(
    state: HistoryPickUiState,
    onBack: () -> Unit,
    onToggle: (String) -> Unit,
    onBuild: () -> Unit,
    modifier: Modifier = Modifier,
    zone: ZoneId = ZoneId.systemDefault()
) {
    Column(modifier.fillMaxSize()) {
        BackTopAppBar(title = "Build from your history", onBack = onBack)
        HistoryRoutinePickContent(state, onToggle, onBuild, Modifier.weight(1f), zone)
    }
}

private val LastDoneFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())
private val CardShape = RoundedCornerShape(14.dp)

/** Stateless: the explanation, one selectable card per workout name, the hint and the pinned Build button. */
@Composable
fun HistoryRoutinePickContent(
    state: HistoryPickUiState,
    onToggle: (String) -> Unit,
    onBuild: () -> Unit,
    modifier: Modifier = Modifier,
    zone: ZoneId = ZoneId.systemDefault()
) {
    Column(modifier.fillMaxSize().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            "Pick the workouts to turn into days, in the order you train them.",
            style = MaterialTheme.typography.bodyMedium,
            color = AutoFitTheme.colors.TextBody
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

            else -> LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(state.picks, key = { it.name.lowercase() }) { pick ->
                    val order = state.ticked.indexOf(pick.name) // -1 = not ticked
                    val full = state.ticked.size >= AutoFitConstants.HISTORY_ROUTINE_MAX_DAYS
                    PickCard(pick, order, enabled = order >= 0 || !full, zone = zone) { onToggle(pick.name) }
                }
                item(key = "hint") {
                    Text(
                        "Days follow the order you tick. You can rename and reorder them in the editor next.",
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(top = 4.dp, bottom = 8.dp)
                    )
                }
            }
        }
        PrimaryButton(
            text = if (state.canBuild) "Build routine (${plural(state.ticked.size, "day", "days")})"
            else "Pick at least ${AutoFitConstants.HISTORY_ROUTINE_MIN_DAYS} workouts",
            onClick = onBuild,
            enabled = state.canBuild,
            modifier = Modifier.padding(bottom = 16.dp)
        )
    }
}

/**
 * One workout as a full-width selectable card. The right side is always visible: an empty outlined circle, which becomes
 * a numbered `Done` badge when ticked (the tick order is the day order). TalkBack reads the merged card as
 * "<name>, <n> times, last <date>, selected, day <k>" / "not selected".
 */
@Composable
private fun PickCard(pick: HistoryPick, order: Int, enabled: Boolean, zone: ZoneId, onClick: () -> Unit) {
    val colors = AutoFitTheme.colors
    val ticked = order >= 0
    val last = Instant.ofEpochMilli(pick.lastMillis).atZone(zone).toLocalDate().format(LastDoneFormat)
    val times = plural(pick.count, "time", "times")
    Row(
        Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else DISABLED_ALPHA) // at the 6-day limit the unticked cards look disabled
            .clip(CardShape)
            .background(colors.Fill)
            .then(if (ticked) Modifier.border(1.5.dp, colors.Done, CardShape) else Modifier)
            .selectable(selected = ticked, enabled = enabled, role = Role.Checkbox, onClick = onClick)
            .semantics(mergeDescendants = true) {
                contentDescription = "${pick.name}, $times, last $last"
                stateDescription = if (ticked) "selected, day ${order + 1}" else "not selected"
            }
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(pick.name, style = MaterialTheme.typography.titleMedium)
            Text("$times · last $last", style = MaterialTheme.typography.labelMedium, color = colors.TextSecondary)
        }
        if (ticked) {
            Box(Modifier.size(28.dp).clip(CircleShape).background(colors.Done), contentAlignment = Alignment.Center) {
                Text("${order + 1}", style = MaterialTheme.typography.labelLarge, color = colors.OnDone)
            }
        } else {
            // Outline colour, not Divider: Divider is almost the card's own fill, so the empty circle would vanish.
            Box(Modifier.size(28.dp).border(1.5.dp, colors.Outline, CircleShape))
        }
    }
}

private const val DISABLED_ALPHA = 0.45f

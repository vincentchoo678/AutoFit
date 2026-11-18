package com.autofit.presentation.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.autofit.domain.history.AccuracySummary
import com.autofit.domain.history.CompletedWorkout
import com.autofit.domain.history.accuracySummary
import com.autofit.domain.history.HistoryRepository
import com.autofit.domain.history.PrKey
import com.autofit.domain.history.detectPersonalRecords
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class HistoryUiState(
    val isLoading: Boolean = true,
    /** Newest first. */
    val workouts: List<CompletedWorkout> = emptyList(),
    val prs: Set<PrKey> = emptySet(),
    /** Null until [com.autofit.domain.common.AutoFitConstants.ACCURACY_MIN_SETS] scored sets exist (the card is hidden). */
    val accuracy: AccuracySummary? = null
)

/** Local History screens only (reads ALL completed workouts); never feeds anything to the AI. */
class HistoryViewModel(
    private val historyRepository: HistoryRepository,
    private val nowMillis: () -> Long = System::currentTimeMillis
) : ViewModel() {

    private val _state = MutableStateFlow(HistoryUiState())
    val state: StateFlow<HistoryUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            historyRepository.observeCompletedWorkouts().collect { newestFirst ->
                _state.value = HistoryUiState(
                    isLoading = false,
                    workouts = newestFirst,
                    prs = detectPersonalRecords(newestFirst.sortedBy { it.finishedAt }),
                    accuracy = accuracySummary(newestFirst, nowMillis()).takeIf { it.isEnough }
                )
            }
        }
    }

    fun delete(workoutId: Long) {
        viewModelScope.launch { historyRepository.deleteWorkout(workoutId) }
    }

    class Factory(private val historyRepository: HistoryRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = HistoryViewModel(historyRepository) as T
    }
}

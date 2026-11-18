package com.autofit.presentation.readiness

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.model.DailyReadinessRecord
import com.autofit.domain.model.HealthConnectAvailability
import com.autofit.domain.repository.ReadinessRepository
import com.autofit.domain.readiness.AssessReadinessUseCase
import com.autofit.domain.readiness.Assessment
import com.autofit.domain.repository.RhrDataSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ReadinessUiState(
    /** True only until the first assessment arrives; later re-assessments update in place (no spinner flash). */
    val isLoading: Boolean = true,
    /** Today's automatic assessment. Null only while [isLoading]. */
    val assessment: Assessment? = null,
    val healthConnectAvailability: HealthConnectAvailability = HealthConnectAvailability.PermissionsNotGranted,
    /** True whenever HC isn't fully available/granted AND the user hasn't manually opted into RIR-only. */
    val showPermissionRequestBanner: Boolean = false,
    /** User-controlled switch: ignore Health Connect even if it is available. */
    val isFallbackModeEnabled: Boolean = false,
    /** Saved readiness days, newest first (read only; demo values are never saved so they never show here). */
    val history: List<DailyReadinessRecord> = emptyList(),
    /** True while today's answer may be changed: no finished workout today, no Demo scenario, a store exists. */
    val canEditCheckIn: Boolean = false
)

/**
 * Read-only "why" page: assesses automatically on open (and after a permission result or a debug seed),
 * and NEVER saves. Permission requesting stays LAZY: this ViewModel only checks availability; the system
 * dialog is launched by the Composable on an explicit user tap.
 */
class ReadinessViewModel(
    private val rhrDataSource: RhrDataSource,
    private val assessReadiness: AssessReadinessUseCase,
    /** Null = no history list (older call sites). */
    private val readinessRepository: ReadinessRepository? = null,
    /** Null = no check-in control (older call sites). */
    private val checkInStore: com.autofit.domain.readiness.CheckInStore? = null,
    private val today: () -> java.time.LocalDate = { java.time.LocalDate.now() }
) : ViewModel() {

    private val _uiState = MutableStateFlow(ReadinessUiState())
    val uiState: StateFlow<ReadinessUiState> = _uiState.asStateFlow()

    init {
        readinessRepository?.let { repo ->
            viewModelScope.launch {
                repo.observeRecentHistory(AutoFitConstants.READINESS_HISTORY_ROWS).collect { rows ->
                    _uiState.update { it.copy(history = rows) }
                }
            }
        }
        viewModelScope.launch {
            refreshAvailability()
            assess()
        }
    }

    /** Re-reads everything. Free to call any number of times: assessing does not save anything. */
    fun refresh() {
        viewModelScope.launch { assess() }
    }

    /** Call from the permission launcher callback, regardless of grant/deny; also used after a debug seed. */
    fun onPermissionRequestHandled() {
        viewModelScope.launch {
            refreshAvailability()
            assess()
        }
    }

    /** RIR-only escape hatch: ignores Health Connect (and so never reads it) until switched back. */
    fun enableFallbackMode(enabled: Boolean) {
        _uiState.update { state ->
            state.copy(
                isFallbackModeEnabled = enabled,
                showPermissionRequestBanner = !enabled && state.healthConnectAvailability != HealthConnectAvailability.Available
            )
        }
        refresh()
    }

    /** Changes today's answer (kept in the settings-style store; copied into the day's row when the workout finishes). */
    fun onCheckIn(answer: com.autofit.domain.model.CheckIn) {
        val store = checkInStore ?: return
        if (!_uiState.value.canEditCheckIn) return
        store.set(today(), answer)
        refresh()
    }

    private suspend fun assess() {
        val useRhr = !_uiState.value.isFallbackModeEnabled
        val result = assessReadiness(useRhr)
        // Editable only until today's workout is finished (that is when the day's row is written).
        val finishedToday = try {
            readinessRepository?.getAssessmentForDate(today()) != null
        } catch (e: Exception) {
            true
        }
        val canEdit = com.autofit.domain.readiness.canEditCheckInToday(checkInStore != null, result.isDemo, finishedToday)
        _uiState.update { it.copy(isLoading = false, assessment = result, canEditCheckIn = canEdit) }
    }

    private suspend fun refreshAvailability() {
        val availability = rhrDataSource.getAvailability()
        _uiState.update { state ->
            state.copy(
                healthConnectAvailability = availability,
                showPermissionRequestBanner = availability != HealthConnectAvailability.Available && !state.isFallbackModeEnabled
            )
        }
    }

    class Factory(
        private val rhrDataSource: RhrDataSource,
        private val assessReadiness: AssessReadinessUseCase,
        private val readinessRepository: ReadinessRepository? = null,
        private val checkInStore: com.autofit.domain.readiness.CheckInStore? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            ReadinessViewModel(rhrDataSource, assessReadiness, readinessRepository, checkInStore) as T
    }
}

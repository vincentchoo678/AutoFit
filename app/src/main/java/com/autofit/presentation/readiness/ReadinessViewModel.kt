package com.autofit.presentation.readiness

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.autofit.domain.model.HealthConnectAvailability
import com.autofit.domain.model.ReadinessLevel
import com.autofit.domain.model.RhrReadinessSnapshot
import com.autofit.domain.readiness.EvaluateReadinessUseCase
import com.autofit.domain.repository.ReadinessRepository
import com.autofit.domain.repository.RhrDataSource
import com.autofit.domain.repository.WorkoutRepository
import com.autofit.domain.workout.roundToHalfRir
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.roundToInt

data class ReadinessUiState(
    val isLoading: Boolean = true,
    val hasEvaluatedToday: Boolean = false,
    val readinessLevel: ReadinessLevel? = null,
    val rhrDeviationPercent: Float? = null,
    val rirDelta: Float? = null,
    /** 7-day RHR baseline average. Only known right after an evaluation (it is not stored), so null after a restart. */
    val baselineBpm: Int? = null,
    val usedFallback: Boolean = false,
    val reasoning: String = "",
    val consecutiveRedFlags: Int = 0,
    val healthConnectAvailability: HealthConnectAvailability = HealthConnectAvailability.PermissionsNotGranted,
    /** True whenever HC isn't fully available/granted AND the user hasn't manually opted into fallback mode. */
    val showPermissionRequestBanner: Boolean = false,
    /** User-controlled switch: force RIR-only evaluation even if Health Connect is available. */
    val isFallbackModeEnabled: Boolean = false,
    /** Pre-fill for the RIR steppers, from the last completed workout. Null when there is no usable data. */
    val suggestedTargetRir: Float? = null,
    val suggestedActualRir: Float? = null,
    val suggestionLabel: String? = null,
    val errorMessage: String? = null
)

/**
 * Permission requesting itself is LAZY, per the "readiness dashboard" UX
 * decision: this ViewModel never requests Health Connect permissions on
 * init. It only checks current availability (a read-only check) and
 * exposes [showPermissionRequestBanner] so the Composable can offer the
 * user a button — the actual system permission dialog only fires when
 * that button is tapped, via the ActivityResultContract launcher living in
 * the Composable (ViewModels can't launch system UI directly).
 */
class ReadinessViewModel(
    private val rhrDataSource: RhrDataSource,
    private val readinessRepository: ReadinessRepository,
    private val workoutRepository: WorkoutRepository,
    private val evaluateReadiness: EvaluateReadinessUseCase = EvaluateReadinessUseCase()
) : ViewModel() {

    private val _uiState = MutableStateFlow(ReadinessUiState())
    val uiState: StateFlow<ReadinessUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            refreshAvailability()
            loadTodayAssessmentIfExists()
        }
        refreshSuggestion()
    }

    /**
     * Pre-fills the steppers from the last completed workout. Also called on screen resume: this
     * ViewModel outlives a workout (the Readiness back-stack entry is kept), so without a refresh
     * the suggestion would be stale after finishing one.
     */
    fun refreshSuggestion() {
        viewModelScope.launch {
            val summary = workoutRepository.getLastCompletedSessionSummary()
            val sessionEffort = summary?.effort
            // No target RIR recorded (or no workout yet) -> no suggestion; the screen keeps its 2.0 defaults.
            if (summary == null || sessionEffort == null) {
                _uiState.update { it.copy(suggestedTargetRir = null, suggestedActualRir = null, suggestionLabel = null) }
            } else {
                val date = Instant.ofEpochMilli(summary.completedAtMillis).atZone(ZoneId.systemDefault()).toLocalDate()
                    .format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
                _uiState.update {
                    it.copy(
                        suggestedTargetRir = roundToHalfRir(sessionEffort.avgTargetRir),
                        suggestedActualRir = roundToHalfRir(sessionEffort.avgAchievedRir),
                        suggestionLabel = "Based on your last workout: ${summary.routineDayName}, $date"
                    )
                }
            }
        }
    }

    /** Call from the Composable's permission launcher callback, regardless of grant/deny — either way availability may have changed. */
    fun onPermissionRequestHandled() {
        viewModelScope.launch { refreshAvailability() }
    }

    /**
     * User-facing escape hatch: if Health Connect is unavailable OR the
     * user declines to grant permission, they can still use the app fully
     * via RIR-only autoregulation. This forces that path even if HC later
     * becomes available, until the user switches it back off.
     */
    fun enableFallbackMode(enabled: Boolean) {
        _uiState.update { state ->
            state.copy(
                isFallbackModeEnabled = enabled,
                showPermissionRequestBanner = !enabled && state.healthConnectAvailability != HealthConnectAvailability.Available
            )
        }
    }

    fun evaluateTodayReadiness(targetRir: Float, actualRir: Float) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            try {
                val snapshot = if (_uiState.value.isFallbackModeEnabled) {
                    // Manual fallback: never touch Health Connect, even if it's technically available.
                    RhrReadinessSnapshot(todayRhr = null, sevenDayBaseline = emptyList())
                } else {
                    rhrDataSource.getRhrSnapshot()
                }

                val input = snapshot.toReadinessInput(targetRir = targetRir, actualRir = actualRir)
                val assessment = evaluateReadiness(input)
                val record = readinessRepository.saveReadinessAssessment(
                    date = LocalDate.now(),
                    input = input,
                    assessment = assessment
                )

                _uiState.update {
                    it.copy(
                        isLoading = false,
                        hasEvaluatedToday = true,
                        readinessLevel = assessment.level,
                        rhrDeviationPercent = assessment.rhrDeviationPercent,
                        rirDelta = assessment.rirDelta,
                        baselineBpm = snapshot.sevenDayBaseline.takeIf { it.isNotEmpty() && !assessment.usedFallback }
                            ?.average()?.roundToInt(),
                        usedFallback = assessment.usedFallback,
                        reasoning = assessment.reasoning,
                        consecutiveRedFlags = record.consecutiveRedFlags
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isLoading = false, errorMessage = e.message ?: "Failed to evaluate readiness")
                }
            }
        }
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

    private suspend fun loadTodayAssessmentIfExists() {
        val today = readinessRepository.getAssessmentForDate(LocalDate.now())
        if (today != null) {
            _uiState.update {
                it.copy(
                    isLoading = false,
                    hasEvaluatedToday = true,
                    readinessLevel = today.assessment.level,
                    rhrDeviationPercent = today.assessment.rhrDeviationPercent,
                    rirDelta = today.assessment.rirDelta,
                    usedFallback = today.assessment.usedFallback,
                    reasoning = today.assessment.reasoning,
                    consecutiveRedFlags = today.consecutiveRedFlags
                )
            }
        } else {
            _uiState.update { it.copy(isLoading = false) }
        }
    }

    class Factory(
        private val rhrDataSource: RhrDataSource,
        private val readinessRepository: ReadinessRepository,
        private val workoutRepository: WorkoutRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ReadinessViewModel(rhrDataSource, readinessRepository, workoutRepository) as T
        }
    }
}

package com.autofit.presentation.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.autofit.domain.model.Equipment
import com.autofit.domain.model.AgeCheck
import com.autofit.domain.model.DailyActivity
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.Gender
import com.autofit.domain.model.TrainingGoal
import com.autofit.domain.model.TrainingLocation
import com.autofit.domain.model.UserProfile
import com.autofit.domain.model.validateAge
import com.autofit.domain.repository.ProfileRepository
import com.autofit.domain.repository.RoutineRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ProfileUiState(
    /** False until the stored profile has been read once, so the form never flashes defaults. */
    val isLoaded: Boolean = false,
    /** True when a profile already existed (edit mode, back allowed). */
    val isEditing: Boolean = false,
    val experienceLevel: ExperienceLevel = ExperienceLevel.SOME,
    val primaryGoal: TrainingGoal = TrainingGoal.HYPERTROPHY,
    val daysPerWeek: Int = DEFAULT_DAYS,
    val trainingLocation: TrainingLocation = TrainingLocation.GYM,
    /** Ticks are kept while GYM is selected, so toggling Gym/Home never loses them. */
    val homeEquipment: Set<Equipment> = emptySet(),
    /** Swimming pool access: a separate tick for gym AND home. */
    val hasPool: Boolean = false,
    /** Typed text, so a half-typed or blank field can be shown and validated. */
    val ageText: String = "",
    /** Shown under the field; null while the text is empty and untouched or valid. */
    val ageError: String? = null,
    /** Optional: left unchosen it is saved as "Prefer not to say". */
    val gender: Gender? = null,
    val dailyActivity: DailyActivity? = null,
    /** True after a save attempt without a daily-activity answer. */
    val activityError: Boolean = false,
    val isSaving: Boolean = false,
    /** One-shot completion signal; cleared by [ProfileViewModel.onSaveHandled]. */
    val saveResult: ProfileSaveResult? = null
) {
    companion object {
        const val MIN_DAYS = 2
        const val MAX_DAYS = 6
        const val DEFAULT_DAYS = 4
    }
}

/**
 * @param routineIsStale true when the saved routine was built for a different (or no) profile,
 * so the user should be offered a regenerate.
 */
data class ProfileSaveResult(val wasEditing: Boolean, val routineIsStale: Boolean)

class ProfileViewModel(
    private val profileRepository: ProfileRepository,
    private val routineRepository: RoutineRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ProfileUiState())
    val uiState: StateFlow<ProfileUiState> = _uiState.asStateFlow()

    /** The profile as it was before this edit; compared on save to detect a stale routine. */
    private var previousProfile: UserProfile? = null

    init {
        // Load once to pre-fill; later DB emissions must not overwrite what the user is editing.
        viewModelScope.launch {
            val existing = profileRepository.observeProfile().first()
            previousProfile = existing
            _uiState.update { state ->
                if (existing == null) {
                    state.copy(isLoaded = true, isEditing = false)
                } else {
                    state.copy(
                        isLoaded = true,
                        isEditing = true,
                        experienceLevel = existing.experienceLevel,
                        primaryGoal = existing.primaryGoal,
                        daysPerWeek = existing.daysPerWeek
                            .coerceIn(ProfileUiState.MIN_DAYS, ProfileUiState.MAX_DAYS),
                        trainingLocation = existing.trainingLocation,
                        homeEquipment = existing.homeEquipment,
                        hasPool = existing.hasPool,
                        ageText = existing.age?.toString().orEmpty(),
                        gender = existing.gender,
                        dailyActivity = existing.dailyActivity
                    )
                }
            }
        }
    }

    fun selectExperience(level: ExperienceLevel) = _uiState.update { it.copy(experienceLevel = level) }

    fun selectGoal(goal: TrainingGoal) = _uiState.update { it.copy(primaryGoal = goal) }

    fun selectLocation(location: TrainingLocation) = _uiState.update { it.copy(trainingLocation = location) }

    fun toggleHomeEquipment(equipment: Equipment) = _uiState.update {
        val updated = if (equipment in it.homeEquipment) it.homeEquipment - equipment else it.homeEquipment + equipment
        it.copy(homeEquipment = updated)
    }

    /** Validates as the user types, but stays quiet while the field is still empty. */
    fun onAgeChange(text: String) = _uiState.update {
        val digits = text.filter { c -> c.isDigit() }.take(3)
        val check = if (digits.isEmpty()) null else validateAge(digits)
        it.copy(ageText = digits, ageError = (check as? AgeCheck.Invalid)?.message)
    }

    fun selectGender(gender: Gender) = _uiState.update { it.copy(gender = gender) }

    fun selectDailyActivity(activity: DailyActivity) = _uiState.update { it.copy(dailyActivity = activity, activityError = false) }

    fun toggleHasPool() = _uiState.update { it.copy(hasPool = !it.hasPool) }

    fun incrementDays() = _uiState.update {
        it.copy(daysPerWeek = (it.daysPerWeek + 1).coerceAtMost(ProfileUiState.MAX_DAYS))
    }

    fun decrementDays() = _uiState.update {
        it.copy(daysPerWeek = (it.daysPerWeek - 1).coerceAtLeast(ProfileUiState.MIN_DAYS))
    }

    fun save() {
        val state = _uiState.value
        if (!state.isLoaded || state.isSaving) return

        // Age and daily activity are required (FR-01); gender may stay "Prefer not to say".
        val age = when (val check = validateAge(state.ageText)) {
            is AgeCheck.Valid -> check.years
            is AgeCheck.Invalid -> {
                _uiState.update { it.copy(ageError = check.message, activityError = it.dailyActivity == null) }
                return
            }
        }
        val activity = state.dailyActivity ?: run {
            _uiState.update { it.copy(activityError = true) }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true) }
            val profile = UserProfile(
                experienceLevel = state.experienceLevel,
                primaryGoal = state.primaryGoal,
                daysPerWeek = state.daysPerWeek,
                trainingLocation = state.trainingLocation,
                homeEquipment = state.homeEquipment,
                hasPool = state.hasPool,
                age = age,
                gender = state.gender ?: Gender.PREFER_NOT_TO_SAY,
                dailyActivity = activity
            )
            val previous = previousProfile
            profileRepository.saveProfile(profile)
            previousProfile = profile

            // Only prompt when the profile actually changed AND there is a routine to be stale.
            // Whole-value equality, so a change of location or ticked equipment counts as a change.
            val profileChanged = previous == null || previous != profile
            val routineIsStale = profileChanged && routineRepository.observeActiveRoutine().first() != null

            _uiState.update {
                it.copy(
                    isSaving = false,
                    saveResult = ProfileSaveResult(wasEditing = state.isEditing, routineIsStale = routineIsStale)
                )
            }
        }
    }

    fun onSaveHandled() {
        _uiState.update { it.copy(saveResult = null) }
    }

    class Factory(
        private val profileRepository: ProfileRepository,
        private val routineRepository: RoutineRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ProfileViewModel(profileRepository, routineRepository) as T
        }
    }
}

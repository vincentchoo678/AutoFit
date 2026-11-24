package com.autofit.presentation.profile

import com.autofit.presentation.common.format.plural
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.autofit.BuildConfig
import com.autofit.domain.model.Equipment
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.HealthConnectAvailability
import com.autofit.domain.model.TrainingGoal
import com.autofit.domain.model.TrainingLocation
import com.autofit.domain.model.UserProfile
import com.autofit.domain.repository.ProfileRepository
import com.autofit.domain.repository.RhrDataSource
import com.autofit.presentation.common.ui.AppCard
import com.autofit.presentation.common.ui.ScreenHeader
import com.autofit.presentation.common.ui.SectionDivider
import com.autofit.presentation.common.ui.TextAction
import com.autofit.presentation.theme.AutoFitTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ProfileHubUiState(
    val profile: UserProfile? = null,
    val healthConnectStatus: String = "Not connected"
)

class ProfileHubViewModel(
    private val profileRepository: ProfileRepository,
    private val rhrDataSource: RhrDataSource
) : ViewModel() {
    private val _state = MutableStateFlow(ProfileHubUiState())
    val state: StateFlow<ProfileHubUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            profileRepository.observeProfile().collect { p -> _state.update { it.copy(profile = p) } }
        }
    }

    /** Health Connect status is re-read whenever the tab is shown (permission can change in system settings). */
    fun refreshHealthConnect() {
        viewModelScope.launch {
            val text = when (rhrDataSource.getAvailability()) {
                HealthConnectAvailability.Available -> "Connected"
                HealthConnectAvailability.PermissionsNotGranted -> "Not connected"
                HealthConnectAvailability.NotInstalled, HealthConnectAvailability.UpdateRequired -> "Not available"
            }
            _state.update { it.copy(healthConnectStatus = text) }
        }
    }

    class Factory(
        private val profileRepository: ProfileRepository,
        private val rhrDataSource: RhrDataSource
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = ProfileHubViewModel(profileRepository, rhrDataSource) as T
    }
}

@Composable
fun ProfileHubScreen(
    viewModel: ProfileHubViewModel,
    onEditProfile: () -> Unit,
    onOpenHealthConnect: () -> Unit,
    onOpenMeasurements: () -> Unit,
    onOpenHowAi: () -> Unit,
    onOpenLibrary: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenImport: () -> Unit = {},
    modifier: Modifier = Modifier,
    /** google-signin: Profile hub > Account (name, email, Sign out, Delete account). */
    accountSection: @Composable () -> Unit = {}
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) {
        viewModel.refreshHealthConnect()
        onPauseOrDispose { }
    }
    ProfileHubContent(state, BuildConfig.VERSION_NAME, onEditProfile, onOpenHealthConnect, onOpenMeasurements, onOpenHowAi, modifier, onOpenLibrary, onOpenSettings, onOpenImport, accountSection)
}

@Composable
fun ProfileHubContent(
    state: ProfileHubUiState,
    versionName: String,
    onEditProfile: () -> Unit,
    onOpenHealthConnect: () -> Unit,
    onOpenMeasurements: () -> Unit,
    onOpenHowAi: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenLibrary: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenImport: () -> Unit = {},
    accountSection: @Composable () -> Unit = {}
) {
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        ScreenHeader(title = "Profile")

        AppCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Training profile", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                TextAction("Edit", onClick = onEditProfile)
            }
            val profile = state.profile
            if (profile != null) {
                Column(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    InfoLine("Experience", profile.experienceLevel.label())
                    InfoLine("Goal", profile.primaryGoal.label())
                    InfoLine("Training days", "${plural(profile.daysPerWeek, "day", "days")} a week")
                    InfoLine("Equipment", equipmentText(profile))
                }
            }
        }

        accountSection()

        Column {
            HubRow("Health Connect", state.healthConnectStatus, onOpenHealthConnect)
            SectionDivider()
            HubRow("Body measurements", null, onOpenMeasurements)
            SectionDivider()
            HubRow("Exercise library", null, onOpenLibrary)
            SectionDivider()
            HubRow("Import workout history", null, onOpenImport)
            SectionDivider()
            HubRow("Settings", null, onOpenSettings)
            SectionDivider()
            HubRow("How AutoFit uses AI", null, onOpenHowAi)
        }

        Text(
            "AutoFit $versionName",
            style = MaterialTheme.typography.labelSmall,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = AutoFitTheme.colors.TextSecondary, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun HubRow(title: String, status: String?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        if (status != null) Text(status, style = MaterialTheme.typography.bodyMedium, color = AutoFitTheme.colors.TextSecondary)
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = AutoFitTheme.colors.TextSecondary)
    }
}

internal fun equipmentText(profile: UserProfile): String {
    val base = when (profile.trainingLocation) {
        TrainingLocation.GYM -> "Full gym"
        TrainingLocation.HOME -> {
            val ticked = (Equipment.HOME_OPTIONS + Equipment.CARDIO_OPTIONS).filter { it in profile.homeEquipment }
            if (ticked.isEmpty()) "Home, bodyweight only"
            else "Home: " + ticked.joinToString(", ") { it.label }
        }
    }
    return if (profile.hasPool) "$base, pool" else base
}

private fun ExperienceLevel.label() = label

private fun TrainingGoal.label() = when (this) {
    TrainingGoal.HYPERTROPHY -> "Hypertrophy"
    TrainingGoal.STRENGTH -> "Strength"
    TrainingGoal.GENERAL_FITNESS -> "General fitness"
}

@Preview(showBackground = true, heightDp = 700)
@Composable
private fun ProfileHubPreview() {
    AutoFitTheme {
        ProfileHubContent(
            ProfileHubUiState(
                UserProfile(ExperienceLevel.CONSISTENT, TrainingGoal.STRENGTH, 4, TrainingLocation.HOME, setOf(Equipment.DUMBBELLS, Equipment.BENCH)),
                "Connected"
            ),
            "1.0", {}, {}, {}, {}
        )
    }
}

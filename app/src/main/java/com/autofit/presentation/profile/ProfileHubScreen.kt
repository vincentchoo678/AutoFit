package com.autofit.presentation.profile

import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.autofit.BuildConfig
import com.autofit.domain.auth.AuthUser
import com.autofit.domain.model.Equipment
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.HealthConnectAvailability
import com.autofit.domain.model.TrainingGoal
import com.autofit.domain.model.TrainingLocation
import com.autofit.domain.model.UserProfile
import com.autofit.domain.repository.ProfileRepository
import com.autofit.domain.repository.RhrDataSource
import com.autofit.presentation.auth.InitialsAvatar
import com.autofit.presentation.common.TestTags
import com.autofit.presentation.common.ui.ScreenHeader
import com.autofit.presentation.common.ui.SectionDivider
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
    /** The signed-in user (identity header); null hides the header and Sign out. */
    user: AuthUser? = null,
    onOpenAccount: () -> Unit = {},
    onSignOut: () -> Unit = {},
    /** The account dialogs (Sign out confirm), drawn over the hub. */
    accountDialogs: @Composable () -> Unit = {}
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) {
        viewModel.refreshHealthConnect()
        onPauseOrDispose { }
    }
    accountDialogs()
    ProfileHubContent(
        state, BuildConfig.VERSION_NAME, onEditProfile, onOpenHealthConnect, onOpenMeasurements, onOpenHowAi, modifier,
        onOpenLibrary, onOpenSettings, onOpenImport, user, onOpenAccount, onSignOut
    )
}

/**
 * Profile hub (profile-today-polish §2.1), organised like a standard app profile: who you are first, then TRAINING / DATA / APP
 * sections of plain rows (one visual system, no boxed cards), Sign out at the bottom. Delete account lives on the Account screen.
 */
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
    user: AuthUser? = null,
    onOpenAccount: () -> Unit = {},
    onSignOut: () -> Unit = {}
) {
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        ScreenHeader(title = "Profile")

        if (user != null) ProfileIdentityHeader(user, onOpenAccount)

        HubSection("Training") {
            HubRow(
                "Training profile",
                state.profile?.let(::trainingSummary),
                onEditProfile,
                Modifier.testTag(TestTags.PROFILE_EDIT).semantics { contentDescription = "Edit training profile" }
            )
            SectionDivider()
            HubRow("Body measurements", null, onOpenMeasurements)
            SectionDivider()
            HubRow("Exercise library", null, onOpenLibrary)
        }

        HubSection("Data") {
            HubRow("Health Connect", state.healthConnectStatus, onOpenHealthConnect)
            SectionDivider()
            HubRow("Import workout history", null, onOpenImport)
        }

        HubSection("App") {
            HubRow("Settings", null, onOpenSettings)
            SectionDivider()
            HubRow("How AutoFit uses AI", null, onOpenHowAi)
        }

        if (user != null) {
            // Plain text colour, not red: signing out keeps every workout on the phone (same confirm dialog as before).
            Text(
                "Sign out",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onSignOut)
                    .padding(vertical = 12.dp).testTag(TestTags.ACCOUNT_SIGN_OUT)
            )
        }

        Text(
            "AutoFit $versionName",
            style = MaterialTheme.typography.labelSmall,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/** Initials, name and email; one tap target that opens the Account screen. */
@Composable
fun ProfileIdentityHeader(user: AuthUser, onOpenAccount: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClick = onOpenAccount).padding(vertical = 8.dp)
            .testTag(TestTags.PROFILE_HEADER),
        verticalAlignment = Alignment.CenterVertically
    ) {
        InitialsAvatar(initials(user.displayName, user.email))
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(identityTitle(user.displayName, user.email), style = MaterialTheme.typography.titleMedium)
            Text(
                user.email.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                color = AutoFitTheme.colors.TextSecondary,
                modifier = Modifier.testTag(TestTags.ACCOUNT_EMAIL)
            )
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = AutoFitTheme.colors.TextSecondary)
    }
}

@Composable
private fun HubSection(title: String, content: @Composable () -> Unit) {
    Column {
        Text(
            title.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = AutoFitTheme.colors.TextSecondary,
            modifier = Modifier.padding(bottom = 2.dp)
        )
        content()
    }
}

@Composable
private fun HubRow(title: String, status: String?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (status == null) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        } else {
            // The title keeps its width; the status takes what is left, right-aligned next to the chevron.
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                status,
                style = MaterialTheme.typography.bodyMedium,
                color = AutoFitTheme.colors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1f).padding(start = 12.dp)
            )
        }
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

@Preview(showBackground = true, heightDp = 700)
@Composable
private fun ProfileHubPreview() {
    AutoFitTheme {
        ProfileHubContent(
            ProfileHubUiState(
                UserProfile(ExperienceLevel.CONSISTENT, TrainingGoal.STRENGTH, 4, TrainingLocation.HOME, setOf(Equipment.DUMBBELLS, Equipment.BENCH)),
                "Connected"
            ),
            "1.0", {}, {}, {}, {},
            user = AuthUser("u", "Test user", "test.user@autofit.debug")
        )
    }
}

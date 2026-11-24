package com.autofit.presentation.auth

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.autofit.presentation.common.BackTopAppBar
import com.autofit.presentation.common.TestTags
import com.autofit.presentation.common.ui.SectionDivider
import com.autofit.presentation.profile.identityTitle
import com.autofit.presentation.profile.initials
import com.autofit.presentation.profile.providerLine
import com.autofit.presentation.theme.AutoFitTheme

/**
 * Profile > Account (profile-today-polish §2.2): who is signed in and how, Sign out, and Delete account at the bottom, away from
 * the everyday rows. The dialogs and AccountViewModel are the google-signin ones, unchanged.
 */
@Composable
fun AccountScreen(vm: AccountViewModel, googleIdToken: GoogleIdTokenSource, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val state by vm.state.collectAsStateWithLifecycle()
    AccountDialogs(vm, googleIdToken)
    Column(modifier.fillMaxSize()) {
        BackTopAppBar(title = "Account", onBack = onBack)
        AccountContent(state, onSignOut = vm::askSignOut, onDelete = vm::askDelete)
    }
}

@Composable
fun AccountContent(state: AccountUiState, onSignOut: () -> Unit, onDelete: () -> Unit, modifier: Modifier = Modifier) {
    val user = state.user ?: return
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            InitialsAvatar(initials(user.displayName, user.email))
            Column(Modifier.padding(start = 14.dp)) {
                Text(identityTitle(user.displayName, user.email), style = MaterialTheme.typography.titleMedium)
                Text(
                    user.email.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = AutoFitTheme.colors.TextSecondary,
                    modifier = Modifier.testTag(TestTags.ACCOUNT_EMAIL)
                )
            }
        }
        Text(providerLine(user), style = MaterialTheme.typography.bodyMedium, color = AutoFitTheme.colors.TextBody)
        if (state.reauth == null) {
            state.error?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = AutoFitTheme.colors.Fatigued, modifier = Modifier.testTag(TestTags.ACCOUNT_ERROR))
            }
        }
        SectionDivider()
        AccountActionRow("Sign out", onSignOut, enabled = !state.busy, tag = TestTags.ACCOUNT_SIGN_OUT)
        Spacer(Modifier.height(24.dp))
        SectionDivider()
        // Destructive, so last and in the error colour (platform convention: inside Account, at the bottom).
        AccountActionRow("Delete account", onDelete, enabled = !state.busy, tag = TestTags.ACCOUNT_DELETE, color = AutoFitTheme.colors.Fatigued)
    }
}

/** A plain full-width row (same look as the hub's Sign out row), at least 48 dp tall. */
@Composable
private fun AccountActionRow(text: String, onClick: () -> Unit, enabled: Boolean, tag: String, color: Color = AutoFitTheme.colors.Ink) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        color = if (enabled) color else AutoFitTheme.colors.TextDisabled,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(vertical = 12.dp).testTag(tag)
    )
}

/** 48 dp circle with the user's initials (identity header and Account screen). */
@Composable
fun InitialsAvatar(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier.size(48.dp).clip(CircleShape).background(AutoFitTheme.colors.Ink),
        contentAlignment = Alignment.Center
    ) {
        Text(text, style = MaterialTheme.typography.titleMedium, color = AutoFitTheme.colors.OnInk)
    }
}

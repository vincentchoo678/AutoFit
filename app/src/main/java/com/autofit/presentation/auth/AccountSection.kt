package com.autofit.presentation.auth

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.autofit.domain.auth.AuthError
import com.autofit.domain.auth.AuthResult
import com.autofit.presentation.common.TestTags
import kotlinx.coroutines.CancellationException
import com.autofit.presentation.common.ui.AppCard
import com.autofit.presentation.common.ui.TextAction
import com.autofit.presentation.theme.AutoFitTheme

/** Profile hub > Account (spec §2): name, email, Sign out, Delete account, and the re-auth step (addendum A5). */
@Composable
fun AccountSection(vm: AccountViewModel, googleIdToken: GoogleIdTokenSource) {
    val state by vm.state.collectAsStateWithLifecycle()
    val activity = LocalActivity.current

    // Google accounts: Firebase wants a fresh Google sign-in before deleting, so open the account picker again.
    LaunchedEffect(state.reauth) {
        if (state.reauth == ReauthKind.GOOGLE && activity != null) {
            val result = try {
                googleIdToken(activity)
            } catch (e: CancellationException) {
                // Rotation or leaving the screen: drop the step instead of leaving it half-done (Delete starts it again).
                vm.onGoogleReauthResult(AuthResult.Failure(AuthError.CANCELLED))
                throw e
            }
            vm.onGoogleReauthResult(result)
        }
    }

    AccountCard(state, onSignOut = vm::askSignOut, onDelete = vm::askDelete)

    if (state.confirmSignOut) {
        AlertDialog(
            onDismissRequest = vm::dismiss,
            containerColor = AutoFitTheme.colors.Surface,
            title = { Text("Sign out?") },
            text = { Text("Your workouts stay on this phone. AI features and circles need you to sign in again.") },
            confirmButton = { TextAction("Sign out", vm::confirmSignOut, Modifier.dialogTag(TestTags.ACCOUNT_SIGN_OUT_CONFIRM)) },
            dismissButton = { TextAction("Cancel", vm::dismiss) }
        )
    }

    state.deleteDialog?.let { dialog ->
        AlertDialog(
            onDismissRequest = vm::dismiss,
            containerColor = AutoFitTheme.colors.Surface,
            title = { Text("Delete account?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "This deletes your AutoFit account and any circle membership. Workouts on this phone stay unless you " +
                            "also tick \"Erase data on this phone\"."
                    )
                    Row(
                        Modifier.fillMaxWidth().clickable { vm.setEraseLocalData(!dialog.eraseLocalData) },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = dialog.eraseLocalData,
                            onCheckedChange = vm::setEraseLocalData,
                            modifier = Modifier.dialogTag(TestTags.ACCOUNT_DELETE_ERASE)
                        )
                        Text("Erase data on this phone")
                    }
                }
            },
            confirmButton = {
                TextAction("Delete", vm::confirmDelete, Modifier.dialogTag(TestTags.ACCOUNT_DELETE_CONFIRM), color = AutoFitTheme.colors.Fatigued)
            },
            dismissButton = { TextAction("Cancel", vm::dismiss) }
        )
    }

    if (state.reauth == ReauthKind.PASSWORD) {
        // remember, not rememberSaveable: a password must not go into the saved-instance-state Bundle.
        var password by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = vm::dismiss,
            containerColor = AutoFitTheme.colors.Surface,
            title = { Text("Confirm your password") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("For your security, enter your password to delete the account.")
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Password") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth().dialogTag(TestTags.ACCOUNT_REAUTH_PASSWORD)
                    )
                    state.error?.let { Text(it, color = AutoFitTheme.colors.Fatigued, style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = {
                TextAction(
                    "Delete account",
                    { vm.reauthWithPassword(password) },
                    Modifier.dialogTag(TestTags.ACCOUNT_REAUTH_CONFIRM),
                    enabled = password.isNotEmpty() && !state.busy,
                    color = AutoFitTheme.colors.Fatigued
                )
            },
            dismissButton = { TextAction("Cancel", vm::dismiss) }
        )
    }
}

@Composable
fun AccountCard(state: AccountUiState, onSignOut: () -> Unit, onDelete: () -> Unit) {
    val user = state.user ?: return
    AppCard {
        Text("Account", style = MaterialTheme.typography.titleMedium)
        Column(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            user.displayName?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            Text(
                user.email.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                color = AutoFitTheme.colors.TextSecondary,
                modifier = Modifier.testTag(TestTags.ACCOUNT_EMAIL)
            )
            if (state.reauth == null) {
                state.error?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = AutoFitTheme.colors.Fatigued, modifier = Modifier.testTag(TestTags.ACCOUNT_ERROR))
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            TextAction("Sign out", onSignOut, Modifier.testTag(TestTags.ACCOUNT_SIGN_OUT), enabled = !state.busy)
            TextAction("Delete account", onDelete, Modifier.testTag(TestTags.ACCOUNT_DELETE), enabled = !state.busy, color = AutoFitTheme.colors.Fatigued)
        }
    }
}

// A dialog is its own window, so the root testTagsAsResourceId flag does not reach it (same as Sheet.kt): set it per node.
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
private fun Modifier.dialogTag(tag: String): Modifier = semantics { testTagsAsResourceId = true }.testTag(tag)

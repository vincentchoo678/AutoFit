package com.autofit.presentation.auth

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.autofit.domain.auth.AuthGate
import com.autofit.domain.auth.AuthRepository
import com.autofit.domain.auth.AuthResult
import com.autofit.domain.auth.AuthState
import com.autofit.domain.auth.authGate
import com.autofit.presentation.common.TestTags
import com.autofit.presentation.common.ui.PrimaryButton
import com.autofit.presentation.common.ui.SecondaryButton
import com.autofit.presentation.common.ui.TextAction
import com.autofit.presentation.theme.AutoFitTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import com.autofit.domain.auth.AuthError

const val PRIVACY_URL = "https://autofitmy.com/privacy"
const val TERMS_URL = "https://autofitmy.com/terms"

/** Gets a Google ID token for the account picker (data/auth/GoogleSignInLauncher, wired in MainActivity). */
typealias GoogleIdTokenSource = suspend (Activity) -> AuthResult<String>

/**
 * The sign-in gate (spec §2, addendum A2). Sits in front of the whole app shell: signed out -> Sign in / Create account;
 * a password account with an unverified email -> Verify your email; otherwise [content] (the normal app, which still
 * sends a first run to profile setup). Signing out anywhere flips the state and lands back here; local data is untouched.
 */
@Composable
fun AuthGateHost(
    authRepository: AuthRepository,
    googleIdToken: GoogleIdTokenSource,
    fakeSignIn: (() -> Unit)?,
    content: @Composable () -> Unit
) {
    val flow = remember(authRepository) { authRepository.observe() }
    val initial = remember(authRepository) { authRepository.currentUser()?.let { AuthState.SignedIn(it) } ?: AuthState.SignedOut }
    val authState by flow.collectAsStateWithLifecycle(initialValue = initial)

    when (authGate(authState)) {
        AuthGate.SIGN_IN -> {
            val vm: AuthViewModel = viewModel(factory = AuthViewModel.Factory(authRepository, fakeSignIn))
            AuthScreen(vm, googleIdToken)
        }
        AuthGate.VERIFY_EMAIL -> {
            // Keyed by account, so a new sign-up gets a fresh cooldown.
            val uid = (authState as? AuthState.SignedIn)?.user?.uid.orEmpty()
            val vm: VerifyEmailViewModel = viewModel(key = "verify-$uid", factory = VerifyEmailViewModel.Factory(authRepository))
            VerifyEmailScreen(vm)
        }
        AuthGate.OPEN -> content()
    }
}

@Composable
private fun AuthScreen(vm: AuthViewModel, googleIdToken: GoogleIdTokenSource) {
    val state by vm.state.collectAsStateWithLifecycle()
    val activity = LocalActivity.current
    val scope = rememberCoroutineScope()
    when (state.mode) {
        AuthMode.SIGN_IN -> SignInContent(
            state = state,
            onGoogle = {
                if (activity != null) scope.launch {
                    vm.onGoogleStarted()
                    val result = try {
                        googleIdToken(activity)
                    } catch (e: CancellationException) {
                        // Rotation while the picker is open cancels this scope: reset busy so the buttons work again.
                        vm.onGoogleResult(AuthResult.Failure(AuthError.CANCELLED))
                        throw e
                    }
                    vm.onGoogleResult(result)
                }
            },
            onEmailChange = vm::onEmailChange,
            onPasswordChange = vm::onPasswordChange,
            onSignIn = vm::signIn,
            onForgot = vm::forgotPassword,
            onCreateAccount = vm::showCreateAccount,
            onDebugFakeUser = vm::continueAsTestUser
        )
        AuthMode.CREATE_ACCOUNT -> {
            BackHandler(onBack = vm::showSignIn)
            CreateAccountContent(
                state = state,
                onEmailChange = vm::onEmailChange,
                onPasswordChange = vm::onPasswordChange,
                onCreate = vm::createAccount,
                onBackToSignIn = vm::showSignIn
            )
        }
    }
}

@Composable
fun SignInContent(
    state: AuthUiState,
    onGoogle: () -> Unit,
    onEmailChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onSignIn: () -> Unit,
    onForgot: () -> Unit,
    onCreateAccount: () -> Unit,
    onDebugFakeUser: () -> Unit
) {
    val uri = LocalUriHandler.current
    AuthColumn {
        Wordmark()
        Text(
            "Sign in to save your account and use AI features",
            style = MaterialTheme.typography.bodyLarge,
            color = AutoFitTheme.colors.TextSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        PrimaryButton("Continue with Google", onGoogle, Modifier.testTag(TestTags.SIGNIN_GOOGLE), enabled = !state.busy)
        Text(
            "or use your email",
            style = MaterialTheme.typography.labelMedium,
            color = AutoFitTheme.colors.TextSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        EmailField(state.email, onEmailChange, TestTags.SIGNIN_EMAIL)
        PasswordField(state.password, onPasswordChange, TestTags.SIGNIN_PASSWORD, isError = false)
        Messages(state.error, state.info)
        SecondaryButton("Sign in", onSignIn, Modifier.testTag(TestTags.SIGNIN_SUBMIT), enabled = !state.busy)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextAction("Forgot password?", onForgot, Modifier.testTag(TestTags.SIGNIN_FORGOT), enabled = !state.busy)
            TextAction("Create account", onCreateAccount, Modifier.testTag(TestTags.SIGNIN_CREATE), enabled = !state.busy)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            TextAction("Privacy policy", { uri.openUri(PRIVACY_URL) }, Modifier.testTag(TestTags.SIGNIN_PRIVACY), color = AutoFitTheme.colors.TextSecondary)
            TextAction("Terms", { uri.openUri(TERMS_URL) }, Modifier.testTag(TestTags.SIGNIN_TERMS), color = AutoFitTheme.colors.TextSecondary)
        }
        if (state.showDebugFakeUser) {
            TextAction(
                "Debug: continue as test user",
                onDebugFakeUser,
                Modifier.testTag(TestTags.SIGNIN_DEBUG_FAKE_USER).align(Alignment.CenterHorizontally),
                color = AutoFitTheme.colors.TextSecondary
            )
        }
    }
}

@Composable
fun CreateAccountContent(
    state: AuthUiState,
    onEmailChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onCreate: () -> Unit,
    onBackToSignIn: () -> Unit
) {
    AuthColumn {
        Text("Create account", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(
            "We'll send a link to check it's your email.",
            style = MaterialTheme.typography.bodyMedium,
            color = AutoFitTheme.colors.TextSecondary
        )
        EmailField(state.email, onEmailChange, TestTags.CREATE_EMAIL)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            PasswordField(state.password, onPasswordChange, TestTags.CREATE_PASSWORD, isError = state.passwordRuleError)
            // Always visible (addendum A1); turns to the error colour when the password breaks it.
            Text(
                PASSWORD_RULE_TEXT,
                style = MaterialTheme.typography.labelSmall,
                color = if (state.passwordRuleError) AutoFitTheme.colors.Fatigued else AutoFitTheme.colors.TextSecondary,
                modifier = Modifier.testTag(TestTags.CREATE_PASSWORD_RULE)
            )
        }
        // Firebase's policy error shows its plain message here (addendum A1); the local check only turns the rule red.
        Messages(state.error, state.info)
        PrimaryButton("Create account", onCreate, Modifier.testTag(TestTags.CREATE_SUBMIT), enabled = !state.busy)
        TextAction(
            "I already have an account",
            onBackToSignIn,
            Modifier.testTag(TestTags.CREATE_BACK_TO_SIGNIN).align(Alignment.CenterHorizontally),
            enabled = !state.busy
        )
    }
}

@Composable
private fun VerifyEmailScreen(vm: VerifyEmailViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    VerifyEmailContent(state, onCheck = vm::checkVerified, onResend = vm::resend, onSignOut = vm::signOut)
}

@Composable
fun VerifyEmailContent(state: VerifyEmailUiState, onCheck: () -> Unit, onResend: () -> Unit, onSignOut: () -> Unit) {
    AuthColumn {
        Text("Verify your email", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("We sent a link to", style = MaterialTheme.typography.bodyLarge, color = AutoFitTheme.colors.TextSecondary)
        Text(
            state.email,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.testTag(TestTags.VERIFY_EMAIL_ADDRESS)
        )
        Text(
            "Open it, then come back and tap I've verified.",
            style = MaterialTheme.typography.bodyMedium,
            color = AutoFitTheme.colors.TextSecondary
        )
        PrimaryButton("I've verified", onCheck, Modifier.testTag(TestTags.VERIFY_CHECK), enabled = !state.busy)
        SecondaryButton(
            if (state.resendSecondsLeft > 0) "Resend in ${state.resendSecondsLeft} s" else "Resend",
            onResend,
            Modifier.testTag(TestTags.VERIFY_RESEND),
            enabled = state.canResend
        )
        state.message?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag(TestTags.VERIFY_MESSAGE))
        }
        TextAction("Sign out", onSignOut, Modifier.testTag(TestTags.VERIFY_SIGN_OUT).align(Alignment.CenterHorizontally))
    }
}

@Composable
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
private fun AuthColumn(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(
        // Explicit here too (MainActivity sets it at the root): the Sign-in, Create account and Verify screens must expose
        // their test tags as resource ids for Maestro even if they are ever hosted outside that root.
        Modifier.semantics { testTagsAsResourceId = true }.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(horizontal = 24.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        content = content
    )
}

@Composable
private fun Wordmark() {
    Text(
        "AutoFit",
        style = MaterialTheme.typography.displaySmall,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(top = 24.dp)
    )
}

@Composable
private fun EmailField(value: String, onChange: (String) -> Unit, tag: String) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text("Email") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
        colors = fieldColors(),
        modifier = Modifier.fillMaxWidth().testTag(tag)
    )
}

@Composable
private fun PasswordField(value: String, onChange: (String) -> Unit, tag: String, isError: Boolean) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text("Password") },
        singleLine = true,
        isError = isError,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        colors = fieldColors(),
        modifier = Modifier.fillMaxWidth().testTag(tag)
    )
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = AutoFitTheme.colors.Ink,
    unfocusedBorderColor = AutoFitTheme.colors.Outline,
    errorBorderColor = AutoFitTheme.colors.Fatigued
)

@Composable
private fun Messages(error: String?, info: String?) {
    error?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = AutoFitTheme.colors.Fatigued, modifier = Modifier.testTag(TestTags.AUTH_ERROR)) }
    info?.let { Text(it, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag(TestTags.AUTH_INFO)) }
}

@Preview(showBackground = true, heightDp = 800)
@Composable
private fun SignInPreview() {
    AutoFitTheme { SignInContent(AuthUiState(showDebugFakeUser = true), {}, {}, {}, {}, {}, {}, {}) }
}

@Preview(showBackground = true, heightDp = 700)
@Composable
private fun CreateAccountPreview() {
    AutoFitTheme { CreateAccountContent(AuthUiState(mode = AuthMode.CREATE_ACCOUNT, email = "sam@example.com", passwordRuleError = true), {}, {}, {}, {}) }
}

@Preview(showBackground = true, heightDp = 700)
@Composable
private fun VerifyEmailPreview() {
    AutoFitTheme { VerifyEmailContent(VerifyEmailUiState(email = "sam@example.com", resendSecondsLeft = 42), {}, {}, {}) }
}

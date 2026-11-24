package com.autofit

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.autofit.domain.model.isSimplifiedMode
import com.autofit.domain.settings.AppSettings
import com.autofit.presentation.common.LocalSimplifiedMode
import com.autofit.domain.settings.resolveDark
import com.autofit.presentation.navigation.AutoFitNavHost
import com.autofit.presentation.auth.AuthGateHost
import androidx.compose.foundation.layout.Box
import com.autofit.presentation.theme.AutoFitTheme
import com.autofit.presentation.theme.DarkPalette
import com.autofit.presentation.theme.LightPalette
import com.autofit.domain.readiness.DemoScenario
import com.autofit.presentation.common.LocalDemoLabel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val settings = (application as AutoFitApplication).settingsRepository
        // Read once up front (it is an in-memory value) so a saved Dark choice never flashes light on start.
        val initialTheme = runBlocking { settings.current() }.theme
        setContent {
            // remember: a new map{} flow on every recomposition would restart the collection each time.
            val themeFlow = remember(settings) { settings.observe().map { it.theme } }
            val theme by themeFlow.collectAsStateWithLifecycle(initialValue = initialTheme)
            val dark = theme.resolveDark(isSystemInDarkTheme())

            // Bar icons follow the ACTIVE theme (light icons on dark), whatever the system theme is.
            DisposableEffect(dark) {
                val bar = (if (dark) DarkPalette else LightPalette).Surface.toArgb()
                enableEdgeToEdge(
                    statusBarStyle = if (dark) SystemBarStyle.dark(bar) else SystemBarStyle.light(bar, bar),
                    navigationBarStyle = if (dark) SystemBarStyle.dark(bar) else SystemBarStyle.light(bar, bar)
                )
                onDispose { }
            }

            // Simplified mode (NEW / SOME, "Show RIR (advanced)" off) hides every RIR number app-wide.
            val app = application as AutoFitApplication
            val simplified by remember {
                combine(app.profileRepository.observeProfile(), settings.observe()) { profile, s ->
                    profile != null && isSimplifiedMode(profile.experienceLevel, s.showRirAdvanced)
                }
            }.collectAsStateWithLifecycle(initialValue = false)

            // Demo mode label (debug only; the store is null in release, so this stays null there).
            val demoLabel by remember {
                app.demoScenarioStore?.scenario?.map { s -> s.label.takeIf { s != DemoScenario.OFF } } ?: flowOf(null)
            }.collectAsStateWithLifecycle(initialValue = null)

            CompositionLocalProvider(LocalSimplifiedMode provides simplified, LocalDemoLabel provides demoLabel) {
                AutoFitTheme(theme) {
                    // Once at the root: every testTag below becomes an Android resource id for Maestro `id:` selectors.
                    Scaffold(modifier = Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }) { innerPadding ->
                        // google-signin: the sign-in gate sits in front of the whole app shell (spec §2, addendum A2).
                        Box(Modifier.padding(innerPadding)) {
                            AuthGateHost(
                                authRepository = app.authRepository,
                                googleIdToken = app.googleSignInLauncher::getIdToken,
                                // Debug builds only: "continue as test user" (the switch is null in release).
                                fakeSignIn = app.fakeAuthSwitch?.let { sw -> { sw.setEmailVerified(true); sw.setEnabled(true) } }
                            ) {
                                AutoFitNavHost()
                            }
                        }
                    }
                }
            }
        }
    }
}

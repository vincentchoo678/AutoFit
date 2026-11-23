package com.autofit.screenshots

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.autofit.presentation.theme.AutoFitTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Before
import org.junit.Rule
import org.robolectric.RuntimeEnvironment

/**
 * Base for the JVM screenshot tests (roborazzi-screenshots spec). Every subclass runs twice through
 * ParameterizedRobolectricTestRunner: light, then dark (`+night`, so AutoFitTheme's SYSTEM choice resolves to dark).
 * Fake UI state only: no database, no network, no AI. Images: app/src/test/screenshots/<name>_<light|dark>.png.
 */
abstract class ScreenshotTest(private val night: Boolean) {

    @get:Rule val compose = createComposeRule()

    @Before fun applyTheme() {
        if (night) RuntimeEnvironment.setQualifiers("+night")
    }

    protected fun snap(name: String, content: @Composable () -> Unit) {
        render(content)
        capture(name, compose.onRoot())
    }

    protected fun render(content: @Composable () -> Unit) {
        compose.setContent {
            AutoFitTheme { Surface(Modifier.fillMaxSize()) { content() } }
        }
        compose.waitForIdle()
    }

    /** Captures one node (for example a single exercise card, when the rest of the screen shows a live clock). */
    protected fun capture(name: String, node: SemanticsNodeInteraction) {
        compose.waitForIdle()
        node.captureRoboImage("src/test/screenshots/${name}_${if (night) "dark" else "light"}.png")
    }

    companion object {
        /** Phone size from the spec; en-US so number and date formats never depend on the build machine. */
        const val PHONE = "en-rUS-w411dp-h891dp-xxhdpi"

        fun themes(): List<Array<Any>> = listOf(arrayOf<Any>(false), arrayOf<Any>(true))
    }
}

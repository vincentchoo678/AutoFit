package com.autofit.screenshots

import com.autofit.domain.settings.AppSettings
import com.autofit.presentation.settings.SettingsContent
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Settings with the default values and a typical plate set (no debug-only sections). */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = ScreenshotTest.PHONE)
class SettingsScreenshotTest(night: Boolean) : ScreenshotTest(night) {

    @Test fun settings() = snap("settings") {
        SettingsContent(AppSettings(availablePlatesKg = listOf(25.0, 20.0, 15.0, 10.0, 5.0, 2.5, 1.25)), {}, {}, {}, {}, {})
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "night={0}")
        fun params() = themes()
    }
}

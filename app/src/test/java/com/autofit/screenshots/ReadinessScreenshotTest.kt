package com.autofit.screenshots

import androidx.compose.runtime.CompositionLocalProvider
import com.autofit.domain.model.HealthConnectAvailability
import com.autofit.presentation.common.LocalSimplifiedMode
import com.autofit.presentation.readiness.ReadinessContent
import com.autofit.presentation.readiness.ReadinessUiState
import com.autofit.domain.readiness.Assessment
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Readiness: Green, Red with a check-in reason, and the beginner hold (simplified Red from the check-in only). */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = ScreenshotTest.PHONE)
class ReadinessScreenshotTest(night: Boolean) : ScreenshotTest(night) {

    private fun readiness(name: String, assessment: Assessment, simplified: Boolean = false) = snap("readiness_$name") {
        CompositionLocalProvider(LocalSimplifiedMode provides simplified) {
            ReadinessContent(
                state = ReadinessUiState(isLoading = false, assessment = assessment, healthConnectAvailability = HealthConnectAvailability.Available),
                today = ScreenshotFixtures.TODAY, onConnectClick = {}, onSkipHealthConnect = {}, onUseHealthConnectAgain = {},
                onBack = {}, onChooseWorkout = {}
            )
        }
    }

    @Test fun green() = readiness("green", ScreenshotFixtures.GREEN)
    @Test fun redCheckIn() = readiness("red_check_in", ScreenshotFixtures.RED_CHECK_IN)
    @Test fun beginnerHold() = readiness("beginner_hold", ScreenshotFixtures.RED_CHECK_IN.copy(consecutiveReds = 2, isDeload = true), simplified = true)

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "night={0}")
        fun params() = themes()
    }
}

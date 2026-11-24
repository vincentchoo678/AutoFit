package com.autofit.presentation.common.ui

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import com.autofit.presentation.theme.AutoFitTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** profile-today-polish spec §3 row 9: the chevron is opt-in, so every existing TextAction stays as it was. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-rUS-w411dp-h891dp-xxhdpi")
class TextActionChevronTest {
    @get:Rule val compose = createComposeRule()

    @Test fun row9_defaultHasNoChevron() {
        compose.setContent { AutoFitTheme { TextAction("See details", onClick = {}) } }
        compose.onAllNodesWithTag(TEXT_ACTION_CHEVRON, useUnmergedTree = true).assertCountEquals(0)
    }

    @Test fun showChevron_addsOneChevron_andA48dpTarget() {
        compose.setContent { AutoFitTheme { TextAction("See details", onClick = {}, showChevron = true) } }
        compose.onAllNodesWithTag(TEXT_ACTION_CHEVRON, useUnmergedTree = true).assertCountEquals(1)
        compose.onNodeWithText("See details").assertHeightIsAtLeast(48.dp)
    }
}

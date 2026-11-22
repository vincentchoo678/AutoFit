package com.autofit.presentation.navigation

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import com.autofit.presentation.common.TestTags
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.autofit.presentation.common.ui.SectionDivider
import com.autofit.presentation.theme.AutoFitTheme

enum class MainTab(val label: String, val icon: ImageVector) {
    TODAY("Today", Icons.Filled.Home),
    ROUTINE("Routine", Icons.AutoMirrored.Filled.List),
    HISTORY("History", Icons.Filled.DateRange),
    PROFILE("Profile", Icons.Filled.Person)
}

private fun MainTab.testTag(): String = when (this) {
    MainTab.TODAY -> TestTags.NAV_TODAY
    MainTab.ROUTINE -> TestTags.NAV_ROUTINE
    MainTab.HISTORY -> TestTags.NAV_HISTORY
    MainTab.PROFILE -> TestTags.NAV_PROFILE
}

/** White bar, 1 dp Divider on top, no indicator pill. Selected = Ink icon + Ink SemiBold 12 sp label. */
@Composable
fun AutoFitBottomBar(selected: MainTab, onSelect: (MainTab) -> Unit) {
    Column {
        SectionDivider()
        NavigationBar(
            containerColor = AutoFitTheme.colors.Surface,
            tonalElevation = 0.dp,
            // MainActivity's Scaffold already pads for the system bars; don't add the inset twice.
            windowInsets = WindowInsets(0, 0, 0, 0)
        ) {
            MainTab.entries.forEach { tab ->
                val isSelected = tab == selected
                NavigationBarItem(
                    selected = isSelected,
                    onClick = { onSelect(tab) },
                    icon = { Icon(tab.icon, contentDescription = tab.label) },
                    label = {
                        Text(
                            tab.label,
                            style = TextStyle(
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                            )
                        )
                    },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = AutoFitTheme.colors.Ink,
                        selectedTextColor = AutoFitTheme.colors.Ink,
                        unselectedIconColor = AutoFitTheme.colors.TextSecondary,
                        unselectedTextColor = AutoFitTheme.colors.TextSecondary,
                        indicatorColor = Color.Transparent
                    ),
                    modifier = Modifier.testTag(tab.testTag())
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun BottomBarPreview() {
    AutoFitTheme { AutoFitBottomBar(MainTab.HISTORY, {}) }
}

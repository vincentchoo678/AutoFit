package com.autofit.presentation.common.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.dp
import com.autofit.presentation.theme.AutoFitTheme

/** White bottom sheet: 24 dp top corners, 32x4 dp #D8D8D8 handle, Ink 40% scrim. */
// A sheet is its own window, so the root testTagsAsResourceId flag does not reach it: set it here too (ids only, no visible change).
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
fun AutoFitSheet(
    onDismiss: () -> Unit,
    /** true = always open fully expanded (for tall content with a pinned footer). Default keeps every other sheet as before. */
    skipPartiallyExpanded: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = skipPartiallyExpanded),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = AutoFitTheme.colors.Surface,
        scrimColor = AutoFitTheme.colors.Scrim,
        dragHandle = {
            Box(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.width(32.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(AutoFitTheme.colors.SheetHandle))
            }
        },
        content = {
            Column(
                Modifier.semantics { testTagsAsResourceId = true }.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp),
                content = content
            )
        }
    )
}

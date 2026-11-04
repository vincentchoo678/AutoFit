package com.autofit.presentation.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.autofit.domain.common.AutoFitConstants
import com.autofit.presentation.theme.AutoFitTheme
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Press = one step at once; keep holding = repeat steps (first after [AutoFitConstants.REST_HOLD_DELAY_MS], then every
 * [AutoFitConstants.REST_HOLD_REPEAT_MS], about 8 per second). Stops on release or when the gesture is cancelled.
 */
fun Modifier.repeatOnHold(onStep: () -> Unit): Modifier = composed {
    val current by rememberUpdatedState(onStep)
    pointerInput(Unit) {
        detectTapGestures(onPress = {
            current()
            coroutineScope {
                val repeater = launch {
                    delay(AutoFitConstants.REST_HOLD_DELAY_MS)
                    while (true) {
                        current()
                        delay(AutoFitConstants.REST_HOLD_REPEAT_MS)
                    }
                }
                tryAwaitRelease()
                repeater.cancel()
            }
        })
    }
}

/** Outlined text button that repeats while held (rest dialog -5 s / +5 s). */
@Composable
fun HoldButton(label: String, onStep: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .defaultMinSize(minHeight = 40.dp)
            .clip(RoundedCornerShape(20.dp))
            .border(BorderStroke(1.dp, AutoFitTheme.colors.Outline), RoundedCornerShape(20.dp))
            .semantics { role = Role.Button }
            .repeatOnHold(onStep)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = AutoFitTheme.colors.Ink)
    }
}

package com.eventmanager.app.ui.screens.onboarding

import androidx.compose.foundation.HorizontalScrollbar
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.ScrollbarStyle
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

@Composable
internal actual fun BoardHorizontalScrollbar(scroll: ScrollState, modifier: Modifier) {
    if (scroll.maxValue <= 0) return
    val onSurface = MaterialTheme.colorScheme.onSurface
    HorizontalScrollbar(
        adapter = rememberScrollbarAdapter(scroll),
        modifier = modifier,
        style = ScrollbarStyle(
            minimalHeight = 32.dp,
            thickness = 6.dp,
            shape = CircleShape,
            hoverDurationMillis = 300,
            unhoverColor = onSurface.copy(alpha = 0.22f),
            hoverColor = onSurface.copy(alpha = 0.45f),
        ),
    )
}

/** Pixels per wheel notch, about what a list scrolls for one notch. */
private val WheelStep = 64.dp

internal actual fun Modifier.wheelScrollsSideways(scroll: ScrollState): Modifier = pointerInput(scroll) {
    val step = WheelStep.toPx()
    awaitPointerEventScope {
        while (true) {
            // Main pass, after the columns: a column that scrolled its cards has consumed the wheel.
            val event = awaitPointerEvent(PointerEventPass.Main)
            if (event.type != PointerEventType.Scroll) continue
            val change = event.changes.firstOrNull() ?: continue
            if (change.isConsumed || scroll.maxValue <= 0) continue
            val delta = change.scrollDelta
            if (delta.y == 0f || delta.x != 0f) continue
            scroll.dispatchRawDelta(delta.y * step)
            change.consume()
        }
    }
}

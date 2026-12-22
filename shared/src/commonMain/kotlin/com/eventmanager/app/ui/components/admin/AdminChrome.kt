package com.eventmanager.app.ui.components.admin

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/**
 * Room the admin shell keeps at the bottom of the screen for its floating buttons (the QR
 * scanner and the sync pill on Android, the QR button on desktop). Every scrolling list and
 * column of an admin page ends with at least this much space, so its last row can be scrolled
 * above them; floating buttons of a page sit above it too.
 */
val LocalAdminBottomInset = staticCompositionLocalOf { 0.dp }

/** Bottom padding of a page's scrolling content: the shell's inset plus [extra]. */
@Composable
fun adminBottomPadding(extra: Dp = 16.dp): Dp = LocalAdminBottomInset.current + extra

/** Content padding of a lazy list on an admin page, ending above the shell's floating buttons. */
@Composable
fun adminListPadding(horizontal: Dp = 0.dp, top: Dp = 0.dp, bottomExtra: Dp = 16.dp): PaddingValues =
    PaddingValues(start = horizontal, end = horizontal, top = top, bottom = adminBottomPadding(bottomExtra))

/**
 * Lets a page hide the shell's floating buttons while it shows its own bar at the bottom
 * (quick add, selection bar, a big confirm button). Counted, so nested callers are fine.
 */
@Stable
class AdminFloatingButtons {
    private var hiders by mutableIntStateOf(0)
    val hidden: Boolean get() = hiders > 0
    internal fun hide() { hiders++ }
    internal fun show() { hiders = (hiders - 1).coerceAtLeast(0) }
}

val LocalAdminFloatingButtons = staticCompositionLocalOf<AdminFloatingButtons?> { null }

/**
 * While this is in the composition, the shell hides its floating buttons (QR scanner, sync
 * pill). Put it next to a bottom bar of the page, inside the same condition. A page that hides
 * them must then also leave out the shell's bottom inset from that bar.
 */
@Composable
fun HideAdminFloatingButtons() {
    val buttons = LocalAdminFloatingButtons.current ?: return
    DisposableEffect(buttons) {
        buttons.hide()
        onDispose { buttons.show() }
    }
}

/**
 * A horizontal swipe on a week strip, a month calendar or any "previous / next" control.
 * A drag of 48 dp moves one step (once per gesture); the drag is consumed, so the admin shell
 * does not also switch to another tab.
 */
fun Modifier.swipeToPage(onPrevious: () -> Unit, onNext: () -> Unit): Modifier = composed {
    val previous by rememberUpdatedState(onPrevious)
    val next by rememberUpdatedState(onNext)
    pointerInput(Unit) {
        val threshold = 48.dp.toPx()
        var total = 0f
        var fired = false
        detectHorizontalDragGestures(
            onDragStart = { total = 0f; fired = false },
            onDragEnd = { total = 0f },
            onDragCancel = { total = 0f },
        ) { change, amount ->
            change.consume()
            total += amount
            if (!fired && abs(total) > threshold) {
                fired = true
                if (total < 0) next() else previous()
            }
        }
    }
}

/**
 * Opens the admin's QR scanner, the one behind the floating button. A page that hides the
 * floating buttons can offer it in its own bar so the scanner stays one tap away.
 */
val LocalAdminOpenScanner = staticCompositionLocalOf<(() -> Unit)?> { null }

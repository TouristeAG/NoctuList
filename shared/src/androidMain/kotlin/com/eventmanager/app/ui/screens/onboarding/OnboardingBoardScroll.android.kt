package com.eventmanager.app.ui.screens.onboarding

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
internal actual fun BoardHorizontalScrollbar(scroll: ScrollState, modifier: Modifier) = Unit

internal actual fun Modifier.wheelScrollsSideways(scroll: ScrollState): Modifier = this

internal actual val BoardScrollbarSpace: Dp = 0.dp

internal actual val FooterStartClearance: Dp = 0.dp

/**
 * The Android admin shell's scanner button (bottom start) and sync pill (bottom end): 8 dp margin, 4 dp
 * card padding, a 44 dp card, so they end 56 dp above the bottom; the footer's own 14 dp plus this sits above.
 */
internal actual val FooterBottomClearance: Dp = 52.dp

internal actual fun Modifier.keepsWheel(canScroll: () -> Boolean): Modifier = this

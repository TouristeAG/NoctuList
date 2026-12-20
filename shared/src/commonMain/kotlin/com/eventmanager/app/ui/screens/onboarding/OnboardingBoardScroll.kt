package com.eventmanager.app.ui.screens.onboarding

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp

/** A horizontal scrollbar for the wide board on desktop, shown only while the columns overflow. Nothing on Android. */
@Composable
internal expect fun BoardHorizontalScrollbar(scroll: ScrollState, modifier: Modifier = Modifier)

/**
 * On desktop, a plain mouse wheel over the board that no column takes scrolls the board sideways.
 * Unchanged on Android.
 */
internal expect fun Modifier.wheelScrollsSideways(scroll: ScrollState): Modifier

/** Room kept under the wide board's columns for [BoardHorizontalScrollbar]: 12 dp on desktop, none on Android. */
internal expect val BoardScrollbarSpace: Dp

/**
 * Room the board's footer keeps at its start for the admin shell's scanner button, drawn over the bottom
 * start corner: on desktop a 56 dp button 16 dp from the edges, so 84 dp; none on Android, see [FooterBottomClearance].
 */
internal expect val FooterStartClearance: Dp

/**
 * Room the board's footer keeps under it: on Android the scanner button and the sync pill sit over both
 * bottom corners (up to 56 dp from the bottom), so the footer rests above them; none on desktop.
 */
internal expect val FooterBottomClearance: Dp

/**
 * A list of cards keeps the wheel while it can scroll: at its top or bottom the wheel stops there,
 * instead of sliding the whole board sideways and losing the column. Desktop only.
 */
internal expect fun Modifier.keepsWheel(canScroll: () -> Boolean): Modifier

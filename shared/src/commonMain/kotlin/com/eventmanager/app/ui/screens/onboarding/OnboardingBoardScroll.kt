package com.eventmanager.app.ui.screens.onboarding

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** A horizontal scrollbar for the wide board on desktop, shown only while the columns overflow. Nothing on Android. */
@Composable
internal expect fun BoardHorizontalScrollbar(scroll: ScrollState, modifier: Modifier = Modifier)

/**
 * On desktop, a plain mouse wheel over the board that no column takes scrolls the board sideways.
 * Unchanged on Android.
 */
internal expect fun Modifier.wheelScrollsSideways(scroll: ScrollState): Modifier

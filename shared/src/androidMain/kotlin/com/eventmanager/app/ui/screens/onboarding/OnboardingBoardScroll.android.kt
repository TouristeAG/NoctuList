package com.eventmanager.app.ui.screens.onboarding

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
internal actual fun BoardHorizontalScrollbar(scroll: ScrollState, modifier: Modifier) = Unit

internal actual fun Modifier.wheelScrollsSideways(scroll: ScrollState): Modifier = this

package com.eventmanager.app.ui.components.admin

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.window.DialogProperties

@OptIn(ExperimentalComposeUiApi::class)
internal actual fun adminDialogProperties(): DialogProperties = DialogProperties(
    dismissOnBackPress = true,
    dismissOnClickOutside = false,
    usePlatformDefaultWidth = false,
    usePlatformInsets = false,
    scrimColor = Color.Transparent,
)

internal actual val adminDialogDrawsScrim: Boolean = true

internal actual fun fullScreenPageDialogProperties(dismissOnBackPress: Boolean): DialogProperties = DialogProperties(
    dismissOnBackPress = dismissOnBackPress,
    dismissOnClickOutside = false,
    usePlatformDefaultWidth = false,
)

@androidx.compose.runtime.Composable
internal actual fun FullScreenPageSystemBars() = Unit

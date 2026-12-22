package com.eventmanager.app.ui.components.admin

import androidx.compose.ui.window.DialogProperties

internal actual fun adminDialogProperties(): DialogProperties = DialogProperties(
    dismissOnBackPress = true,
    dismissOnClickOutside = false,
    usePlatformDefaultWidth = false,
)

internal actual val adminDialogDrawsScrim: Boolean = false

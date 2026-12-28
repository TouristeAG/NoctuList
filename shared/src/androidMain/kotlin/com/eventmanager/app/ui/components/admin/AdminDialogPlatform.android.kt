package com.eventmanager.app.ui.components.admin

import androidx.compose.ui.window.DialogProperties

internal actual fun adminDialogProperties(): DialogProperties = DialogProperties(
    dismissOnBackPress = true,
    dismissOnClickOutside = false,
    usePlatformDefaultWidth = false,
)

internal actual val adminDialogDrawsScrim: Boolean = false

internal actual fun fullScreenPageDialogProperties(dismissOnBackPress: Boolean): DialogProperties = DialogProperties(
    dismissOnBackPress = dismissOnBackPress,
    dismissOnClickOutside = false,
    usePlatformDefaultWidth = false,
    decorFitsSystemWindows = false,
)

@androidx.compose.runtime.Composable
internal actual fun FullScreenPageSystemBars() {
    val view = androidx.compose.ui.platform.LocalView.current
    val dark = isDarkScheme()
    androidx.compose.runtime.SideEffect {
        val window = (view.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window ?: return@SideEffect
        window.setDimAmount(0f)
        androidx.core.view.WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
    }
}

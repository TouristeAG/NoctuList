package com.eventmanager.app.ui.components.admin

import androidx.compose.ui.window.DialogProperties

/**
 * Window settings of a centred admin dialog. Clicks outside the card are handled by the dialog
 * itself so it can animate out first.
 */
internal expect fun adminDialogProperties(): DialogProperties

/**
 * True where the dialog paints its own fading scrim (desktop). On Android the dialog window
 * already dims what is behind it, so a second scrim would only darken it twice.
 */
internal expect val adminDialogDrawsScrim: Boolean

/**
 * Window settings of a page shown as a dialog that fills a phone screen. On Android the window
 * reaches under the status and navigation bars, so the page colour covers them instead of the
 * grey dim; the content pads itself with the system bar insets.
 */
internal expect fun fullScreenPageDialogProperties(dismissOnBackPress: Boolean): DialogProperties

/**
 * Call inside such a dialog when it covers the whole screen: no dim behind it, and status and
 * navigation bar icons that read on the page colour. No-op on desktop.
 */
@androidx.compose.runtime.Composable
internal expect fun FullScreenPageSystemBars()

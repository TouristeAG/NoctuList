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

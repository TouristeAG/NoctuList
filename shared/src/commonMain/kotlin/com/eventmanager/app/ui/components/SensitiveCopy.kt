package com.eventmanager.app.ui.components

import androidx.compose.runtime.Composable

/**
 * Copies a secret (the Intégration reception address) to the clipboard. On Android 13 and later the clip is marked
 * sensitive, so the system does not show it in its copy preview; elsewhere it is a plain copy.
 */
@Composable
expect fun rememberSensitiveCopy(): (String) -> Unit

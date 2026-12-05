package com.eventmanager.app.ui.screens.photobooth

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.eventmanager.app.platform.PlatformContext
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel

/**
 * The PhotoBooth as the welcome screen opens it: the booth, or its settings. The session is kept while the
 * settings are open. It ends when the group leaves ([PhotoBoothFlow]) or when an administrator turns the space off,
 * here or on another device, which also sends the device back through [onExit].
 */
@Composable
fun PhotoBoothSpace(
    viewModel: EventManagerViewModel,
    platformContext: PlatformContext,
    onExit: () -> Unit,
) {
    var inSettings by rememberSaveable { mutableStateOf(false) }

    val spaces by viewModel.enabledSpaces.collectAsState()
    LaunchedEffect(spaces.photobooth) {
        if (!spaces.photobooth) {
            viewModel.photoBoothSessionHolder.endSessionNow()
            onExit()
        }
    }

    if (inSettings) {
        PhotoBoothSettingsScreen(viewModel, platformContext, onBack = { inSettings = false })
    } else {
        PhotoBoothFlow(viewModel, platformContext, onExit = onExit, onOpenSettings = { inSettings = true })
    }
}

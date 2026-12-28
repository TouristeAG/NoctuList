package com.eventmanager.app.ui.screens.photobooth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.eventmanager.app.data.sync.settingsManagerFor
import com.eventmanager.app.platform.PlatformBackHandler
import com.eventmanager.app.platform.PlatformContext
import com.eventmanager.app.ui.screens.SettingsScreen
import com.eventmanager.app.ui.screens.SettingsScreenVariant
import com.eventmanager.app.ui.screens.SpaceSettingsFrame
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel

/** Settings of the PhotoBooth: the shared settings screen with the booth's own rows first, over the booth's background. */
@Composable
fun PhotoBoothSettingsScreen(
    viewModel: EventManagerViewModel,
    platformContext: PlatformContext,
    onBack: () -> Unit,
    onFactoryResetComplete: () -> Unit = {},
) {
    PlatformBackHandler(onBack = onBack)
    val settingsManager = remember(platformContext) { settingsManagerFor(platformContext) }
    androidx.compose.runtime.CompositionLocalProvider(com.eventmanager.app.ui.components.admin.LocalUiOpacityOverride provides com.eventmanager.app.ui.platform.AppAppearanceState.photoBoothUiOpacity) {
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        PhotoBoothBackground(settingsManager)
        SpaceSettingsFrame(onBack = onBack) { frameModifier ->
            SettingsScreen(
                viewModel = viewModel,
                variant = SettingsScreenVariant.PhotoBoothBasic,
                onFactoryResetComplete = onFactoryResetComplete,
                modifier = Modifier
                    .fillMaxSize()
                    .then(frameModifier),
            )
        }
    }
    }
}

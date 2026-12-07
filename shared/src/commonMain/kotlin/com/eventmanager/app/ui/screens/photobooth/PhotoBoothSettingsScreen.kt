package com.eventmanager.app.ui.screens.photobooth

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.eventmanager.app.platform.PlatformBackHandler
import com.eventmanager.app.platform.PlatformContext
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.settings_title
import com.eventmanager.app.resources.setup_back
import com.eventmanager.app.ui.screens.SettingsScreen
import com.eventmanager.app.ui.screens.SettingsScreenVariant
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel
import org.jetbrains.compose.resources.stringResource

/** Settings of the PhotoBooth: the shared settings screen with the booth's own rows first. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhotoBoothSettingsScreen(
    viewModel: EventManagerViewModel,
    platformContext: PlatformContext,
    onBack: () -> Unit,
) {
    PlatformBackHandler(onBack = onBack)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(Res.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(Res.string.setup_back))
                    }
                },
            )
        },
    ) { padding ->
        SettingsScreen(
            viewModel = viewModel,
            variant = SettingsScreenVariant.PhotoBoothBasic,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        )
    }
}

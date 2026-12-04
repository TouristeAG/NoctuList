package com.eventmanager.app.ui.screens.cloakroom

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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.eventmanager.app.data.cloakroom.CloakroomVenueRef
import com.eventmanager.app.data.cloakroom.cloakroomVenueOptions
import com.eventmanager.app.platform.PlatformBackHandler
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.settings_title
import com.eventmanager.app.resources.setup_back
import com.eventmanager.app.ui.screens.SettingsScreen
import com.eventmanager.app.ui.screens.SettingsScreenVariant
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel
import org.jetbrains.compose.resources.stringResource

/**
 * Settings of the cloakroom mode: the shared settings screen with the cloakroom's own rows
 * (venue, scan feedback, inventory) first. The venue choice is only reported through
 * [onVenueChange]; the caller stores it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CloakroomSettingsScreen(
    viewModel: EventManagerViewModel,
    venue: CloakroomVenueRef?,
    onVenueChange: (CloakroomVenueRef) -> Unit,
    onOpenInventory: () -> Unit,
    onBack: () -> Unit,
    onFactoryResetComplete: () -> Unit = {},
) {
    val venues by viewModel.venues.collectAsState()
    val cards by viewModel.cloakroomCards.collectAsState()
    val showOrg = viewModel.cloakroomOrgIds().size > 1
    var pickingVenue by rememberSaveable { mutableStateOf(false) }

    // Composed after the caller's handler, so system back closes the venue step first.
    PlatformBackHandler(enabled = pickingVenue) { pickingVenue = false }

    if (pickingVenue) {
        CloakroomVenuePickerScreen(
            options = cloakroomVenueOptions(venues, cards, viewModel.cloakroomOrgIds()),
            selected = venue,
            showOrg = showOrg,
            onPick = {
                onVenueChange(it)
                pickingVenue = false
            },
            onBack = { pickingVenue = false },
            orgLabel = viewModel::cloakroomOrgLabel,
        )
        return
    }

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
            variant = SettingsScreenVariant.CloakroomBasic,
            onFactoryResetComplete = onFactoryResetComplete,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            cloakroom = CloakroomSettingsEntry(
                venueLabel = venue?.let {
                    if (showOrg && it.orgId.isNotBlank()) "${it.venueName} · ${viewModel.cloakroomOrgLabel(it.orgId)}"
                    else it.venueName
                },
                onChooseVenue = { pickingVenue = true },
                onOpenInventory = onOpenInventory,
            ),
        )
    }
}

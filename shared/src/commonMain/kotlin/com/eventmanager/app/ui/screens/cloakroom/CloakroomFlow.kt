package com.eventmanager.app.ui.screens.cloakroom

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.eventmanager.app.data.cloakroom.CloakroomVenueRef
import com.eventmanager.app.data.cloakroom.cloakroomVenueOptions
import com.eventmanager.app.data.cloakroom.cloakroomVenueToPersist
import com.eventmanager.app.data.cloakroom.defaultCloakroomVenue
import com.eventmanager.app.data.models.Guest
import com.eventmanager.app.data.models.SalesCategory
import com.eventmanager.app.data.models.SalesSheetItem
import com.eventmanager.app.data.models.Volunteer
import com.eventmanager.app.data.sync.settingsManagerFor
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.platform.PlatformBackHandler
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.back
import com.eventmanager.app.ui.components.KeepAwakeSpace
import com.eventmanager.app.ui.components.KeepScreenAwakeForSpace
import com.eventmanager.app.ui.screens.PosFlow
import com.eventmanager.app.ui.screens.performPosFlowExit
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel
import org.jetbrains.compose.resources.stringResource

private enum class CloakroomSection { Scan, Settings, Inventory, Pos }

/**
 * Cloakroom mode: scan, settings, inventory and the POS, with the venue chosen once per device.
 * Back goes Inventory → Settings → Scan → [onExit].
 */
@Composable
fun CloakroomFlow(
    viewModel: EventManagerViewModel,
    salesItems: List<SalesSheetItem>,
    volunteers: List<Volunteer>,
    guests: List<Guest>,
    onExit: () -> Unit,
    onFactoryResetComplete: () -> Unit,
) {
    val platformContext = LocalPlatformContext.current
    val settingsManager = remember(platformContext) { settingsManagerFor(platformContext) }
    var sectionName by rememberSaveable { mutableStateOf(CloakroomSection.Scan.name) }
    val section = CloakroomSection.valueOf(sectionName)

    val venues by viewModel.venues.collectAsState()
    val cards by viewModel.cloakroomCards.collectAsState()
    val orgIds = viewModel.cloakroomOrgIds()
    val options = remember(venues, cards, orgIds) { cloakroomVenueOptions(venues, cards, orgIds) }
    var savedVenue by remember { mutableStateOf(settingsManager.getCloakroomVenue()) }
    // Recomputed when the options change, so a venue removed while the mode is open falls back too.
    val venue: CloakroomVenueRef? = remember(savedVenue, options, cards) {
        savedVenue?.takeIf { it in options } ?: defaultCloakroomVenue(options, cards)
    }
    LaunchedEffect(venue) {
        cloakroomVenueToPersist(savedVenue, venue)?.let {
            settingsManager.setCloakroomVenue(it)
            savedVenue = it
        }
    }
    val chooseVenue: (CloakroomVenueRef) -> Unit = {
        settingsManager.setCloakroomVenue(it)
        savedVenue = it
    }

    // PosFlow holds its own lock with the POS switch.
    KeepScreenAwakeForSpace(KeepAwakeSpace.Cloakroom, active = section != CloakroomSection.Pos)

    // Composed before the screens so their own handlers (settings venue step, POS) take priority.
    PlatformBackHandler {
        when (section) {
            CloakroomSection.Inventory -> sectionName = CloakroomSection.Settings.name
            CloakroomSection.Settings -> sectionName = CloakroomSection.Scan.name
            CloakroomSection.Scan -> onExit()
            CloakroomSection.Pos -> performPosFlowExit(viewModel) { sectionName = CloakroomSection.Scan.name }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        when {
            section == CloakroomSection.Pos -> PosFlow(
                viewModel = viewModel,
                salesItems = salesItems,
                volunteers = volunteers,
                guests = guests,
                onBack = { sectionName = CloakroomSection.Scan.name },
                onFactoryResetComplete = onFactoryResetComplete,
            )
            section == CloakroomSection.Settings -> CloakroomSettingsScreen(
                viewModel = viewModel,
                venue = venue,
                onVenueChange = chooseVenue,
                onOpenInventory = { sectionName = CloakroomSection.Inventory.name },
                onBack = { sectionName = CloakroomSection.Scan.name },
            )
            venue == null -> Column(Modifier.fillMaxSize()) {
                IconButton(
                    onClick = {
                        if (section == CloakroomSection.Inventory) sectionName = CloakroomSection.Settings.name
                        else onExit()
                    },
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(Res.string.back))
                }
                CloakroomVenuePicker(
                    options = options,
                    showOrg = orgIds.size > 1,
                    onPick = chooseVenue,
                    orgLabel = viewModel::cloakroomOrgLabel,
                )
            }
            section == CloakroomSection.Inventory -> CloakroomInventoryScreen(
                viewModel = viewModel,
                venue = venue,
                onBack = { sectionName = CloakroomSection.Settings.name },
            )
            else -> CloakroomScanScreen(
                viewModel = viewModel,
                venue = venue,
                showPosButton = true,
                onBack = onExit,
                onOpenSettings = { sectionName = CloakroomSection.Settings.name },
                onOpenPos = {
                    val hasCloakroomItem = salesItems.any { item ->
                        SalesCategory.parseList(item.categories).contains(SalesCategory.VESTIAIRE)
                    }
                    if (hasCloakroomItem) settingsManager.setPosSelectedCategoryName(SalesCategory.VESTIAIRE.name)
                    sectionName = CloakroomSection.Pos.name
                },
            )
        }
    }
}

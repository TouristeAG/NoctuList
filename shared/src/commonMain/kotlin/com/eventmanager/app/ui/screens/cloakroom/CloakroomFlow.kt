package com.eventmanager.app.ui.screens.cloakroom

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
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
import com.eventmanager.app.platform.isDesktop
import com.eventmanager.app.ui.components.AppBackgroundAnimation
import com.eventmanager.app.ui.components.KeepAwakeSpace
import com.eventmanager.app.ui.components.KeepScreenAwakeForSpace
import com.eventmanager.app.ui.screens.PosFlow
import com.eventmanager.app.ui.screens.performPosFlowExit
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel

private enum class CloakroomSection { Scan, Venue, Settings, Inventory, Pos }

/**
 * Cloakroom mode: scan, settings, inventory and the POS, with the venue chosen once per device.
 * Back goes Inventory → Settings → Scan → [onExit]; the venue choice opened from the scan screen goes back to it.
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

    // An admin turned the Vestiaire off (here or on another device): back to the welcome screen.
    val spaces by viewModel.enabledSpaces.collectAsState()
    LaunchedEffect(spaces.cloakroom) {
        if (!spaces.cloakroom) {
            if (section == CloakroomSection.Pos) viewModel.endPosSession()
            onExit()
        }
    }

    val venues by viewModel.venues.collectAsState()
    val cards by viewModel.cloakroomCards.collectAsState()
    val orgIds = viewModel.cloakroomOrgIds()
    val options = remember(venues, cards, orgIds) { cloakroomVenueOptions(venues, cards, orgIds) }
    var savedVenue by remember { mutableStateOf(settingsManager.getCloakroomVenue()) }
    // Recomputed when the options change, so a venue removed while the mode is open falls back too.
    val venue: CloakroomVenueRef? = remember(savedVenue, options) {
        savedVenue?.takeIf { it in options } ?: defaultCloakroomVenue(options)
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
            CloakroomSection.Settings, CloakroomSection.Venue -> sectionName = CloakroomSection.Scan.name
            CloakroomSection.Scan -> onExit()
            CloakroomSection.Pos -> performPosFlowExit(viewModel) { sectionName = CloakroomSection.Scan.name }
        }
    }

    androidx.compose.runtime.CompositionLocalProvider(com.eventmanager.app.ui.components.admin.LocalUiOpacityOverride provides com.eventmanager.app.ui.platform.AppAppearanceState.cloakroomUiOpacity) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        // The POS draws its own background, with its own style.
        if (section != CloakroomSection.Pos) {
            // The Vestiaire's own background, set in its settings apart from the admin one.
            val style = com.eventmanager.app.ui.components.rememberCloakroomBackgroundAnimationStyle(settingsManager)
            val opacity = remember(style, com.eventmanager.app.ui.platform.AppAppearanceState.refreshNonce) { settingsManager.getCloakroomBackgroundAnimationOpacity() }
            AppBackgroundAnimation(
                style = style,
                opacity = opacity,
                settingsManager = settingsManager,
                isDesktop = platformContext.isDesktop,
                blur = com.eventmanager.app.ui.platform.AppAppearanceState.cloakroomBlur,
            )
        }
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
                onFactoryResetComplete = onFactoryResetComplete,
            )
            section == CloakroomSection.Venue -> CloakroomVenuePickerScreen(
                options = options,
                selected = venue,
                showOrg = orgIds.size > 1,
                onPick = {
                    chooseVenue(it)
                    sectionName = CloakroomSection.Scan.name
                },
                onBack = { sectionName = CloakroomSection.Scan.name },
                orgLabel = viewModel::cloakroomOrgLabel,
            )
            venue == null -> CloakroomVenuePickerScreen(
                options = options,
                selected = null,
                showOrg = orgIds.size > 1,
                onPick = chooseVenue,
                onBack = {
                    if (section == CloakroomSection.Inventory) sectionName = CloakroomSection.Settings.name
                    else onExit()
                },
                orgLabel = viewModel::cloakroomOrgLabel,
            )
            section == CloakroomSection.Inventory -> CloakroomInventoryScreen(
                viewModel = viewModel,
                venue = venue,
                onBack = { sectionName = CloakroomSection.Settings.name },
            )
            else -> CloakroomScanScreen(
                viewModel = viewModel,
                venue = venue,
                showPosButton = spaces.pos,
                onBack = onExit,
                onOpenSettings = { sectionName = CloakroomSection.Settings.name },
                venueOptions = options,
                venueLabel = { option ->
                    if (orgIds.size > 1) "${option.venueName} · ${viewModel.cloakroomOrgLabel(option.orgId)}" else option.venueName
                },
                onPickVenue = chooseVenue,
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
}

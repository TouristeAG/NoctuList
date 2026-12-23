package com.eventmanager.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.models.Guest
import com.eventmanager.app.data.sync.settingsManagerFor
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.*
import com.eventmanager.app.ui.components.FirebaseOrgSwitcher
import com.eventmanager.app.ui.components.FirebaseOrgSwitcherPlacement
import com.eventmanager.app.ui.components.KeepAwakeSpace
import com.eventmanager.app.ui.components.KeepScreenAwakeToggle
import com.eventmanager.app.ui.components.SyncStatusPill
import com.eventmanager.app.ui.components.admin.ProvideAdminMotion
import com.eventmanager.app.ui.components.admin.adminEntrance
import com.eventmanager.app.ui.components.admin.rememberAdminEntrance
import com.eventmanager.app.ui.components.rememberTemporaryGuestFeatures
import com.eventmanager.app.ui.screens.billetterie.BilleterieAnnouncePill
import com.eventmanager.app.ui.screens.billetterie.BilleterieClock
import com.eventmanager.app.ui.screens.billetterie.BilleterieCounterCard
import com.eventmanager.app.ui.screens.billetterie.BilleterieDestinationCard
import com.eventmanager.app.ui.screens.billetterie.BilleterieEveningCard
import com.eventmanager.app.ui.screens.billetterie.BilleterieHomeSearch
import com.eventmanager.app.ui.screens.billetterie.BilleterieHomeTitle
import com.eventmanager.app.ui.screens.billetterie.BilleteriePendingFiche
import com.eventmanager.app.ui.screens.billetterie.BilleterieScannerCard
import com.eventmanager.app.ui.screens.billetterie.BilleterieSettingsCircle
import com.eventmanager.app.ui.screens.billetterie.HomeSize
import com.eventmanager.app.ui.screens.billetterie.billeterieGuestListIcon
import com.eventmanager.app.ui.screens.billetterie.billeteriePosIcon
import com.eventmanager.app.ui.screens.billetterie.billeterieTonight
import com.eventmanager.app.ui.utils.GuestListDefaultZoneId
import com.eventmanager.app.ui.utils.rememberGuestListEffectiveToday
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel
import org.jetbrains.compose.resources.stringResource

/**
 * The Billetterie home on desktop and tablet, drawn as the Main and TabletHome boards. Left: the
 * clock, the Scanner card, the name search, Guest List and Caisse. Right: "Vue du soir" and the
 * people counter. A name picked in the search opens its fiche in the Guest List.
 */
@Composable
fun WideBilleterieHomeScreen(
    guests: List<Guest>,
    viewModel: EventManagerViewModel,
    onBack: () -> Unit,
    onOpenGuestList: () -> Unit,
    onOpenScanner: () -> Unit,
    onOpenPos: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    hoverEnabled: Boolean = false,
    /** Tablet portrait: one column, the evening figures and the counter under the actions. */
    stackCounterBelowActions: Boolean = false,
) {
    val platformContext = LocalPlatformContext.current
    val settingsManager = remember(platformContext) { settingsManagerFor(platformContext) }
    val isPeopleCounterVisible = settingsManager.isPeopleCounterVisible()
    val isClockVisible = settingsManager.isBilleterieClockVisible()
    val dateChangeOffsetHours = remember { settingsManager.getDateChangeOffsetHours() }
    val zone = GuestListDefaultZoneId
    val today = rememberGuestListEffectiveToday(zone = zone, offsetHours = dateChangeOffsetHours)
    val announcementsSendEnabled by viewModel.announcementsBilleterieSendEnabled.collectAsState()
    val spaces by viewModel.enabledSpaces.collectAsState()
    val volunteers by viewModel.volunteers.collectAsState()
    val temporaryFeatures = rememberTemporaryGuestFeatures(viewModel)
    val size = if (hoverEnabled) HomeSize.Desktop else HomeSize.Tablet

    LaunchedEffect(isPeopleCounterVisible) {
        if (isPeopleCounterVisible) viewModel.refreshVenuesForPeopleCounterQuietly()
    }
    val tonight = remember(guests, today) { billeterieTonight(guests, zone, today) }
    val entrance = rememberAdminEntrance(Unit)

    ProvideAdminMotion(settingsManager) {
        Column(modifier.fillMaxSize()) {
            // Header: back and title, then announcement, org, sync, keep awake and settings.
            Row(
                Modifier.fillMaxWidth().padding(start = 32.dp, end = 32.dp, top = 18.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                BilleterieHomeTitle(onBack, size)
                Spacer(Modifier.weight(1f))
                if (announcementsSendEnabled) {
                    BilleterieAnnouncePill(onClick = { viewModel.openSendAnnouncementDialog() }, height = if (size == HomeSize.Tablet) 48.dp else 44.dp)
                }
                FirebaseOrgSwitcher(viewModel = viewModel, placement = FirebaseOrgSwitcherPlacement.TopBarBeforeSync)
                SyncStatusPill(viewModel = viewModel)
                if (size == HomeSize.Desktop) KeepScreenAwakeToggle(KeepAwakeSpace.Billeterie)
                BilleterieSettingsCircle(onOpenSettings, size)
            }

            val left: @Composable (Modifier) -> Unit = { m ->
                Column(m, verticalArrangement = Arrangement.spacedBy(if (size == HomeSize.Desktop) 18.dp else 16.dp)) {
                    if (isClockVisible) BilleterieClock(settingsManager, size, Modifier.adminEntrance(0, entrance = entrance))
                    BilleterieScannerCard(onOpenScanner, size, Modifier.adminEntrance(1, entrance = entrance))
                    BilleterieHomeSearch(
                        volunteers = volunteers,
                        guests = guests,
                        includeTemporary = temporaryFeatures.enabled,
                        onPick = { match ->
                            BilleteriePendingFiche.match = match
                            onOpenGuestList()
                        },
                        size = size,
                        modifier = Modifier.adminEntrance(2, entrance = entrance),
                    )
                    val guestList: @Composable (Modifier) -> Unit = { cm ->
                        BilleterieDestinationCard(
                            title = stringResource(Res.string.billeterie_button_guest_list),
                            subtitle = stringResource(Res.string.billetterie_guestlist_subtitle),
                            icon = billeterieGuestListIcon(),
                            accent = true,
                            onClick = onOpenGuestList,
                            size = size,
                            corner = stringResource(Res.string.billetterie_on_list_count, tonight.onList),
                            modifier = cm,
                        )
                    }
                    val pos: @Composable (Modifier) -> Unit = { cm ->
                        BilleterieDestinationCard(
                            title = stringResource(Res.string.pos_welcome_button),
                            subtitle = stringResource(Res.string.welcome_pos_hint),
                            icon = billeteriePosIcon(),
                            accent = false,
                            onClick = onOpenPos,
                            size = size,
                            corner = if (size == HomeSize.Tablet) stringResource(Res.string.billetterie_pos_subtitle) else null,
                            modifier = cm,
                        )
                    }
                    if (size == HomeSize.Desktop) {
                        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max).adminEntrance(3, entrance = entrance), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            guestList(Modifier.weight(1f).fillMaxHeight())
                            if (spaces.pos) pos(Modifier.weight(1f).fillMaxHeight())
                        }
                    } else {
                        Column(Modifier.adminEntrance(3, entrance = entrance), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            guestList(Modifier.fillMaxWidth())
                            if (spaces.pos) pos(Modifier.fillMaxWidth())
                        }
                    }
                }
            }
            val right: @Composable (Modifier) -> Unit = { m ->
                Column(m, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    BilleterieEveningCard(tonight, size, Modifier.fillMaxWidth().adminEntrance(2, entrance = entrance))
                    if (isPeopleCounterVisible) {
                        BilleterieCounterCard(viewModel, size, Modifier.fillMaxWidth().adminEntrance(4, entrance = entrance))
                    }
                }
            }

            if (stackCounterBelowActions) {
                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    left(Modifier.fillMaxWidth())
                    right(Modifier.fillMaxWidth())
                }
            } else {
                Row(
                    Modifier.weight(1f).fillMaxWidth().padding(start = if (size == HomeSize.Desktop) 32.dp else 24.dp, end = if (size == HomeSize.Desktop) 32.dp else 24.dp, bottom = 28.dp),
                    horizontalArrangement = Arrangement.spacedBy(if (size == HomeSize.Desktop) 28.dp else 20.dp),
                ) {
                    left(Modifier.weight(if (size == HomeSize.Desktop) 1.55f else 1.25f).fillMaxHeight().verticalScroll(rememberScrollState()))
                    right(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()))
                }
            }
        }
    }
}

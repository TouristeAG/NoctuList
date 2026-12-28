package com.eventmanager.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.QrCodeScanner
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.eventmanager.app.data.remote.MultiOrgMerge
import com.eventmanager.app.ui.utils.generateVenueFilterOptions
import com.eventmanager.app.ui.screens.billetterie.BilleterieClockCard
import com.eventmanager.app.ui.screens.billetterie.BilleterieCompactStatsCard
import com.eventmanager.app.ui.screens.billetterie.BilleterieLastEntriesCard
import com.eventmanager.app.ui.screens.billetterie.BilleterieTonightEntriesCard
import com.eventmanager.app.ui.screens.billetterie.billeterieEnteredIds
import com.eventmanager.app.ui.screens.billetterie.billeterieEntriesFigures
import com.eventmanager.app.ui.screens.billetterie.billeterieEntriesOfTonight
import com.eventmanager.app.ui.screens.billetterie.billeterieListPersonIds
import com.eventmanager.app.ui.screens.billetterie.BilleterieTonightListsCard
import com.eventmanager.app.ui.screens.billetterie.BilleterieTonightAccessesCard
import com.eventmanager.app.ui.screens.billetterie.VenueSegments
import com.eventmanager.app.ui.screens.billetterie.billeterieTonightLists
import com.eventmanager.app.ui.screens.billetterie.billeterieTonightAccesses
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
import com.eventmanager.app.ui.screens.billetterie.BilleterieClock
import com.eventmanager.app.ui.screens.billetterie.BilleterieCounterCard
import com.eventmanager.app.ui.screens.billetterie.BilleterieDestinationCard
import com.eventmanager.app.ui.screens.billetterie.BilleterieListStatsCard
import com.eventmanager.app.ui.screens.billetterie.BilleterieInlineClock
import com.eventmanager.app.ui.screens.billetterie.BilleterieActionCard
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
 * The Billetterie home on desktop and tablet (V3Home board): the clock and the name search on
 * one line, Scanner / Guest List / Caisse on one row, then the list figures and the people
 * counter sharing the rest of the window. A name picked in the search opens its fiche.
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
    val spaces by viewModel.enabledSpaces.collectAsState()
    val volunteers by viewModel.volunteers.collectAsState()
    val temporaryFeatures = rememberTemporaryGuestFeatures(viewModel)
    val size = if (hoverEnabled) HomeSize.Desktop else HomeSize.Tablet

    LaunchedEffect(isPeopleCounterVisible) {
        if (isPeopleCounterVisible) viewModel.refreshVenuesForPeopleCounterQuietly()
    }
    val venues by viewModel.venues.collectAsState()
    val venueOptions = generateVenueFilterOptions(venues)
    val allOrgsMode = viewModel.isFirebaseAllOrgsMode()
    // The venue filter of the home: the figures, lists and accesses show that venue only.
    var venueFilter by remember { mutableStateOf<String?>(null) }
    val shownGuests = remember(guests, venueFilter, venues, allOrgsMode) {
        if (venueFilter == null) guests else guests.filter { MultiOrgMerge.matchesGuestVenueSelection(it, venueFilter, venues, allOrgsMode) }
    }
    val tonight = remember(shownGuests, today) { billeterieTonight(shownGuests, zone, today) }
    // The entries record (Firebase only): "Ce soir" and the last entries; Sheets keeps the old figures.
    val recordOn = viewModel.isEntriesRecordEnabled()
    val entries by viewModel.entriesTonight.collectAsState()
    val allTonightEntries = remember(entries, today) { billeterieEntriesOfTonight(entries, today) }
    val tonightEntries = remember(allTonightEntries, shownGuests, venueFilter, today) {
        if (venueFilter == null) {
            allTonightEntries
        } else {
            val ids = billeterieListPersonIds(shownGuests, zone, today)
            allTonightEntries.filter { it.personId in ids }
        }
    }
    val enteredIds = remember(tonightEntries) { billeterieEnteredIds(tonightEntries) }
    val figures = remember(shownGuests, tonightEntries, today, venueFilter) {
        billeterieEntriesFigures(shownGuests, tonightEntries, zone, today, onlyListed = venueFilter != null)
    }
    val lists = remember(shownGuests, today, enteredIds) { billeterieTonightLists(shownGuests, zone, today, enteredIds) }
    val accessesTonight = remember(shownGuests, today, temporaryFeatures.venueAccesses, enteredIds) {
        billeterieTonightAccesses(shownGuests, temporaryFeatures.venueAccesses, zone, today, enteredIds)
    }
    val entrance = rememberAdminEntrance(Unit)

    ProvideAdminMotion(settingsManager) {
        Column(modifier.fillMaxSize()) {
            // Header, in the Vestiaire order: back and title, then org, sync, keep awake, announcements and settings.
            Row(
                Modifier.fillMaxWidth().padding(start = 32.dp, end = 32.dp, top = 18.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                BilleterieHomeTitle(onBack, size)
                Spacer(Modifier.weight(1f))
                FirebaseOrgSwitcher(viewModel = viewModel, placement = FirebaseOrgSwitcherPlacement.TopBarBeforeSync)
                SyncStatusPill(viewModel = viewModel)
                if (size == HomeSize.Desktop) KeepScreenAwakeToggle(KeepAwakeSpace.Billeterie)
                com.eventmanager.app.ui.components.announcements.SpaceAnnouncementBell(
                    viewModel,
                    com.eventmanager.app.data.announcements.AnnouncementSpace.TICKETING,
                    size = if (size == HomeSize.Tablet) 48.dp else 44.dp,
                    container = com.eventmanager.app.ui.screens.billetterie.billeterieHomeCardColor(),
                )
                BilleterieSettingsCircle(onOpenSettings, size)
            }

            val pad = if (size == HomeSize.Desktop) 32.dp else 24.dp
            val clockAndSearch: @Composable () -> Unit = {
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).adminEntrance(0, entrance = entrance), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    if (isClockVisible) BilleterieClockCard(settingsManager, Modifier.fillMaxHeight())
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically)) {
                        if (venueOptions.size > 1) {
                            VenueSegments(venueOptions.map { it.displayName to (if (it.isAllOption) null else it.venueName) }, venueFilter) { picked ->
                                venueFilter = picked
                                // The counter follows the chosen venue when it has one of that name.
                                picked?.let { name -> venues.firstOrNull { it.isActive && it.name == name }?.let { viewModel.setPeopleCounterSelectedVenueId(it.id) } }
                            }
                        }
                        BilleterieHomeSearch(
                            volunteers = volunteers,
                            guests = guests,
                            includeTemporary = temporaryFeatures.enabled,
                            onPick = { match ->
                                BilleteriePendingFiche.match = match
                                onOpenGuestList()
                            },
                            size = size,
                            overlay = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
            val actions: @Composable () -> Unit = {
                Row(Modifier.fillMaxWidth().height(if (size == HomeSize.Desktop) 96.dp else 92.dp).adminEntrance(1, entrance = entrance), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    BilleterieActionCard(
                        title = stringResource(Res.string.billeterie_button_scanner),
                        subtitle = stringResource(Res.string.billetterie_scanner_subtitle),
                        icon = Icons.Default.QrCodeScanner,
                        primary = true,
                        onClick = onOpenScanner,
                        modifier = Modifier.weight(1.25f).fillMaxHeight(),
                    )
                    BilleterieActionCard(
                        title = stringResource(Res.string.billeterie_button_guest_list),
                        subtitle = null,
                        icon = billeterieGuestListIcon(),
                        primary = false,
                        accentTile = true,
                        onClick = onOpenGuestList,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                    if (spaces.pos) {
                        BilleterieActionCard(
                            title = stringResource(Res.string.billetterie_cash_desk),
                            subtitle = stringResource(Res.string.billetterie_internal_credits),
                            icon = billeteriePosIcon(),
                            primary = false,
                            onClick = onOpenPos,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                }
            }

            // "Ce soir" from the record, or the old figures on Sheets.
            val figuresCard: @Composable (Modifier) -> Unit = { m ->
                if (recordOn) BilleterieTonightEntriesCard(figures, size, m) else BilleterieCompactStatsCard(tonight, m)
            }
            val lastEntriesCard: @Composable (Modifier) -> Unit = { m ->
                BilleterieLastEntriesCard(tonightEntries, size, m, limit = 8)
            }

            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                // Short windows and portrait tablets scroll with fixed heights; otherwise the panels
                // below the figures and the counter take the free height.
                val scroll = stackCounterBelowActions || maxHeight < 600.dp
                val listsHeight = Modifier.height(260.dp)
                if (scroll) {
                    Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = pad, end = pad, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        clockAndSearch()
                        actions()
                        if (stackCounterBelowActions) {
                            figuresCard(Modifier.fillMaxWidth().adminEntrance(2, entrance = entrance))
                            if (isPeopleCounterVisible) BilleterieCounterCard(viewModel, size, Modifier.fillMaxWidth().adminEntrance(3, entrance = entrance))
                            if (recordOn) lastEntriesCard(Modifier.fillMaxWidth().then(listsHeight))
                            BilleterieTonightListsCard(lists, onOpenGuestList, Modifier.fillMaxWidth().then(listsHeight))
                            BilleterieTonightAccessesCard(accessesTonight, Modifier.fillMaxWidth().then(listsHeight))
                        } else if (recordOn) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                Column(Modifier.weight(1.25f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                    figuresCard(Modifier.fillMaxWidth().adminEntrance(2, entrance = entrance))
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                        BilleterieTonightListsCard(lists, onOpenGuestList, Modifier.weight(1f).then(listsHeight))
                                        BilleterieTonightAccessesCard(accessesTonight, Modifier.weight(1f).then(listsHeight))
                                    }
                                }
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                    if (isPeopleCounterVisible) BilleterieCounterCard(viewModel, size, Modifier.fillMaxWidth().adminEntrance(3, entrance = entrance))
                                    lastEntriesCard(Modifier.fillMaxWidth().then(listsHeight))
                                }
                            }
                        } else {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                Column(Modifier.weight(1.25f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                    figuresCard(Modifier.fillMaxWidth().adminEntrance(2, entrance = entrance))
                                    BilleterieTonightListsCard(lists, onOpenGuestList, Modifier.fillMaxWidth().then(listsHeight))
                                }
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                    if (isPeopleCounterVisible) BilleterieCounterCard(viewModel, size, Modifier.fillMaxWidth().adminEntrance(3, entrance = entrance))
                                    BilleterieTonightAccessesCard(accessesTonight, Modifier.fillMaxWidth().then(listsHeight))
                                }
                            }
                        }
                    }
                } else {
                    Column(
                        Modifier.fillMaxSize().padding(start = pad, end = pad, bottom = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        clockAndSearch()
                        actions()
                        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            if (recordOn) {
                                // Lists and accesses side by side under "Ce soir"; the last entries under the counter.
                                Column(Modifier.weight(1.25f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                    figuresCard(Modifier.fillMaxWidth().adminEntrance(2, entrance = entrance))
                                    Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                        BilleterieTonightListsCard(lists, onOpenGuestList, Modifier.weight(1f).fillMaxHeight().adminEntrance(4, entrance = entrance))
                                        BilleterieTonightAccessesCard(accessesTonight, Modifier.weight(1f).fillMaxHeight().adminEntrance(5, entrance = entrance))
                                    }
                                }
                                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                    if (isPeopleCounterVisible) BilleterieCounterCard(viewModel, size, Modifier.fillMaxWidth().adminEntrance(3, entrance = entrance))
                                    lastEntriesCard(Modifier.fillMaxWidth().weight(1f).adminEntrance(6, entrance = entrance))
                                }
                            } else {
                                Column(Modifier.weight(1.25f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                    figuresCard(Modifier.fillMaxWidth().adminEntrance(2, entrance = entrance))
                                    BilleterieTonightListsCard(lists, onOpenGuestList, Modifier.fillMaxWidth().weight(1f).adminEntrance(4, entrance = entrance))
                                }
                                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                    if (isPeopleCounterVisible) BilleterieCounterCard(viewModel, size, Modifier.fillMaxWidth().adminEntrance(3, entrance = entrance))
                                    BilleterieTonightAccessesCard(accessesTonight, Modifier.fillMaxWidth().weight(1f).adminEntrance(5, entrance = entrance))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

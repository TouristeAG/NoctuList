package com.eventmanager.app.ui.screens.guestlist

import com.eventmanager.app.data.models.allowedVenues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.eventmanager.app.data.models.AccountHolderKey
import com.eventmanager.app.data.models.AccountHolderType
import com.eventmanager.app.data.models.Guest
import com.eventmanager.app.data.models.GuestForm
import com.eventmanager.app.data.models.GuestFormRequestKind
import com.eventmanager.app.data.models.GuestFormSubmissionCodec
import com.eventmanager.app.data.models.Job
import com.eventmanager.app.data.models.JobTypeConfig
import com.eventmanager.app.data.models.VenueEntity
import com.eventmanager.app.data.models.Volunteer
import com.eventmanager.app.data.models.requestKindValue
import com.eventmanager.app.data.remote.MultiOrgMerge
import com.eventmanager.app.data.sync.SettingsManager
import com.eventmanager.app.resources.*
import com.eventmanager.app.ui.components.GuestFormReviewDialog
import com.eventmanager.app.ui.components.rememberTemporaryGuestFeatures
import com.eventmanager.app.ui.components.admin.ProvideAdminMotion
import com.eventmanager.app.ui.screens.shifts.ShiftsLocale
import com.eventmanager.app.ui.screens.shifts.countText
import com.eventmanager.app.ui.utils.GuestListDefaultZoneId
import com.eventmanager.app.ui.utils.rememberGuestListEffectiveToday
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel
import org.jetbrains.compose.resources.stringResource

/**
 * The new admin Guest-List body, shared by desktop and Android. The platform screens keep their
 * dialogs (add, edit, detail panel with QR and NFC, forms, portal) and pass in how to open them.
 */
@Composable
internal fun GuestListHost(
    guests: List<Guest>,
    volunteers: List<Volunteer>,
    jobs: List<Job>,
    jobTypeConfigs: List<JobTypeConfig>,
    venues: List<VenueEntity>,
    settings: SettingsManager,
    viewModel: EventManagerViewModel?,
    readOnly: Boolean,
    searchFocusTick: Int,
    addMenu: List<AddMenuEntry>,
    onAdd: () -> Unit,
    onHistory: (() -> Unit)?,
    onOpenGuest: (Guest) -> Unit,
    onUpdateGuest: (Guest) -> Unit,
    onDeleteGuest: (Guest) -> Unit,
    phone: Boolean? = null,
    invitesPage: Boolean = false,
    onOpenInvites: (() -> Unit)? = null,
    onOpenPdf: (() -> Unit)? = null,
    temporaryAddMenu: List<AddMenuEntry> = emptyList(),
    onAddTemporary: (() -> Unit)? = null,
) {
    val offsetHours = remember(settings) { settings.getDateChangeOffsetHours() }
    val today = rememberGuestListEffectiveToday(zone = GuestListDefaultZoneId, offsetHours = offsetHours)
    val features = rememberTemporaryGuestFeatures(viewModel)
    val data = remember(guests, volunteers, jobs, jobTypeConfigs, features.venueAccesses, today, offsetHours) {
        GuestListData(guests, volunteers, jobs, jobTypeConfigs, features.venueAccesses, today, offsetHours)
    }
    val languageTag = com.eventmanager.app.ui.platform.LocalAppLocale.current
    ShiftsLocale.current = remember(languageTag) {
        languageTag.takeIf { it.isNotBlank() }?.let { java.util.Locale.forLanguageTag(it) } ?: java.util.Locale.getDefault()
    }

    // Forms waiting for a review, shown in the "Demandes à valider" card.
    val pendingForms by (viewModel?.pendingGuestForms?.collectAsState() ?: remember { mutableStateOf(emptyList()) })
    var reviewing by remember { mutableStateOf<GuestForm?>(null) }
    var showRequests by remember { mutableStateOf(false) }
    val pending = pendingItems(pendingForms, viewModel, data, onOpen = { reviewing = it })

    val allOrgsMode = viewModel?.isFirebaseAllOrgsMode() == true
    val venueNames = remember(venues, allOrgsMode) {
        if (allOrgsMode) MultiOrgMerge.mergedVenueFilterNames(venues) else venues.filter { it.isActive }.map { it.name }
    }
    val balances by (viewModel?.accountBalances?.collectAsState() ?: remember { mutableStateOf(emptyMap()) })
    val guestSpaceOn = viewModel?.guestPortalEnabled?.collectAsState()?.value == true
    val extras = GuestListExtras(
        pending = pending,
        venueOptions = venueNames,
        // A temporary goes where its list goes; a list without venue is valid in every venue.
        matchesVenue = { guest, venue ->
            MultiOrgMerge.matchesVenueSelection(guest.allowedVenues(), guest.firebaseOrgId, venue, venues, allOrgsMode)
        },
        initialSort = remember(settings) { GuestSort.of(settings.getGuestListSort()) },
        onSort = { settings.setGuestListSort(it.id) },
        balanceOf = if (features.creditsEnabled && !readOnly) ({ guest ->
            val key = if (guest.isVolunteerBenefit && guest.volunteerId != null) AccountHolderKey(AccountHolderType.VOLUNTEER, guest.volunteerId)
            else AccountHolderKey(AccountHolderType.GUEST, guest.nanoId)
            balances[key] ?: 0.0
        }) else null,
        currencyCode = remember(settings) { settings.getCurrencyCode() },
        portalFeature = guestSpaceOn,
        liveCounts = if (remember(settings) { settings.isPeopleCounterVisible() }) {
            venues.filter { it.isActive }.distinctBy { it.name.trim().lowercase() }.map { it.name to it.peopleCounterCount.coerceAtLeast(0) }
        } else null,
    )
    val actions = GuestListActions(
        openGuest = onOpenGuest,
        updateGuest = onUpdateGuest,
        deleteGuests = { list -> list.forEach(onDeleteGuest) },
        addMenu = addMenu,
        onAdd = onAdd,
        readOnly = readOnly,
        onHistory = onHistory,
        mode = if (invitesPage) GuestListMode.Invites else GuestListMode.Result,
        onAddTemporary = onAddTemporary,
        temporaryAddMenu = temporaryAddMenu,
        onOpenInvites = onOpenInvites,
        onOpenRequests = if (viewModel != null) ({ showRequests = true }) else null,
        onOpenPdf = onOpenPdf,
    )

    ProvideAdminMotion(settings) {
        androidx.compose.runtime.key(languageTag) {
            GuestListPage(data, actions, extras, searchFocusTick, phone)
        }
    }

    val form = reviewing
    if (form != null && viewModel != null) {
        GuestFormReviewDialog(form = form, viewModel = viewModel, onDismiss = { reviewing = null })
    }
    if (showRequests && viewModel != null) {
        GuestRequestsDialog(viewModel = viewModel, onDismiss = { showRequests = false })
    }
}

@Composable
private fun pendingItems(forms: List<GuestForm>, viewModel: EventManagerViewModel?, data: GuestListData, onOpen: (GuestForm) -> Unit): List<PendingItem> {
    val keep = stringResource(Res.string.gl_keep)
    val remove = stringResource(Res.string.gl_bulk_remove)
    return forms.map { form ->
        val removal = form.requestKindValue == GuestFormRequestKind.REMOVE
        val people = remember(form.submissionJson) { GuestFormSubmissionCodec.decode(form.submissionJson)?.people?.size ?: 0 }
        val day = form.eventDateMillis.takeIf { it > 0 }?.let { data.dayOf(it) }
        val dayText = day?.let { shortDate(it, data.today) }
        val name = form.artistName.ifBlank { form.eventName }
        PendingItem(
            id = form.formId,
            title = if (removal) stringResource(Res.string.portal_invites_review_remove, name) else stringResource(Res.string.gl_list_of, name),
            subtitle = listOfNotNull(dayText, if (people > 0) countText(people, Res.string.gl_people_one, Res.string.gl_people_other) else null).joinToString(" · "),
            onOpen = { onOpen(form) },
            quick = if (removal && viewModel != null) QuickAnswer(
                acceptLabel = remove,
                refuseLabel = keep,
                onAccept = { viewModel.acceptGuestFormRemoval(form) },
                onRefuse = { viewModel.rejectGuestForm(form) },
            ) else null,
        )
    }
}

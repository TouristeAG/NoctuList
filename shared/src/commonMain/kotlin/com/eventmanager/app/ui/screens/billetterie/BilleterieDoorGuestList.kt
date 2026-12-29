package com.eventmanager.app.ui.screens.billetterie

import androidx.compose.animation.AnimatedVisibility
import com.eventmanager.app.data.models.entryVenueValue
import com.eventmanager.app.data.models.listVenueValue
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.History
import androidx.compose.ui.text.withStyle
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eventmanager.app.data.models.BenefitCalculator
import com.eventmanager.app.data.models.EntryKind
import com.eventmanager.app.data.models.EntryVia
import com.eventmanager.app.data.models.Guest
import com.eventmanager.app.data.models.Job
import com.eventmanager.app.data.models.JobTypeConfig
import com.eventmanager.app.data.models.VenueAccess
import com.eventmanager.app.data.models.Volunteer
import com.eventmanager.app.data.models.temporaryAccessIdSet
import com.eventmanager.app.data.models.temporaryEntryValidated
import com.eventmanager.app.data.remote.MultiOrgMerge
import com.eventmanager.app.data.remote.resolvedProfilePhotoPath
import com.eventmanager.app.data.sync.settingsManagerFor
import com.eventmanager.app.data.utils.FutureEntryGroup
import com.eventmanager.app.data.utils.GuestListOccupancy
import com.eventmanager.app.data.utils.groupFutureEntriesByInvites
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.*
import com.eventmanager.app.ui.components.EntryConfirmControl
import com.eventmanager.app.ui.components.GuestFormPendingCard
import com.eventmanager.app.ui.components.ProfileAvatarTone
import com.eventmanager.app.ui.components.ProfilePhotoHeaderAvatar
import com.eventmanager.app.ui.components.ScannerMatch
import com.eventmanager.app.ui.components.admin.AdminFilterPill
import com.eventmanager.app.ui.components.admin.ProvideAdminMotion
import com.eventmanager.app.ui.components.admin.adminBorderColor
import com.eventmanager.app.ui.components.admin.adminCardColor
import com.eventmanager.app.ui.components.admin.adminEntrance
import com.eventmanager.app.ui.components.admin.adminFieldColor
import com.eventmanager.app.ui.components.admin.adminPress
import com.eventmanager.app.ui.components.admin.rememberAdminEntrance
import com.eventmanager.app.ui.components.rememberTemporaryGuestFeatures
import com.eventmanager.app.ui.components.temporaryEntryValidatedLabel
import com.eventmanager.app.ui.utils.GuestListDefaultZoneId
import com.eventmanager.app.ui.utils.generateVenueFilterOptions
import com.eventmanager.app.ui.utils.rememberGuestListEffectiveToday
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel
import org.jetbrains.compose.resources.stringResource
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Who a fiche is about: a guest-list row, a volunteer, or both (a volunteer's list entry).
 * The home search hands one over through [BilleteriePendingFiche].
 */
class FicheSubject(val guest: Guest?, val volunteer: Volunteer?) {
    val key: String = volunteer?.let { "v:${it.firebaseOrgId}:${it.id}" }
        ?: guest!!.let { "g:${it.firebaseOrgId}:${it.nanoId}:${it.id}" }

    companion object {
        fun of(match: ScannerMatch): FicheSubject = when (match) {
            is ScannerMatch.VolunteerMatch -> FicheSubject(null, match.volunteer)
            is ScannerMatch.GuestMatch -> FicheSubject(match.guest, null)
        }
    }
}

/** A person picked in the home search, opened as a fiche when the Guest List shows. */
object BilleteriePendingFiche {
    var match by mutableStateOf<ScannerMatch?>(null)

    fun take(): ScannerMatch? = match.also { match = null }
}

private enum class DoorCategory { All, Volunteers, Permanent, Temporary, ToValidate }

private val DotVolunteer = Color(0xFF7FA8FF)
private val DotPermanent = Color(0xFFB79CFF)
private val DotTemporary = Color(0xFFF2A65A)

private fun dotOf(subject: FicheSubject): Color = when {
    subject.volunteer != null || subject.guest?.isVolunteerBenefit == true -> DotVolunteer
    subject.guest?.isTemporaryGuest == true -> DotTemporary
    else -> DotPermanent
}

/**
 * One row of the list. [enteredAt]: the person's last entry tonight in the entries record.
 * [uniqueLeft]: for a volunteer, the single entries still left for friends (as on the fiche).
 */
private class DoorRowData(
    val subject: FicheSubject,
    val name: String,
    val accesses: List<VenueAccess>,
    val enteredAt: Long?,
    val uniqueLeft: Int = 0,
    /** +1 of the allowed +n not in yet, for someone already in (entries record only). */
    val plusLeft: Int = 0,
)

/**
 * The single entries a volunteer still has, grouped by +n, as the fiche spends them (the unique
 * entry box and the "+ Faire entrer un·e ami·e" button). Empty when nothing is left.
 */
internal fun volunteerUniqueEntryGroups(
    volunteer: Volunteer,
    jobs: List<Job>,
    jobTypeConfigs: List<JobTypeConfig>,
    offsetHours: Int,
): List<FutureEntryGroup> {
    val own = jobs.filter { it.volunteerId == volunteer.id }
    if (own.isEmpty()) return emptyList()
    val excluded = BenefitCalculator.isVolunteerOrionActive(own, jobTypeConfigs, System.currentTimeMillis(), offsetHours)
    return groupFutureEntriesByInvites(own, jobTypeConfigs.associateBy { it.name }, offsetHours = offsetHours, meetingNovaBenefitsExcludedForOrion = excluded)
        .filter { it.totalRemaining > 0 }
}

/**
 * Whether a row shows without a search. Someone already in leaves the list, except a volunteer who
 * still has single entries left: a friend may join later and staff open the fiche to let them in.
 */
internal fun doorRowListed(entered: Boolean, uniqueLeft: Int, searching: Boolean, plusLeft: Int = 0): Boolean =
    searching || !entered || uniqueLeft > 0 || plusLeft > 0

/**
 * The +1 a person may still bring from their +n: none when their single entry brought its +n (the
 * stepper) or when a temporary ticket is not for tonight; an entry of an older version (people above
 * 1) already counted part of it.
 */
internal fun plusOnesAllowed(plus: Int, entryPeople: Int, uniqueEntry: Boolean, ticketTonight: Boolean): Int =
    if (uniqueEntry || !ticketTonight) 0 else (plus - (entryPeople - 1).coerceAtLeast(0)).coerceAtLeast(0)

/** The id the entries record keeps this person under. */
private val FicheSubject.entryPersonId: String
    get() = com.eventmanager.app.data.entries.entryPersonId(guest, volunteer)

/**
 * The Guest List of the door, as the DesktopGuestList, TabletGuestList and PhoneGuestList boards:
 * the list of tonight, and the fiche of the chosen person (what to know to let them in). Wide
 * screens show the fiche beside the list; phones open it as a sheet. Nothing here plays a scan
 * verdict: the fiche only validates a temporary guest or a single entry, on purpose.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BilleterieDoorGuestList(
    guests: List<Guest>,
    volunteers: List<Volunteer>,
    viewModel: EventManagerViewModel?,
    onOpenScanner: () -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(start = 32.dp, end = 32.dp, top = 4.dp, bottom = 28.dp),
    /** The platform's past / future temporary guests window; a pick opens that person's fiche. */
    historyDialog: (@Composable (onPick: (Guest) -> Unit, onDismiss: () -> Unit) -> Unit)? = null,
    /** Back to the Billetterie home; with it the screen draws its own header, as the home and the scanner. */
    onBack: (() -> Unit)? = null,
    /** Header items at the right (org switcher, keep awake, sync). */
    headerTrailing: (@Composable () -> Unit)? = null,
) {
    val platformContext = LocalPlatformContext.current
    val settings = remember(platformContext) { settingsManagerFor(platformContext) }
    val offsetHours = remember(settings) { settings.getDateChangeOffsetHours() }
    val zone = GuestListDefaultZoneId
    val today = rememberGuestListEffectiveToday(zone = zone, offsetHours = offsetHours)
    val venues by (viewModel?.venues?.collectAsState() ?: remember { mutableStateOf(emptyList()) })
    val jobs by (viewModel?.jobs?.collectAsState() ?: remember { mutableStateOf(emptyList()) })
    val jobTypeConfigs by (viewModel?.jobTypeConfigs?.collectAsState() ?: remember { mutableStateOf(emptyList()) })
    val venueOptions = generateVenueFilterOptions(venues)
    val allOrgsMode = viewModel?.isFirebaseAllOrgsMode() == true
    val features = rememberTemporaryGuestFeatures(viewModel)
    val formsValidate by (viewModel?.guestFormsBilleterieValidateEnabled?.collectAsState() ?: remember { mutableStateOf(false) })
    val volunteersById = remember(volunteers) { volunteers.associateBy { it.id } }
    val accessesById = remember(features.venueAccesses) { features.venueAccesses.associateBy { it.id } }

    var query by remember { mutableStateOf("") }
    var venue by remember { mutableStateOf<String?>(null) }
    var category by remember { mutableStateOf(DoorCategory.All) }
    // Rows rise in when the list opens or a filter changes, never while scrolling through it.
    val entrance = rememberAdminEntrance(category to venue)
    var selected by remember { mutableStateOf<FicheSubject?>(null) }
    var sheetOpen by remember { mutableStateOf(false) }
    var historyOpen by remember { mutableStateOf(false) }
    // Entries validated from this screen, to say "Entré·e à" rather than "Déjà entré·e à".
    val justValidated = remember { mutableStateMapOf<String, Boolean>() }
    // What was done here, for the banner until the record has it (and on Sheets, which has none).
    val localEntries = remember { mutableStateMapOf<String, FicheEntry>() }
    val localFriends = remember { mutableStateMapOf<String, List<Long>>() }
    val cover = rememberEntryCoverState()
    // A fiche opened from a name search records its entry as found by search, else from the list.
    var ficheVia by remember { mutableStateOf(EntryVia.GUEST_LIST) }
    val entries by (viewModel?.entriesTonight?.collectAsState() ?: remember { mutableStateOf(emptyList()) })
    val recordOn = viewModel?.isEntriesRecordEnabled() == true
    // Last entry tonight per person; what they brought along does not count as their own entry.
    val ownEntryById = remember(entries, today) {
        val day = today.toString()
        entries.asSequence()
            .filter { it.day == day && it.kind != EntryKind.FRIEND }
            .groupBy { it.personId }
            .mapValues { (_, list) -> list.maxBy { it.at } }
    }
    // The +1 of their +n each person let in tonight.
    val plusOnesById = remember(entries, today) {
        val day = today.toString()
        entries.filter { it.day == day && it.isAllowancePlusOne }.groupingBy { it.personId }.eachCount()
    }

    val tonight = remember(guests, volunteersById, today, venue, venues, allOrgsMode, accessesById, ownEntryById, plusOnesById, jobs, jobTypeConfigs, offsetHours, recordOn) {
        guests.asSequence()
            .filter { g -> !g.isTemporaryGuest || g.isTonightTemporary(zone, today) }
            .filter { g -> MultiOrgMerge.matchesGuestVenueSelection(g, venue, venues, allOrgsMode) }
            .map { g ->
                val volunteer = if (g.isVolunteerBenefit) g.volunteerId?.let { volunteersById[it] } else null
                val subject = FicheSubject(g, volunteer)
                val own = ownEntryById[subject.entryPersonId]
                val enteredAt = own?.at
                val isIn = enteredAt != null || (g.isTemporaryGuest && g.temporaryEntryValidated)
                // Someone in with +1 still to come stays listed (entries record only, the list is tonight's).
                val plusLeft = if (recordOn && isIn) {
                    val allowed = plusOnesAllowed(
                        g.invitations.coerceAtLeast(0),
                        own?.people ?: 1,
                        own?.reason == com.eventmanager.app.data.models.EntryReason.UNIQUE_ENTRY,
                        ticketTonight = true,
                    )
                    (allowed - (plusOnesById[subject.entryPersonId] ?: 0)).coerceAtLeast(0)
                } else {
                    0
                }
                DoorRowData(
                    subject,
                    volunteer?.billeterieName ?: g.billeterieName,
                    g.temporaryAccessIdSet().mapNotNull { accessesById[it] },
                    enteredAt,
                    // Only worth computing for a volunteer already in: it decides whether they stay listed.
                    if (volunteer != null && enteredAt != null) {
                        volunteerUniqueEntryGroups(volunteer, jobs, jobTypeConfigs, offsetHours).sumOf { it.totalRemaining }
                    } else {
                        0
                    },
                    plusLeft,
                )
            }
            .sortedBy { it.name.lowercase() }
            .toList()
    }
    val searched = remember(tonight, query) {
        val q = query.trim()
        if (q.isEmpty()) tonight else tonight.filter { it.name.contains(q, ignoreCase = true) }
    }
    // Someone already in leaves the list (a name search still finds them, to see when they came in),
    // unless they still have a +1 to come or, for a volunteer, single entries left for a friend.
    val rows = remember(searched, category, query) {
        val searching = query.isNotBlank()
        searched.filter { it.inCategory(category) && doorRowListed(it.entered, it.uniqueLeft, searching, it.plusLeft) }
    }
    val counts = remember(searched, query) {
        val searching = query.isNotBlank()
        DoorCategory.entries.associateWith { cat -> searched.count { it.inCategory(cat) && doorRowListed(it.entered, it.uniqueLeft, searching, it.plusLeft) } }
    }
    val tempTotal = remember(tonight) { tonight.count { it.subject.guest?.isTemporaryGuest == true } }
    val tempIn = remember(tonight) { tonight.count { it.subject.guest?.isTemporaryGuest == true && it.entered } }

    // Keep the open fiche on the live data (a validation updates the guest).
    val liveSelected = remember(selected, tonight) {
        val key = selected?.key ?: return@remember null
        tonight.firstOrNull { it.subject.key == key }?.subject ?: selected
    }

    ProvideAdminMotion(settings) {
        BoxWithConstraints(modifier.fillMaxSize()) {
            val wide = maxWidth >= 840.dp
            val ficheWidth = if (maxWidth < 1300.dp) 420.dp else 400.dp
            // The fiche keeps the last person while it slides out.
            val lastShown = remember { arrayOfNulls<FicheSubject>(1) }
            if (liveSelected != null) lastShown[0] = liveSelected
            val shownSubject = lastShown[0]
            val ficheShown = liveSelected != null
            val accessColumn = if (maxWidth < 1200.dp) 200.dp else 260.dp
            val venueColumn = if (ficheShown) 180.dp else 220.dp
            LaunchedEffect(Unit) {
                BilleteriePendingFiche.take()?.let { match ->
                    ficheVia = EntryVia.SEARCH
                    val subject = FicheSubject.of(match)
                    selected = tonight.firstOrNull { row ->
                        row.subject.key == subject.key ||
                            (subject.volunteer != null && row.subject.volunteer?.id == subject.volunteer.id)
                    }?.subject ?: subject
                    if (!wide) sheetOpen = true
                }
            }
            // Another person, or the sheet closed: no cover left over from the last one.
            LaunchedEffect(liveSelected?.key) { cover.dismiss() }
            val fiche: @Composable ColumnScope.(Boolean) -> Unit = { sheet ->
                val subject = if (sheet) liveSelected else liveSelected ?: shownSubject
                if (subject == null) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            stringResource(Res.string.billetterie_pick_person),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                } else {
                    val key = subject.key
                    val name = subject.volunteer?.billeterieName ?: subject.guest?.billeterieName.orEmpty()
                    val personId = subject.entryPersonId
                    val recorded = remember(entries, today, personId) { ficheEntryOf(entries, personId, today.toString()) }
                    val recordedFriends = remember(entries, today, personId) { ficheFriendsOf(entries, personId, today.toString()) }
                    BilleterieFiche(
                        subject = subject,
                        jobs = jobs,
                        jobTypeConfigs = jobTypeConfigs,
                        offsetHours = offsetHours,
                        accessesById = accessesById,
                        allGuests = guests,
                        justValidated = justValidated[subject.key] == true,
                        sheet = sheet,
                        onValidateTemporary = { guest ->
                            justValidated[key] = true
                            localEntries[key] = FicheEntry(System.currentTimeMillis(), 1, unique = false)
                            cover.play(name)
                            viewModel?.validateTemporaryGuestEntry(guest, via = ficheVia)
                        },
                        onConfirmUnique = { job, invites, people ->
                            localEntries[key] = FicheEntry(System.currentTimeMillis(), people, unique = true)
                            cover.play(name, people)
                            viewModel?.markBenefitAsUsed(job, invites, ficheVia)
                        },
                        entry = recorded ?: localEntries[key],
                        // The record also has other doors' friends; this screen's list covers the moment before it lands.
                        friends = localFriends[key].orEmpty().let { here -> if (recordedFriends.size >= here.size) recordedFriends else here },
                        onMarkEntered = if (recordOn && viewModel != null) {
                            {
                                localEntries[key] = FicheEntry(System.currentTimeMillis(), 1, unique = false)
                                cover.play(name)
                                viewModel.recordGrantedFiche(subject, jobs, jobTypeConfigs, offsetHours, ficheVia)
                            }
                        } else {
                            null
                        },
                        onFriendEntry = if (viewModel != null) {
                            { job, invites -> viewModel.markBenefitAsUsed(job, invites, ficheVia, friend = true) }
                        } else {
                            null
                        },
                        onFriendSpent = { localFriends[key] = localFriends[key].orEmpty() + System.currentTimeMillis() },
                        plusOnes = remember(entries, today, personId) { plusOnesOf(entries, personId, today.toString()) },
                        onPlusOne = if (recordOn && viewModel != null) {
                            { viewModel.recordPlusOne(subject.guest, subject.volunteer, ficheVia) }
                        } else {
                            null
                        },
                    )
                }
            }

            if (wide) {
                // A click beside the list and the fiche clears the choice and closes the fiche.
                Column(
                    Modifier
                        .fillMaxSize()
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { selected = null }
                        .padding(contentPadding),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (onBack != null) BilleterieHomeTitle(onBack, HomeSize.Desktop, stringResource(Res.string.billeterie_button_guest_list))
                        Spacer(Modifier.weight(1f))
                        if (historyDialog != null) HistoryPill { viewModel?.refreshTemporaryGuests(); historyOpen = true }
                        if (venueOptions.size > 1) {
                            VenueSegments(venueOptions.map { it.displayName to (if (it.isAllOption) null else it.venueName) }, venue) { venue = it }
                        }
                        ScannerPill(onOpenScanner)
                        headerTrailing?.invoke()
                    }
                    Row(Modifier.height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        BilleterieSearchField(
                            value = query,
                            onValueChange = { query = it },
                            placeholder = stringResource(Res.string.billetterie_search_name),
                            height = 60.dp,
                            modifier = Modifier.weight(1f),
                        )
                        if (tempTotal > 0) TempFigures(tempIn, tempTotal, Modifier.width(380.dp).fillMaxHeight())
                    }
                    CategoryPills(counts, category, withToValidate = true) { category = it }
                    Row(Modifier.weight(1f).fillMaxWidth()) {
                        Column(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(22.dp))
                                .background(adminCardColor())
                                .border(1.dp, adminBorderColor(), RoundedCornerShape(22.dp)),
                        ) {
                            val head: @Composable (String, Modifier) -> Unit = { label, m ->
                                Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = m)
                            }
                            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                head(stringResource(Res.string.billetterie_col_name), Modifier.weight(1f))
                                if (!ficheShown) head(stringResource(Res.string.temp_guest_access_person_label), Modifier.width(accessColumn))
                                head(stringResource(Res.string.billetterie_col_venue), Modifier.width(venueColumn))
                            }
                            LazyColumn(Modifier.weight(1f)) {
                                if (viewModel != null && formsValidate) {
                                    item(key = "guest_form_pending") {
                                        Box(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) { GuestFormPendingCard(viewModel = viewModel, isPhone = false) }
                                    }
                                }
                                if (rows.isEmpty()) item(key = "empty") { EmptyLine() }
                                itemsIndexed(rows, key = { _, row -> row.subject.key }) { index, row ->
                                    TableRow(
                                        row = row,
                                        selected = row.subject.key == liveSelected?.key,
                                        onClick = {
                                            ficheVia = if (query.isBlank()) EntryVia.GUEST_LIST else EntryVia.SEARCH
                                            selected = if (selected?.key == row.subject.key) null else row.subject
                                        },
                                        accessWidth = if (ficheShown) null else accessColumn,
                                        venueWidth = venueColumn,
                                        modifier = Modifier.adminEntrance(index.coerceAtMost(10), key = category to venue, entrance = entrance).animateItem(),
                                    )
                                }
                            }
                        }
                        // The fiche is a side sheet: it slides in when someone is chosen and leaves
                        // when the choice is cleared, the list taking the whole width again.
                        AnimatedVisibility(
                            visible = ficheShown,
                            enter = expandHorizontally(expandFrom = Alignment.Start) + fadeIn(),
                            exit = shrinkHorizontally(shrinkTowards = Alignment.Start) + fadeOut(),
                        ) {
                            Row {
                                Spacer(Modifier.width(16.dp))
                                EntryCoverHost(
                                    cover,
                                    Modifier
                                        .width(ficheWidth)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(22.dp))
                                        .background(adminCardColor())
                                        .border(1.dp, adminBorderColor(), RoundedCornerShape(22.dp))
                                        // Clicks inside the fiche must not close it.
                                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
                                    discSize = 132.dp,
                                ) {
                                    Column(Modifier.fillMaxSize().padding(22.dp)) { this.fiche(false) }
                                }
                            }
                        }
                    }
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (onBack != null) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                BilleterieHomeTitle(onBack, HomeSize.Phone, stringResource(Res.string.billeterie_button_guest_list))
                                Spacer(Modifier.weight(1f))
                                headerTrailing?.invoke()
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            BilleterieSearchField(
                                value = query,
                                onValueChange = { query = it },
                                placeholder = stringResource(Res.string.billetterie_search_name),
                                height = 46.dp,
                                modifier = Modifier.weight(1f),
                            )
                            if (venueOptions.size > 1) {
                                VenueDropdown(venueOptions.map { it.displayName to (if (it.isAllOption) null else it.venueName) }, venue) { venue = it }
                            }
                        }
                        CategoryPills(counts, category, withToValidate = false) { category = it }
                        if (tempTotal > 0 || historyDialog != null) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (tempTotal > 0) TempFigures(tempIn, tempTotal, Modifier.weight(1f).height(52.dp))
                                if (historyDialog != null) HistoryPill { viewModel?.refreshTemporaryGuests(); historyOpen = true }
                            }
                        }
                    }
                    Box(Modifier.weight(1f)) {
                        LazyColumn(
                            Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 110.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (viewModel != null && formsValidate) {
                                item(key = "guest_form_pending") { GuestFormPendingCard(viewModel = viewModel, isPhone = true) }
                            }
                            if (rows.isEmpty()) item(key = "empty") { EmptyLine() }
                            itemsIndexed(rows, key = { _, row -> row.subject.key }) { index, row ->
                                PhoneRow(
                                    row = row,
                                    onClick = {
                                        ficheVia = if (query.isBlank()) EntryVia.GUEST_LIST else EntryVia.SEARCH
                                        selected = row.subject
                                        sheetOpen = true
                                    },
                                    modifier = Modifier.adminEntrance(index.coerceAtMost(10), key = category to venue, entrance = entrance).animateItem(),
                                )
                            }
                        }
                        ScannerSquare(onOpenScanner, Modifier.align(Alignment.BottomStart).navigationBarsPadding().padding(start = 16.dp, bottom = 24.dp))
                    }
                }
                if (sheetOpen && liveSelected != null) {
                    ModalBottomSheet(
                        onDismissRequest = { sheetOpen = false; cover.dismiss() },
                        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
                        containerColor = com.eventmanager.app.ui.components.admin.adminPopupColor(),
                        // The handle is drawn inside, so the green cover takes the whole sheet.
                        dragHandle = null,
                    ) {
                        com.eventmanager.app.ui.components.admin.OpaquePopupSurfaces {
                            EntryCoverHost(cover, Modifier.fillMaxWidth()) {
                                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                                    androidx.compose.material3.BottomSheetDefaults.DragHandle()
                                    Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 34.dp)) { this.fiche(true) }
                                }
                            }
                        }
                    }
                }
            }
            if (historyOpen && historyDialog != null) {
                historyDialog(
                    { guest ->
                        historyOpen = false
                        val volunteer = if (guest.isVolunteerBenefit) guest.volunteerId?.let { volunteersById[it] } else null
                        ficheVia = EntryVia.SEARCH
                        selected = FicheSubject(guest, volunteer)
                        if (!wide) sheetOpen = true
                    },
                    { historyOpen = false },
                )
            }
        }
    }
}

/** "Historique": past and future temporary guests, as in the admin Guest List. */
@Composable
private fun HistoryPill(onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        Modifier
            .height(44.dp)
            .adminPress(interaction, pressedScale = 0.96f, hoverScale = 1.03f)
            .clip(RoundedCornerShape(50))
            .background(adminCardColor())
            .border(1.dp, adminBorderColor(), RoundedCornerShape(50))
            .clickable(interactionSource = interaction, indication = LocalIndication.current, onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(18.dp))
        Text(stringResource(Res.string.gl_history), style = MaterialTheme.typography.labelLarge)
    }
}

/** Temporary guests of the shown list: in, not yet, and a bar. */
@Composable
private fun TempFigures(entered: Int, total: Int, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val ok = com.eventmanager.app.ui.components.admin.positiveColor()
    Column(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(adminCardColor())
            .border(1.dp, adminBorderColor(), RoundedCornerShape(16.dp))
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(Res.string.billetterie_filter_temporary), style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f), maxLines = 1)
            Text(
                androidx.compose.ui.text.buildAnnotatedString {
                    withStyle(androidx.compose.ui.text.SpanStyle(color = ok, fontWeight = FontWeight.Bold)) { append(stringResource(Res.string.billetterie_entered_n, entered)) }
                },
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
            )
            Text(stringResource(Res.string.billetterie_not_yet_n, (total - entered).coerceAtLeast(0)), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1)
        }
        val progress = com.eventmanager.app.ui.components.admin.animatedProgress(if (total == 0) 0f else entered.toFloat() / total)
        Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(6.dp)).background(scheme.outlineVariant.copy(alpha = 0.35f))) {
            Box(Modifier.fillMaxWidth(progress).fillMaxHeight().clip(RoundedCornerShape(6.dp)).background(ok))
        }
    }
}

/**
 * What a row says about a person already in: "Entré·e à 03:14", and for a volunteer who can still
 * bring a friend, "Entré·e à 03:14 · 2 entrées uniques restantes".
 */
@Composable
private fun doorRowEnteredText(row: DoorRowData): String {
    val base = row.enteredAt?.let { stringResource(Res.string.billetterie_banner_entered_tonight, billeterieEntryTime(it)) }
        ?: stringResource(Res.string.billetterie_entered_tag)
    val plus = if (row.plusLeft > 0) stringResource(Res.string.billetterie_row_plus_left, row.plusLeft) else null
    val unique = when {
        row.uniqueLeft <= 0 -> null
        row.uniqueLeft == 1 -> stringResource(Res.string.billetterie_unique_left_one)
        else -> stringResource(Res.string.billetterie_unique_left, row.uniqueLeft)
    }
    return listOfNotNull(base, plus, unique).joinToString(" · ")
}

/** In tonight: a temporary guest's own validation, or any entry of the record for every other type. */
private val DoorRowData.entered: Boolean
    get() = enteredAt != null || subject.guest?.let { it.isTemporaryGuest && it.temporaryEntryValidated } == true

private fun DoorRowData.inCategory(cat: DoorCategory): Boolean {
    val g = subject.guest ?: return cat == DoorCategory.All || cat == DoorCategory.Volunteers
    return when (cat) {
        DoorCategory.All -> true
        DoorCategory.Volunteers -> g.isVolunteerBenefit
        DoorCategory.Permanent -> !g.isVolunteerBenefit && !g.isTemporaryGuest
        DoorCategory.Temporary -> g.isTemporaryGuest
        DoorCategory.ToValidate -> g.isTemporaryGuest && !g.temporaryEntryValidated
    }
}

@Composable
private fun EmptyLine() {
    Text(
        stringResource(Res.string.billetterie_search_empty),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(40.dp),
    )
}

@Composable
private fun CategoryPills(counts: Map<DoorCategory, Int>, category: DoorCategory, withToValidate: Boolean, onPick: (DoorCategory) -> Unit) {
    val labels = buildList {
        add(DoorCategory.All to stringResource(Res.string.billetterie_filter_everyone))
        add(DoorCategory.Volunteers to stringResource(Res.string.billetterie_filter_volunteers))
        add(DoorCategory.Permanent to stringResource(Res.string.billetterie_filter_permanent))
        add(DoorCategory.Temporary to stringResource(Res.string.billetterie_filter_temporary))
        if (withToValidate) add(DoorCategory.ToValidate to stringResource(Res.string.billetterie_filter_to_validate))
    }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        labels.forEach { (cat, label) ->
            AdminFilterPill(label = label, selected = category == cat, onClick = { onPick(cat) }, count = counts[cat] ?: 0, height = 44.dp)
        }
    }
}

/** The venue picker of the wide screens: the admin filter pills, with their animation. */
@Composable
internal fun VenueSegments(options: List<Pair<String, String?>>, venue: String?, onPick: (String?) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (label, value) ->
            AdminFilterPill(label = label, selected = value == venue, onClick = { onPick(value) }, height = 44.dp)
        }
    }
}

/** The venue picker of the phone board: a pill that opens a menu. */
@Composable
private fun VenueDropdown(options: List<Pair<String, String?>>, venue: String?, onPick: (String?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val current = options.firstOrNull { it.second == venue }?.first ?: options.first().first
    Box {
        Row(
            Modifier
                .height(46.dp)
                .clip(RoundedCornerShape(50))
                .background(adminFieldColor())
                .border(1.dp, adminBorderColor(), RoundedCornerShape(50))
                .clickable { open = true }
                .padding(start = 14.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(current, style = MaterialTheme.typography.labelLarge, maxLines = 1)
            Icon(Icons.Default.ArrowDropDown, contentDescription = null)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { (label, value) ->
                DropdownMenuItem(text = { Text(label) }, onClick = { onPick(value); open = false })
            }
        }
    }
}

@Composable
private fun ScannerPill(onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    Row(
        Modifier
            .height(44.dp)
            .adminPress(interaction, pressedScale = 0.96f, hoverScale = 1.03f)
            .clip(RoundedCornerShape(50))
            .background(scheme.primary)
            .clickable(interactionSource = interaction, indication = LocalIndication.current, onClick = onClick)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(Icons.Default.QrCodeScanner, contentDescription = null, tint = scheme.onPrimary, modifier = Modifier.size(20.dp))
        Text(stringResource(Res.string.billeterie_button_scanner), fontWeight = FontWeight.Bold, color = scheme.onPrimary)
    }
}

@Composable
private fun ScannerSquare(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier
            .size(60.dp)
            .adminPress(interaction, pressedScale = 0.92f)
            .clip(RoundedCornerShape(20.dp))
            .background(scheme.primary)
            .clickable(interactionSource = interaction, indication = LocalIndication.current, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Default.QrCodeScanner, contentDescription = stringResource(Res.string.billeterie_button_scanner), tint = scheme.onPrimary, modifier = Modifier.size(28.dp))
    }
}

/** "Bénévole · Galaxie", "Invité·e permanent·e", "Liste Nova Lux": who the person is, under the name. */
@Composable
private fun viaOf(subject: FicheSubject, rankName: String?, withVenue: Boolean = false): String {
    val g = subject.guest
    return when {
        subject.volunteer != null || g?.isVolunteerBenefit == true ->
            rankName?.let { stringResource(Res.string.billetterie_volunteer_rank, it) } ?: stringResource(Res.string.billetterie_filter_volunteers)
        g?.isTemporaryGuest == true -> {
            val list = g.temporaryArtistName.takeIf { it.isNotBlank() }?.let { stringResource(Res.string.billetterie_list_of, it) }
                ?: stringResource(Res.string.billetterie_chip_temporary)
            if (withVenue) "$list · ${billeterieVenueLabel(g.listVenueValue())}" else list
        }
        else -> stringResource(Res.string.billetterie_chip_permanent)
    }
}

@Composable
private fun RowAvatar(subject: FicheSubject, name: String, size: Dp) {
    val v = subject.volunteer
    val g = subject.guest
    ProfilePhotoHeaderAvatar(
        name = name,
        photoUrl = v?.profilePhotoUrl ?: g?.profilePhotoUrl.orEmpty(),
        photoPath = v?.resolvedProfilePhotoPath() ?: g?.resolvedProfilePhotoPath().orEmpty(),
        size = size,
        tone = ProfileAvatarTone.Brand,
    )
}

@Composable
private fun TableRow(row: DoorRowData, selected: Boolean, onClick: () -> Unit, accessWidth: Dp?, venueWidth: Dp, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val g = row.subject.guest
    val plus = g?.invitations ?: 0
    Column(modifier) {
        Row(
            Modifier
                .fillMaxWidth()
                .background(if (selected) scheme.primary.copy(alpha = 0.12f) else Color.Transparent)
                .clickable(onClick = onClick)
                .padding(horizontal = 20.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                RowAvatar(row.subject, row.name, 42.dp)
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(row.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        if (plus > 0) Text("+$plus", style = MaterialTheme.typography.titleMedium, color = scheme.onSurfaceVariant)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        Box(Modifier.size(9.dp).clip(CircleShape).background(dotOf(row.subject)))
                        Text(viaOf(row.subject, null), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            if (accessWidth != null) {
                Box(Modifier.width(accessWidth)) {
                    if (row.accesses.isEmpty()) {
                        Text("–", style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant.copy(alpha = 0.6f))
                    } else {
                        AccessChips(row.accesses.map { it.name })
                    }
                }
            }
            Column(Modifier.width(venueWidth), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                val venue = g?.let { if (it.isTemporaryGuest) it.listVenueValue() else it.entryVenueValue() }.orEmpty()
                Text(billeterieVenueLabel(venue), style = MaterialTheme.typography.bodyLarge, color = scheme.onSurface.copy(alpha = 0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                // Without the access column (fiche open) the accesses stay under the venue.
                if (accessWidth == null && row.accesses.isNotEmpty()) {
                    Text(row.accesses.joinToString(" · ") { it.name }, style = MaterialTheme.typography.labelMedium, color = scheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (row.entered) {
                    Text(doorRowEnteredText(row), style = MaterialTheme.typography.labelMedium, color = com.eventmanager.app.ui.components.admin.positiveColor(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        HorizontalDivider(color = adminBorderColor().copy(alpha = 0.6f))
    }
}

/** The special accesses of a row as small chips on one line. */
@Composable
private fun AccessChips(names: List<String>) {
    val scheme = MaterialTheme.colorScheme
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
        names.forEach { n ->
            Box(Modifier.height(28.dp).clip(RoundedCornerShape(50)).background(scheme.primaryContainer).padding(horizontal = 11.dp), contentAlignment = Alignment.Center) {
                Text(n, style = MaterialTheme.typography.labelMedium, color = scheme.onPrimaryContainer, maxLines = 1)
            }
        }
    }
}

@Composable
private fun PhoneRow(row: DoorRowData, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val plus = row.subject.guest?.invitations ?: 0
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 62.dp)
            .adminPress(interaction, pressedScale = 0.985f)
            .clip(RoundedCornerShape(16.dp))
            .background(adminCardColor())
            .border(1.dp, adminBorderColor(), RoundedCornerShape(16.dp))
            .clickable(interactionSource = interaction, indication = LocalIndication.current, onClick = onClick)
            .padding(start = 14.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(row.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (plus > 0) Text("+$plus", style = MaterialTheme.typography.titleMedium, color = scheme.onSurfaceVariant)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Box(Modifier.size(9.dp).clip(CircleShape).background(dotOf(row.subject)))
                Text(viaOf(row.subject, null, withVenue = true), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (row.entered) {
                Text(doorRowEnteredText(row), style = MaterialTheme.typography.labelMedium, color = com.eventmanager.app.ui.components.admin.positiveColor(), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = scheme.onSurfaceVariant)
    }
}

/**
 * The fiche of a person: photo, who they are, a banner saying what to do, the venue and special
 * accesses, what they get, and the validation when one is needed (temporary guest, single entry).
 * [sheet] is the phone sheet, whose height follows its content.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColumnScope.BilleterieFiche(
    subject: FicheSubject,
    jobs: List<Job>,
    jobTypeConfigs: List<JobTypeConfig>,
    offsetHours: Int,
    accessesById: Map<String, VenueAccess>,
    allGuests: List<Guest>,
    justValidated: Boolean,
    sheet: Boolean,
    onValidateTemporary: (Guest) -> Unit,
    /** A single entry spent: the job, its +n, and how many people came in with it. */
    onConfirmUnique: (Job, Int, Int) -> Unit,
    /** The person's entry tonight: the entries record, else what was done on this screen. */
    entry: FicheEntry? = null,
    /** Times of the friends the person let in tonight with a single entry each. */
    friends: List<Long> = emptyList(),
    /** Records the entry of a person let in (list, free entry); null hides the control (Sheets). */
    onMarkEntered: (() -> Unit)? = null,
    /** Spends one more single entry for a friend of a volunteer already in; null hides the button. */
    onFriendEntry: ((Job, Int) -> Unit)? = null,
    /** A friend entry was really spent (the entries left went down): add its line. */
    onFriendSpent: () -> Unit = {},
    /** How many +1 of their allowed +n the person let in tonight. */
    plusOnes: Int = 0,
    /** Records one +1 of the allowed +n; null hides that way (Sheets). */
    onPlusOne: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val guest = subject.guest
    val volunteer = subject.volunteer
    val name = volunteer?.billeterieName ?: guest?.billeterieName.orEmpty()
    // Friend lines that appear while the fiche is open pop their check.
    val openedAt = remember(subject.key) { System.currentTimeMillis() }

    val status = remember(volunteer, jobs, jobTypeConfigs, offsetHours) {
        volunteer?.let { BenefitCalculator.calculateVolunteerBenefitStatus(volunteer = it, jobs = jobs, jobTypeConfigs = jobTypeConfigs, offsetHours = offsetHours) }
    }
    val uniqueGroups: List<FutureEntryGroup> = remember(volunteer, jobs, jobTypeConfigs, offsetHours) {
        volunteer?.let { volunteerUniqueEntryGroups(it, jobs, jobTypeConfigs, offsetHours) }.orEmpty()
    }
    val rank = billeterieRankName(status?.rank)
    val isTemp = guest?.isTemporaryGuest == true
    val isVolunteerish = volunteer != null || guest?.isVolunteerBenefit == true
    val venueRaw = guest?.let { if (it.isTemporaryGuest) it.listVenueValue() else it.entryVenueValue() }.orEmpty()
    val venueLabel = billeterieVenueLabel(venueRaw)
    val plus = guest?.invitations ?: status?.let { GuestListOccupancy.friendInvitesFromBenefit(it.benefits) } ?: 0
    val onList = guest != null && !isTemp
    val freeEntry = status?.benefits?.freeEntry == true || onList
    val uniqueLeft = uniqueGroups.sumOf { it.totalRemaining }

    val state = ficheStateOf(
        isTemporary = isTemp,
        temporaryValidated = guest?.temporaryEntryValidated == true,
        justValidated = justValidated,
        entered = entry != null,
        freeEntry = freeEntry,
        uniqueLeft = uniqueLeft,
    )
    val validatedAt = guest?.let { temporaryEntryValidatedLabel(it) }.orEmpty()
    val bannerTitle = when (state) {
        FicheState.Pending -> stringResource(Res.string.billetterie_banner_not_yet)
        FicheState.JustValidated -> entry?.let { ficheEnteredTitle(it) } ?: stringResource(Res.string.billetterie_banner_entered_tonight, validatedAt)
        FicheState.Used -> stringResource(Res.string.billetterie_banner_entered_at, validatedAt)
        FicheState.Granted -> stringResource(Res.string.billetterie_banner_on_list)
        FicheState.Unique -> stringResource(Res.string.billetterie_banner_unique)
        FicheState.Refused -> stringResource(Res.string.billetterie_banner_no_entry)
        FicheState.Entered -> ficheEnteredTitle(entry!!)
    }
    val bannerSub = when (state) {
        FicheState.Unique -> if (uniqueLeft > 1) stringResource(Res.string.billetterie_unique_left, uniqueLeft) else null
        FicheState.Entered -> when {
            volunteer == null || uniqueLeft <= 0 -> null
            uniqueLeft == 1 -> stringResource(Res.string.billetterie_unique_left_one)
            else -> stringResource(Res.string.billetterie_unique_left, uniqueLeft)
        }
        else -> null
    }
    // Someone in brings their +1 one at a time: first from their allowed +n (nothing to say), then a
    // volunteer can spend a single entry per extra friend (the button says so). One button for both.
    val friendGroup = uniqueGroups.filter { it.jobs.isNotEmpty() }.minByOrNull { it.invites }
    val personIn = state == FicheState.Entered || state == FicheState.JustValidated || state == FicheState.Used
    // A single entry brought its +n with it (the stepper): no allowance is left for that night. An
    // entry of an older version kept its +n in its people. A temporary ticket's +n is for its own night.
    val ficheToday = com.eventmanager.app.ui.utils.rememberGuestListEffectiveToday(offsetHours = offsetHours)
    val ticketTonight = !isTemp || guest?.isTonightTemporary(com.eventmanager.app.ui.utils.GuestListDefaultZoneId, ficheToday) == true
    val allowed = plusOnesAllowed(plus, entry?.people ?: 1, entry?.unique == true, ticketTonight)
    val uniqueForFriend = if (volunteer != null && onFriendEntry != null && friendGroup != null) uniqueLeft else 0
    val plusMode = if (personIn) plusOneModeOf(if (onPlusOne != null) allowed else 0, plusOnes, uniqueForFriend) else PlusOneMode.None
    val canAddFriend = plusMode != PlusOneMode.None
    // Writes paused by the update lock: no entry action is offered, the update message is shown instead.
    val writesPaused = billeterieWritesPaused()
    val entryActionBlocked = writesPaused && (
        state == FicheState.Unique ||
            (state == FicheState.Pending && guest != null) ||
            (state == FicheState.Granted && onMarkEntered != null) ||
            canAddFriend
        )
    // One friend at a time: the button waits until the spent entry shows in the entries left (the
    // spend is asynchronous), so a double tap never spends two. Only a real spend adds a line, and
    // exactly one: the spend is cleared as soon as it is seen, so a later change of the entries left
    // (another door, a second emission) adds nothing. If nothing changes (no entry could be spent),
    // the button comes back after a few seconds.
    var friendSpendFrom by remember(subject.key) { mutableStateOf<Int?>(null) }
    var friendLocked by remember(subject.key) { mutableStateOf(false) }
    val latestFriendSpent by androidx.compose.runtime.rememberUpdatedState(onFriendSpent)
    LaunchedEffect(uniqueLeft, friendSpendFrom) {
        val from = friendSpendFrom ?: return@LaunchedEffect
        if (uniqueLeft < from) {
            friendSpendFrom = null
            latestFriendSpent()
        } else {
            kotlinx.coroutines.delay(5_000)
            friendSpendFrom = null
            friendLocked = false
        }
    }
    // The local write can show before a second tap of a double tap lands: stay locked a moment.
    LaunchedEffect(friendLocked, friendSpendFrom) {
        if (friendLocked && friendSpendFrom == null) {
            kotlinx.coroutines.delay(1_000)
            friendLocked = false
        }
    }
    val chips: List<String> = when {
        state != FicheState.Granted && state != FicheState.Entered -> emptyList()
        isVolunteerish -> buildList {
            rank?.let { add(it) }
            billeterieInviteChip(plus)?.let { add(it) }
            status?.let { addAll(billeteriePerkLines(it.benefits)) }
        }
        guest != null -> buildList {
            billeterieInviteChip(guest.invitations)?.let { add(it) }
            val bar = guest.barDiscountPercent.coerceIn(0, 100)
            if (bar > 0) add(stringResource(Res.string.billetterie_perk_bar, bar))
        }
        else -> emptyList()
    }
    val via = if (isTemp) {
        val g = guest!!
        val sameList = remember(allGuests, g) {
            allGuests.filter {
                it.isTemporaryGuest && it.temporaryArtistName == g.temporaryArtistName &&
                    it.temporaryEventDate == g.temporaryEventDate && it.firebaseOrgId == g.firebaseOrgId
            }
        }
        val base = viaOf(subject, rank)
        if (sameList.size > 1) "$base · ${stringResource(Res.string.billetterie_fact_entered_of, sameList.count { it.temporaryEntryValidated }, sameList.size)}" else base
    } else {
        viaOf(subject, rank)
    }

    Column(
        (if (sheet) Modifier else Modifier.weight(1f)).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Header: a big photo, the name with its +n, and who they are.
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            RowAvatar(subject, name, if (sheet) 96.dp else 112.dp)
            Text(
                androidx.compose.ui.text.buildAnnotatedString {
                    append(name)
                    if (plus > 0) withStyle(androidx.compose.ui.text.SpanStyle(color = scheme.primary)) { append(" +$plus") }
                },
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(dotOf(subject)))
                Text(via, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, textAlign = TextAlign.Center)
            }
        }

        BilleterieFicheBanner(state, bannerTitle, bannerSub, Modifier.adminEntrance(1, key = subject.key to state), chips = chips)

        if (personIn && allowed > 0 && onPlusOne != null) {
            Text(
                stringResource(Res.string.billetterie_plus_ones_in, plusOnes.coerceAtMost(allowed), allowed),
                style = MaterialTheme.typography.titleSmall,
                color = if (plusOnes > 0) com.eventmanager.app.ui.components.admin.positiveColor() else scheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
            )
        }

        if (state == FicheState.Entered && friends.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                friends.forEach { at ->
                    androidx.compose.runtime.key(at) {
                        FriendLine(stringResource(Res.string.billetterie_friend_of, name, billeterieEntryTime(at)), animate = at >= openedAt)
                    }
                }
            }
        }

        // Venue and special accesses, always as two separate things.
        val accesses = remember(guest, accessesById) { guest?.takeIf { it.isTemporaryGuest }?.temporaryAccessIdSet()?.mapNotNull { accessesById[it] }.orEmpty() }
        if (guest != null || venueRaw.isNotBlank()) {
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FicheBox(Modifier.weight(1f).fillMaxHeight()) {
                    Text(stringResource(Res.string.billetterie_venue), style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
                    Text(venueLabel, style = MaterialTheme.typography.titleMedium)
                }
                FicheBox(Modifier.weight(1.4f).fillMaxHeight()) {
                    Text(stringResource(Res.string.temp_guest_access_person_label), style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
                    if (accesses.isEmpty()) {
                        Text(stringResource(Res.string.billetterie_none), style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant)
                    } else {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            accesses.forEach { a ->
                                Box(Modifier.height(30.dp).clip(RoundedCornerShape(50)).background(scheme.primaryContainer).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                                    Text(a.name, style = MaterialTheme.typography.labelLarge, color = scheme.onPrimaryContainer)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (state == FicheState.Unique && !writesPaused) {
            androidx.compose.runtime.key(subject.key) {
                BilleterieUniqueEntryBox(
                    groups = uniqueGroups,
                    question = stringResource(Res.string.billetterie_unique_how_many, name),
                    onConfirm = onConfirmUnique,
                    onDark = false,
                )
            }
        }
    }
    // Each control is keyed on the person, so another fiche never inherits a used swipe. Once the
    // person is in, the fiche shows the "Entré·e à" banner instead: a second pass is a new scan.
    if (entryActionBlocked) {
        Spacer(Modifier.height(16.dp))
        BilleterieWritesPausedNote(onDark = false)
    }
    if (state == FicheState.Pending && guest != null && !writesPaused) {
        Spacer(Modifier.height(16.dp))
        androidx.compose.runtime.key(subject.key) {
            EntryConfirmControl(
                onConfirm = { onValidateTemporary(guest) },
                swipeText = stringResource(Res.string.billetterie_swipe_validate),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
    if (state == FicheState.Granted && onMarkEntered != null && !writesPaused) {
        Spacer(Modifier.height(16.dp))
        androidx.compose.runtime.key(subject.key) {
            EntryConfirmControl(
                onConfirm = onMarkEntered,
                swipeText = stringResource(Res.string.billetterie_mark_entered),
                buttonText = stringResource(Res.string.billetterie_mark_entered),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
    if (canAddFriend && !writesPaused) {
        Spacer(Modifier.height(16.dp))
        BilleteriePlusOneButton(
            enabled = !friendLocked,
            uniqueLeft = if (plusMode == PlusOneMode.UniqueEntry) uniqueLeft else null,
            onDark = false,
        ) {
            if (!friendLocked) {
                friendLocked = true
                when (plusMode) {
                    PlusOneMode.Allowance -> onPlusOne?.invoke()
                    PlusOneMode.UniqueEntry -> {
                        friendSpendFrom = uniqueLeft
                        onFriendEntry!!(friendGroup!!.jobs.first(), friendGroup.invites)
                    }
                    PlusOneMode.None -> Unit
                }
            }
        }
    }
}

/** "Ami·e de Léa Martin · 03:20", with a check that pops when the line is new. */
@Composable
private fun FriendLine(text: String, animate: Boolean) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(adminFieldColor())
            .border(1.dp, adminBorderColor(), RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        com.eventmanager.app.ui.components.admin.SuccessCheck(animate = animate, diameter = 30.dp)
        Text(text, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** "+ Faire entrer un·e ami·e": one more single entry each time. */
/**
 * "+ Faire entrer un +1". With [uniqueLeft] the +1 spends a single entry, and the button says so
 * ("Utilise 1 entrée unique (2 restantes)"); a +1 of the allowed +n says nothing more. [onDark] is
 * the coloured scanner verdict.
 */
@Composable
internal fun BilleteriePlusOneButton(enabled: Boolean, uniqueLeft: Int?, onDark: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val tint = if (onDark) Color.White else scheme.primary
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .adminPress(interaction, pressedScale = 0.97f, hoverScale = 1.01f)
            .clip(RoundedCornerShape(28.dp))
            .background(tint.copy(alpha = if (enabled) (if (onDark) 0.16f else 0.12f) else 0.06f))
            .border(1.dp, tint.copy(alpha = if (enabled) 0.45f else 0.2f), RoundedCornerShape(28.dp))
            .clickable(interactionSource = interaction, indication = LocalIndication.current, enabled = enabled, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            stringResource(Res.string.billetterie_add_plus_one),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = tint.copy(alpha = if (enabled) 1f else 0.45f),
        )
        if (uniqueLeft != null) {
            Text(
                if (uniqueLeft == 1) {
                    stringResource(Res.string.billetterie_plus_one_uses_unique_last)
                } else {
                    stringResource(Res.string.billetterie_plus_one_uses_unique, uniqueLeft)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = tint.copy(alpha = if (enabled) 0.85f else 0.4f),
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun FicheBox(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(adminFieldColor())
            .border(1.dp, adminBorderColor(), RoundedCornerShape(16.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        content = content,
    )
}

private fun ficheDate(millis: Long): String =
    Instant.ofEpochMilli(millis).atZone(GuestListDefaultZoneId).toLocalDate()
        .format(DateTimeFormatter.ofPattern("EEE d MMMM", Locale.getDefault()))
        .replaceFirstChar { it.uppercase() }

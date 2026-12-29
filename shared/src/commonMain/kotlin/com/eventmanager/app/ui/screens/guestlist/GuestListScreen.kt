package com.eventmanager.app.ui.screens.guestlist

import com.eventmanager.app.data.models.venuesText
import com.eventmanager.app.data.models.allowedVenues
import com.eventmanager.app.data.models.fullName
import com.eventmanager.app.ui.components.admin.ConfettiBurst
import com.eventmanager.app.ui.components.admin.adminChevronRotation
import com.eventmanager.app.ui.components.admin.adminScrollRow

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Person
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.models.Guest
import com.eventmanager.app.data.models.temporaryEntryValidated
import com.eventmanager.app.resources.*
import com.eventmanager.app.platform.PlatformBackHandler
import com.eventmanager.app.ui.components.admin.AdminAddButton
import com.eventmanager.app.ui.components.admin.AdminControlHeight
import com.eventmanager.app.ui.components.admin.AdminFilterPill
import com.eventmanager.app.ui.components.admin.AdminHeaderAction
import com.eventmanager.app.ui.components.admin.AdminPageTitle
import com.eventmanager.app.ui.components.admin.AdminSectionLabel
import com.eventmanager.app.ui.components.admin.AdminShapes
import com.eventmanager.app.ui.components.admin.AdminSurfaceAlpha
import com.eventmanager.app.ui.components.admin.GlassCard
import com.eventmanager.app.ui.components.admin.HideAdminFloatingButtons
import com.eventmanager.app.ui.components.admin.LocalAdminBottomInset
import com.eventmanager.app.ui.components.admin.PillSearchField
import com.eventmanager.app.ui.components.admin.adminBorderColor
import com.eventmanager.app.ui.components.admin.adminEntrance
import com.eventmanager.app.ui.components.admin.adminMutedColor
import com.eventmanager.app.ui.components.admin.adminFieldColor
import com.eventmanager.app.ui.components.admin.adminMotionOn
import com.eventmanager.app.ui.components.admin.adminSpring
import com.eventmanager.app.ui.components.admin.adminTween
import com.eventmanager.app.ui.components.admin.barEnter
import com.eventmanager.app.ui.components.admin.barExit
import com.eventmanager.app.ui.components.admin.popOn
import com.eventmanager.app.ui.components.admin.positiveColor
import com.eventmanager.app.ui.components.admin.rememberAdminEntrance
import com.eventmanager.app.ui.components.admin.rowHighlight
import com.eventmanager.app.ui.components.admin.slideThrough
import com.eventmanager.app.ui.components.admin.swipeToPage
import com.eventmanager.app.ui.screens.shifts.RankChip
import com.eventmanager.app.ui.screens.shifts.ShiftsLocale
import com.eventmanager.app.ui.screens.shifts.countText
import com.eventmanager.app.ui.screens.shifts.venueLabel
import org.jetbrains.compose.resources.stringResource
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.TemporalAdjusters
import com.eventmanager.app.ui.components.admin.AdminDialog
import com.eventmanager.app.ui.components.admin.AdminConfirmDialog
import com.eventmanager.app.ui.components.admin.AdminQuickChips
import com.eventmanager.app.ui.components.admin.AdminFieldShape
import com.eventmanager.app.ui.components.admin.adminTextFieldColors
import com.eventmanager.app.ui.components.admin.AdminMenu
import com.eventmanager.app.ui.components.admin.AdminMenuItem
import com.eventmanager.app.ui.components.admin.AdminMenuDivider
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.getValue
import com.eventmanager.app.resources.gl_selected_one
import com.eventmanager.app.resources.gl_selected_other

/** Everything the page needs besides the guests themselves. */
internal class GuestListExtras(
    val pending: List<PendingItem>,
    val venueOptions: List<String>,
    val matchesVenue: (Guest, String?) -> Boolean,
    /** The order remembered from the last visit, and how to remember a new one. */
    val initialSort: GuestSort = GuestSort.Type,
    val onSort: (GuestSort) -> Unit = {},
    /** A guest's credit balance, or null when the association does not use credits. */
    val balanceOf: ((Guest) -> Double)? = null,
    val currencyCode: String = "CHF",
    /** The guest portal is on: the table shows who has it. */
    val portalFeature: Boolean = false,
    /** Each venue's live people counter, or null when the counter is hidden in the settings. */
    val liveCounts: List<Pair<String, Int>>? = null,
)

/** The list state shared by the wide and phone layouts. */
@Stable
internal class GuestListState(initialDay: LocalDate, initialFilter: GuestFilter, initialSort: GuestSort = GuestSort.Type) {
    var sort by mutableStateOf(initialSort)
    var day by mutableStateOf(initialDay)
    var filter by mutableStateOf(initialFilter)
    var venue by mutableStateOf<String?>(null)
    var query by mutableStateOf("")
    var checked by mutableStateOf(setOf<String>())
    var pendingRemove by mutableStateOf<List<Guest>?>(null)
    var discountFor by mutableStateOf<List<Guest>?>(null)
    var celebrate by mutableStateOf(0)
    /** Invité·e·s page: the open tab. */
    var tab by mutableStateOf(InvitesTab.Permanent)
    /** Guest-List: only the temporaries whose name is on two lists of the day. */
    var onlyDuplicates by mutableStateOf(false)

    fun toggle(key: String) { checked = if (key in checked) checked - key else checked + key }
}

/** A stable key per row that does not depend on the order, so rows glide to their new place. */
internal fun rowKey(guest: Guest): String = when {
    guest.isTemporaryGuest -> "t-"
    guest.isVolunteerBenefit -> "v-"
    else -> "p-"
} + guestKey(guest)

internal fun guestKey(guest: Guest): String = guest.nanoId.ifBlank { "id-${guest.id}" }

/** One group of the list: its title, the line under it and its rows. */
/** [key] tells the groups apart in the list: the kind of guest, or the venue when sorted by venue. */
internal class GuestGroup(val filter: GuestFilter, val title: String, val meta: String, val rows: List<Guest>, val key: String = filter.name)

/** The venues a guest enters, joined, blank for every venue ("BOTH"). */
internal fun guestVenue(guest: Guest): String = venuesText(guest.allowedVenues())

@Composable
internal fun guestGroups(data: GuestListData, state: GuestListState, extras: GuestListExtras): List<GuestGroup> {
    val q = state.query.trim()
    fun matches(guest: Guest): Boolean {
        if (!extras.matchesVenue(guest, state.venue)) return false
        if (q.isEmpty()) return true
        return data.displayName(guest).contains(q, true) || guest.email.contains(q, true) ||
            guest.phoneNumber.contains(q, true) || guest.notes.contains(q, true) ||
            guest.nfcCardUid.contains(q, true) || guest.temporaryArtistName.contains(q, true)
    }
    // A search looks through every day; otherwise only the chosen day's temporaries are shown.
    val temps = (if (q.isEmpty()) data.temporariesOn(state.day) else data.temporariesByDay.values.flatten().sortedBy { it.temporaryEventDate })
        .filter(::matches)
        .filter { !state.onlyDuplicates || data.isDuplicate(it, state.day) }
    val perms = data.permanents.filter(::matches)
    val vols = data.volunteerGuests.filter(::matches)
    val tempMeta = if (temps.isEmpty()) stringResource(Res.string.gl_none_this_day) else countText(temps.size, Res.string.gl_people_one, Res.string.gl_people_other)
    val all = listOf(
        GuestGroup(GuestFilter.Temporary, stringResource(Res.string.gl_group_temporary), tempMeta, temps),
        GuestGroup(GuestFilter.Permanent, stringResource(Res.string.gl_group_permanent), countText(perms.size, Res.string.gl_people_one, Res.string.gl_people_other), perms),
        GuestGroup(GuestFilter.Volunteers, stringResource(Res.string.gl_group_volunteers), countText(vols.size, Res.string.gl_people_one, Res.string.gl_people_other), vols),
    )
    val shown = all.filter { state.filter == GuestFilter.All || it.filter == state.filter }
    val sort = state.sort
    // An empty group only shows when it is the one asked for.
    if (sort == GuestSort.Type) return shown.filter { it.rows.isNotEmpty() || state.filter == GuestFilter.Temporary }
    val mixed = shown.flatMap { it.rows }
    val rows = remember(mixed, sort, data) { data.sorted(mixed, sort, ShiftsLocale.current) }
    if (rows.isEmpty()) return shown.filter { state.filter == GuestFilter.Temporary }
    if (sort == GuestSort.Venue) {
        // One group per venue, in the order of the settings; guests of every venue come last.
        val byVenue = rows.groupBy(::guestVenue)
        val order = (extras.venueOptions + byVenue.keys.filter { it.isNotEmpty() }.sorted()).distinct().filter { it in byVenue } +
            listOf("").filter { it in byVenue }
        val everywhere = stringResource(Res.string.gl_all_venues)
        return order.map { venue ->
            val people = byVenue.getValue(venue)
            GuestGroup(
                state.filter,
                if (venue.isEmpty()) everywhere else venue,
                countText(people.size, Res.string.gl_people_one, Res.string.gl_people_other),
                people,
                key = "venue-$venue",
            )
        }
    }
    val only = shown.singleOrNull()
    return listOf(
        GuestGroup(
            state.filter,
            only?.title ?: stringResource(Res.string.gl_filter_all),
            only?.meta ?: countText(rows.size, Res.string.gl_people_one, Res.string.gl_people_other),
            rows,
        ),
    )
}

/** The page: picks the wide or phone layout from the space it gets. */
@Composable
internal fun GuestListPage(
    data: GuestListData,
    actions: GuestListActions,
    extras: GuestListExtras,
    searchFocusTick: Int = 0,
    phone: Boolean? = null,
) {
    val invites = actions.mode == GuestListMode.Invites
    val state = remember {
        GuestListState(data.today, if (invites) GuestFilter.Permanent else GuestFilter.All, extras.initialSort).also {
            // Requests to answer sit on the Temporaires tab: open there while some wait.
            if (invites && extras.pending.isNotEmpty()) it.tab = InvitesTab.Temporary
        }
    }
    // The Invité·e·s tabs are the list filter: Permanent·e·s or Temporaires, never the volunteers.
    if (invites) state.filter = if (state.tab == InvitesTab.Permanent) GuestFilter.Permanent else GuestFilter.Temporary
    // Follow midnight (with the day-change offset) when the admin stays on today.
    var lastToday by remember { mutableStateOf(data.today) }
    LaunchedEffect(data.today) {
        if (state.day == lastToday) state.day = data.today
        lastToday = data.today
    }
    // Confetti when the last temporary of today comes in.
    val todayTemps = data.temporariesOn(data.today)
    val allIn = todayTemps.isNotEmpty() && todayTemps.all { it.temporaryEntryValidated }
    var wasAllIn by remember { mutableStateOf(allIn) }
    LaunchedEffect(allIn) {
        if (allIn && !wasAllIn) state.celebrate++
        wasAllIn = allIn
    }

    // Back first drops the selection, then the search; after that the shell handles it.
    PlatformBackHandler(enabled = state.checked.isNotEmpty() || state.query.isNotEmpty()) {
        if (state.checked.isNotEmpty()) state.checked = emptySet() else state.query = ""
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val usePhone = phone ?: (maxWidth < 700.dp)
        when {
            invites && usePhone -> InvitesPhoneLayout(data, actions, extras, state, searchFocusTick)
            invites -> InvitesWideLayout(data, actions, extras, state, searchFocusTick)
            usePhone -> GuestListPhoneLayout(data, actions, extras, state, searchFocusTick)
            else -> GuestListWideLayout(data, actions, extras, state, searchFocusTick)
        }
        ConfettiBurst(state.celebrate, Modifier.matchParentSize())
    }

    state.pendingRemove?.let { victims ->
        AdminConfirmDialog(
            title = countText(victims.size, Res.string.gl_remove_title_one, Res.string.gl_remove_title_other),
            message = stringResource(Res.string.gl_remove_text),
            items = victims.map { it.fullName },
            confirmLabel = stringResource(Res.string.gl_bulk_remove),
            danger = true,
            onConfirm = {
                actions.deleteGuests(victims.filter { !it.isVolunteerBenefit })
                state.checked = emptySet()
                state.pendingRemove = null
            },
            onDismiss = { state.pendingRemove = null },
        )
    }
    state.discountFor?.let { targets ->
        DiscountDialog(
            count = targets.size,
            onApply = { percent ->
                targets.filter { !it.isVolunteerBenefit }.forEach { actions.updateGuest(it.copy(barDiscountPercent = percent, lastModified = System.currentTimeMillis())) }
                state.checked = emptySet()
                state.discountFor = null
            },
            onDismiss = { state.discountFor = null },
        )
    }
}

@Composable
private fun DiscountDialog(count: Int, onApply: (Int) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf("") }
    val value = text.toIntOrNull()?.takeIf { it in 0..100 }
    val presets = listOf(0, 25, 50, 75, 100)
    AdminDialog(
        onDismissRequest = onDismiss,
        title = stringResource(Res.string.gl_bulk_discount),
        subtitle = countText(count, Res.string.gl_selected_one, Res.string.gl_selected_other),
        maxWidth = 420.dp,
        actions = {
            CancelAction()
            Action(stringResource(Res.string.ok), onClick = { value?.let { v -> close { onApply(v) } } ?: shake() }, enabled = text.isNotEmpty())
        },
    ) {
        val scheme = MaterialTheme.colorScheme
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.Bottom) {
            Text(
                text.ifEmpty { "0" },
                style = MaterialTheme.typography.displayMedium,
                fontWeight = FontWeight.Bold,
                color = if (text.isEmpty()) scheme.onSurfaceVariant.copy(alpha = 0.5f) else scheme.onSurface,
            )
            Text(" %", style = MaterialTheme.typography.headlineSmall, color = scheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 8.dp))
        }
        val shown by animateFloatAsState(((value ?: 0) / 100f), adminSpring(), label = "discountBar")
        Box(Modifier.fillMaxWidth().height(8.dp).clip(AdminShapes.pill).background(scheme.surfaceVariant)) {
            Box(Modifier.fillMaxWidth(shown).fillMaxHeight().clip(AdminShapes.pill).background(scheme.primary))
        }
        AdminQuickChips(presets, value, { "$it %" }, { text = it.toString() })
        OutlinedTextField(
            value = text,
            onValueChange = { new -> text = new.filter { it.isDigit() }.take(3) },
            label = { Text(stringResource(Res.string.gl_col_discount) + " (%)") },
            singleLine = true,
            isError = text.isNotEmpty() && value == null,
            shape = AdminFieldShape,
            colors = adminTextFieldColors(),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

// ---------------------------------------------------------------- wide

@Composable
internal fun GuestListWideLayout(
    data: GuestListData,
    actions: GuestListActions,
    extras: GuestListExtras,
    state: GuestListState,
    searchFocusTick: Int = 0,
) {
    val scheme = MaterialTheme.colorScheme
    val groups = guestGroups(data, state, extras)
    CompositionLocalProvider(LocalContentColor provides scheme.onSurface) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            // The side cards only come when the table keeps enough room next to them.
            val rail = maxWidth >= 1040.dp
            // Everything above the list takes the whole width; the side cards start level with the list.
            Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                TopBar(state, actions, extras, searchFocusTick)
                WeekStrip(data, state, compact = false)
                ResultShortcuts(data, state, extras, actions)
                FilterRow(data, state, extras)
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        GlassCard(Modifier.weight(1f).fillMaxWidth().adminEntrance(1)) {
                            GuestTable(data, actions, extras, state, groups)
                        }
                        BulkBarAnimated(actions, state, groups)
                    }
                    if (rail) SideRail(data, state, actions, extras, Modifier.width(280.dp).fillMaxHeight())
                }
            }
        }
    }
}

@Composable
private fun TopBar(state: GuestListState, actions: GuestListActions, extras: GuestListExtras, searchFocusTick: Int) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(searchFocusTick) { if (searchFocusTick > 0) runCatching { focus.requestFocus() } }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        AdminPageTitle(stringResource(Res.string.gl_title), Modifier.semantics { heading() })
        Spacer(Modifier.weight(1f))
        PillSearchField(
            value = state.query,
            onValueChange = { state.query = it },
            placeholder = stringResource(Res.string.gl_search),
            modifier = Modifier.width(300.dp).focusRequester(focus),
        )
        PdfButton(actions)
    }
}

/** The Guest-List's only action: the printable list. */
@Composable
internal fun PdfButton(actions: GuestListActions, compact: Boolean = false) {
    val onPdf = actions.onOpenPdf ?: return
    val label = stringResource(Res.string.gl_pdf)
    if (compact) {
        AdminHeaderAction(Icons.Default.Print, label, onPdf)
        return
    }
    OutlinedButton(
        onClick = onPdf,
        shape = AdminShapes.pill,
        border = BorderStroke(1.dp, adminBorderColor()),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = adminFieldColor(), contentColor = MaterialTheme.colorScheme.onSurface),
        contentPadding = PaddingValues(horizontal = 14.dp),
        modifier = Modifier.height(44.dp),
    ) {
        Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, maxLines = 1)
    }
}


/** The timeline of every temporary guest. Text on wide screens, a round header action on a phone. */
@Composable
internal fun HistoryButton(actions: GuestListActions, compact: Boolean = false) {
    val onHistory = actions.onHistory ?: return
    val label = stringResource(Res.string.gl_history)
    if (compact) {
        AdminHeaderAction(Icons.Default.History, label, onHistory)
    } else {
        // Filled like the search field, so it stays readable on the animated background.
        OutlinedButton(
            onClick = onHistory,
            shape = AdminShapes.pill,
            border = BorderStroke(1.dp, adminBorderColor()),
            colors = ButtonDefaults.outlinedButtonColors(containerColor = adminFieldColor(), contentColor = MaterialTheme.colorScheme.onSurface),
            contentPadding = PaddingValues(horizontal = 14.dp),
            modifier = Modifier.height(44.dp),
        ) {
            Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, maxLines = 1)
        }
    }
}

/**
 * "Ajouter": the kit split button on wide screens. On a phone it is the round primary action of
 * the header; with more than one way to add, it opens the same menu.
 */
@Composable
internal fun AddButton(actions: GuestListActions, compact: Boolean = false) {
    val label = stringResource(Res.string.gl_add)
    if (!compact) {
        AdminAddButton(
            label = label,
            onAdd = actions.onAdd,
            moreDescription = label,
            menu = if (actions.addMenu.isEmpty()) null else { close ->
                actions.addMenu.forEach { entry ->
                    AdminMenuItem(text = entry.label, onClick = { close(); entry.onClick() })
                }
            },
        )
        return
    }
    var open by remember { mutableStateOf(false) }
    Box {
        AdminHeaderAction(Icons.Default.Add, label, onClick = { if (actions.addMenu.size > 1) open = true else actions.onAdd() }, primary = true)
        AdminMenu(expanded = open, onDismissRequest = { open = false }) {
            actions.addMenu.forEach { entry ->
                AdminMenuItem(text = entry.label, onClick = { open = false; entry.onClick() })
            }
        }
    }
}

internal fun mondayOf(day: LocalDate): LocalDate = day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

@Composable
internal fun WeekStrip(data: GuestListData, state: GuestListState, compact: Boolean) {
    val motion = adminMotionOn()
    // Moving a week keeps the same weekday chosen; the week shown is always the chosen day's.
    val previousWeek = { state.day = state.day.minusWeeks(1) }
    val nextWeek = { state.day = state.day.plusWeeks(1) }
    val gap = if (compact) 4.dp else 8.dp
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(gap)) {
        IconButton(onClick = previousWeek, modifier = Modifier.size(if (compact) 28.dp else 36.dp)) {
            Icon(Icons.Default.KeyboardArrowLeft, contentDescription = stringResource(Res.string.gl_week_previous))
        }
        AnimatedContent(
            targetState = mondayOf(state.day),
            transitionSpec = { slideThrough(motion, forward = targetState > initialState) },
            modifier = Modifier.weight(1f).swipeToPage(onPrevious = previousWeek, onNext = nextWeek),
            label = "week",
        ) { shownMonday ->
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                (0L..6L).forEach { i ->
                    val d = shownMonday.plusDays(i)
                    DayCard(
                        day = d,
                        today = data.today,
                        temporaries = data.temporariesByDay[d]?.size ?: 0,
                        selected = d == state.day,
                        onClick = { state.day = d },
                        compact = compact,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        IconButton(onClick = nextWeek, modifier = Modifier.size(if (compact) 28.dp else 36.dp)) {
            Icon(Icons.Default.KeyboardArrowRight, contentDescription = stringResource(Res.string.gl_week_next))
        }
        // On wide screens the way back sits on the same line, so the calendar never grows.
        if (!compact) AnimatedVisibility(
            visible = state.day != data.today,
            enter = com.eventmanager.app.ui.components.admin.pillEnter(motion),
            exit = com.eventmanager.app.ui.components.admin.pillExit(motion),
        ) {
            BackToToday(onClick = { state.day = data.today })
        }
    }
    if (compact) AnimatedVisibility(visible = state.day != data.today, enter = barEnter(motion), exit = barExit(motion)) {
        BackToToday(onClick = { state.day = data.today })
    }
}

/** A small filled pill, readable on the animated background and on the phone header. */
@Composable
private fun BackToToday(onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = AdminShapes.pill,
        color = adminFieldColor(),
        contentColor = MaterialTheme.colorScheme.primary,
        border = BorderStroke(1.dp, adminBorderColor()),
    ) {
        Box(Modifier.height(38.dp).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
            Text(stringResource(Res.string.gl_back_to_today), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
        }
    }
}

/** The four list filters. Counts only on wide screens: on a phone the row already scrolls. */
@Composable
internal fun GuestFilters(data: GuestListData, state: GuestListState, extras: GuestListExtras, withCounts: Boolean, modifier: Modifier = Modifier) {
    val temps = if (state.query.isBlank()) data.temporariesOn(state.day).count { extras.matchesVenue(it, state.venue) } else null
    val perms = data.permanents.count { extras.matchesVenue(it, state.venue) }
    val vols = data.volunteerGuests.count { extras.matchesVenue(it, state.venue) }
    fun shown(count: Int?): Int? = if (withCounts) count else null
    Row(modifier.adminScrollRow(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AdminFilterPill(stringResource(Res.string.gl_filter_all), state.filter == GuestFilter.All, { state.filter = GuestFilter.All }, count = shown(temps?.let { it + perms + vols }))
        AdminFilterPill(stringResource(Res.string.gl_filter_volunteers), state.filter == GuestFilter.Volunteers, { state.filter = GuestFilter.Volunteers }, count = shown(vols))
        AdminFilterPill(stringResource(Res.string.gl_filter_permanent), state.filter == GuestFilter.Permanent, { state.filter = GuestFilter.Permanent }, count = shown(perms))
        AdminFilterPill(stringResource(Res.string.gl_filter_temporary), state.filter == GuestFilter.Temporary, { state.filter = GuestFilter.Temporary }, count = shown(temps))
    }
}

@Composable
internal fun FilterRow(data: GuestListData, state: GuestListState, extras: GuestListExtras) {
    // The venues join the type filters when the row has room, otherwise they take a row of their own.
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val inline = maxWidth >= 1000.dp || extras.venueOptions.size < 2
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (!inline) VenueFilter(state, extras)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                if (inline && extras.venueOptions.size > 1) {
                    GuestFilters(data, state, extras, withCounts = true)
                    Box(Modifier.width(1.dp).height(24.dp).background(adminBorderColor()))
                    // Takes the rest of the row and scrolls when there are many venues.
                    VenueFilter(state, extras, Modifier.weight(1f))
                } else {
                    GuestFilters(data, state, extras, withCounts = true, modifier = Modifier.weight(1f))
                }
                ViewButton(state, extras, compact = false)
            }
        }
    }
}

@Composable
private fun sortLabel(sort: GuestSort): String = stringResource(
    when (sort) {
        GuestSort.Type -> Res.string.gl_sort_type
        GuestSort.Venue -> Res.string.gl_sort_venue
        GuestSort.NameAsc -> Res.string.gl_sort_name_asc
        GuestSort.NameDesc -> Res.string.gl_sort_name_desc
        GuestSort.Invitations -> Res.string.gl_col_invitations
    },
)

private fun GuestListState.sortBy(sort: GuestSort, extras: GuestListExtras) {
    this.sort = sort
    extras.onSort(sort)
}

/**
 * One button for the order of the list and the venue. It says what is chosen on wide screens; on
 * a phone it is a round header action that fills with colour while something other than the
 * default is on.
 */
@Composable
internal fun ViewButton(state: GuestListState, extras: GuestListExtras, compact: Boolean, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    var open by remember { mutableStateOf(false) }
    val label = stringResource(Res.string.gl_sort)
    val value = sortLabel(state.sort)
    val changed = state.sort != GuestSort.Type
    Box(modifier) {
        if (compact) {
            AdminHeaderAction(Icons.AutoMirrored.Filled.Sort, "$label: $value", onClick = { open = true }, active = changed)
        } else {
            Row(
                Modifier.height(AdminControlHeight)
                    .clip(AdminShapes.pill)
                    .background(adminFieldColor())
                    .border(1.dp, adminBorderColor(), AdminShapes.pill)
                    .clickable { open = true }
                    .semantics(mergeDescendants = true) { contentDescription = "$label: $value"; role = Role.Button }
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            ) {
                Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                Text(value, style = MaterialTheme.typography.labelLarge, maxLines = 1)
            }
        }
        AdminMenu(expanded = open, onDismissRequest = { open = false }) {
            GuestSort.entries.forEach { sort ->
                ViewChoice(sortLabel(sort), sort == state.sort) { state.sortBy(sort, extras); open = false }
            }
        }
    }
}

/**
 * The venue, always in sight: every venue, or one of them. Hidden with a single venue, where
 * there is nothing to choose.
 */
@Composable
internal fun VenueFilter(state: GuestListState, extras: GuestListExtras, modifier: Modifier = Modifier) {
    if (extras.venueOptions.size < 2) return
    Row(modifier.adminScrollRow(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        AdminFilterPill(
            label = stringResource(Res.string.gl_all_venues),
            selected = state.venue == null,
            onClick = { state.venue = null; state.checked = emptySet() },
            leading = { Icon(Icons.Default.Place, contentDescription = null, modifier = Modifier.size(16.dp)) },
        )
        extras.venueOptions.forEach { venue ->
            AdminFilterPill(
                label = venueLabel(venue),
                selected = state.venue == venue,
                onClick = { state.venue = venue; state.checked = emptySet() },
            )
        }
    }
}

@Composable
private fun ViewChoice(text: String, chosen: Boolean, onClick: () -> Unit) {
    AdminMenuItem(text = text, onClick = onClick, selected = chosen)
}

// ---------------------------------------------------------------- table

private val ColInv = 104.dp
private val ColDiscount = 80.dp
private val ColCredits = 110.dp
private val ColAccess = 190.dp

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun GuestTable(data: GuestListData, actions: GuestListActions, extras: GuestListExtras, state: GuestListState, groups: List<GuestGroup>) {
    val scheme = MaterialTheme.colorScheme
    val motion = adminMotionOn()
    val replay = Triple(state.day, state.filter, state.venue)
    val entrance = rememberAdminEntrance(replay)
    val listState = rememberLazyListState()
    val detailed = actions.mode == GuestListMode.Invites
    // A new order starts from its first name.
    LaunchedEffect(state.sort) { listState.scrollToItem(0) }
    // A click on a title sorts by it, one more click (two for the name: A to Z, Z to A) goes back to the groups.
    fun next(vararg cycle: GuestSort): () -> Unit = { state.sortBy(cycle.getOrElse(cycle.indexOf(state.sort) + 1) { GuestSort.Type }, extras) }
    fun arrow(sort: GuestSort, up: Boolean = false): Boolean? = if (state.sort == sort) up else null
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().background(scheme.surfaceContainerLow.copy(alpha = 0.6f)).padding(start = 16.dp, end = 12.dp, top = 6.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HeaderCell(stringResource(Res.string.gl_col_name), Modifier.weight(0.6f), up = arrow(GuestSort.NameAsc) ?: arrow(GuestSort.NameDesc, up = true), onClick = next(GuestSort.NameAsc, GuestSort.NameDesc))
            HeaderCell(stringResource(Res.string.gl_col_places), Modifier.weight(0.4f), up = arrow(GuestSort.Venue), onClick = next(GuestSort.Venue))
            HeaderCell(stringResource(Res.string.gl_col_invitations), Modifier.width(ColInv), end = true, up = arrow(GuestSort.Invitations), onClick = next(GuestSort.Invitations))
            // The result page says who enters; rabais, credits, card and portal are managed on Guests.
            if (detailed) {
                HeaderCell(stringResource(Res.string.gl_col_discount), Modifier.width(ColDiscount), end = true)
                if (extras.balanceOf != null) HeaderCell(stringResource(Res.string.volunteers_col_credits), Modifier.width(ColCredits), end = true)
                HeaderCell(stringResource(Res.string.gl_col_access), Modifier.width(ColAccess).padding(start = 12.dp))
            }
        }
        if (groups.all { it.rows.isEmpty() } && state.query.isNotBlank()) {
            TableEmpty(stringResource(Res.string.gl_empty_search))
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = listState) {
            groups.forEach { group ->
                item(key = "h-${group.key}") {
                    GroupHeader(group, Modifier.then(if (motion) Modifier.animateItem() else Modifier))
                }
                if (group.rows.isEmpty() && state.query.isBlank()) {
                    item(key = "e-${group.key}") { TableEmpty(stringResource(Res.string.gl_none_this_day)) }
                }
                var index = 0
                items(group.rows, key = { rowKey(it) }) { guest ->
                    val i = index++
                    GuestRow(
                        guest, data, actions, extras, state,
                        Modifier.then(if (motion) Modifier.animateItem() else Modifier).adminEntrance(i, replay, entrance),
                    )
                }
            }
            // The last rows can scroll above the shell's floating buttons.
            item(key = "bottom") { Spacer(Modifier.height(maxOf(12.dp, LocalAdminBottomInset.current - 8.dp))) }
        }
    }
}

@Composable
private fun HeaderCell(text: String, modifier: Modifier, end: Boolean = false, up: Boolean? = null, onClick: (() -> Unit)? = null) {
    val scheme = MaterialTheme.colorScheme
    val tint = if (up != null) scheme.primary else scheme.onSurfaceVariant
    Row(
        modifier.clip(RoundedCornerShape(8.dp)).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = if (end) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = tint, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        if (up != null) Icon(if (up) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
    }
}

@Composable
private fun GroupHeader(group: GuestGroup, modifier: Modifier = Modifier) {
    AdminSectionLabel(
        group.title,
        modifier.fillMaxWidth().padding(start = 24.dp, end = 16.dp, top = 18.dp, bottom = 6.dp).semantics { heading() },
        trailing = group.meta.takeIf { group.rows.isNotEmpty() },
    )
}

/** "Nothing here" inside the table card. */
@Composable
private fun TableEmpty(text: String) {
    // Fades and rises in like the rows it replaces.
    Box(Modifier.fillMaxWidth().adminEntrance(0, key = text).padding(horizontal = 24.dp, vertical = 20.dp), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun guestSubtitle(guest: Guest, data: GuestListData, day: LocalDate, searching: Boolean): String = when {
    guest.isTemporaryGuest -> {
        val list = stringResource(Res.string.gl_list_of, data.listNameOf(guest))
        val guestDay = guest.temporaryEventDate?.let { data.dayOf(it) }
        when {
            searching && guestDay != null && guestDay != day -> list + " · " + shortDate(guestDay, data.today)
            guestDay == data.today && guest.temporaryEntryValidated -> list + " · " + stringResource(Res.string.gl_entered_at, timeOf(guest.temporaryEntryValidatedAt, data))
            guestDay == data.today -> list + " · " + stringResource(Res.string.gl_not_entered)
            else -> list
        }
    }
    guest.isVolunteerBenefit -> data.volunteerOf(guest)?.email.orEmpty()
    else -> guest.email.ifBlank { guest.phoneNumber }
}

@Composable
internal fun shortDate(day: LocalDate, today: LocalDate): String =
    if (day == today) stringResource(Res.string.gl_today)
    else DateTimeFormatter.ofPattern("EEE d MMM", ShiftsLocale.current).format(day)

internal fun timeOf(millis: Long, data: GuestListData): String =
    DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(ShiftsLocale.current).format(Instant.ofEpochMilli(millis).atZone(data.zone))

@Composable
private fun GuestRow(guest: Guest, data: GuestListData, actions: GuestListActions, extras: GuestListExtras, state: GuestListState, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val key = guestKey(guest)
    val checked = key in state.checked
    val name = data.displayName(guest)
    Column(modifier) {
        Row(
            Modifier.fillMaxWidth().rowHighlight(checked) { actions.openGuest(guest) }.padding(horizontal = 16.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(Modifier.weight(0.6f).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                // The avatar is the select box: a click ticks it, the pointer hints at it.
                GuestAvatar(name, data.volunteerOf(guest), size = 36.dp, checked = checked, selectLabel = stringResource(Res.string.gl_select_one, name), onSelect = if (actions.canSelect) ({ state.toggle(key) }) else null)
                GuestNameLines(guest, data, state, Modifier.weight(1f))
            }
            Text(
                placeLabel(guest, data, extras),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(0.4f).padding(horizontal = 8.dp),
            )
            NumCell(if (guest.invitations > 0) "+${guest.invitations}" else "", Modifier.width(ColInv))
            if (actions.mode == GuestListMode.Invites) {
                NumCell(if (guest.barDiscountPercent > 0) "${guest.barDiscountPercent} %" else "", Modifier.width(ColDiscount))
                extras.balanceOf?.let { balance -> CreditsText(balance(guest), extras.currencyCode, Modifier.width(ColCredits).padding(horizontal = 8.dp)) }
                Row(Modifier.width(ColAccess).padding(start = 20.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GuestAccessPills(guest, extras)
                }
            }
        }
        HorizontalDivider(Modifier.padding(start = 72.dp, end = 16.dp), color = scheme.outlineVariant.copy(alpha = 0.3f))
    }
}

/** The name with its rank or warning, and one quiet line under it. Shared by the table and the phone cards. */
@Composable
internal fun GuestNameLines(guest: Guest, data: GuestListData, state: GuestListState, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val day = guest.temporaryEventDate?.let { data.dayOf(it) }
    val duplicate = guest.isTemporaryGuest && day != null && data.isDuplicate(guest, day)
    val enteredToday = guest.isTemporaryGuest && guest.temporaryEntryValidated && day == data.today
    val subtitle = guestSubtitle(guest, data, state.day, state.query.isNotBlank())
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(data.displayName(guest), fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            if (guest.isVolunteerBenefit) RankChip(data.rankOf(guest))
            if (duplicate) SmallChip(stringResource(Res.string.gl_duplicate), scheme.errorContainer, scheme.onErrorContainer)
        }
        if (subtitle.isNotBlank()) Text(
            subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = if (enteredToday) positiveColor() else scheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Where a guest may go, in full: the venue (every venue named when the guest has all of them),
 * then the access zones of a temporary guest, such as "Le Hangar · Backstage, Salle".
 */
@Composable
internal fun placeLabel(guest: Guest, data: GuestListData, extras: GuestListExtras): String {
    val venues = venuesLabel(guest, extras)
    val zones = data.accessNames(guest)
    return if (zones.isEmpty()) venues else venues + " · " + zones.joinToString(", ")
}

/** The venue part alone: one venue, or the list of every venue for "all venues". */
@Composable
internal fun venuesLabel(guest: Guest, extras: GuestListExtras): String {
    val venue = guestVenue(guest)
    return when {
        venue.isNotEmpty() -> venue
        extras.venueOptions.isNotEmpty() -> extras.venueOptions.joinToString(", ")
        else -> stringResource(Res.string.shifts_all_venues)
    }
}

/** A credit balance: red below zero, quiet at zero. */
@Composable
internal fun CreditsText(balance: Double, currencyCode: String, modifier: Modifier = Modifier, end: Boolean = true) {
    val scheme = MaterialTheme.colorScheme
    Text(
        com.eventmanager.app.data.utils.formatMoney(balance, currencyCode),
        modifier = modifier,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.Medium,
        textAlign = if (end) androidx.compose.ui.text.style.TextAlign.End else androidx.compose.ui.text.style.TextAlign.Start,
        maxLines = 1,
        color = when {
            balance < 0 -> scheme.error
            balance == 0.0 -> adminMutedColor()
            else -> scheme.onSurface
        },
    )
}

/** NFC card and portal, filled when the guest has it, outlined when not. */
@Composable
internal fun GuestAccessPills(guest: Guest, extras: GuestListExtras) {
    AccessPill(Icons.Default.CreditCard, stringResource(Res.string.volunteers_access_card), guest.nfcCardUid.isNotBlank())
    if (extras.portalFeature && !guest.isTemporaryGuest && !guest.isVolunteerBenefit) {
        AccessPill(Icons.Default.Person, stringResource(Res.string.volunteers_access_portal), guest.portalEnabled && !guest.portalRevoked && guest.portalUid.isNotBlank())
    }
}

@Composable
private fun AccessPill(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, on: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val fg = if (on) scheme.onPrimaryContainer else scheme.onSurfaceVariant
    Row(
        Modifier
            .then(
                if (on) Modifier.background(scheme.primaryContainer, AdminShapes.pill)
                else Modifier.border(androidx.compose.foundation.BorderStroke(1.dp, scheme.outline.copy(alpha = 0.6f)), AdminShapes.pill),
            )
            .padding(horizontal = 9.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(14.dp), tint = fg)
        Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium, color = fg, maxLines = 1)
    }
}

@Composable
private fun NumCell(text: String, modifier: Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = androidx.compose.ui.text.style.TextAlign.End,
        maxLines = 1,
        modifier = modifier.padding(horizontal = 8.dp),
    )
}

@Composable
internal fun BulkBarAnimated(actions: GuestListActions, state: GuestListState, groups: List<GuestGroup>) {
    val motion = adminMotionOn()
    val chosen = groups.flatMap { it.rows }.filter { guestKey(it) in state.checked }.distinctBy { guestKey(it) }
    AnimatedVisibility(visible = chosen.isNotEmpty(), enter = barEnter(motion), exit = barExit(motion)) {
        // The bar sits where the shell's floating buttons are: they step aside while it shows.
        HideAdminFloatingButtons()
        GuestBulkBar(chosen.size, actions, onDiscount = { state.discountFor = chosen }, onRemove = { state.pendingRemove = chosen }, onClear = { state.checked = emptySet() })
    }
}

@Composable
internal fun GuestBulkBar(count: Int, actions: GuestListActions, onDiscount: () -> Unit, onRemove: () -> Unit, onClear: () -> Unit, compact: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    val countLabel = countText(count, Res.string.gl_selected_one, Res.string.gl_selected_other)
    if (compact) {
        // Phone: docked at the bottom on a band, like the selection bar of Shifts.
        Surface(color = scheme.surface.copy(alpha = AdminSurfaceAlpha), contentColor = scheme.onSurface) {
            Column {
                HorizontalDivider(color = adminBorderColor())
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onClear) { Icon(Icons.Default.Close, contentDescription = stringResource(Res.string.gl_clear_selection)) }
                    Text(countLabel, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).popOn(count))
                    if (!actions.readOnly) {
                        TextButton(onClick = onDiscount) { Text(stringResource(Res.string.gl_col_discount), maxLines = 1) }
                        TextButton(onClick = onRemove, colors = ButtonDefaults.textButtonColors(contentColor = scheme.error)) { Text(stringResource(Res.string.gl_bulk_remove), maxLines = 1) }
                    }
                }
            }
        }
        return
    }
    Surface(shape = AdminShapes.row, color = scheme.inverseSurface, contentColor = scheme.inverseOnSurface, shadowElevation = 8.dp) {
        Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 6.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(countLabel, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.popOn(count))
            Spacer(Modifier.weight(1f))
            val onBar = ButtonDefaults.textButtonColors(contentColor = scheme.inverseOnSurface)
            if (!actions.readOnly) {
                TextButton(onClick = onDiscount, colors = onBar) { Text(stringResource(Res.string.gl_bulk_discount), maxLines = 1) }
                TextButton(onClick = onRemove, colors = ButtonDefaults.textButtonColors(contentColor = scheme.inversePrimary)) { Text(stringResource(Res.string.gl_bulk_remove), maxLines = 1) }
            }
            IconButton(onClick = onClear) { Icon(Icons.Default.Close, contentDescription = stringResource(Res.string.gl_clear_selection)) }
        }
    }
}

// ---------------------------------------------------------------- requests

/** Requests waiting for an answer: one quiet line, which opens on the list of requests. */
@Composable
internal fun PendingCard(pending: List<PendingItem>, actions: GuestListActions, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val motion = adminMotionOn()
    var open by remember { mutableStateOf(false) }
    var burst by remember { mutableStateOf(0) }
    val turn = adminChevronRotation(open)
    Box(modifier) {
        GlassCard(shape = AdminShapes.row) {
            Column {
                Row(
                    Modifier.fillMaxWidth().clickable { open = !open }.heightIn(min = 48.dp).padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        pending.size.toString(),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onTertiary,
                        modifier = Modifier.popOn(pending.size).background(scheme.tertiary, AdminShapes.pill).padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                    Text(stringResource(Res.string.gl_rail_requests), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.graphicsLayer { rotationZ = turn })
                }
                AnimatedVisibility(visible = open, enter = barEnter(motion), exit = barExit(motion)) {
                    Column(Modifier.heightIn(max = 280.dp).verticalScroll(rememberScrollState())) {
                        pending.forEach { PendingRow(it, actions, onAccepted = { burst++ }) }
                    }
                }
            }
        }
        ConfettiBurst(burst, Modifier.matchParentSize())
    }
}

@Composable
internal fun PendingRow(item: PendingItem, actions: GuestListActions, onAccepted: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    HorizontalDivider(color = adminBorderColor())
    Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Column(Modifier.weight(1f).clickable(onClick = item.onOpen)) {
            Text(item.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (item.subtitle.isNotBlank()) Text(item.subtitle, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        val quick = item.quick
        if (quick != null && !actions.readOnly) {
            TextButton(onClick = quick.onRefuse) { Text(quick.refuseLabel) }
            Button(onClick = { onAccepted(); quick.onAccept() }, contentPadding = PaddingValues(horizontal = 14.dp)) { Text(quick.acceptLabel) }
        } else {
            OutlinedButton(onClick = item.onOpen, contentPadding = PaddingValues(horizontal = 14.dp)) { Text(stringResource(Res.string.gl_review)) }
        }
    }
}

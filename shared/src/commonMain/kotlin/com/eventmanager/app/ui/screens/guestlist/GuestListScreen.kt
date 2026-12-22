package com.eventmanager.app.ui.screens.guestlist

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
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
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.History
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
import com.eventmanager.app.ui.screens.shifts.GlassCard
import com.eventmanager.app.ui.screens.shifts.PillSearchField
import com.eventmanager.app.ui.screens.shifts.RankChip
import com.eventmanager.app.ui.screens.shifts.ShiftsLocale
import com.eventmanager.app.ui.screens.shifts.barEnter
import com.eventmanager.app.ui.screens.shifts.barExit
import com.eventmanager.app.ui.screens.shifts.countText
import com.eventmanager.app.ui.screens.shifts.fadeThrough
import com.eventmanager.app.ui.screens.shifts.rowHighlight
import com.eventmanager.app.ui.screens.shifts.venueLabel
import org.jetbrains.compose.resources.stringResource
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.TemporalAdjusters

/** Everything the page needs besides the guests themselves. */
internal class GuestListExtras(
    val pending: List<PendingItem>,
    val venueOptions: List<String>,
    val matchesVenue: (Guest, String?) -> Boolean,
    /** The order remembered from the last visit, and how to remember a new one. */
    val initialSort: GuestSort = GuestSort.Type,
    val onSort: (GuestSort) -> Unit = {},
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
internal class GuestGroup(val filter: GuestFilter, val title: String, val meta: String, val rows: List<Guest>)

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
    val temps = (if (q.isEmpty()) data.temporariesOn(state.day) else data.temporariesByDay.values.flatten().sortedBy { it.temporaryEventDate }).filter(::matches)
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
    val state = remember { GuestListState(data.today, GuestFilter.All, extras.initialSort) }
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

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val usePhone = phone ?: (maxWidth < 700.dp)
        if (usePhone) GuestListPhoneLayout(data, actions, extras, state, searchFocusTick)
        else GuestListWideLayout(data, actions, extras, state, searchFocusTick)
        ConfettiBurst(state.celebrate, Modifier.matchParentSize())
    }

    state.pendingRemove?.let { victims ->
        AlertDialog(
            onDismissRequest = { state.pendingRemove = null },
            title = { Text(countText(victims.size, Res.string.gl_remove_title_one, Res.string.gl_remove_title_other)) },
            text = { Text(stringResource(Res.string.gl_remove_text)) },
            confirmButton = {
                TextButton(onClick = {
                    actions.deleteGuests(victims.filter { !it.isVolunteerBenefit })
                    state.checked = emptySet()
                    state.pendingRemove = null
                }) { Text(stringResource(Res.string.gl_bulk_remove), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { state.pendingRemove = null }) { Text(stringResource(Res.string.cancel)) } },
        )
    }
    state.discountFor?.let { targets ->
        DiscountDialog(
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
private fun DiscountDialog(onApply: (Int) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf("") }
    val value = text.toIntOrNull()?.takeIf { it in 0..100 }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.gl_bulk_discount)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { new -> text = new.filter { it.isDigit() }.take(3) },
                label = { Text(stringResource(Res.string.gl_col_discount) + " (%)") },
                singleLine = true,
            )
        },
        confirmButton = { TextButton(enabled = value != null, onClick = { value?.let(onApply) }) { Text(stringResource(Res.string.ok)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) } },
    )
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
            Row(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 18.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    TopBar(state, actions, searchFocusTick)
                    WeekStrip(data, state, compact = false)
                    if (!rail && extras.pending.isNotEmpty()) PendingCard(extras.pending, actions, Modifier.fillMaxWidth())
                    FilterRow(data, state, extras)
                    GlassCard(Modifier.weight(1f).fillMaxWidth()) {
                        GuestTable(data, actions, extras, state, groups)
                    }
                    BulkBarAnimated(actions, state, groups)
                }
                if (rail) SideRail(data, state, extras, actions, Modifier.width(280.dp).fillMaxHeight())
            }
        }
    }
}

@Composable
private fun TopBar(state: GuestListState, actions: GuestListActions, searchFocusTick: Int) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(searchFocusTick) { if (searchFocusTick > 0) runCatching { focus.requestFocus() } }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            stringResource(Res.string.gl_title),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.weight(1f))
        PillSearchField(
            value = state.query,
            onValueChange = { state.query = it },
            placeholder = stringResource(Res.string.gl_search),
            modifier = Modifier.width(300.dp).focusRequester(focus),
        )
        HistoryButton(actions)
        if (!actions.readOnly) AddButton(actions)
    }
}

/** The timeline of every temporary guest. Text on wide screens, a round icon on a phone. */
@Composable
internal fun HistoryButton(actions: GuestListActions, compact: Boolean = false) {
    val onHistory = actions.onHistory ?: return
    val label = stringResource(Res.string.gl_history)
    if (compact) {
        FilledTonalIconButton(onClick = onHistory, modifier = Modifier.size(44.dp)) {
            Icon(Icons.Default.History, contentDescription = label, modifier = Modifier.size(20.dp))
        }
    } else {
        OutlinedButton(onClick = onHistory, shape = RoundedCornerShape(50), contentPadding = PaddingValues(horizontal = 14.dp), modifier = Modifier.height(44.dp)) {
            Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, maxLines = 1)
        }
    }
}

@Composable
internal fun AddButton(actions: GuestListActions, compact: Boolean = false) {
    var open by remember { mutableStateOf(false) }
    Box {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = actions.onAdd,
                shape = if (actions.addMenu.isEmpty()) RoundedCornerShape(50) else RoundedCornerShape(topStartPercent = 50, bottomStartPercent = 50),
                contentPadding = PaddingValues(start = 14.dp, end = 16.dp),
                modifier = Modifier.height(44.dp),
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                if (!compact) {
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(Res.string.gl_add), fontWeight = FontWeight.SemiBold)
                }
            }
            if (actions.addMenu.isNotEmpty()) {
                Spacer(Modifier.width(1.dp))
                Button(
                    onClick = { open = true },
                    shape = RoundedCornerShape(topEndPercent = 50, bottomEndPercent = 50),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier.height(44.dp).width(40.dp),
                ) { Icon(Icons.Default.KeyboardArrowDown, contentDescription = stringResource(Res.string.gl_add)) }
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            actions.addMenu.forEach { entry ->
                DropdownMenuItem(text = { Text(entry.label) }, onClick = { open = false; entry.onClick() })
            }
        }
    }
}

internal fun mondayOf(day: LocalDate): LocalDate = day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

@Composable
internal fun WeekStrip(data: GuestListData, state: GuestListState, compact: Boolean) {
    var monday by remember { mutableStateOf(mondayOf(state.day)) }
    LaunchedEffect(state.day) { if (state.day !in monday..monday.plusDays(6)) monday = mondayOf(state.day) }
    val motion = motionOn()
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 8.dp)) {
        IconButton(onClick = { monday = monday.minusWeeks(1); state.day = monday }, modifier = Modifier.size(if (compact) 28.dp else 36.dp)) {
            Icon(Icons.Default.KeyboardArrowLeft, contentDescription = stringResource(Res.string.gl_week_previous))
        }
        AnimatedContent(
            targetState = monday,
            transitionSpec = { fadeThrough(motion) },
            modifier = Modifier.weight(1f),
            label = "week",
        ) { shownMonday ->
            Row(horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 8.dp)) {
                (0L..6L).forEach { i ->
                    val d = shownMonday.plusDays(i)
                    DayCard(
                        day = d,
                        today = data.today,
                        temporaries = data.temporariesByDay[d]?.size ?: 0,
                        selected = d == state.day,
                        onClick = { state.day = d },
                        compact = compact,
                        modifier = Modifier.weight(1f).arrive(i.toInt(), shownMonday),
                    )
                }
            }
        }
        IconButton(onClick = { monday = monday.plusWeeks(1); state.day = monday }, modifier = Modifier.size(if (compact) 28.dp else 36.dp)) {
            Icon(Icons.Default.KeyboardArrowRight, contentDescription = stringResource(Res.string.gl_week_next))
        }
        // On wide screens the way back sits on the same line, so the calendar never grows.
        if (!compact) AnimatedVisibility(
            visible = state.day != data.today,
            enter = if (motion) fadeIn() + expandHorizontally() else EnterTransition.None,
            exit = if (motion) fadeOut() + shrinkHorizontally() else ExitTransition.None,
        ) {
            TextButton(onClick = { state.day = data.today }) { Text(stringResource(Res.string.gl_back_to_today), maxLines = 1, softWrap = false) }
        }
    }
    if (compact) AnimatedVisibility(visible = state.day != data.today, enter = barEnter(motion), exit = barExit(motion)) {
        TextButton(onClick = { state.day = data.today }) { Text(stringResource(Res.string.gl_back_to_today)) }
    }
}

@Composable
private fun FilterRow(data: GuestListData, state: GuestListState, extras: GuestListExtras) {
    val temps = if (state.query.isBlank()) data.temporariesOn(state.day).count { extras.matchesVenue(it, state.venue) } else null
    val perms = data.permanents.count { extras.matchesVenue(it, state.venue) }
    val vols = data.volunteerGuests.count { extras.matchesVenue(it, state.venue) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterPill(stringResource(Res.string.gl_filter_all), temps?.let { it + perms + vols }, state.filter == GuestFilter.All) { state.filter = GuestFilter.All }
            FilterPill(stringResource(Res.string.gl_filter_volunteers), vols, state.filter == GuestFilter.Volunteers) { state.filter = GuestFilter.Volunteers }
            FilterPill(stringResource(Res.string.gl_filter_permanent), perms, state.filter == GuestFilter.Permanent) { state.filter = GuestFilter.Permanent }
            FilterPill(stringResource(Res.string.gl_filter_temporary), temps, state.filter == GuestFilter.Temporary) { state.filter = GuestFilter.Temporary }
        }
        ViewButton(state, extras, compact = false)
    }
}

@Composable
private fun sortLabel(sort: GuestSort): String = stringResource(
    when (sort) {
        GuestSort.Type -> Res.string.gl_sort_type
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
 * a phone it is a round icon that fills with colour while something other than the default is on.
 */
@Composable
internal fun ViewButton(state: GuestListState, extras: GuestListExtras, compact: Boolean, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    var open by remember { mutableStateOf(false) }
    val label = stringResource(Res.string.gl_sort)
    val value = listOfNotNull(sortLabel(state.sort), state.venue?.let { venueLabel(it) }).joinToString(" · ")
    val changed = state.sort != GuestSort.Type || state.venue != null
    Box(modifier) {
        Row(
            Modifier.height(if (compact) 44.dp else 36.dp)
                .then(if (compact) Modifier.width(44.dp) else Modifier)
                .clip(RoundedCornerShape(50))
                .background(if (compact && changed) scheme.primary else scheme.onSurface.copy(alpha = 0.06f))
                .clickable { open = true }
                .semantics(mergeDescendants = true) { contentDescription = "$label: $value"; role = Role.Button }
                .padding(horizontal = if (compact) 0.dp else 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        ) {
            Icon(
                Icons.AutoMirrored.Filled.Sort,
                contentDescription = null,
                tint = if (compact && changed) scheme.onPrimary else scheme.onSurfaceVariant,
                modifier = Modifier.size(if (compact) 20.dp else 18.dp),
            )
            if (!compact) Text(value, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            GuestSort.entries.forEach { sort ->
                ViewChoice(sortLabel(sort), sort == state.sort) { state.sortBy(sort, extras); open = false }
            }
            if (extras.venueOptions.size > 1) {
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                ViewChoice(stringResource(Res.string.gl_all_venues), state.venue == null) { state.venue = null; open = false }
                extras.venueOptions.forEach { venue ->
                    ViewChoice(venueLabel(venue), venue == state.venue) { state.venue = venue; open = false }
                }
            }
        }
    }
}

@Composable
private fun ViewChoice(text: String, chosen: Boolean, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(text, fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Normal) },
        trailingIcon = { if (chosen) Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp)) },
        onClick = onClick,
    )
}

// ---------------------------------------------------------------- table

private val ColInv = 104.dp
private val ColDiscount = 80.dp

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GuestTable(data: GuestListData, actions: GuestListActions, extras: GuestListExtras, state: GuestListState, groups: List<GuestGroup>) {
    val scheme = MaterialTheme.colorScheme
    val motion = motionOn()
    val replay = Triple(state.day, state.filter, state.venue)
    val entrance = rememberEntrance(replay)
    val listState = rememberLazyListState()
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
            HeaderCell(stringResource(Res.string.gl_col_access), Modifier.weight(0.4f))
            HeaderCell(stringResource(Res.string.gl_col_invitations), Modifier.width(ColInv), end = true, up = arrow(GuestSort.Invitations), onClick = next(GuestSort.Invitations))
            HeaderCell(stringResource(Res.string.gl_col_discount), Modifier.width(ColDiscount), end = true)
        }
        if (groups.all { it.rows.isEmpty() } && state.query.isNotBlank()) {
            Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                Text(stringResource(Res.string.gl_empty_search), color = scheme.onSurfaceVariant)
            }
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = listState) {
            groups.forEach { group ->
                item(key = "h-${group.filter}") {
                    GroupHeader(group, Modifier.then(if (motion) Modifier.animateItem() else Modifier))
                }
                var index = 0
                items(group.rows, key = { rowKey(it) }) { guest ->
                    val i = index++
                    GuestRow(
                        guest, data, actions, state,
                        Modifier.then(if (motion) Modifier.animateItem() else Modifier).arrive(i, replay, entrance),
                    )
                }
            }
            item(key = "bottom") { Spacer(Modifier.height(12.dp)) }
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
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 6.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Text(group.title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = scheme.onSurfaceVariant, modifier = Modifier.semantics { heading() })
        Spacer(Modifier.width(8.dp))
        Text(group.meta, style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant.copy(alpha = 0.7f))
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
private fun GuestRow(guest: Guest, data: GuestListData, actions: GuestListActions, state: GuestListState, modifier: Modifier) {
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
                NameAvatar(name, size = 36, checked = checked, selectLabel = stringResource(Res.string.gl_select_one, name), onSelect = if (actions.readOnly) null else ({ state.toggle(key) }))
                GuestNameLines(guest, data, state, Modifier.weight(1f))
            }
            Text(
                accessLabels(guest, data).joinToString(", "),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(0.4f).padding(horizontal = 8.dp),
            )
            NumCell(if (guest.invitations > 0) "+${guest.invitations}" else "", Modifier.width(ColInv))
            NumCell(if (guest.barDiscountPercent > 0) "${guest.barDiscountPercent} %" else "", Modifier.width(ColDiscount))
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
            color = if (enteredToday) scheme.primary else scheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun accessLabels(guest: Guest, data: GuestListData): List<String> = when {
    guest.isTemporaryGuest -> data.accessNames(guest).ifEmpty { listOf(venueLabel(guest.temporaryVenueName.ifBlank { guest.venueName })) }
    else -> listOf(venueLabel(guest.venueName))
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
private fun BulkBarAnimated(actions: GuestListActions, state: GuestListState, groups: List<GuestGroup>) {
    val motion = motionOn()
    val chosen = groups.flatMap { it.rows }.filter { guestKey(it) in state.checked }.distinctBy { guestKey(it) }
    AnimatedVisibility(visible = chosen.isNotEmpty(), enter = barEnter(motion), exit = barExit(motion)) {
        GuestBulkBar(chosen.size, actions, onDiscount = { state.discountFor = chosen }, onRemove = { state.pendingRemove = chosen }, onClear = { state.checked = emptySet() })
    }
}

@Composable
internal fun GuestBulkBar(count: Int, actions: GuestListActions, onDiscount: () -> Unit, onRemove: () -> Unit, onClear: () -> Unit, compact: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(16.dp), color = scheme.inverseSurface, contentColor = scheme.inverseOnSurface, shadowElevation = 8.dp) {
        Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 6.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                // A phone has no room for the sentence next to the buttons.
                if (compact) count.toString() else countText(count, Res.string.gl_selected_one, Res.string.gl_selected_other),
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                modifier = Modifier.popOn(count),
            )
            Spacer(Modifier.weight(1f))
            val onBar = ButtonDefaults.textButtonColors(contentColor = scheme.inverseOnSurface)
            if (!actions.readOnly) {
                TextButton(onClick = onDiscount, colors = onBar) { Text(stringResource(if (compact) Res.string.gl_col_discount else Res.string.gl_bulk_discount), maxLines = 1) }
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
    val motion = motionOn()
    var open by remember { mutableStateOf(false) }
    var burst by remember { mutableStateOf(0) }
    val turn by animateFloatAsState(if (open) 180f else 0f, if (motion) spring(dampingRatio = 0.7f, stiffness = 500f) else snap(), label = "pendingArrow")
    Box(modifier) {
        Surface(shape = RoundedCornerShape(16.dp), color = scheme.surface.copy(alpha = 0.9f), border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.35f))) {
            Column {
                Row(
                    Modifier.fillMaxWidth().clickable { open = !open }.heightIn(min = 44.dp).padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        pending.size.toString(),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onTertiary,
                        modifier = Modifier.popOn(pending.size).background(scheme.tertiary, RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                    Text(stringResource(Res.string.gl_rail_requests), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.graphicsLayer { rotationZ = turn })
                }
                AnimatedVisibility(
                    visible = open,
                    enter = if (motion) expandVertically() + fadeIn() else EnterTransition.None,
                    exit = if (motion) shrinkVertically() + fadeOut() else ExitTransition.None,
                ) {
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
private fun PendingRow(item: PendingItem, actions: GuestListActions, onAccepted: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.3f))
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

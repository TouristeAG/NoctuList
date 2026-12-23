package com.eventmanager.app.ui.screens.guestlist

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.models.Guest
import com.eventmanager.app.data.models.temporaryEntryValidated
import com.eventmanager.app.resources.*
import com.eventmanager.app.ui.components.admin.AdminEmptyState
import com.eventmanager.app.ui.components.admin.AdminPageTitle
import com.eventmanager.app.ui.components.admin.AdminPhoneControlHeight
import com.eventmanager.app.ui.components.admin.AdminPhoneHeader
import com.eventmanager.app.ui.components.admin.AdminRowSpacing
import com.eventmanager.app.ui.components.admin.AdminSectionLabel
import com.eventmanager.app.ui.components.admin.AdminShapes
import com.eventmanager.app.ui.components.admin.GlassCard
import com.eventmanager.app.ui.components.admin.HideAdminFloatingButtons
import com.eventmanager.app.ui.components.admin.PillSearchField
import com.eventmanager.app.ui.components.admin.adminBorderColor
import com.eventmanager.app.ui.components.admin.adminBottomPadding
import com.eventmanager.app.ui.components.admin.adminEntrance
import com.eventmanager.app.ui.components.admin.adminFieldColor
import com.eventmanager.app.ui.components.admin.adminListPadding
import com.eventmanager.app.ui.components.admin.adminScrollRow
import com.eventmanager.app.ui.components.admin.adminMotionOn
import com.eventmanager.app.ui.components.admin.adminSpring
import com.eventmanager.app.ui.components.admin.barEnter
import com.eventmanager.app.ui.components.admin.barExit
import com.eventmanager.app.ui.components.admin.fadeThrough
import com.eventmanager.app.ui.components.admin.popOn
import com.eventmanager.app.ui.components.admin.positiveColor
import com.eventmanager.app.ui.components.admin.rememberAdminEntrance
import com.eventmanager.app.ui.components.admin.rowHighlight
import com.eventmanager.app.ui.screens.shifts.ShiftsLocale
import com.eventmanager.app.ui.screens.shifts.countText
import org.jetbrains.compose.resources.stringResource

/*
 * The Invité·e·s page: the permanent guests in one tab, the temporary lists in the other. Every
 * dialog (add, detail with QR, forms, review) stays the platform screen's, as on the Guest-List.
 */

/** The add button and menu of the open tab. */
private fun GuestListActions.forTab(tab: InvitesTab): GuestListActions =
    if (tab == InvitesTab.Permanent) this
    else GuestListActions(
        openGuest = openGuest,
        updateGuest = updateGuest,
        deleteGuests = deleteGuests,
        addMenu = temporaryAddMenu,
        onAdd = onAddTemporary ?: onAdd,
        readOnly = readOnly || (onAddTemporary == null && temporaryAddMenu.isEmpty()),
        onHistory = onHistory,
        mode = mode,
    )

/** The lists the Temporaires tab shows: the chosen day's, or every day's while searching. */
private fun shownLists(data: GuestListData, state: GuestListState, extras: GuestListExtras): List<TemporaryList> {
    val q = state.query.trim()
    val inVenue = { list: TemporaryList -> list.guests.firstOrNull()?.let { extras.matchesVenue(it, state.venue) } ?: false }
    if (q.isEmpty()) return data.listsOn(state.day).filter(inVenue)
    return data.temporariesByDay.keys.sorted().flatMap { data.listsOn(it) }.filter(inVenue).filter { list ->
        list.name.contains(q, true) || list.guests.any { guest ->
            guest.name.contains(q, true) || guest.email.contains(q, true) || guest.temporaryContactEmail.contains(q, true)
        }
    }
}

// ---------------------------------------------------------------- wide

@Composable
internal fun InvitesWideLayout(
    data: GuestListData,
    actions: GuestListActions,
    extras: GuestListExtras,
    state: GuestListState,
    searchFocusTick: Int = 0,
) {
    val scheme = MaterialTheme.colorScheme
    val motion = adminMotionOn()
    val tabActions = actions.forTab(state.tab)
    val focus = remember { FocusRequester() }
    LaunchedEffect(searchFocusTick) { if (searchFocusTick > 0) runCatching { focus.requestFocus() } }
    CompositionLocalProvider(LocalContentColor provides scheme.onSurface) {
        Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AdminPageTitle(stringResource(Res.string.nav_invites), Modifier.semantics { heading() })
                InvitesTabs(data, extras, state)
                Spacer(Modifier.weight(1f))
                PillSearchField(
                    value = state.query,
                    onValueChange = { state.query = it },
                    placeholder = stringResource(Res.string.gl_search),
                    modifier = Modifier.width(280.dp).focusRequester(focus),
                )
                if (state.tab == InvitesTab.Permanent) ViewButton(state, extras, compact = false)
                if (state.tab == InvitesTab.Temporary) HistoryButton(actions)
                if (!tabActions.readOnly) AddButton(tabActions)
            }
            VenueFilter(state, extras)
            AnimatedContent(targetState = state.tab, transitionSpec = { fadeThrough(motion) }, modifier = Modifier.weight(1f), label = "invitesTab") { tab ->
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    if (tab == InvitesTab.Permanent) {
                        val groups = guestGroups(data, state, extras)
                        GlassCard(Modifier.weight(1f).fillMaxWidth()) {
                            if (data.permanents.isEmpty()) AdminEmptyState(stringResource(Res.string.gi_no_permanent), Modifier.padding(24.dp))
                            else GuestTable(data, actions, extras, state, groups)
                        }
                        BulkBarAnimated(actions, state, groups)
                    } else {
                        TemporaryTabWide(data, actions, extras, state)
                    }
                }
            }
        }
    }
}

@Composable
private fun TemporaryTabWide(data: GuestListData, actions: GuestListActions, extras: GuestListExtras, state: GuestListState) {
    val lists = shownLists(data, state, extras)
    val searching = state.query.isNotBlank()
    val entrance = rememberAdminEntrance(state.day to searching)
    if (!searching) WeekStrip(data, state, compact = false)
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 380.dp),
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(bottom = adminBottomPadding(0.dp)),
    ) {
        if (extras.pending.isNotEmpty()) {
            item(key = "review", span = { GridItemSpan(maxLineSpan) }) { ToReviewCard(extras.pending, actions) }
        }
        item(key = "dayTitle", span = { GridItemSpan(maxLineSpan) }) { DayTitle(data, state, lists, searching) }
        if (lists.isEmpty()) {
            item(key = "none", span = { GridItemSpan(maxLineSpan) }) {
                AdminEmptyState(stringResource(if (searching) Res.string.gl_empty_search else Res.string.gl_rail_no_list), Modifier.adminEntrance(0))
            }
        }
        var index = 0
        items(lists, key = { "${it.day}-${it.key}" }) { list ->
            val i = index++
            TemporaryListCard(list, data, actions, extras, showDay = searching, modifier = Modifier.adminEntrance(i, state.day to searching, entrance))
        }
    }
}

@Composable
private fun DayTitle(data: GuestListData, state: GuestListState, lists: List<TemporaryList>, searching: Boolean) {
    if (searching) return
    val people = lists.sumOf { it.guests.size }
    AdminSectionLabel(
        shortDate(state.day, data.today).replaceFirstChar { it.titlecase(ShiftsLocale.current) },
        Modifier.fillMaxWidth().padding(start = 4.dp, top = 4.dp).semantics { heading() },
        trailing = if (lists.isEmpty()) null else countText(people, Res.string.gl_people_one, Res.string.gl_people_other),
    )
}

// ---------------------------------------------------------------- tabs

/** Permanent·e·s | Temporaires, with the number of people and, on Temporaires, the open requests. */
@Composable
private fun InvitesTabs(data: GuestListData, extras: GuestListExtras, state: GuestListState, modifier: Modifier = Modifier, height: Dp = 44.dp, stretch: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier.height(height)
            .background(scheme.onSurface.copy(alpha = 0.07f), AdminShapes.pill)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        InvitesTabButton(
            label = stringResource(Res.string.gl_filter_permanent),
            selected = state.tab == InvitesTab.Permanent,
            trailing = data.permanents.size.toString(),
            onClick = { state.tab = InvitesTab.Permanent; state.checked = emptySet() },
            modifier = Modifier.weight(1f, fill = stretch),
        )
        InvitesTabButton(
            label = stringResource(Res.string.gl_filter_temporary),
            selected = state.tab == InvitesTab.Temporary,
            badge = extras.pending.size.takeIf { it > 0 },
            onClick = { state.tab = InvitesTab.Temporary; state.checked = emptySet() },
            modifier = Modifier.weight(1f, fill = stretch),
        )
    }
}

@Composable
private fun InvitesTabButton(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, trailing: String? = null, badge: Int? = null) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = AdminShapes.pill,
        color = if (selected) scheme.surface else androidx.compose.ui.graphics.Color.Transparent,
        contentColor = if (selected) scheme.onSurface else scheme.onSurfaceVariant,
        border = if (selected) androidx.compose.foundation.BorderStroke(1.dp, adminBorderColor()) else null,
        shadowElevation = if (selected) 3.dp else 0.dp,
        modifier = modifier.fillMaxHeight().semantics { role = Role.Tab; this.selected = selected },
    ) {
        Row(Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
            Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1)
            if (trailing != null) Text(trailing, style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant, maxLines = 1)
            if (badge != null) Text(
                badge.toString(),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = scheme.onTertiary,
                modifier = Modifier.popOn(badge).background(scheme.tertiary, AdminShapes.pill).padding(horizontal = 7.dp, vertical = 1.dp),
            )
        }
    }
}

// ---------------------------------------------------------------- requests and lists

/** The requests of every day, open: forms, portal additions and removals. */
@Composable
private fun ToReviewCard(pending: List<PendingItem>, actions: GuestListActions, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val motion = adminMotionOn()
    GlassCard(modifier.fillMaxWidth(), shape = AdminShapes.row) {
        Column(if (motion) Modifier.animateContentSize(adminSpring()) else Modifier) {
            Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(Res.string.gi_to_review), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() })
                Text(
                    pending.size.toString(),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onTertiary,
                    modifier = Modifier.popOn(pending.size).background(scheme.tertiary, AdminShapes.pill).padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
            pending.forEach { PendingRow(it, actions, onAccepted = {}) }
        }
    }
}

/**
 * One artist's or one portal holder's list for one day: who to reach, the venue, then each person
 * with their zones, companions, rabais and credits.
 */
@Composable
private fun TemporaryListCard(list: TemporaryList, data: GuestListData, actions: GuestListActions, extras: GuestListExtras, showDay: Boolean, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val first = list.guests.firstOrNull()
    val contact = listOfNotNull(
        first?.temporaryContactEmail?.takeIf { it.isNotBlank() },
        first?.temporaryContactPhone?.takeIf { it.isNotBlank() },
    ).joinToString(" · ")
    val venues = first?.let { venuesLabel(it, extras) }.orEmpty()
    // One rabais for the whole list reads once on top; different ones go on each person.
    val discounts = list.guests.map { it.barDiscountPercent }.distinct()
    val listDiscount = discounts.singleOrNull()?.takeIf { it > 0 }
    val isToday = list.day == data.today
    GlassCard(modifier.fillMaxWidth(), shape = AdminShapes.row) {
        Column(Modifier.padding(start = 16.dp, end = 12.dp, top = 14.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(list.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val sub = listOfNotNull(
                        if (showDay) shortDate(list.day, data.today) else null,
                        contact.takeIf { it.isNotBlank() }?.let { stringResource(Res.string.gi_contact, it) },
                    ).joinToString(" · ")
                    if (sub.isNotBlank()) Text(sub, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Text(
                    if (isToday) stringResource(Res.string.gl_rail_entered_value, list.entered, list.guests.size) else list.guests.size.toString(),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isToday && list.entered == list.guests.size) positiveColor() else scheme.onSurfaceVariant,
                    modifier = Modifier.popOn(list.entered),
                )
            }
            Row(Modifier.adminScrollRow(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (venues.isNotBlank()) SmallChip(venues, scheme.secondaryContainer, scheme.onSecondaryContainer)
                if (listDiscount != null) SmallChip(stringResource(Res.string.gl_col_discount) + " $listDiscount %", scheme.surfaceContainerHigh, scheme.onSurface)
            }
            Column {
                list.guests.forEach { guest -> TemporaryPersonRow(guest, data, actions, extras, isToday, showDiscount = listDiscount == null && discounts.size > 1) }
            }
        }
    }
}

@Composable
private fun TemporaryPersonRow(guest: Guest, data: GuestListData, actions: GuestListActions, extras: GuestListExtras, isToday: Boolean, showDiscount: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val duplicate = data.isDuplicate(guest, data.dayOf(guest.temporaryEventDate ?: 0L))
    val details = listOfNotNull(
        data.accessNames(guest).takeIf { it.isNotEmpty() }?.joinToString(", "),
        "+${guest.invitations}".takeIf { guest.invitations > 0 },
        (stringResource(Res.string.gl_col_discount) + " ${guest.barDiscountPercent} %").takeIf { showDiscount && guest.barDiscountPercent > 0 },
    ).joinToString(" · ")
    HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.3f))
    Row(
        Modifier.fillMaxWidth().rowHighlight(false) { actions.openGuest(guest) }.padding(start = 4.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(guest.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (details.isNotBlank()) Text(details, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (duplicate) Text(stringResource(Res.string.gl_duplicate), style = MaterialTheme.typography.labelSmall, color = scheme.error, fontWeight = FontWeight.SemiBold)
        }
        extras.balanceOf?.let { balance -> CreditsText(balance(guest), extras.currencyCode) }
        // Entries exist only for today's temporaries.
        if (isToday) Text(
            if (guest.temporaryEntryValidated) timeOf(guest.temporaryEntryValidatedAt, data) else stringResource(Res.string.gl_not_entered),
            style = MaterialTheme.typography.labelMedium,
            color = if (guest.temporaryEntryValidated) positiveColor() else scheme.onSurfaceVariant,
            fontWeight = if (guest.temporaryEntryValidated) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
        )
        // The QR code is sent from the guest's detail.
        IconButton(onClick = { actions.openGuest(guest) }, modifier = Modifier.size(36.dp)) {
            Icon(Icons.Default.QrCode2, contentDescription = guest.name, tint = scheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
        }
    }
}

// ---------------------------------------------------------------- phone

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun InvitesPhoneLayout(
    data: GuestListData,
    actions: GuestListActions,
    extras: GuestListExtras,
    state: GuestListState,
    searchFocusTick: Int = 0,
) {
    val scheme = MaterialTheme.colorScheme
    val motion = adminMotionOn()
    val tabActions = actions.forTab(state.tab)
    val permanentTab = state.tab == InvitesTab.Permanent
    val groups = if (permanentTab) guestGroups(data, state, extras) else emptyList()
    val lists = if (permanentTab) emptyList() else shownLists(data, state, extras)
    val replay = Triple(state.day, state.tab, state.query.isBlank())
    val entrance = rememberAdminEntrance(replay)
    val focus = remember { FocusRequester() }
    LaunchedEffect(searchFocusTick) { if (searchFocusTick > 0) runCatching { focus.requestFocus() } }
    val chosen = groups.flatMap { it.rows }.filter { guestKey(it) in state.checked }.distinctBy { guestKey(it) }

    CompositionLocalProvider(LocalContentColor provides scheme.onSurface) {
        Column(Modifier.fillMaxSize()) {
            AdminPhoneHeader(
                title = stringResource(Res.string.nav_invites),
                actions = {
                    if (!permanentTab) HistoryButton(actions, compact = true)
                    if (!tabActions.readOnly) AddButton(tabActions, compact = true)
                },
                below = {
                    InvitesTabs(data, extras, state, Modifier.fillMaxWidth(), height = AdminPhoneControlHeight, stretch = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        PillSearchField(state.query, { state.query = it }, stringResource(Res.string.gl_search_short), Modifier.weight(1f).focusRequester(focus), height = AdminPhoneControlHeight)
                        if (permanentTab) ViewButton(state, extras, compact = true)
                    }
                    VenueFilter(state, extras)
                    if (!permanentTab && state.query.isBlank()) WeekStrip(data, state, compact = true)
                },
            )
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                contentPadding = adminListPadding(horizontal = 14.dp, top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(AdminRowSpacing),
            ) {
                if (permanentTab) {
                    val rows = groups.flatMap { it.rows }
                    if (rows.isEmpty()) item(key = "none") {
                        AdminEmptyState(stringResource(if (state.query.isBlank()) Res.string.gi_no_permanent else Res.string.gl_empty_search), Modifier.adminEntrance(0))
                    }
                    var index = 0
                    items(rows, key = { rowKey(it) }) { guest ->
                        val i = index++
                        PhoneGuestCard(guest, data, actions, state, Modifier.then(if (motion) Modifier.animateItem() else Modifier).adminEntrance(i, replay, entrance), extras)
                    }
                } else {
                    if (extras.pending.isNotEmpty()) item(key = "review") { ToReviewCard(extras.pending, actions) }
                    if (state.query.isBlank()) item(key = "dayTitle") { DayTitle(data, state, lists, searching = false) }
                    if (lists.isEmpty()) item(key = "none") {
                        AdminEmptyState(stringResource(if (state.query.isBlank()) Res.string.gl_rail_no_list else Res.string.gl_empty_search), Modifier.adminEntrance(0))
                    }
                    var index = 0
                    items(lists, key = { "${it.day}-${it.key}" }) { list ->
                        val i = index++
                        TemporaryListCard(list, data, actions, extras, showDay = state.query.isNotBlank(), modifier = Modifier.then(if (motion) Modifier.animateItem() else Modifier).adminEntrance(i, replay, entrance))
                    }
                }
            }
            AnimatedVisibility(visible = chosen.isNotEmpty(), enter = barEnter(motion), exit = barExit(motion)) {
                HideAdminFloatingButtons()
                GuestBulkBar(chosen.size, actions, onDiscount = { state.discountFor = chosen }, onRemove = { state.pendingRemove = chosen }, onClear = { state.checked = emptySet() }, compact = true)
            }
        }
    }
}

package com.eventmanager.app.ui.screens.guestlist

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.models.Guest
import com.eventmanager.app.resources.*
import com.eventmanager.app.ui.components.admin.AdminEmptyState
import com.eventmanager.app.ui.components.admin.AdminPhoneControlHeight
import com.eventmanager.app.ui.components.admin.AdminPhoneHeader
import com.eventmanager.app.ui.components.admin.AdminRowCard
import com.eventmanager.app.ui.components.admin.AdminRowSpacing
import com.eventmanager.app.ui.components.admin.AdminSectionLabel
import com.eventmanager.app.ui.components.admin.HideAdminFloatingButtons
import com.eventmanager.app.ui.components.admin.PillSearchField
import com.eventmanager.app.ui.components.admin.adminEntrance
import com.eventmanager.app.ui.components.admin.adminListPadding
import com.eventmanager.app.ui.components.admin.adminMotionOn
import com.eventmanager.app.ui.components.admin.barEnter
import com.eventmanager.app.ui.components.admin.barExit
import com.eventmanager.app.ui.components.admin.rememberAdminEntrance
import org.jetbrains.compose.resources.stringResource

/**
 * The phone page: a pinned header (title, search, week, filters), then one scrolling list of
 * row cards. A long press selects; the selection bar docks at the bottom.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun GuestListPhoneLayout(
    data: GuestListData,
    actions: GuestListActions,
    extras: GuestListExtras,
    state: GuestListState,
    searchFocusTick: Int = 0,
) {
    val scheme = MaterialTheme.colorScheme
    val groups = guestGroups(data, state, extras)
    val motion = adminMotionOn()
    val replay = Triple(state.day, state.filter, state.venue)
    val entrance = rememberAdminEntrance(replay)
    val focus = remember { FocusRequester() }
    LaunchedEffect(searchFocusTick) { if (searchFocusTick > 0) runCatching { focus.requestFocus() } }
    val chosen = groups.flatMap { it.rows }.filter { guestKey(it) in state.checked }.distinctBy { guestKey(it) }

    CompositionLocalProvider(LocalContentColor provides scheme.onSurface) {
        Column(Modifier.fillMaxSize()) {
            AdminPhoneHeader(
                title = stringResource(Res.string.gl_title),
                actions = { PdfButton(actions, compact = true) },
                below = {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        PillSearchField(
                            state.query,
                            { state.query = it },
                            stringResource(Res.string.gl_search_short),
                            Modifier.weight(1f).focusRequester(focus),
                            height = AdminPhoneControlHeight,
                        )
                        ViewButton(state, extras, compact = true)
                    }
                    VenueFilter(state, extras)
                    WeekStrip(data, state, compact = true)
                    GuestFilters(data, state, extras, withCounts = false)
                },
            )
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                contentPadding = adminListPadding(horizontal = 14.dp, top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(AdminRowSpacing),
            ) {
                if (state.query.isBlank()) {
                    item(key = "summary") { DaySummaryBand(data, state, extras, compact = true, modifier = Modifier.adminEntrance(0, state.day)) }
                    item(key = "shortcuts") { ResultShortcuts(data, state, extras, actions) }
                }
                if (state.query.isNotBlank() && groups.all { it.rows.isEmpty() }) {
                    item(key = "nobody") { AdminEmptyState(stringResource(Res.string.gl_empty_search), Modifier.adminEntrance(0)) }
                }
                groups.forEach { group ->
                    item(key = "h-${group.filter}") {
                        AdminSectionLabel(
                            group.title,
                            Modifier.fillMaxWidth().then(if (motion) Modifier.animateItem() else Modifier)
                                .padding(start = 6.dp, end = 6.dp, top = 10.dp).semantics { heading() },
                            trailing = group.meta.takeIf { group.rows.isNotEmpty() },
                        )
                    }
                    if (group.rows.isEmpty()) {
                        if (state.query.isBlank()) item(key = "e-${group.filter}") {
                            AdminEmptyState(stringResource(Res.string.gl_none_this_day), Modifier.then(if (motion) Modifier.animateItem() else Modifier).adminEntrance(0))
                        }
                        return@forEach
                    }
                    var index = 0
                    items(group.rows, key = { rowKey(it) }) { guest ->
                        val i = index++
                        PhoneGuestCard(guest, data, actions, state, Modifier.then(if (motion) Modifier.animateItem() else Modifier).adminEntrance(i, replay, entrance))
                    }
                }
            }
            AnimatedVisibility(visible = chosen.isNotEmpty(), enter = barEnter(motion), exit = barExit(motion)) {
                // Docked where the scanner and sync buttons float: they step aside while it shows.
                HideAdminFloatingButtons()
                GuestBulkBar(chosen.size, actions, onDiscount = { state.discountFor = chosen }, onRemove = { state.pendingRemove = chosen }, onClear = { state.checked = emptySet() }, compact = true)
            }
        }
    }
}

@Composable
internal fun PhoneGuestCard(guest: Guest, data: GuestListData, actions: GuestListActions, state: GuestListState, modifier: Modifier, extras: GuestListExtras? = null) {
    val scheme = MaterialTheme.colorScheme
    val key = guestKey(guest)
    val checked = key in state.checked
    val name = data.displayName(guest)
    val selecting = state.checked.isNotEmpty()
    AdminRowCard(
        modifier = modifier,
        selected = checked,
        onClick = { if (selecting && actions.canSelect) state.toggle(key) else actions.openGuest(guest) },
        onLongClick = if (actions.canSelect) ({ state.toggle(key) }) else null,
    ) {
        GuestAvatar(name, data.volunteerOf(guest), size = 40.dp, checked = checked)
        GuestNameLines(guest, data, state, Modifier.weight(1f))
        // The result page shows who enters with whom; rabais and credits belong to Guests.
        val detailed = actions.mode == GuestListMode.Invites
        val balance = if (detailed) extras?.balanceOf?.invoke(guest) else null
        val discount = detailed && guest.barDiscountPercent > 0
        if (guest.invitations > 0 || discount || balance != null) {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (balance != null) CreditsText(balance, extras!!.currencyCode)
                if (guest.invitations > 0) Text("+${guest.invitations}", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                if (discount) Text(stringResource(Res.string.gl_col_discount) + " ${guest.barDiscountPercent} %", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            }
        }
    }
}

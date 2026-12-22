package com.eventmanager.app.ui.screens.guestlist

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.models.Guest
import com.eventmanager.app.resources.*
import com.eventmanager.app.ui.screens.shifts.PillSearchField
import com.eventmanager.app.ui.screens.shifts.barEnter
import com.eventmanager.app.ui.screens.shifts.barExit
import com.eventmanager.app.ui.screens.shifts.shiftsTween
import org.jetbrains.compose.resources.stringResource

/** The phone page: one scrolling column, rows as cards, a long press selects. */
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
    val motion = motionOn()
    val replay = Triple(state.day, state.filter, state.venue)
    val entrance = rememberEntrance(replay)
    val focus = remember { FocusRequester() }
    LaunchedEffect(searchFocusTick) { if (searchFocusTick > 0) runCatching { focus.requestFocus() } }
    val chosen = groups.flatMap { it.rows }.filter { guestKey(it) in state.checked }.distinctBy { guestKey(it) }

    CompositionLocalProvider(LocalContentColor provides scheme.onSurface) {
        Box(Modifier.fillMaxSize()) {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = if (chosen.isEmpty()) 88.dp else 148.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item(key = "top") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(Res.string.gl_title), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).semantics { heading() })
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                HistoryButton(actions, compact = true)
                                if (!actions.readOnly) AddButton(actions, compact = true)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            PillSearchField(state.query, { state.query = it }, stringResource(Res.string.gl_search_short), Modifier.weight(1f).height(44.dp).focusRequester(focus))
                            ViewButton(state, extras, compact = true)
                        }
                        WeekStrip(data, state, compact = true)
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterPill(stringResource(Res.string.gl_filter_all), null, state.filter == GuestFilter.All) { state.filter = GuestFilter.All }
                            FilterPill(stringResource(Res.string.gl_filter_volunteers), null, state.filter == GuestFilter.Volunteers) { state.filter = GuestFilter.Volunteers }
                            FilterPill(stringResource(Res.string.gl_filter_permanent), null, state.filter == GuestFilter.Permanent) { state.filter = GuestFilter.Permanent }
                            FilterPill(stringResource(Res.string.gl_filter_temporary), null, state.filter == GuestFilter.Temporary) { state.filter = GuestFilter.Temporary }
                        }
                        if (extras.pending.isNotEmpty()) PendingCard(extras.pending, actions, Modifier.fillMaxWidth())
                    }
                }
                if (state.query.isNotBlank() && groups.all { it.rows.isEmpty() }) {
                    item(key = "nobody") {
                        Text(stringResource(Res.string.gl_empty_search), color = scheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth().padding(24.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    }
                }
                groups.forEach { group ->
                    item(key = "h-${group.filter}") {
                        Row(
                            Modifier.fillMaxWidth().then(if (motion) Modifier.animateItem() else Modifier).padding(start = 6.dp, end = 6.dp, top = 14.dp, bottom = 2.dp),
                            verticalAlignment = Alignment.Bottom,
                        ) {
                            Text(group.title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = scheme.onSurfaceVariant, modifier = Modifier.semantics { heading() })
                            Spacer(Modifier.width(8.dp))
                            Text(group.meta, style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (group.rows.isEmpty()) return@forEach
                    var index = 0
                    items(group.rows, key = { rowKey(it) }) { guest ->
                        val i = index++
                        PhoneGuestCard(guest, data, actions, state, Modifier.then(if (motion) Modifier.animateItem() else Modifier).arrive(i, replay, entrance))
                    }
                }
            }
            AnimatedVisibility(
                visible = chosen.isNotEmpty(),
                enter = barEnter(motion),
                exit = barExit(motion),
                // Above the scanner and sync buttons that float at the bottom of the admin pages.
                modifier = Modifier.align(Alignment.BottomCenter).padding(start = 12.dp, end = 12.dp, bottom = 76.dp),
            ) {
                GuestBulkBar(chosen.size, actions, onDiscount = { state.discountFor = chosen }, onRemove = { state.pendingRemove = chosen }, onClear = { state.checked = emptySet() }, compact = true)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PhoneGuestCard(guest: Guest, data: GuestListData, actions: GuestListActions, state: GuestListState, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val key = guestKey(guest)
    val checked = key in state.checked
    val name = data.displayName(guest)
    val selecting = state.checked.isNotEmpty()
    val bg by androidx.compose.animation.animateColorAsState(if (checked) scheme.secondaryContainer else scheme.surface.copy(alpha = 0.92f), shiftsTween(180), label = "cardBg")
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = bg,
        modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).combinedClickable(
            onClick = { if (selecting && !actions.readOnly) state.toggle(key) else actions.openGuest(guest) },
            onLongClick = { if (!actions.readOnly) state.toggle(key) },
        ),
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            NameAvatar(name, size = 40, checked = checked)
            GuestNameLines(guest, data, state, Modifier.weight(1f))
            if (guest.invitations > 0 || guest.barDiscountPercent > 0) {
                Column(horizontalAlignment = Alignment.End) {
                    if (guest.invitations > 0) Text("+${guest.invitations}", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                    if (guest.barDiscountPercent > 0) Text("${guest.barDiscountPercent} %", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant.copy(alpha = 0.8f))
                }
            }
        }
    }
}

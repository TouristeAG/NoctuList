package com.eventmanager.app.ui.screens.guestlist

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.eventmanager.app.resources.*
import com.eventmanager.app.ui.components.admin.AdminFilterPill
import com.eventmanager.app.ui.components.admin.AdminShapes
import com.eventmanager.app.ui.components.admin.adminScrollRow
import com.eventmanager.app.ui.components.admin.popOn
import com.eventmanager.app.ui.components.admin.adminMotionOn
import com.eventmanager.app.ui.components.admin.pillEnter
import com.eventmanager.app.ui.components.admin.pillExit
import org.jetbrains.compose.resources.stringResource

/**
 * What needs a look, as two shortcuts: the requests (answered on the Invité·e·s page) and the
 * names that appear on two lists of the day. Nothing shows when all is in order.
 */
@Composable
internal fun ResultShortcuts(data: GuestListData, state: GuestListState, extras: GuestListExtras, actions: GuestListActions, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val duplicates = data.temporariesOn(state.day).count { extras.matchesVenue(it, state.venue) && data.isDuplicate(it, state.day) }
    val requests = extras.pending.size
    val onOpenInvites = actions.onOpenRequests ?: actions.onOpenInvites
    val motion = adminMotionOn()
    if ((requests == 0 || onOpenInvites == null) && duplicates == 0 && !state.onlyDuplicates) return
    Row(modifier.adminScrollRow(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        AnimatedVisibility(visible = requests > 0 && onOpenInvites != null, enter = pillEnter(motion), exit = pillExit(motion)) {
            AdminFilterPill(
                label = stringResource(Res.string.gl_rail_requests),
                selected = false,
                onClick = { onOpenInvites?.invoke() },
                leading = {
                    Text(
                        requests.toString(),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onTertiary,
                        modifier = Modifier.popOn(requests).background(scheme.tertiary, AdminShapes.pill).padding(horizontal = 7.dp, vertical = 1.dp),
                    )
                },
            )
        }
        AnimatedVisibility(visible = duplicates > 0 || state.onlyDuplicates, enter = pillEnter(motion), exit = pillExit(motion)) {
            AdminFilterPill(
                label = stringResource(Res.string.gl_duplicate),
                selected = state.onlyDuplicates,
                onClick = {
                    state.onlyDuplicates = !state.onlyDuplicates
                    if (state.onlyDuplicates) state.filter = GuestFilter.Temporary
                },
                count = duplicates,
            )
        }
    }
}

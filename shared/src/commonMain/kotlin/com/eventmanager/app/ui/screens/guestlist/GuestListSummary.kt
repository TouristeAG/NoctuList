package com.eventmanager.app.ui.screens.guestlist

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.models.temporaryEntryValidated
import com.eventmanager.app.resources.*
import com.eventmanager.app.ui.components.admin.AdminFilterPill
import com.eventmanager.app.ui.components.admin.AdminShapes
import com.eventmanager.app.ui.components.admin.GlassCard
import com.eventmanager.app.ui.components.admin.adminBorderColor
import com.eventmanager.app.ui.components.admin.adminScrollRow
import com.eventmanager.app.ui.components.admin.animatedProgress
import com.eventmanager.app.ui.components.admin.popOn
import com.eventmanager.app.ui.components.admin.positiveColor
import com.eventmanager.app.ui.components.admin.adminMotionOn
import com.eventmanager.app.ui.components.admin.pillEnter
import com.eventmanager.app.ui.components.admin.pillExit
import com.eventmanager.app.ui.screens.benefits.Figure
import com.eventmanager.app.ui.screens.benefits.ShareBar
import org.jetbrains.compose.resources.stringResource

/**
 * The Guest-List in numbers for the chosen day: everyone who may enter, then each kind of guest
 * and the companions. Arrivals only for today's temporaries, the only guests with an entry.
 */
@Composable
internal fun DaySummaryBand(data: GuestListData, state: GuestListState, extras: GuestListExtras, compact: Boolean, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val temps = data.temporariesOn(state.day).filter { extras.matchesVenue(it, state.venue) }
    val perms = data.permanents.count { extras.matchesVenue(it, state.venue) }
    val vols = data.volunteerGuests.count { extras.matchesVenue(it, state.venue) }
    val total = temps.size + perms + vols
    val invitations = (data.permanents + data.volunteerGuests).filter { extras.matchesVenue(it, state.venue) }.sumOf { it.invitations }
    val entered = temps.count { it.temporaryEntryValidated }
    val showEntries = state.day == data.today && temps.isNotEmpty()

    @Composable
    fun Entries(entriesModifier: Modifier) {
        val allIn = entered == temps.size
        Column(entriesModifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(if (allIn) Res.string.gl_all_in else Res.string.gl_rail_entered),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (allIn) positiveColor() else scheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(Res.string.gl_rail_entered_value, entered, temps.size),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.popOn(entered),
                )
            }
            // The same slim bar as the Avantages overview, filling when the page opens.
            ShareBar(entered, temps.size, Modifier.fillMaxWidth())
        }
    }

    // The figures of the Avantages overview: they count up when the page opens, the companions as "+n".
    GlassCard(modifier.fillMaxWidth()) {
        if (compact) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Figure(total.toDouble(), stringResource(Res.string.gl_rail_can_enter), plus = invitations, big = false)
                Row {
                    Figure(vols.toDouble(), stringResource(Res.string.gl_filter_volunteers), Modifier.weight(1f), big = false)
                    Figure(perms.toDouble(), stringResource(Res.string.gl_filter_permanent), Modifier.weight(1f), big = false)
                    Figure(temps.size.toDouble(), stringResource(Res.string.gl_filter_temporary), Modifier.weight(1f), big = false)
                }
                if (showEntries) Entries(Modifier.fillMaxWidth())
            }
        } else {
            Row(
                Modifier.padding(22.dp).height(IntrinsicSize.Min),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(28.dp),
            ) {
                Figure(total.toDouble(), stringResource(Res.string.gl_rail_can_enter), plus = invitations)
                Box(Modifier.width(1.dp).fillMaxHeight().background(adminBorderColor()))
                Figure(vols.toDouble(), stringResource(Res.string.gl_filter_volunteers), big = false)
                Figure(perms.toDouble(), stringResource(Res.string.gl_filter_permanent), big = false)
                Figure(temps.size.toDouble(), stringResource(Res.string.gl_filter_temporary), big = false)
                Spacer(Modifier.weight(1f))
                if (showEntries) Entries(Modifier.widthIn(min = 200.dp, max = 280.dp))
            }
        }
    }
}

/**
 * What needs a look, as two shortcuts: the requests (answered on the Invité·e·s page) and the
 * names that appear on two lists of the day. Nothing shows when all is in order.
 */
@Composable
internal fun ResultShortcuts(data: GuestListData, state: GuestListState, extras: GuestListExtras, actions: GuestListActions, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val duplicates = data.temporariesOn(state.day).count { extras.matchesVenue(it, state.venue) && data.isDuplicate(it, state.day) }
    val requests = extras.pending.size
    val onOpenInvites = actions.onOpenInvites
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

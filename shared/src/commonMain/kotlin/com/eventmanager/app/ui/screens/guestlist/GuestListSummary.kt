package com.eventmanager.app.ui.screens.guestlist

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
    fun Figure(value: String, label: String, muted: Boolean = false, popKey: Int = 0, figureModifier: Modifier = Modifier) {
        Column(figureModifier) {
            Text(
                value,
                style = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = if (muted) scheme.onSurfaceVariant else scheme.onSurface,
                maxLines = 1,
                modifier = Modifier.popOn(popKey),
            )
            Text(label, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1)
        }
    }

    @Composable
    fun Entries(entriesModifier: Modifier) {
        val allIn = entered == temps.size
        Column(entriesModifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(if (allIn) Res.string.gl_all_in else Res.string.gl_rail_entered),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (allIn) positiveColor() else scheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(Res.string.gl_rail_entered_value, entered, temps.size),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.popOn(entered),
                )
            }
            val progress = animatedProgress(entered.toFloat() / temps.size)
            LinearProgressIndicator(
                progress = { progress },
                color = positiveColor(),
                modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(50)),
                trackColor = scheme.onSurface.copy(alpha = 0.08f),
                drawStopIndicator = {},
            )
        }
    }

    GlassCard(modifier.fillMaxWidth(), shape = AdminShapes.row) {
        if (compact) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(total.toString(), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, modifier = Modifier.popOn(total))
                    Text(stringResource(Res.string.gl_rail_can_enter), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 4.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Figure(vols.toString(), stringResource(Res.string.gl_filter_volunteers), popKey = vols, figureModifier = Modifier.weight(1f))
                    Figure(perms.toString(), stringResource(Res.string.gl_filter_permanent), popKey = perms, figureModifier = Modifier.weight(1f))
                    Figure(temps.size.toString(), stringResource(Res.string.gl_filter_temporary), popKey = temps.size, figureModifier = Modifier.weight(1f))
                    Figure("+$invitations", stringResource(Res.string.gl_col_invitations), muted = true, popKey = invitations, figureModifier = Modifier.weight(1f))
                }
                if (showEntries) Entries(Modifier.fillMaxWidth())
            }
        } else {
            Row(
                Modifier.padding(horizontal = 22.dp, vertical = 16.dp).height(IntrinsicSize.Min),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                Column {
                    Text(total.toString(), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, modifier = Modifier.popOn(total))
                    Text(stringResource(Res.string.gl_rail_can_enter), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                }
                Box(Modifier.width(1.dp).fillMaxHeight().background(adminBorderColor()))
                Figure(vols.toString(), stringResource(Res.string.gl_filter_volunteers), popKey = vols)
                Figure(perms.toString(), stringResource(Res.string.gl_filter_permanent), popKey = perms)
                Figure(temps.size.toString(), stringResource(Res.string.gl_filter_temporary), popKey = temps.size)
                Figure("+$invitations", stringResource(Res.string.gl_col_invitations), muted = true, popKey = invitations)
                Spacer(Modifier.weight(1f))
                if (showEntries) Entries(Modifier.widthIn(min = 180.dp, max = 260.dp))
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
    if ((requests == 0 || onOpenInvites == null) && duplicates == 0 && !state.onlyDuplicates) return
    Row(modifier.adminScrollRow(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (requests > 0 && onOpenInvites != null) {
            AdminFilterPill(
                label = stringResource(Res.string.gl_rail_requests),
                selected = false,
                onClick = onOpenInvites,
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
        if (duplicates > 0 || state.onlyDuplicates) {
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

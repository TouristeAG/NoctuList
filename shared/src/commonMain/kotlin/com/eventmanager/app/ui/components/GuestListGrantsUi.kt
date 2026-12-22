package com.eventmanager.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ListAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.eventmanager.app.portal.GuestListDays
import com.eventmanager.app.portal.GuestListGrant
import com.eventmanager.app.portal.GuestListGrants
import com.eventmanager.app.portal.PortalHolder
import com.eventmanager.app.portal.SHIFT_GRANT_PREFIX
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.cancel
import com.eventmanager.app.resources.close
import com.eventmanager.app.resources.guest_list_access_add
import com.eventmanager.app.resources.guest_list_access_all_venues
import com.eventmanager.app.resources.guest_list_access_current
import com.eventmanager.app.resources.guest_list_access_from
import com.eventmanager.app.resources.guest_list_access_given_by
import com.eventmanager.app.resources.guest_list_access_history
import com.eventmanager.app.resources.guest_list_access_kind_date
import com.eventmanager.app.resources.guest_list_access_kind_period
import com.eventmanager.app.resources.guest_list_access_kind_unlimited
import com.eventmanager.app.resources.guest_list_access_none
import com.eventmanager.app.resources.guest_list_access_period
import com.eventmanager.app.resources.guest_list_access_revoke
import com.eventmanager.app.resources.guest_list_access_revoked_on
import com.eventmanager.app.resources.guest_list_access_title
import com.eventmanager.app.resources.guest_list_access_unlimited
import com.eventmanager.app.resources.guest_list_access_until
import com.eventmanager.app.resources.guest_list_access_via_shift
import com.eventmanager.app.resources.portal_invites_venue
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import com.eventmanager.app.ui.components.admin.AdminDialog
import com.eventmanager.app.ui.components.admin.AdminButtonKind
import com.eventmanager.app.ui.components.admin.AdminFieldShape
import com.eventmanager.app.ui.components.admin.adminTextFieldColors
import com.eventmanager.app.ui.components.admin.AdminChoiceTile
import com.eventmanager.app.ui.components.admin.AdminTone
import com.eventmanager.app.ui.components.admin.adminEntrance
import androidx.compose.material.icons.outlined.Delete

private fun day(millis: Long): String =
    DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)
        .format(Instant.ofEpochMilli(millis).atZone(com.eventmanager.app.ui.utils.GuestListDefaultZoneId).toLocalDate())

private fun dateTime(millis: Long): String =
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT)
        .format(Instant.ofEpochMilli(millis).atZone(com.eventmanager.app.ui.utils.GuestListDefaultZoneId))

/**
 * "Manage guest list access" (spec guest list periods §6.1): current grants (manual, then those
 * of shifts) each with Remove, the history apart, and a new grant for a date, a period or without end.
 */
@Composable
fun GuestListGrantsDialog(viewModel: EventManagerViewModel, holder: PortalHolder, onDismiss: () -> Unit) {
    val volunteers by viewModel.volunteers.collectAsState()
    val guests by viewModel.guests.collectAsState()
    val jobs by viewModel.jobs.collectAsState()
    val configs by viewModel.jobTypeConfigs.collectAsState()
    val raw = remember(volunteers, guests, holder) { viewModel.guestListGrantsOf(holder) }
    val now = System.currentTimeMillis()
    val offset = remember { viewModel.dateChangeOffsetHours() }
    val current = remember(raw) {
        GuestListGrants.active(raw, now, offset).filterNot { it.id.startsWith(SHIFT_GRANT_PREFIX) }
    }
    val shiftCurrent = remember(volunteers, jobs, configs, holder) { viewModel.shiftGuestListGrantsOf(holder) }
    val history = remember(raw) {
        GuestListGrants.history(raw, now, offset).filterNot { it.id.startsWith(SHIFT_GRANT_PREFIX) }
    }
    val shiftHistory = remember(volunteers, jobs, configs, holder) { viewModel.revokedShiftGuestListGrantsOf(holder) }
    var adding by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    AdminDialog(
        onDismissRequest = onDismiss,
        title = stringResource(Res.string.guest_list_access_title),
        icon = Icons.Default.ListAlt,
        scrollable = false,
        actions = {
            Action(text = stringResource(Res.string.close), onClick = { close { onDismiss() } }, kind = AdminButtonKind.Primary)
        },
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(Res.string.guest_list_access_current), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            if (current.isEmpty() && shiftCurrent.isEmpty()) {
                Text(stringResource(Res.string.guest_list_access_none), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            current.forEach { grant ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GrantText(grant, Modifier.weight(1f))
                    TextButton(onClick = { scope.launch { viewModel.revokeGuestListAccess(holder, grant.id) } }) {
                        Text(stringResource(Res.string.guest_list_access_revoke), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
            shiftCurrent.forEach { (grant, typeName) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GrantText(grant, Modifier.weight(1f), shiftTypeName = typeName)
                    TextButton(
                        onClick = {
                            scope.launch { viewModel.revokeShiftGuestListAccess(holder, grant.jobNanoId, grant.eventDateMillis) }
                        },
                    ) {
                        Text(stringResource(Res.string.guest_list_access_revoke), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
            Button(onClick = { adding = true }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(Res.string.guest_list_access_add)) }
            if (history.isNotEmpty() || shiftHistory.isNotEmpty()) {
                HorizontalDivider()
                Text(stringResource(Res.string.guest_list_access_history), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                history.forEach { grant -> GrantText(grant, Modifier.fillMaxWidth(), past = true) }
                shiftHistory.forEach { (grant, typeName) ->
                    GrantText(grant, Modifier.fillMaxWidth(), past = true, shiftTypeName = typeName)
                }
            }
        }
    }

    if (adding) {
        AddGrantDialog(
            viewModel = viewModel,
            onDismiss = { adding = false },
            onAdd = { from, until, unlimited, venue ->
                adding = false
                scope.launch { viewModel.grantGuestListAccess(holder, from, until, unlimited, venue) }
            },
        )
    }
}

/** The days a grant covers: one date, a period, or no end. */
@Composable
internal fun grantDaysText(grant: GuestListGrant): String {
    if (grant.unlimited) return stringResource(Res.string.guest_list_access_unlimited)
    val lastKey = grant.lastDayKey()
    if (lastKey == null || grant.untilDateMillis <= 0L || lastKey == GuestListDays.key(grant.eventDateMillis)) {
        return day(grant.eventDateMillis)
    }
    return stringResource(Res.string.guest_list_access_period, day(grant.eventDateMillis), day(grant.untilDateMillis))
}

@Composable
private fun GrantText(grant: GuestListGrant, modifier: Modifier, past: Boolean = false, shiftTypeName: String? = null) {
    val days = grantDaysText(grant)
    val first = if (shiftTypeName != null) {
        stringResource(Res.string.guest_list_access_via_shift, shiftTypeName) + " · " + days
    } else {
        days + " · " + grant.venueName.ifBlank { stringResource(Res.string.guest_list_access_all_venues) }
    }
    Column(modifier) {
        Text(
            first,
            style = MaterialTheme.typography.bodyMedium,
            color = if (past) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
        )
        if (grant.grantedAt > 0) {
            Text(
                stringResource(Res.string.guest_list_access_given_by, grant.grantedBy.ifBlank { "-" }, dateTime(grant.grantedAt)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (grant.revokedAt > 0) {
            Text(
                stringResource(Res.string.guest_list_access_revoked_on, dateTime(grant.revokedAt)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

private enum class GrantKind { DATE, PERIOD, UNLIMITED }

/**
 * Start of a new grant. A grant without end has no start date in the dialog (spec §5.1): it
 * starts on the Geneva day it is given. A dated grant needs the picked date.
 */
internal fun addGrantStart(unlimited: Boolean, picked: Long?, now: Long): Long? =
    if (unlimited) GuestListDays.start(GuestListDays.key(now)) else picked

@Composable
private fun AddGrantDialog(viewModel: EventManagerViewModel, onDismiss: () -> Unit, onAdd: (Long, Long?, Boolean, String) -> Unit) {
    var kind by remember { mutableStateOf(GrantKind.DATE) }
    var from by remember { mutableStateOf<Long?>(null) }
    var until by remember { mutableStateOf<Long?>(null) }
    var venue by remember { mutableStateOf("") }
    val venues by viewModel.venues.collectAsState()
    val endBeforeStart = kind == GrantKind.PERIOD && from != null && until != null && until!! < from!!
    val canAdd = kind == GrantKind.UNLIMITED || (from != null && (kind != GrantKind.PERIOD || (until != null && !endBeforeStart)))
    AdminDialog(
        onDismissRequest = onDismiss,
        title = stringResource(Res.string.guest_list_access_add),
        scrollable = false,
        actions = {
            CancelAction(text = stringResource(Res.string.cancel))
            Action(text = stringResource(Res.string.guest_list_access_add), onClick = {
                close {
                    val start = addGrantStart(kind == GrantKind.UNLIMITED, from, System.currentTimeMillis()) ?: return@close
                    when (kind) {
                        GrantKind.DATE -> onAdd(start, null, false, venue)
                        GrantKind.PERIOD -> until?.let { onAdd(start, it, false, venue) }
                        GrantKind.UNLIMITED -> onAdd(start, null, true, venue)
                    }
                }
            }, kind = AdminButtonKind.Primary, enabled = canAdd)
        },
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(
                GrantKind.DATE to Res.string.guest_list_access_kind_date,
                GrantKind.PERIOD to Res.string.guest_list_access_kind_period,
                GrantKind.UNLIMITED to Res.string.guest_list_access_kind_unlimited,
            ).forEach { (k, label) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = kind == k, onClick = { kind = k })
                    Text(stringResource(label))
                }
            }
            if (kind == GrantKind.PERIOD) {
                EventDatePickerField(
                    selectedDateMillis = from,
                    onDateSelected = { from = it },
                    label = stringResource(Res.string.guest_list_access_from),
                )
                EventDatePickerField(
                    selectedDateMillis = until,
                    onDateSelected = { until = it },
                    label = stringResource(Res.string.guest_list_access_until),
                )
            } else if (kind == GrantKind.DATE) {
                EventDatePickerField(selectedDateMillis = from, onDateSelected = { from = it })
            }
            Text(stringResource(Res.string.portal_invites_venue), style = MaterialTheme.typography.labelMedium)
            Row(verticalAlignment = Alignment.CenterVertically) {
                RadioButton(selected = venue.isBlank(), onClick = { venue = "" })
                Text(stringResource(Res.string.guest_list_access_all_venues))
            }
            venues.filter { it.isActive }.forEach { v ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = venue == v.name, onClick = { venue = v.name })
                    Text(v.name)
                }
            }
        }
    }
}

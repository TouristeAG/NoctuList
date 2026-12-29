package com.eventmanager.app.ui.screens.guestlist

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.models.GuestForm
import com.eventmanager.app.data.models.GuestFormRequestKind
import com.eventmanager.app.data.models.GuestFormSubmissionCodec
import com.eventmanager.app.data.models.requestKindValue
import com.eventmanager.app.resources.*
import com.eventmanager.app.ui.components.GuestFormReviewDialog
import com.eventmanager.app.ui.components.admin.AdminDialog
import com.eventmanager.app.ui.components.admin.adminBorderColor
import com.eventmanager.app.ui.screens.shifts.countText
import com.eventmanager.app.ui.utils.GuestListDefaultZoneId
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel
import org.jetbrains.compose.resources.stringResource
import java.time.Instant
import java.time.LocalDate

/**
 * Every guest list request waiting for an admin, opened from wherever it is announced (dashboard,
 * Guest-List). One request opens straight on its review; several show a short list first. The
 * window closes by itself once nothing is left to answer.
 */
@Composable
fun GuestRequestsDialog(viewModel: EventManagerViewModel, onDismiss: () -> Unit) {
    val pending by viewModel.pendingGuestForms.collectAsState()
    // The review stays on its form after an answer takes it out of the queue.
    var reviewing by remember { mutableStateOf<GuestForm?>(null) }
    var started by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (pending.size == 1) reviewing = pending.first()
        started = true
    }
    LaunchedEffect(pending.isEmpty(), reviewing, started) {
        if (started && reviewing == null && pending.isEmpty()) onDismiss()
    }

    val form = reviewing
    if (form != null) {
        GuestFormReviewDialog(form = form, viewModel = viewModel, onDismiss = { reviewing = null })
        return
    }
    if (!started || pending.isEmpty()) return

    val today = remember { LocalDate.now(GuestListDefaultZoneId) }
    AdminDialog(onDismissRequest = onDismiss, title = stringResource(Res.string.dashboard_review_guest_lists)) {
        Column(Modifier.fillMaxWidth()) {
            pending.forEach { request ->
                RequestRow(request, today, viewModel, onOpen = { reviewing = request })
            }
        }
    }
}

@Composable
private fun RequestRow(form: GuestForm, today: LocalDate, viewModel: EventManagerViewModel, onOpen: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val removal = form.requestKindValue == GuestFormRequestKind.REMOVE
    val people = remember(form.submissionJson) { GuestFormSubmissionCodec.decode(form.submissionJson)?.people?.size ?: 0 }
    val name = form.artistName.ifBlank { form.eventName }
    val title = if (removal) stringResource(Res.string.portal_invites_review_remove, name) else stringResource(Res.string.gl_list_of, name)
    val day = form.eventDateMillis.takeIf { it > 0 }?.let { Instant.ofEpochMilli(it).atZone(GuestListDefaultZoneId).toLocalDate() }
    val subtitle = listOfNotNull(
        day?.let { shortDate(it, today) },
        if (people > 0) countText(people, Res.string.gl_people_one, Res.string.gl_people_other) else null,
    ).joinToString(" · ")
    HorizontalDivider(color = adminBorderColor())
    Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Column(Modifier.weight(1f).clickable(onClick = onOpen)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (removal) {
            TextButton(onClick = { viewModel.rejectGuestForm(form) }) { Text(stringResource(Res.string.gl_keep)) }
            Button(onClick = { viewModel.acceptGuestFormRemoval(form) }, contentPadding = PaddingValues(horizontal = 14.dp)) {
                Text(stringResource(Res.string.gl_bulk_remove))
            }
        } else {
            OutlinedButton(onClick = onOpen, contentPadding = PaddingValues(horizontal = 14.dp)) { Text(stringResource(Res.string.gl_review)) }
        }
    }
}

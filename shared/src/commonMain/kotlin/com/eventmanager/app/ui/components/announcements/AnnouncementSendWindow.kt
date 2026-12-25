package com.eventmanager.app.ui.components.announcements

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.announcements.AnnouncementSendState
import com.eventmanager.app.data.models.VenueEntity
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.ann_all_venues
import com.eventmanager.app.resources.ann_cancel
import com.eventmanager.app.resources.ann_for_label
import com.eventmanager.app.resources.ann_make
import com.eventmanager.app.resources.ann_message_label
import com.eventmanager.app.resources.ann_message_placeholder
import com.eventmanager.app.resources.ann_quick_label
import com.eventmanager.app.resources.ann_send
import com.eventmanager.app.resources.ann_send_failed
import com.eventmanager.app.resources.ann_sent_title
import com.eventmanager.app.resources.ann_title_label
import com.eventmanager.app.resources.ann_title_placeholder
import com.eventmanager.app.ui.components.admin.AdminButtonKind
import com.eventmanager.app.ui.components.admin.AdminButtonState
import com.eventmanager.app.ui.components.admin.AdminDialog
import com.eventmanager.app.ui.components.admin.AdminFieldShape
import com.eventmanager.app.ui.components.admin.AdminShapes
import com.eventmanager.app.ui.components.admin.AdminSuccess
import com.eventmanager.app.ui.components.admin.adminBorderColor
import com.eventmanager.app.ui.components.admin.adminPress
import com.eventmanager.app.ui.components.admin.adminTextFieldColors
import com.eventmanager.app.ui.components.admin.adminTween
import org.jetbrains.compose.resources.stringResource

private const val TITLE_MAX = 80
private const val MESSAGE_MAX = 500

/**
 * "Faire une annonce": who it is for, a quick message or a title, an optional message. While
 * [state] is Sending the window stays; Sent shows the green check, then [onFinished] once it closed.
 * A failure keeps everything typed and says so above the buttons.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AnnouncementSendWindow(
    venues: List<VenueEntity>,
    quickMessages: List<String>,
    state: AnnouncementSendState,
    onDismiss: () -> Unit,
    onSend: (venueIds: List<Long>, allVenues: Boolean, title: String, message: String) -> Unit,
    onFinished: () -> Unit,
) {
    var all by remember { mutableStateOf(true) }
    var picked by remember { mutableStateOf(emptySet<Long>()) }
    var title by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    val sending = state == AnnouncementSendState.Sending
    val sent = state as? AnnouncementSendState.Sent
    val canSend = title.isNotBlank() && !sending && (all || picked.isNotEmpty())

    fun pick(id: Long?) {
        if (id == null) {
            all = true
            picked = emptySet()
            return
        }
        val next = if (all) setOf(id) else if (id in picked) picked - id else picked + id
        if (next.isEmpty() || next.size == venues.size) {
            all = true
            picked = emptySet()
        } else {
            all = false
            picked = next
        }
    }

    val send = {
        if (canSend) {
            val ids = if (all) venues.map { it.id } else venues.filter { it.id in picked }.map { it.id }
            onSend(ids, all, title.trim(), message.trim())
        }
    }

    AdminDialog(
        onDismissRequest = onDismiss,
        title = if (sent == null) stringResource(Res.string.ann_make) else null,
        leading = if (sent == null) ({ SendWindowTile() }) else null,
        maxWidth = 560.dp,
        dismissible = !sending && sent == null,
        actions = if (sent != null) null else ({
            CancelAction(stringResource(Res.string.ann_cancel), enabled = !sending)
            Action(
                text = stringResource(Res.string.ann_send),
                onClick = send,
                enabled = canSend,
                state = if (sending) AdminButtonState.Loading else AdminButtonState.Idle,
                icon = Icons.AutoMirrored.Outlined.Send,
            )
        }),
    ) {
        if (sent != null) {
            AdminSuccess(
                title = stringResource(Res.string.ann_sent_title),
                detail = if (sent.allVenues) stringResource(Res.string.ann_all_venues) else announcementNames(sent.destination),
                onFinished = { close(onFinished) },
            )
            return@AdminDialog
        }
        FieldLabel(stringResource(Res.string.ann_for_label))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AnnouncementChoicePill(stringResource(Res.string.ann_all_venues), all, enabled = !sending) { pick(null) }
            venues.forEach { venue ->
                AnnouncementChoicePill(venue.name, !all && venue.id in picked, enabled = !sending) { pick(venue.id) }
            }
        }
        if (quickMessages.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            FieldLabel(stringResource(Res.string.ann_quick_label))
            if (isSheet) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    quickMessages.forEach { q -> QuickChip(q, title == q, enabled = !sending) { title = q } }
                }
            } else {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    quickMessages.forEach { q -> QuickChip(q, title == q, enabled = !sending) { title = q } }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        FieldLabel(stringResource(Res.string.ann_title_label))
        OutlinedTextField(
            value = title,
            onValueChange = { title = it.replace('\n', ' ').take(TITLE_MAX) },
            modifier = Modifier.fillMaxWidth(),
            enabled = !sending,
            singleLine = true,
            placeholder = { Text(stringResource(Res.string.ann_title_placeholder)) },
            shape = AdminFieldShape,
            colors = adminTextFieldColors(),
        )
        FieldLabel(stringResource(Res.string.ann_message_label))
        OutlinedTextField(
            value = message,
            onValueChange = { message = it.take(MESSAGE_MAX) },
            modifier = Modifier.fillMaxWidth(),
            enabled = !sending,
            minLines = 3,
            maxLines = 6,
            placeholder = { Text(stringResource(Res.string.ann_message_placeholder)) },
            shape = AdminFieldShape,
            colors = adminTextFieldColors(),
        )
        AnimatedVisibility(state == AnnouncementSendState.Failed) {
            Text(
                stringResource(Res.string.ann_send_failed),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp)
                    .background(MaterialTheme.colorScheme.errorContainer, RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            )
        }
    }
}

@Composable
private fun SendWindowTile() {
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier.size(44.dp).background(scheme.primaryContainer, RoundedCornerShape(14.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Outlined.Campaign, contentDescription = null, tint = scheme.onPrimaryContainer, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun FieldLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
fun AnnouncementChoicePill(label: String, on: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val fill by animateColorAsState(if (on) scheme.primary else scheme.surface, adminTween(180), label = "destFill")
    val text by animateColorAsState(if (on) scheme.onPrimary else scheme.onSurface, adminTween(180), label = "destText")
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.height(40.dp).adminPress(interaction),
        shape = AdminShapes.pill,
        color = fill,
        contentColor = text,
        border = BorderStroke(1.dp, if (on) scheme.primary else adminBorderColor()),
        interactionSource = interaction,
    ) {
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            if (on) {
                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
            }
            Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

@Composable
private fun QuickChip(label: String, on: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.height(36.dp).adminPress(interaction),
        shape = AdminShapes.pill,
        color = if (on) scheme.primaryContainer else scheme.surface,
        contentColor = if (on) scheme.onPrimaryContainer else scheme.onSurface,
        border = BorderStroke(1.dp, if (on) scheme.primary else adminBorderColor()),
        interactionSource = interaction,
    ) {
        Box(Modifier.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
            Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

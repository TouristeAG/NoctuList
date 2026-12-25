package com.eventmanager.app.ui.screens

import com.eventmanager.app.ui.components.admin.AdminConfirmDialog
import com.eventmanager.app.ui.components.admin.AdminEmptyState
import com.eventmanager.app.ui.components.admin.AdminFilterPill
import com.eventmanager.app.ui.components.admin.AdminShapes
import com.eventmanager.app.ui.components.admin.PillSearchField
import com.eventmanager.app.ui.components.admin.adminListPadding
import com.eventmanager.app.ui.components.admin.positiveColor
import com.eventmanager.app.ui.screens.catalog.*
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.foundation.background
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.models.GuestForm
import com.eventmanager.app.data.models.GuestFormStatus
import com.eventmanager.app.data.models.isPortalInvite
import com.eventmanager.app.data.models.closedAtMillis
import com.eventmanager.app.data.models.isListedAsOpen
import com.eventmanager.app.data.models.isListedAsPending
import com.eventmanager.app.data.models.isListedAsRecentlyClosed
import com.eventmanager.app.data.models.statusValue
import com.eventmanager.app.data.utils.AppTimeZone
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.filter_all
import com.eventmanager.app.resources.close
import com.eventmanager.app.resources.edit
import com.eventmanager.app.resources.guest_form_allow_multiple
import com.eventmanager.app.resources.guest_form_artist
import com.eventmanager.app.resources.guest_form_close_action
import com.eventmanager.app.resources.guest_form_close_confirm_body
import com.eventmanager.app.resources.guest_form_close_confirm_title
import com.eventmanager.app.resources.guest_form_copy_link
import com.eventmanager.app.resources.guest_form_count
import com.eventmanager.app.resources.guest_form_empty
import com.eventmanager.app.resources.guest_form_event_name
import com.eventmanager.app.resources.guest_form_filter_closed
import com.eventmanager.app.resources.guest_form_filter_open
import com.eventmanager.app.resources.guest_form_filter_pending
import com.eventmanager.app.resources.guest_form_link_copied
import com.eventmanager.app.resources.guest_form_management_title
import com.eventmanager.app.resources.guest_form_search_placeholder
import com.eventmanager.app.resources.guest_form_status_accepted
import com.eventmanager.app.resources.guest_form_status_expired
import com.eventmanager.app.resources.guest_form_status_open
import com.eventmanager.app.resources.guest_form_status_pending
import com.eventmanager.app.resources.guest_form_status_rejected
import com.eventmanager.app.ui.components.GuestFormCreatorDialog
import com.eventmanager.app.ui.components.SearchBarWithFilter
import com.eventmanager.app.ui.utils.getResponsiveBodyTypography
import com.eventmanager.app.ui.utils.getResponsiveCardElevation
import com.eventmanager.app.ui.utils.getResponsiveCardPadding
import com.eventmanager.app.ui.utils.getResponsivePadding
import com.eventmanager.app.ui.utils.getResponsiveSpacing
import com.eventmanager.app.ui.utils.getResponsiveTitleTypography
import com.eventmanager.app.ui.utils.getResponsiveTypography
import com.eventmanager.app.ui.utils.isCompactScreen
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel
import org.jetbrains.compose.resources.stringResource
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class GuestFormFilter { All, Open, Pending, Closed }

@Composable
fun GuestFormManagementScreen(
    viewModel: EventManagerViewModel,
    onBack: () -> Unit = {},
) {
    val forms by viewModel.guestForms.collectAsState()
    val venues by viewModel.venues.collectAsState()
    val venueAccesses by viewModel.temporaryGuestVenueAccesses.collectAsState()
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var searchText by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(GuestFormFilter.All) }
    var editing by remember { mutableStateOf<GuestForm?>(null) }
    var closing by remember { mutableStateOf<GuestForm?>(null) }

    LaunchedEffect(Unit) {
        viewModel.refreshGuestFormsFromRemote()
        nowMillis = System.currentTimeMillis()
    }

    val listed = remember(forms, nowMillis) {
        forms.filter { form ->
            // A portal invite template has no public link; its answers are listed like any other.
            !(form.isPortalInvite && form.parentFormId.isBlank()) && (form.isListedAsOpen(nowMillis) ||
                form.isListedAsPending() ||
                form.isListedAsRecentlyClosed(nowMillis))
        }
    }
    val filtered = remember(listed, searchText, filter, nowMillis) {
        val query = searchText.trim().lowercase()
        listed.filter { form ->
            val matchesSearch = query.isEmpty() ||
                form.artistName.lowercase().contains(query) ||
                form.eventName.lowercase().contains(query) ||
                form.venueName.lowercase().contains(query)
            val matchesFilter = when (filter) {
                GuestFormFilter.Open -> form.isListedAsOpen(nowMillis)
                GuestFormFilter.Pending -> form.isListedAsPending()
                GuestFormFilter.Closed -> form.isListedAsRecentlyClosed(nowMillis)
                GuestFormFilter.All -> true
            }
            matchesSearch && matchesFilter
        }
    }

    CatalogScaffold(
        title = stringResource(Res.string.guest_form_management_title),
        onBack = onBack,
        count = listed.size,
        toolbar = {
            PillSearchField(
                value = searchText,
                onValueChange = { searchText = it },
                placeholder = stringResource(Res.string.guest_form_search_placeholder),
                modifier = Modifier.fillMaxWidth(),
            )
            CatalogFilterRow {
                AdminFilterPill(stringResource(Res.string.filter_all), filter == GuestFormFilter.All, { filter = GuestFormFilter.All })
                AdminFilterPill(
                    stringResource(Res.string.guest_form_filter_open),
                    filter == GuestFormFilter.Open,
                    { filter = GuestFormFilter.Open },
                    count = listed.count { it.isListedAsOpen(nowMillis) },
                )
                AdminFilterPill(
                    stringResource(Res.string.guest_form_filter_pending),
                    filter == GuestFormFilter.Pending,
                    { filter = GuestFormFilter.Pending },
                    count = listed.count { it.isListedAsPending() },
                )
                AdminFilterPill(
                    stringResource(Res.string.guest_form_filter_closed),
                    filter == GuestFormFilter.Closed,
                    { filter = GuestFormFilter.Closed },
                    count = listed.count { it.isListedAsRecentlyClosed(nowMillis) },
                )
            }
        },
    ) {
        if (filtered.isEmpty()) {
            AdminEmptyState(stringResource(Res.string.guest_form_empty), Modifier.fillMaxWidth().padding(top = 32.dp))
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(CatalogDefaults.RowSpacing),
                contentPadding = adminListPadding(),
                modifier = Modifier.fillMaxWidth().weight(1f),
            ) {
                items(items = filtered, key = { it.formId }) { form ->
                    GuestFormRow(
                        form = form,
                        nowMillis = nowMillis,
                        publicUrl = viewModel.guestFormUrl(form),
                        onEdit = { editing = form },
                        onClose = { closing = form },
                    )
                }
            }
        }
    }

    editing?.let { form ->
        GuestFormCreatorDialog(
            viewModel = viewModel,
            venues = venues,
            venueAccesses = venueAccesses,
            editing = form,
            onDismiss = { editing = null },
        )
    }

    closing?.let { form ->
        AdminConfirmDialog(
            title = stringResource(Res.string.guest_form_close_confirm_title),
            message = stringResource(Res.string.guest_form_close_confirm_body, form.artistName),
            confirmLabel = stringResource(Res.string.guest_form_close_action),
            onConfirm = {
                viewModel.expireGuestForm(form)
                closing = null
            },
            onDismiss = { closing = null },
        )
    }
}

/**
 * A form in the list: its date, artist, event and venue, its status. An open form opens its editor
 * and offers its link and « Fermer ».
 */
@Composable
private fun GuestFormRow(
    form: GuestForm,
    nowMillis: Long,
    publicUrl: String,
    onEdit: () -> Unit,
    onClose: () -> Unit,
) {
    val isOpen = form.isListedAsOpen(nowMillis)
    val isPending = form.isListedAsPending()
    val clipboard = LocalClipboardManager.current
    var copied by remember(form.formId) { mutableStateOf(false) }
    val statusLabel = when {
        isOpen -> stringResource(Res.string.guest_form_status_open)
        isPending -> stringResource(Res.string.guest_form_status_pending)
        else -> when (form.statusValue) {
            GuestFormStatus.ACCEPTED -> stringResource(Res.string.guest_form_status_accepted)
            GuestFormStatus.REJECTED -> stringResource(Res.string.guest_form_status_rejected)
            GuestFormStatus.EXPIRED, GuestFormStatus.OPEN ->
                stringResource(Res.string.guest_form_status_expired)
            GuestFormStatus.PENDING_REVIEW -> stringResource(Res.string.guest_form_status_pending)
        }
    }
    val statusTone = when {
        isOpen -> CatalogTagTone.Positive
        isPending -> CatalogTagTone.Accent
        form.statusValue == GuestFormStatus.REJECTED -> CatalogTagTone.Danger
        else -> CatalogTagTone.Neutral
    }
    val dateMillis = if (isOpen || isPending) form.eventDateMillis else form.closedAtMillis()
    CatalogRow(
        title = form.artistName.ifBlank { stringResource(Res.string.guest_form_artist) },
        subtitle = listOfNotNull(
            form.eventName.takeIf { it.isNotBlank() },
            form.venueName.takeIf { it.isNotBlank() },
        ).joinToString(" · "),
        selected = false,
        dimmed = !isOpen && !isPending,
        onClick = { if (isOpen) onEdit() },
        leading = { GuestFormDateTile(dateMillis) },
        tags = {
            CatalogTag(statusLabel, statusTone)
            if (form.allowMultipleResponses && form.parentFormId.isBlank()) {
                CatalogTag(stringResource(Res.string.guest_form_allow_multiple))
            }
        },
        trailing = if (!isOpen) null else {
            {
                if (publicUrl.isNotBlank()) {
                    IconButton(onClick = {
                        clipboard.setText(AnnotatedString(publicUrl))
                        copied = true
                    }) {
                        Icon(
                            if (copied) Icons.Default.Check else Icons.Default.ContentCopy,
                            contentDescription = stringResource(
                                if (copied) Res.string.guest_form_link_copied else Res.string.guest_form_copy_link
                            ),
                            tint = if (copied) positiveColor() else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                IconButton(onClick = onClose) {
                    Icon(
                        Icons.Default.Block,
                        contentDescription = stringResource(Res.string.guest_form_close_action),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
    )
}

/** Day and month of the form, as the row starts. */
@Composable
private fun GuestFormDateTile(millis: Long) {
    Column(
        Modifier
            .size(44.dp)
            .background(MaterialTheme.colorScheme.primaryContainer, AdminShapes.tile),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (millis > 0L) {
            Text(
                formatGuestFormDate(millis, "d"),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Text(
                formatGuestFormDate(millis, "MMM").trimEnd('.'),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        } else {
            Text("·", color = MaterialTheme.colorScheme.onPrimaryContainer)
        }
    }
}

private fun formatGuestFormDate(millis: Long, pattern: String): String {
    val fmt = SimpleDateFormat(pattern, Locale.getDefault()).apply {
        timeZone = AppTimeZone.java
    }
    return fmt.format(Date(millis))
}

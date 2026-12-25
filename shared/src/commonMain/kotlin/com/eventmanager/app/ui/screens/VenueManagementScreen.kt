package com.eventmanager.app.ui.screens
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.*
import org.jetbrains.compose.resources.stringResource

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.models.VenueEntity
import com.eventmanager.app.data.models.VenueAccessCatalog
import com.eventmanager.app.ui.components.VenueAccessBindings
import com.eventmanager.app.ui.components.VenueAccessDraft
import com.eventmanager.app.ui.components.VenueAccessEditor
import com.eventmanager.app.ui.utils.*
import com.eventmanager.app.ui.components.admin.AdminButtonKind
import com.eventmanager.app.ui.components.admin.AdminConfirmDialog
import com.eventmanager.app.ui.components.admin.AdminDialogButton
import com.eventmanager.app.ui.components.admin.AdminEmptyState
import com.eventmanager.app.ui.components.admin.AdminFilterPill
import com.eventmanager.app.ui.components.admin.PillSearchField
import com.eventmanager.app.ui.components.admin.adminListPadding
import com.eventmanager.app.ui.screens.catalog.*

@Composable
fun VenueManagementScreen(
    venues: List<VenueEntity>,
    onAddVenue: (VenueEntity) -> Unit,
    onUpdateVenue: (VenueEntity) -> Unit,
    onDeleteVenue: (VenueEntity) -> Unit,
    onUpdateVenueStatus: (Long, Boolean) -> Unit,
    onBack: () -> Unit = {},
    /** Temporary guest accesses, edited per venue. Null on the Sheets backend. */
    venueAccesses: VenueAccessBindings? = null,
) {
    var searchText by remember { mutableStateOf("") }
    var showInactive by remember { mutableStateOf(false) }
    var creating by remember { mutableStateOf(false) }
    var editingId by remember { mutableStateOf<Long?>(null) }
    var confirmDelete by remember { mutableStateOf<VenueEntity?>(null) }
    val editing = venues.firstOrNull { it.id == editingId }
    val accesses = venueAccesses?.accesses.orEmpty()

    val filtered = remember(venues, searchText, showInactive) {
        venues.filter { venue ->
            (searchText.isBlank() ||
                venue.name.contains(searchText.trim(), ignoreCase = true) ||
                venue.description.contains(searchText.trim(), ignoreCase = true)) &&
                (!showInactive || !venue.isActive)
        }
    }

    fun closePanel() {
        creating = false
        editingId = null
    }

    val panelKey: Any? = if (creating) "new" else editing?.id
    var name by remember(panelKey) { mutableStateOf(if (creating) "" else editing?.name.orEmpty()) }
    var description by remember(panelKey) { mutableStateOf(if (creating) "" else editing?.description.orEmpty()) }
    // Accesses are stored by venue name, so the draft and its changes use the saved name.
    val accessDraft = remember(panelKey, editing?.name) {
        VenueAccessDraft(VenueAccessCatalog.forVenue(accesses, editing?.name.orEmpty()))
    }
    val panel = if (panelKey == null) null else CatalogPanel(
        title = if (creating) stringResource(Res.string.add_new_venue) else editing?.name.orEmpty(),
        key = panelKey,
        onClose = ::closePanel,
        footer = {
            if (!creating && editing != null) {
                AdminDialogButton(
                    text = stringResource(Res.string.delete),
                    onClick = { confirmDelete = editing },
                    kind = AdminButtonKind.Text,
                    icon = Icons.Default.Delete,
                )
                Spacer(Modifier.weight(1f))
            }
            AdminDialogButton(
                text = stringResource(if (creating) Res.string.add_venue else Res.string.save),
                onClick = {
                    if (creating) {
                        onAddVenue(VenueEntity(name = name, description = description))
                    } else if (editing != null) {
                        if (venueAccesses != null && venueAccesses.canEdit) {
                            accessDraft.apply(editing.name, venueAccesses)
                        }
                        onUpdateVenue(editing.copy(name = name, description = description))
                    }
                    closePanel()
                },
                enabled = name.isNotBlank(),
            )
        },
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text(stringResource(Res.string.venue_name)) },
            placeholder = { Text(stringResource(Res.string.venue_name_placeholder)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = description,
            onValueChange = { description = it },
            label = { Text(stringResource(Res.string.venue_description)) },
            placeholder = { Text(stringResource(Res.string.venue_description_placeholder)) },
            maxLines = 3,
            modifier = Modifier.fillMaxWidth(),
        )
        if (!creating && editing != null) {
            CatalogSection(title = null) {
                CatalogSwitchLine(
                    label = stringResource(Res.string.venue_active),
                    checked = editing.isActive,
                    onCheckedChange = { onUpdateVenueStatus(editing.id, it) },
                )
            }
            if (venueAccesses != null) {
                VenueAccessEditor(
                    venueName = editing.name,
                    draft = accessDraft,
                    canEdit = venueAccesses.canEdit,
                )
            }
        }
    }

    CatalogScaffold(
        title = stringResource(Res.string.venues_title),
        onBack = onBack,
        count = venues.size,
        addLabel = stringResource(Res.string.add_venue),
        onAdd = {
            editingId = null
            creating = true
        },
        toolbar = {
            PillSearchField(
                value = searchText,
                onValueChange = { searchText = it },
                placeholder = stringResource(Res.string.search_venues_placeholder),
                modifier = Modifier.fillMaxWidth(),
            )
            val inactive = venues.count { !it.isActive }
            if (inactive > 0 || showInactive) {
                CatalogFilterRow {
                    AdminFilterPill(stringResource(Res.string.filter_all), !showInactive, { showInactive = false })
                    AdminFilterPill(stringResource(Res.string.catalog_filter_inactive), showInactive, { showInactive = true }, count = inactive)
                }
            }
        },
        panel = panel,
    ) {
        if (filtered.isEmpty()) {
            AdminEmptyState(stringResource(Res.string.catalog_no_match), Modifier.fillMaxWidth().padding(top = 32.dp))
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(CatalogDefaults.RowSpacing),
                contentPadding = adminListPadding(),
                modifier = Modifier.fillMaxWidth().weight(1f),
            ) {
                items(items = filtered, key = { it.id }) { venue ->
                    val venueAccessNames = remember(accesses, venue.name) {
                        VenueAccessCatalog.forVenue(accesses, venue.name).map { it.name }
                    }
                    CatalogRow(
                        title = venue.name,
                        subtitle = venue.description,
                        selected = !creating && venue.id == editingId,
                        dimmed = !venue.isActive,
                        onClick = {
                            creating = false
                            editingId = venue.id
                        },
                        leading = {
                            CatalogLeadingTile(
                                venue.name.trim().take(1).uppercase(),
                                container = MaterialTheme.colorScheme.primaryContainer,
                            )
                        },
                        tags = if (venueAccessNames.isEmpty()) null else {
                            { venueAccessNames.forEach { CatalogTag(it) } }
                        },
                        trailing = {
                            Switch(checked = venue.isActive, onCheckedChange = { onUpdateVenueStatus(venue.id, it) })
                        },
                    )
                }
            }
        }
    }

    confirmDelete?.let { venue ->
        AdminConfirmDialog(
            title = stringResource(Res.string.catalog_delete_title, venue.name),
            confirmLabel = stringResource(Res.string.delete),
            danger = true,
            onConfirm = {
                onDeleteVenue(venue)
                confirmDelete = null
                closePanel()
            },
            onDismiss = { confirmDelete = null },
        )
    }
}

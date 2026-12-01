package com.eventmanager.app.ui.components.guestlistpdf

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.guestlist.GuestListEntry
import com.eventmanager.app.data.guestlist.GuestListEntryKind
import com.eventmanager.app.data.guestlist.GuestListExternalPerson
import com.eventmanager.app.data.guestlist.GuestListExternalType
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.delete
import com.eventmanager.app.resources.guest_list_pdf_add_person
import com.eventmanager.app.resources.guest_list_pdf_empty
import com.eventmanager.app.resources.guest_list_pdf_label_list_prefix
import com.eventmanager.app.resources.guest_list_pdf_label_section_external
import com.eventmanager.app.resources.guest_list_pdf_search
import com.eventmanager.app.resources.guest_list_pdf_type_guest
import com.eventmanager.app.resources.guest_list_pdf_type_volunteer
import org.jetbrains.compose.resources.stringResource
import java.text.Normalizer

/**
 * People section: the rule result with one box per row (unticked = excluded), then the people
 * added by hand with their own box and a delete button.
 *
 * @param entries result of `build(applyExclusions = false)`; its EXTERNAL rows are ignored here,
 *   the people added by hand are listed from [externals] so unticked ones stay visible.
 * @param isComputing true while [entries] is being computed; the empty message waits for the result.
 */
@Composable
fun GuestListPdfPeopleSection(
    entries: List<GuestListEntry>,
    isComputing: Boolean,
    externals: List<GuestListExternalPerson>,
    excludedIds: Set<String>,
    onEntryIncludedChange: (id: String, included: Boolean) -> Unit,
    onExternalIncludedChange: (id: String, included: Boolean) -> Unit,
    onDeleteExternal: (id: String) -> Unit,
    onAddExternal: (GuestListExternalPerson) -> Unit,
    customTypeSuggestions: List<String>,
) {
    var query by remember { mutableStateOf("") }
    var showAddDialog by remember { mutableStateOf(false) }

    val guestText = stringResource(Res.string.guest_list_pdf_type_guest)
    val volunteerText = stringResource(Res.string.guest_list_pdf_type_volunteer)
    val listPrefix = stringResource(Res.string.guest_list_pdf_label_list_prefix)

    val needle = searchKey(query)
    val rows = remember(entries, needle) {
        entries.filter { it.kind != GuestListEntryKind.EXTERNAL && matches(needle, it.name, it.typeLabel) }
    }
    val externalRows = remember(externals, needle) {
        externals.filter { matches(needle, it.name, it.customType) }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            placeholder = { Text(stringResource(Res.string.guest_list_pdf_search)) },
        )

        if (!isComputing && rows.isEmpty() && externalRows.isEmpty()) {
            Text(
                stringResource(Res.string.guest_list_pdf_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp),
            )
        }

        rows.forEach { entry ->
            val type = when {
                entry.kind == GuestListEntryKind.TEMPORARY_GUEST && entry.typeLabel.isNotBlank() ->
                    listPrefix.replace("%s", entry.typeLabel)
                entry.countsAsVolunteer -> volunteerText
                else -> guestText
            }
            PersonRow(
                name = entry.name,
                type = type,
                plusOnes = entry.plusOnes,
                checked = entry.id !in excludedIds,
                onCheckedChange = { onEntryIncludedChange(entry.id, it) },
            )
        }

        if (externalRows.isNotEmpty()) {
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            Text(
                stringResource(Res.string.guest_list_pdf_label_section_external),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            externalRows.forEach { person ->
                val type = when (person.type) {
                    GuestListExternalType.GUEST -> guestText
                    GuestListExternalType.VOLUNTEER -> volunteerText
                    GuestListExternalType.CUSTOM -> person.customType.trim()
                }
                PersonRow(
                    name = person.name,
                    type = type,
                    plusOnes = person.plusOnes,
                    checked = person.included,
                    onCheckedChange = { onExternalIncludedChange(person.id, it) },
                    onDelete = { onDeleteExternal(person.id) },
                )
            }
        }

        OutlinedButton(onClick = { showAddDialog = true }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(Res.string.guest_list_pdf_add_person))
        }
    }

    if (showAddDialog) {
        GuestListPdfAddPersonDialog(
            customTypeSuggestions = customTypeSuggestions,
            onDismiss = { showAddDialog = false },
            onAdd = {
                onAddExternal(it)
                showAddDialog = false
            },
        )
    }
}

@Composable
private fun PersonRow(
    name: String,
    type: String,
    plusOnes: Int,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Column(Modifier.weight(1f)) {
            Text(
                name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = if (checked) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (type.isNotBlank()) {
                Text(
                    type,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (plusOnes > 0) {
            Text(
                "+$plusOnes",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
        }
        if (onDelete != null) {
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, contentDescription = stringResource(Res.string.delete))
            }
        }
    }
}

private fun matches(needle: String, vararg fields: String): Boolean =
    needle.isEmpty() || fields.any { searchKey(it).contains(needle) }

private fun searchKey(text: String): String =
    Normalizer.normalize(text.trim(), Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "")
        .lowercase()

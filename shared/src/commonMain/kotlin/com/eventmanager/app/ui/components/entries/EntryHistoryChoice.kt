package com.eventmanager.app.ui.components.entries

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.entries.EntriesAge
import com.eventmanager.app.data.entries.entriesOfPeople
import com.eventmanager.app.data.models.EntryRecord
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.entries_history_also_delete_many
import com.eventmanager.app.resources.entries_history_also_delete_one
import com.eventmanager.app.resources.entries_history_count_one
import com.eventmanager.app.resources.entries_history_count_other
import com.eventmanager.app.resources.entries_history_keep_note
import com.eventmanager.app.ui.components.admin.AdminShapes
import com.eventmanager.app.ui.components.admin.adminFieldColor
import java.time.LocalDate
import org.jetbrains.compose.resources.stringResource

/**
 * What the app can do with the entries history (Firebase only). The view model registers itself in
 * [EntryHistoryRegistry], so the delete windows of volunteers and guests can offer to delete a
 * person's history without every screen passing it along.
 */
interface EntryHistoryAccess {
    /** False on Google Sheets: there is no history, nothing is offered. */
    val enabled: Boolean

    /** Every entry of the organisations this device syncs, oldest first. Throws on a failed read. [fresh] skips the cache. */
    suspend fun loadAll(fresh: Boolean = false): List<EntryRecord>

    /** Deletes these entries for good; returns how many were deleted. Throws when a delete fails. */
    suspend fun delete(entries: List<EntryRecord>): Int

    /** Deletes, in the background, the history of these people (their passes and their companions). */
    fun deletePeopleHistory(personIds: Collection<String>)

    /** How long entries are kept; null = for ever. */
    fun retention(): EntriesAge?

    fun setRetention(age: EntriesAge?)

    /** Tonight, after the date change offset. */
    fun today(): LocalDate
}

object EntryHistoryRegistry {
    @Volatile
    var access: EntryHistoryAccess? = null
}

/** The number of entries in the history of these people, null while loading or when there is none to offer. */
@Composable
fun rememberEntryHistoryCount(personIds: List<String>): Int? {
    val access = EntryHistoryRegistry.access
    val count by produceState<Int?>(null, personIds, access) {
        value = if (access == null || !access.enabled || personIds.isEmpty()) {
            null
        } else {
            runCatching { entriesOfPeople(access.loadAll(), personIds).size }.getOrNull()
        }
    }
    return count
}

/**
 * "Supprimer aussi son historique d'entrées" in a delete window. Shows nothing when the history is
 * off (Google Sheets) or holds nothing for these people. [several] words it for a group.
 */
@Composable
fun EntryHistoryCheckbox(
    personIds: List<String>,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    several: Boolean = false,
) {
    val count = rememberEntryHistoryCount(personIds) ?: return
    if (count == 0) return
    Row(
        Modifier
            .fillMaxWidth()
            .clip(AdminShapes.row)
            .background(adminFieldColor())
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 6.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                stringResource(if (several) Res.string.entries_history_also_delete_many else Res.string.entries_history_also_delete_one),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
            )
            val countText = if (count == 1) stringResource(Res.string.entries_history_count_one) else stringResource(Res.string.entries_history_count_other, count)
            Text(
                "$countText. " + stringResource(Res.string.entries_history_keep_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Runs the history delete chosen in a delete window. */
fun deleteEntryHistoryOf(personIds: Collection<String>) {
    val access = EntryHistoryRegistry.access ?: return
    if (!access.enabled) return
    access.deletePeopleHistory(personIds)
}

/**
 * The history ids of a guest being deleted: their own NanoID. A volunteer's benefit row is left out,
 * its entries belong to the volunteer, who stays.
 */
fun guestEntryHistoryIds(guest: com.eventmanager.app.data.models.Guest): List<String> =
    if (guest.isVolunteerBenefit) emptyList() else listOfNotNull(guest.nanoId.takeIf { it.isNotBlank() })

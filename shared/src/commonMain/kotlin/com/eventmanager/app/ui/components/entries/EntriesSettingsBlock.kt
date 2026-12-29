package com.eventmanager.app.ui.components.entries

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.eventmanager.app.data.entries.EntriesAge
import com.eventmanager.app.data.entries.entriesOlderThan
import com.eventmanager.app.data.models.EntryRecord
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.cancel
import com.eventmanager.app.resources.entries_age_all
import com.eventmanager.app.resources.entries_age_forever
import com.eventmanager.app.resources.entries_age_month_1
import com.eventmanager.app.resources.entries_age_months
import com.eventmanager.app.resources.entries_age_week_1
import com.eventmanager.app.resources.entries_age_year_1
import com.eventmanager.app.resources.entries_age_years
import com.eventmanager.app.resources.entries_data_open
import com.eventmanager.app.resources.entries_data_open_empty
import com.eventmanager.app.resources.entries_data_open_sub
import com.eventmanager.app.resources.entries_delete_all_label
import com.eventmanager.app.resources.entries_delete_confirm
import com.eventmanager.app.resources.entries_delete_failed
import com.eventmanager.app.resources.entries_delete_none
import com.eventmanager.app.resources.entries_delete_older_than
import com.eventmanager.app.resources.entries_delete_preview_one
import com.eventmanager.app.resources.entries_delete_preview_other
import com.eventmanager.app.resources.entries_delete_range
import com.eventmanager.app.resources.entries_delete_sub
import com.eventmanager.app.resources.entries_delete_title
import com.eventmanager.app.resources.entries_delete_warning
import com.eventmanager.app.resources.entries_load_failed
import com.eventmanager.app.resources.entries_loading
import com.eventmanager.app.resources.entries_retention_forever_sub
import com.eventmanager.app.resources.entries_retention_sub
import com.eventmanager.app.resources.entries_retention_title
import com.eventmanager.app.ui.components.DialogWindowFollowsScreenSize
import com.eventmanager.app.ui.components.admin.AdminButtonKind
import com.eventmanager.app.ui.components.admin.AdminButtonState
import com.eventmanager.app.ui.components.admin.AdminDialog
import com.eventmanager.app.ui.components.admin.AdminMenu
import com.eventmanager.app.ui.components.admin.AdminMenuItem
import com.eventmanager.app.ui.components.admin.AdminShapes
import com.eventmanager.app.ui.components.admin.AdminTone
import com.eventmanager.app.ui.components.admin.adminFieldColor
import com.eventmanager.app.ui.components.fullScreenDialogProperties
import com.eventmanager.app.ui.components.settings.SettingsBlock
import com.eventmanager.app.ui.components.settings.SettingsDivider
import com.eventmanager.app.ui.components.settings.SettingsRow
import com.eventmanager.app.ui.components.settings.nav.SettingsChildId
import com.eventmanager.app.ui.components.settings.nav.settingsAnchor
import com.eventmanager.app.ui.components.settings.nav.settingsChildTitle
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

internal val entriesDayFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy")

internal fun formatEntriesDay(day: String): String =
    runCatching { LocalDate.parse(day).format(entriesDayFormat) }.getOrDefault(day)

/** "1 mois", "2 ans", "Pour toujours" (null). */
@Composable
internal fun entriesAgeLabel(age: EntriesAge?, nullLabel: String = stringResource(Res.string.entries_age_forever)): String = when (age) {
    null -> nullLabel
    EntriesAge.WEEK_1 -> stringResource(Res.string.entries_age_week_1)
    EntriesAge.MONTH_1 -> stringResource(Res.string.entries_age_month_1)
    EntriesAge.MONTH_3 -> stringResource(Res.string.entries_age_months, 3)
    EntriesAge.MONTH_6 -> stringResource(Res.string.entries_age_months, 6)
    EntriesAge.YEAR_1 -> stringResource(Res.string.entries_age_year_1)
    EntriesAge.YEAR_2 -> stringResource(Res.string.entries_age_years, 2)
    EntriesAge.YEAR_3 -> stringResource(Res.string.entries_age_years, 3)
    EntriesAge.YEAR_5 -> stringResource(Res.string.entries_age_years, 5)
    EntriesAge.YEAR_10 -> stringResource(Res.string.entries_age_years, 10)
}

/** The "Données d'entrées" block of Maintenance: the data page, how long entries are kept, and the delete. */
@Composable
fun EntriesSettingsBlock(modifier: Modifier = Modifier) {
    val access = EntryHistoryRegistry.access ?: return
    if (!access.enabled) return
    var openData by remember { mutableStateOf(false) }
    var openDelete by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }
    var retention by remember { mutableStateOf(access.retention()) }
    val summary by produceState<Pair<Int, String?>?>(null, reload) {
        value = runCatching { access.loadAll() }.getOrNull()?.let { all -> all.size to all.minOfOrNull { it.day } }
    }

    Column(modifier.fillMaxWidth().settingsAnchor(SettingsChildId.MaintenanceEntries)) {
        SettingsBlock(title = settingsChildTitle(SettingsChildId.MaintenanceEntries)) {
            SettingsRow(
                title = stringResource(Res.string.entries_data_open),
                subtitle = summary?.let { (count, first) ->
                    if (count == 0 || first == null) stringResource(Res.string.entries_data_open_empty)
                    else stringResource(Res.string.entries_data_open_sub, count, formatEntriesDay(first))
                },
                onClick = { openData = true },
                trailing = { Icon(Icons.Default.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
            )
            SettingsDivider()
            var menu by remember { mutableStateOf(false) }
            SettingsRow(
                title = stringResource(Res.string.entries_retention_title),
                subtitle = stringResource(if (retention == null) Res.string.entries_retention_forever_sub else Res.string.entries_retention_sub),
                onClick = { menu = true },
                trailing = {
                    Box {
                        Row(
                            Modifier.clip(AdminShapes.tile).background(adminFieldColor()).padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(entriesAgeLabel(retention), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Icon(Icons.Default.ArrowDropDown, null)
                        }
                        AdminMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            EntriesAge.retentionChoices.forEach { choice ->
                                AdminMenuItem(
                                    text = entriesAgeLabel(choice),
                                    selected = choice == retention,
                                    onClick = {
                                        menu = false
                                        retention = choice
                                        access.setRetention(choice)
                                        reload++
                                    },
                                )
                            }
                        }
                    }
                },
            )
            SettingsDivider()
            SettingsRow(
                title = stringResource(Res.string.entries_delete_title),
                subtitle = stringResource(Res.string.entries_delete_sub),
                onClick = { openDelete = true },
                trailing = { Icon(Icons.Default.ChevronRight, null, tint = MaterialTheme.colorScheme.error) },
            )
        }
    }

    if (openDelete) {
        DeleteEntriesHistoryDialog(access, onDone = { openDelete = false; reload++ })
    }
    if (openData) {
        Dialog(onDismissRequest = { openData = false; reload++ }, properties = fullScreenDialogProperties()) {
            DialogWindowFollowsScreenSize()
            EntriesDataScreen(
                access = access,
                onBack = { openData = false; reload++ },
                onDeleteHistory = { openDelete = true },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** "Supprimer l'historique des entrées": a slider from every entry to the entries older than 10 years. */
@Composable
internal fun DeleteEntriesHistoryDialog(access: EntryHistoryAccess, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    val steps = EntriesAge.deleteSteps
    // Starts on "1 an": the full delete is one deliberate move away.
    var index by remember { mutableIntStateOf(steps.indexOf(EntriesAge.YEAR_1)) }
    var reload by remember { mutableIntStateOf(0) }
    var running by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val loaded by produceState<Result<List<EntryRecord>>?>(null, reload) {
        value = try { Result.success(access.loadAll()) } catch (e: CancellationException) { throw e } catch (e: Exception) { Result.failure(e) }
    }
    val age = steps[index]
    val today = remember { access.today() }
    val selected = remember(loaded, age) { loaded?.getOrNull()?.let { entriesOlderThan(it, age, today) }.orEmpty() }

    AdminDialog(
        onDismissRequest = { if (!running) onDone() },
        title = stringResource(Res.string.entries_delete_title),
        icon = Icons.Default.Warning,
        iconTone = AdminTone.Danger,
        scrollable = false,
        actions = {
            CancelAction(text = stringResource(Res.string.cancel), enabled = !running)
            Action(
                text = stringResource(Res.string.entries_delete_confirm, selected.size),
                kind = AdminButtonKind.Danger,
                enabled = selected.isNotEmpty() && !running,
                state = if (running) AdminButtonState.Loading else AdminButtonState.Idle,
                onClick = {
                    running = true
                    error = null
                    scope.launch {
                        try {
                            access.delete(selected)
                            onDone()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            error = e.message ?: e::class.simpleName.orEmpty()
                            running = false
                            reload++
                        }
                    }
                },
            )
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (age == null) stringResource(Res.string.entries_delete_all_label) else stringResource(Res.string.entries_delete_older_than),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    if (age != null) {
                        Text(entriesAgeLabel(age), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    }
                }
                Slider(
                    value = index.toFloat(),
                    onValueChange = { index = it.toInt().coerceIn(0, steps.lastIndex) },
                    valueRange = 0f..steps.lastIndex.toFloat(),
                    steps = steps.size - 2,
                    enabled = !running,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    listOf(null, EntriesAge.MONTH_1, EntriesAge.YEAR_1, EntriesAge.YEAR_10).forEach {
                        Text(entriesAgeLabel(it, stringResource(Res.string.entries_age_all)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            val result = loaded
            val box = Modifier.fillMaxWidth().clip(AdminShapes.row).background(adminFieldColor()).padding(14.dp)
            when {
                result == null -> Text(stringResource(Res.string.entries_loading), style = MaterialTheme.typography.bodyMedium, modifier = box)
                result.isFailure -> Text(
                    stringResource(Res.string.entries_load_failed, result.exceptionOrNull()?.message.orEmpty()),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = box,
                )
                selected.isEmpty() -> Text(stringResource(Res.string.entries_delete_none), style = MaterialTheme.typography.bodyMedium, modifier = box)
                else -> Column(box, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        if (selected.size == 1) stringResource(Res.string.entries_delete_preview_one) else stringResource(Res.string.entries_delete_preview_other, selected.size),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    val first = selected.minOf { it.day }
                    val last = selected.maxOf { it.day }
                    Text(
                        stringResource(Res.string.entries_delete_range, formatEntriesDay(first), formatEntriesDay(last), selected.map { it.day }.distinct().size),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (selected.isNotEmpty()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(AdminShapes.row)
                        .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f))
                        .border(1.dp, MaterialTheme.colorScheme.errorContainer, AdminShapes.row)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Default.Warning, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                    Text(stringResource(Res.string.entries_delete_warning), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onErrorContainer)
                }
            }
            error?.let {
                Text(stringResource(Res.string.entries_delete_failed, it), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

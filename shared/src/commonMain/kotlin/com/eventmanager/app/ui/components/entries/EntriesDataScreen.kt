package com.eventmanager.app.ui.components.entries

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.DatePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.models.EntryKind
import com.eventmanager.app.data.models.EntryRecord
import com.eventmanager.app.data.models.EntryVia
import com.eventmanager.app.data.utils.AppTimeZone
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.back
import com.eventmanager.app.resources.billetterie_filter_permanent
import com.eventmanager.app.resources.billetterie_filter_temporary
import com.eventmanager.app.resources.billetterie_filter_volunteers
import com.eventmanager.app.resources.cancel
import com.eventmanager.app.resources.entries_chart_follows
import com.eventmanager.app.resources.entries_col_by
import com.eventmanager.app.resources.entries_col_group
import com.eventmanager.app.resources.entries_col_name
import com.eventmanager.app.resources.entries_col_night
import com.eventmanager.app.resources.entries_col_people
import com.eventmanager.app.resources.entries_col_time
import com.eventmanager.app.resources.entries_col_venue
import com.eventmanager.app.resources.entries_col_via
import com.eventmanager.app.resources.entries_data_delete_history
import com.eventmanager.app.resources.entries_data_export
import com.eventmanager.app.resources.entries_data_title
import com.eventmanager.app.resources.entries_empty
import com.eventmanager.app.resources.entries_fig_distinct
import com.eventmanager.app.resources.entries_fig_distinct_sub
import com.eventmanager.app.resources.entries_fig_peak
import com.eventmanager.app.resources.entries_fig_peak_sub
import com.eventmanager.app.resources.entries_fig_people
import com.eventmanager.app.resources.entries_fig_people_sub
import com.eventmanager.app.resources.entries_fig_plus_ones_sub
import com.eventmanager.app.resources.entries_fig_split
import com.eventmanager.app.resources.entries_filter_all_venues
import com.eventmanager.app.resources.entries_filter_all_via
import com.eventmanager.app.resources.entries_filter_button
import com.eventmanager.app.resources.entries_filter_everyone
import com.eventmanager.app.resources.entries_filter_from
import com.eventmanager.app.resources.entries_filter_hide_repeats
import com.eventmanager.app.resources.entries_filter_search
import com.eventmanager.app.resources.entries_filter_to
import com.eventmanager.app.resources.entries_filter_venue
import com.eventmanager.app.resources.entries_filter_via
import com.eventmanager.app.resources.entries_history_list_count
import com.eventmanager.app.resources.entries_history_title
import com.eventmanager.app.resources.entries_load_failed
import com.eventmanager.app.resources.entries_loading
import com.eventmanager.app.resources.entries_more
import com.eventmanager.app.resources.entries_range_30
import com.eventmanager.app.resources.entries_range_7
import com.eventmanager.app.resources.entries_range_all
import com.eventmanager.app.resources.entries_range_tonight
import com.eventmanager.app.resources.entries_range_year
import com.eventmanager.app.resources.entries_refresh
import com.eventmanager.app.resources.entries_repeat_tag
import com.eventmanager.app.resources.entries_tag_permanent
import com.eventmanager.app.resources.entries_tag_temporary
import com.eventmanager.app.resources.entries_tag_volunteer
import com.eventmanager.app.resources.ok
import com.eventmanager.app.resources.stats_entries_per_night
import com.eventmanager.app.resources.stats_entries_plus_one
import com.eventmanager.app.resources.stats_entries_via_list
import com.eventmanager.app.resources.stats_entries_via_nfc
import com.eventmanager.app.resources.stats_entries_via_portal
import com.eventmanager.app.resources.stats_entries_via_qr
import com.eventmanager.app.resources.stats_entries_via_search
import com.eventmanager.app.ui.components.EventDatePickerDialog
import com.eventmanager.app.ui.components.ExportType
import com.eventmanager.app.ui.components.ExportedFilePreviewDialog
import com.eventmanager.app.ui.components.GraphExportBridge
import com.eventmanager.app.ui.components.admin.AdminButtonKind
import com.eventmanager.app.ui.components.admin.AdminDialogButton
import com.eventmanager.app.ui.components.admin.AdminFilterPill
import com.eventmanager.app.ui.components.admin.AdminHeaderAction
import com.eventmanager.app.ui.components.admin.AdminMenu
import com.eventmanager.app.ui.components.admin.AdminMenuItem
import com.eventmanager.app.ui.components.admin.AdminPageTitle
import com.eventmanager.app.ui.components.admin.AdminPhoneHeader
import com.eventmanager.app.ui.components.admin.AdminSectionLabel
import com.eventmanager.app.ui.components.admin.AdminShapes
import com.eventmanager.app.ui.components.admin.GlassCard
import com.eventmanager.app.ui.components.admin.PillPicker
import com.eventmanager.app.ui.components.admin.PillSearchField
import com.eventmanager.app.ui.components.admin.adminFieldColor
import com.eventmanager.app.ui.screens.billetterie.BilleterieDotColors
import com.eventmanager.app.ui.screens.dashboard.EntryGroup
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

private const val PAGE = 50

/** The quick ranges of the filter bar; [Custom] once a date is picked by hand. */
private enum class EntriesRange { Tonight, Days7, Days30, Year, All, Custom }

private val timeFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

@Composable
private fun groupLabel(group: EntryGroup): String = stringResource(
    when (group) {
        EntryGroup.Volunteers -> Res.string.billetterie_filter_volunteers
        EntryGroup.Permanent -> Res.string.billetterie_filter_permanent
        EntryGroup.Temporary -> Res.string.billetterie_filter_temporary
        EntryGroup.PlusOne -> Res.string.stats_entries_plus_one
    },
)

@Composable
private fun groupTag(group: EntryGroup): String = stringResource(
    when (group) {
        EntryGroup.Volunteers -> Res.string.entries_tag_volunteer
        EntryGroup.Permanent -> Res.string.entries_tag_permanent
        EntryGroup.Temporary -> Res.string.entries_tag_temporary
        EntryGroup.PlusOne -> Res.string.stats_entries_plus_one
    },
)

private fun groupColor(group: EntryGroup): Color = when (group) {
    EntryGroup.Volunteers -> BilleterieDotColors.Volunteer
    EntryGroup.Permanent -> BilleterieDotColors.Permanent
    EntryGroup.Temporary -> BilleterieDotColors.Temporary
    EntryGroup.PlusOne -> BilleterieDotColors.PlusOne
}

@Composable
private fun viaName(via: EntryVia): String = stringResource(
    when (via) {
        EntryVia.QR -> Res.string.stats_entries_via_qr
        EntryVia.NFC -> Res.string.stats_entries_via_nfc
        EntryVia.PORTAL_QR -> Res.string.stats_entries_via_portal
        EntryVia.GUEST_LIST -> Res.string.stats_entries_via_list
        EntryVia.SEARCH -> Res.string.stats_entries_via_search
    },
)

private fun nightLabel(day: String): String = runCatching {
    val d = LocalDate.parse(day)
    val name = d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()).replaceFirstChar { it.uppercase() }.trimEnd('.')
    "$name ${d.format(DateTimeFormatter.ofPattern("dd.MM"))}"
}.getOrDefault(day)

private fun nightTitle(day: String): String = runCatching {
    LocalDate.parse(day).format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.getDefault())).uppercase(Locale.getDefault())
}.getOrDefault(day)

private fun timeOf(at: Long): String = Instant.ofEpochMilli(at).atZone(AppTimeZone.zoneId).format(timeFormat)

/** Who validated: the e-mail without its domain, the device when there is none. */
private fun validatedBy(e: EntryRecord): String = e.byEmail.substringBefore('@').ifBlank { e.deviceId.take(8) }

private fun initials(name: String): String =
    name.split(' ').filter { it.isNotBlank() && it.first().isLetter() }.take(2).joinToString("") { it.first().uppercase() }.ifEmpty { "?" }

/**
 * "Données d'entrées": the figures of the filtered entries on top, the whole history under them.
 * A wide window shows a table; a phone groups the passes by night.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EntriesDataScreen(
    access: EntryHistoryAccess,
    onBack: () -> Unit,
    onDeleteHistory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var reload by remember { mutableIntStateOf(0) }
    val loaded by produceState<Result<List<EntryRecord>>?>(null, reload) {
        value = null
        value = try { Result.success(access.loadAll(fresh = reload > 0)) } catch (e: CancellationException) { throw e } catch (e: Exception) { Result.failure(e) }
    }
    val today = remember { access.today() }
    var range by remember { mutableStateOf(EntriesRange.Days30) }
    var filter by remember { mutableStateOf(EntriesFilter(from = today.minusDays(29), to = today)) }
    var shown by remember { mutableIntStateOf(PAGE) }
    var exported by remember { mutableStateOf<File?>(null) }
    val all = loaded?.getOrNull().orEmpty()
    val filtered = remember(all, filter) { filterEntries(all, filter).sortedByDescending { it.at } }
    val figures = remember(filtered, filter.groups) { computeEntriesDataFigures(filtered, filter.groups, AppTimeZone.zoneId) }
    val venues = remember(all) { all.map { it.venueName }.filter { it.isNotBlank() }.distinct().sorted() }
    val vias = remember(all) { EntryVia.entries.filter { v -> all.any { it.via == v } } }
    val platformContext = LocalPlatformContext.current
    val scope = rememberCoroutineScope()

    fun pickRange(r: EntriesRange) {
        range = r
        shown = PAGE
        filter = when (r) {
            EntriesRange.Tonight -> filter.copy(from = today, to = today)
            EntriesRange.Days7 -> filter.copy(from = today.minusDays(6), to = today)
            EntriesRange.Days30 -> filter.copy(from = today.minusDays(29), to = today)
            EntriesRange.Year -> filter.copy(from = today.minusYears(1).plusDays(1), to = today)
            EntriesRange.All, EntriesRange.Custom -> filter.copy(from = null, to = null)
        }
    }

    val headers = listOf(
        stringResource(Res.string.entries_col_night), stringResource(Res.string.entries_col_time), stringResource(Res.string.entries_col_name),
        stringResource(Res.string.entries_col_group), stringResource(Res.string.entries_col_venue), stringResource(Res.string.entries_col_via),
        stringResource(Res.string.entries_col_people), stringResource(Res.string.entries_col_by), stringResource(Res.string.entries_repeat_tag),
    )
    val groupTags = EntryGroup.entries.associateWith { groupTag(it) }
    val viaNames = EntryVia.entries.associateWith { viaName(it) }
    val title = stringResource(Res.string.entries_data_title)
    val export: () -> Unit = {
        scope.launch {
            runCatching {
                GraphExportBridge.exportTableXlsx(
                    platformContext,
                    fileNamePrefix = "entrees",
                    sheetName = title,
                    headers = headers,
                    rows = filtered.map { e ->
                        listOf(
                            formatEntriesDay(e.day), timeOf(e.at), e.personName, groupTags.getValue(e.historyGroup()), e.venueName,
                            viaNames.getValue(e.via), e.people.toString(), e.byEmail.ifBlank { e.deviceId }, if (e.repeat) "x" else "",
                        )
                    },
                )
            }.onSuccess { exported = it }
        }
    }

    Surface(modifier, color = MaterialTheme.colorScheme.background) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = maxWidth >= 820.dp
            var filtersOpen by remember { mutableStateOf(false) }
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = if (wide) 28.dp else 14.dp, vertical = if (wide) 22.dp else 10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item(key = "header") {
                    if (wide) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            AdminHeaderAction(Icons.AutoMirrored.Filled.ArrowBack, stringResource(Res.string.back), onBack)
                            AdminPageTitle(title, Modifier.weight(1f))
                            AdminHeaderAction(Icons.Default.Refresh, stringResource(Res.string.entries_refresh), { reload++ })
                            AdminDialogButton(stringResource(Res.string.entries_data_export), export, kind = AdminButtonKind.Secondary, icon = Icons.Default.FileDownload, enabled = filtered.isNotEmpty())
                            AdminDialogButton(stringResource(Res.string.entries_data_delete_history), onDeleteHistory, kind = AdminButtonKind.Danger, icon = Icons.Outlined.Delete)
                        }
                    } else {
                        var menu by remember { mutableStateOf(false) }
                        AdminPhoneHeader(
                            title = title,
                            onBack = onBack,
                            backDescription = stringResource(Res.string.back),
                            actions = {
                                Box {
                                    AdminHeaderAction(Icons.Default.MoreVert, title, { menu = true })
                                    AdminMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                        AdminMenuItem(stringResource(Res.string.entries_refresh), { menu = false; reload++ }, icon = Icons.Default.Refresh)
                                        AdminMenuItem(stringResource(Res.string.entries_data_export), { menu = false; export() }, icon = Icons.Default.FileDownload, enabled = filtered.isNotEmpty())
                                        AdminMenuItem(stringResource(Res.string.entries_data_delete_history), { menu = false; onDeleteHistory() }, icon = Icons.Outlined.Delete, danger = true)
                                    }
                                }
                            },
                        )
                    }
                }

                item(key = "filters") {
                    val rangePills: @Composable () -> Unit = {
                        listOf(
                            EntriesRange.Tonight to Res.string.entries_range_tonight,
                            EntriesRange.Days7 to Res.string.entries_range_7,
                            EntriesRange.Days30 to Res.string.entries_range_30,
                            EntriesRange.Year to Res.string.entries_range_year,
                            EntriesRange.All to Res.string.entries_range_all,
                        ).forEach { (r, label) -> AdminFilterPill(stringResource(label), range == r, { pickRange(r) }) }
                    }
                    val groupPills: @Composable () -> Unit = {
                        AdminFilterPill(stringResource(Res.string.entries_filter_everyone), filter.groups.isEmpty(), { filter = filter.copy(groups = emptySet()); shown = PAGE })
                        EntryGroup.entries.forEach { g ->
                            AdminFilterPill(
                                groupLabel(g),
                                g in filter.groups,
                                {
                                    filter = filter.copy(groups = if (g in filter.groups) filter.groups - g else filter.groups + g)
                                    shown = PAGE
                                },
                                leading = { Box(Modifier.size(9.dp).clip(RoundedCornerShape(3.dp)).background(groupColor(g))) },
                            )
                        }
                    }
                    val dates: @Composable () -> Unit = {
                        EntriesDateButton(stringResource(Res.string.entries_filter_from), filter.from) { d ->
                            range = EntriesRange.Custom
                            filter = filter.copy(from = d, to = filter.to?.takeIf { it >= d } ?: filter.to)
                            shown = PAGE
                        }
                        EntriesDateButton(stringResource(Res.string.entries_filter_to), filter.to) { d ->
                            range = EntriesRange.Custom
                            filter = filter.copy(to = d, from = filter.from?.takeIf { it <= d } ?: filter.from)
                            shown = PAGE
                        }
                    }
                    val allVenues = stringResource(Res.string.entries_filter_all_venues)
                    val allVia = stringResource(Res.string.entries_filter_all_via)
                    val pickers: @Composable () -> Unit = {
                        PillPicker(
                            label = stringResource(Res.string.entries_filter_venue),
                            value = filter.venue ?: allVenues,
                            options = listOf<String?>(null) + venues,
                            optionLabel = { it ?: allVenues },
                            onPick = { filter = filter.copy(venue = it); shown = PAGE },
                            prefix = stringResource(Res.string.entries_filter_venue),
                        )
                        PillPicker(
                            label = stringResource(Res.string.entries_filter_via),
                            value = filter.via?.let { viaNames.getValue(it) } ?: allVia,
                            options = listOf<EntryVia?>(null) + vias,
                            optionLabel = { it?.let { v -> viaNames.getValue(v) } ?: allVia },
                            onPick = { filter = filter.copy(via = it); shown = PAGE },
                            prefix = stringResource(Res.string.entries_filter_via),
                        )
                    }
                    val repeats: @Composable () -> Unit = {
                        AdminFilterPill(stringResource(Res.string.entries_filter_hide_repeats), filter.hideRepeats, { filter = filter.copy(hideRepeats = !filter.hideRepeats); shown = PAGE })
                    }
                    val search: @Composable (Modifier) -> Unit = { m ->
                        PillSearchField(filter.query, { filter = filter.copy(query = it); shown = PAGE }, stringResource(Res.string.entries_filter_search), m)
                    }
                    if (wide) {
                        GlassCard(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    dates()
                                    Spacer(Modifier.width(6.dp))
                                    rangePills()
                                    Spacer(Modifier.width(6.dp))
                                    pickers()
                                }
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    groupPills()
                                    repeats()
                                    search(Modifier.widthIn(min = 240.dp, max = 320.dp))
                                }
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                search(Modifier.weight(1f))
                                val active = listOfNotNull(filter.venue, filter.via, filter.hideRepeats.takeIf { it }, (range == EntriesRange.Custom).takeIf { it }).size
                                AdminFilterPill(
                                    stringResource(Res.string.entries_filter_button),
                                    filtersOpen,
                                    { filtersOpen = !filtersOpen },
                                    count = active.takeIf { it > 0 },
                                    leading = { Icon(Icons.Default.Tune, null, Modifier.size(16.dp)) },
                                )
                            }
                            if (filtersOpen) {
                                GlassCard(Modifier.fillMaxWidth(), shape = AdminShapes.row) {
                                    FlowRow(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        dates()
                                        pickers()
                                        repeats()
                                    }
                                }
                            }
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { rangePills() }
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { groupPills() }
                        }
                    }
                }

                val result = loaded
                when {
                    result == null -> item(key = "loading") { EntriesNote(stringResource(Res.string.entries_loading)) }
                    result.isFailure -> item(key = "failed") {
                        EntriesNote(stringResource(Res.string.entries_load_failed, result.exceptionOrNull()?.message.orEmpty()), error = true)
                    }
                    else -> {
                        item(key = "figures") { EntriesFiguresRow(figures, wide) }
                        if (figures.bars.isNotEmpty()) item(key = "chart") { EntriesBarsCard(figures.bars, filter.groups) }
                        item(key = "history-title") {
                            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(stringResource(Res.string.entries_history_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                Text(stringResource(Res.string.entries_history_list_count, filtered.size), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        if (filtered.isEmpty()) {
                            item(key = "empty") { EntriesNote(stringResource(Res.string.entries_empty)) }
                        } else {
                            val page = filtered.take(shown)
                            if (wide) {
                                item(key = "table-head") { EntriesTableHead(headers) }
                                items(page, key = { "${it.orgId}/${it.id}" }) { e -> EntriesTableRow(e, groupTags, viaNames) }
                            } else {
                                page.groupBy { it.day }.forEach { (day, rows) ->
                                    item(key = "night-$day") { AdminSectionLabel(nightTitle(day), Modifier.padding(top = 6.dp)) }
                                    items(rows, key = { "${it.orgId}/${it.id}" }) { e -> EntriesPhoneRow(e, groupTags, viaNames) }
                                }
                            }
                            if (filtered.size > shown) {
                                item(key = "more") {
                                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                        AdminDialogButton(stringResource(Res.string.entries_more, minOf(PAGE, filtered.size - shown)), { shown += PAGE }, kind = AdminButtonKind.Secondary)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    exported?.let { file ->
        ExportedFilePreviewDialog(file = file, exportType = ExportType.XLSX, title = title, onDismiss = { exported = null })
    }
}

@Composable
private fun EntriesNote(text: String, error: Boolean = false) {
    GlassCard(Modifier.fillMaxWidth(), shape = AdminShapes.row) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 20.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EntriesDateButton(label: String, value: LocalDate?, onPick: (LocalDate) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(
        Modifier
            .clip(AdminShapes.pill)
            .background(adminFieldColor())
            .clickable { open = true }
            .height(40.dp)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(Icons.Default.CalendarToday, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value?.format(entriesDayFormat) ?: "…", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
    if (open) {
        val state = rememberDatePickerState(initialSelectedDateMillis = (value ?: LocalDate.now()).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        EventDatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                    open = false
                }) { Text(stringResource(Res.string.ok)) }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text(stringResource(Res.string.cancel)) } },
        ) { DatePicker(state = state) }
    }
}

@Composable
private fun EntriesFigure(title: String, value: String, sub: String, modifier: Modifier) {
    GlassCard(modifier) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(value, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
        }
    }
}

@Composable
private fun EntriesFiguresRow(f: EntriesDataFigures, wide: Boolean) {
    val people: @Composable (Modifier) -> Unit = { m -> EntriesFigure(stringResource(Res.string.entries_fig_people), "${f.people}", stringResource(Res.string.entries_fig_people_sub, f.nights, f.perNight), m) }
    val distinct: @Composable (Modifier) -> Unit = { m -> EntriesFigure(stringResource(Res.string.entries_fig_distinct), "${f.distinctPeople}", stringResource(Res.string.entries_fig_distinct_sub), m) }
    val plus: @Composable (Modifier) -> Unit = { m -> EntriesFigure(stringResource(Res.string.stats_entries_plus_one), "${f.plusOnes}", stringResource(Res.string.entries_fig_plus_ones_sub, "${f.accompaniedPercent} %"), m) }
    val peak: @Composable (Modifier) -> Unit = { m ->
        val h = f.peakHour
        EntriesFigure(
            stringResource(Res.string.entries_fig_peak),
            if (h == null) "–" else "%02d h".format(h),
            if (h == null) "" else stringResource(Res.string.entries_fig_peak_sub, "${f.peakHourPercent} %", "%02d h".format(h), "%02d h".format((h + 1) % 24)),
            m,
        )
    }
    if (wide) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            people(Modifier.weight(1f)); distinct(Modifier.weight(1f)); plus(Modifier.weight(1f)); peak(Modifier.weight(1f))
            EntriesSplitCard(f, Modifier.weight(1.6f))
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { people(Modifier.weight(1f)); distinct(Modifier.weight(1f)) }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { plus(Modifier.weight(1f)); peak(Modifier.weight(1f)) }
            EntriesSplitCard(f, Modifier.fillMaxWidth())
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EntriesSplitCard(f: EntriesDataFigures, modifier: Modifier) {
    GlassCard(modifier) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(Res.string.entries_fig_split), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val total = f.people.coerceAtLeast(1)
            Row(Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(6.dp)).background(adminFieldColor())) {
                EntryGroup.entries.forEach { g ->
                    val n = f.byGroup[g] ?: 0
                    if (n > 0) Box(Modifier.weight(n.toFloat() / total).fillMaxSize().background(groupColor(g)))
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                EntryGroup.entries.forEach { g ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.size(9.dp).clip(RoundedCornerShape(3.dp)).background(groupColor(g)))
                        Text("${groupLabel(g)} ${f.byGroup[g] ?: 0}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun EntriesBarsCard(bars: List<EntriesDataBar>, groups: Set<EntryGroup>) {
    GlassCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(Res.string.stats_entries_per_night), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text(stringResource(Res.string.entries_chart_follows), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            val max = bars.maxOf { it.total }.coerceAtLeast(1)
            val order = EntryGroup.entries.filter { groups.isEmpty() || it in groups }
            val baseline = MaterialTheme.colorScheme.outlineVariant
            Canvas(Modifier.fillMaxWidth().height(130.dp)) {
                val slot = size.width / bars.size
                val barWidth = (slot * 0.62f).coerceAtMost(56.dp.toPx())
                drawLine(baseline, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 1.dp.toPx())
                bars.forEachIndexed { i, bar ->
                    var top = size.height
                    val left = i * slot + (slot - barWidth) / 2
                    order.forEach { g ->
                        val n = bar.people[g] ?: 0
                        if (n > 0) {
                            val h = n.toFloat() / max * (size.height - 4.dp.toPx())
                            drawRoundRect(groupColor(g), Offset(left, top - h), Size(barWidth, h), CornerRadius(3.dp.toPx()))
                            top -= h
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth()) {
                Text(formatEntriesDay(bars.first().start.toString()), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                if (bars.size > 1) Text(formatEntriesDay(bars.last().start.toString()), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

private val tableWeights = listOf(1.1f, 0.7f, 2.2f, 1.2f, 1.4f, 1.1f, 0.8f, 1.4f, 1f)

@Composable
private fun EntriesTableHead(headers: List<String>) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp)) {
        headers.forEachIndexed { i, h ->
            Text(
                if (i == headers.lastIndex) "" else h,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                modifier = Modifier.weight(tableWeights[i]),
            )
        }
    }
}

@Composable
private fun GroupTag(group: EntryGroup, text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        modifier = Modifier.clip(AdminShapes.pill).background(groupColor(group).copy(alpha = 0.28f)).padding(horizontal = 9.dp, vertical = 3.dp),
    )
}

@Composable
private fun RepeatTag() {
    Text(
        stringResource(Res.string.entries_repeat_tag),
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        modifier = Modifier.clip(AdminShapes.pill).background(adminFieldColor()).padding(horizontal = 9.dp, vertical = 3.dp),
    )
}

@Composable
private fun EntriesTableRow(e: EntryRecord, tags: Map<EntryGroup, String>, vias: Map<EntryVia, String>) {
    val group = e.historyGroup()
    Column {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            val cell = MaterialTheme.typography.bodyMedium
            Text(nightLabel(e.day), style = cell, maxLines = 1, modifier = Modifier.weight(tableWeights[0]))
            Text(timeOf(e.at), style = cell, maxLines = 1, modifier = Modifier.weight(tableWeights[1]))
            Text(e.personName, style = cell, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(tableWeights[2]))
            Box(Modifier.weight(tableWeights[3])) { GroupTag(group, tags.getValue(group)) }
            Text(e.venueName, style = cell, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(tableWeights[4]))
            Text(vias.getValue(e.via), style = cell, maxLines = 1, modifier = Modifier.weight(tableWeights[5]))
            Text("${e.people}", style = cell, maxLines = 1, modifier = Modifier.weight(tableWeights[6]))
            Text(validatedBy(e), style = cell, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(tableWeights[7]))
            Box(Modifier.weight(tableWeights[8])) { if (e.repeat) RepeatTag() }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    }
}

@Composable
private fun EntriesPhoneRow(e: EntryRecord, tags: Map<EntryGroup, String>, vias: Map<EntryVia, String>) {
    val group = e.historyGroup()
    GlassCard(Modifier.fillMaxWidth(), shape = AdminShapes.row) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(38.dp).clip(CircleShape).background(groupColor(group).copy(alpha = 0.28f)), contentAlignment = Alignment.Center) {
                Text(if (e.kind == EntryKind.FRIEND) "+1" else initials(e.personName), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            }
            Column(Modifier.weight(1f)) {
                Text(e.personName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val details = listOf(e.venueName, vias.getValue(e.via)).filter { it.isNotBlank() }.joinToString(" · ")
                Text(details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(timeOf(e.at), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                if (e.repeat) RepeatTag() else GroupTag(group, tags.getValue(group))
            }
        }
    }
}

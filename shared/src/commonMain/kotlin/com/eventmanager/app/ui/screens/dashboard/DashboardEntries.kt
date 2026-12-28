package com.eventmanager.app.ui.screens.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Percent
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.models.EntryVia
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.*
import com.eventmanager.app.ui.components.BarExportItem
import com.eventmanager.app.ui.components.DataPoint
import com.eventmanager.app.ui.components.DistributionExportRow
import com.eventmanager.app.ui.components.ExportLoadingDialog
import com.eventmanager.app.ui.components.ExportOptionsDialog
import com.eventmanager.app.ui.components.ExportType
import com.eventmanager.app.ui.components.ExportedFilePreviewDialog
import com.eventmanager.app.ui.components.GraphCardWithExport
import com.eventmanager.app.ui.components.GraphExportBridge
import com.eventmanager.app.ui.components.GraphLoadingPlaceholder
import com.eventmanager.app.ui.components.GraphExportType
import com.eventmanager.app.ui.components.GraphSeriesExport
import com.eventmanager.app.ui.components.PieSlice
import com.eventmanager.app.ui.components.PosHighlightCard
import com.eventmanager.app.ui.components.SlicePalette
import com.eventmanager.app.ui.components.StatsCard
import com.eventmanager.app.ui.components.StatsGroup
import com.eventmanager.app.ui.components.StatsLegend
import com.eventmanager.app.ui.components.StatsPieCard
import com.eventmanager.app.ui.components.TimePeriod
import com.eventmanager.app.ui.components.formatGraphDateLabel
import com.eventmanager.app.ui.components.formatPct
import com.eventmanager.app.ui.components.rememberStatsDraw
import com.eventmanager.app.ui.components.statsAxisColor
import com.eventmanager.app.ui.components.statsAxisFont
import com.eventmanager.app.ui.components.statsAxisWidth
import com.eventmanager.app.ui.components.statsHeaderRoom
import com.eventmanager.app.ui.components.statsPlotHeight
import com.eventmanager.app.ui.components.statsShowsDescription
import com.eventmanager.app.ui.components.statsTitleStyle
import com.eventmanager.app.ui.components.toHourGraphPoints
import com.eventmanager.app.ui.screens.billetterie.BilleterieDotColors
import com.eventmanager.app.ui.utils.GuestListDefaultZoneId
import java.io.File
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

/*
 * The "Entrées" section of the statistics: the entries record over the chosen period (Firebase
 * only, the section is hidden on Sheets). Same cards, enlarged view and export as the other sections.
 */

/** Where the entries of the period are: loading, not readable, or counted. */
internal sealed interface EntriesLoad {
    data object Loading : EntriesLoad
    data object Failed : EntriesLoad
    class Ready(val stats: EntriesStats) : EntriesLoad
}

/** The chapters of the section, for "Aller à". Loading, failure and an empty period are one chapter with one card. */
internal fun entriesChapters(load: EntriesLoad, isPhone: Boolean, now: Long): List<Chapter> =
    when (load) {
        EntriesLoad.Loading -> listOf(Chapter(Res.string.stats_section_entries) { GraphLoadingPlaceholder(isPhone = isPhone, cardCount = 2) })
        EntriesLoad.Failed -> listOf(Chapter(Res.string.stats_section_entries) { EntriesMessageCard(stringResource(Res.string.stats_entries_failed), isPhone) })
        is EntriesLoad.Ready -> {
            val stats = load.stats
            if (stats.isEmpty) {
                listOf(Chapter(Res.string.stats_section_entries) { EntriesMessageCard(stringResource(Res.string.stats_entries_empty), isPhone) })
            } else {
                listOf(
                    Chapter(Res.string.stats_entries_toc_nights) {
                        StatsGroup {
                            EntriesNightsCard(stats, isPhone, now)
                            EntriesPresenceCard(stats, isPhone, now)
                        }
                    },
                    Chapter(Res.string.stats_entries_toc_plus_ones) {
                        StatsGroup {
                            EntriesPlusOnesCard(stats, isPhone, now)
                            EntriesAccompaniedCard(stats, isPhone, now)
                        }
                    },
                    Chapter(Res.string.stats_entries_toc_arrivals) {
                        StatsGroup {
                            EntriesHoursCard(stats, isPhone)
                            EntriesViaCard(stats, isPhone)
                        }
                    },
                    Chapter(Res.string.stats_entries_toc_regulars) { EntriesRegularsCard(stats, isPhone) },
                ).filter { it.title.key != Res.string.stats_entries_toc_regulars.key || stats.regulars.isNotEmpty() }
            }
        }
    }

private fun stepPeriod(step: EntriesStep): TimePeriod = when (step) {
    EntriesStep.Night -> TimePeriod.ONE_MONTH
    EntriesStep.Week -> TimePeriod.SIX_MONTHS
    EntriesStep.Month -> TimePeriod.ONE_YEAR
}

private fun dayMillis(day: java.time.LocalDate): Long = day.atTime(12, 0).atZone(GuestListDefaultZoneId).toInstant().toEpochMilli()


/** The groups in drawing order (bottom of the bar first), with their name and colour. */
@Composable
private fun entryGroups(): List<Triple<EntryGroup, String, Color>> = listOf(
    Triple(EntryGroup.Volunteers, stringResource(Res.string.billetterie_filter_volunteers), BilleterieDotColors.Volunteer),
    Triple(EntryGroup.Permanent, stringResource(Res.string.billetterie_filter_permanent), BilleterieDotColors.Permanent),
    Triple(EntryGroup.Temporary, stringResource(Res.string.billetterie_filter_temporary), BilleterieDotColors.Temporary),
    Triple(EntryGroup.PlusOne, stringResource(Res.string.stats_entries_plus_one), BilleterieDotColors.PlusOne),
)

@Composable
private fun cardColors(isPhone: Boolean) = CardDefaults.cardColors(
    containerColor = if (isPhone) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceContainerLow,
)

@Composable
private fun cardElevation(isPhone: Boolean) = CardDefaults.cardElevation(defaultElevation = if (isPhone) 2.dp else 4.dp)

/** The export dialogs of a card; the returned action opens the format choice. */
@Composable
private fun rememberEntriesExport(title: String, make: suspend (ExportType) -> File): () -> Unit {
    var choosing by remember { mutableStateOf(false) }
    var running by remember { mutableStateOf<ExportType?>(null) }
    var done by remember { mutableStateOf<Pair<File, ExportType>?>(null) }
    val current by rememberUpdatedState(make)
    LaunchedEffect(running) {
        val type = running ?: return@LaunchedEffect
        val file = try {
            withContext(Dispatchers.IO) { current(type) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
        if (file != null) done = file to type
        running = null
    }
    if (choosing) {
        ExportOptionsDialog(
            onDismiss = { choosing = false },
            onExportXLSX = { choosing = false; running = ExportType.XLSX },
            onExportJPG = { choosing = false; running = ExportType.JPG },
        )
    }
    done?.let { (file, type) -> ExportedFilePreviewDialog(file = file, exportType = type, title = title, onDismiss = { done = null }) }
    if (running != null) ExportLoadingDialog()
    return { choosing = true }
}

@Composable
private fun CardHeader(title: String, description: String, isPhone: Boolean) {
    Text(title, statsHeaderRoom(), style = statsTitleStyle(isPhone), fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
    if (statsShowsDescription()) {
        Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** A card with only a line of text: the empty period, or entries that could not be read. */
@Composable
private fun EntriesMessageCard(text: String, isPhone: Boolean) {
    PosHighlightCard(
        title = stringResource(Res.string.stats_section_entries),
        icon = Icons.Default.QrCodeScanner,
        isPhone = isPhone,
        value = null,
        subtitle = null,
        emptyText = text,
    )
}

/**
 * Entrées par soirée: one bar per night (week, month), stacked by group. Pointing at a bar (or
 * touching it) shows its date and its people above the plot; otherwise the line gives the period total.
 */
@Composable
private fun EntriesNightsCard(stats: EntriesStats, isPhone: Boolean, now: Long) {
    val title = stringResource(Res.string.stats_entries_per_night)
    val description = stringResource(Res.string.stats_entries_per_night_info)
    val groups = entryGroups()
    val buckets = stats.buckets
    val period = stepPeriod(stats.step)
    val stamps = remember(buckets) { buckets.map { dayMillis(it.start) } }
    val labels = remember(stamps, period, now) {
        val format = formatGraphDateLabel(period, stamps.firstOrNull() ?: now, now)
        stamps.map(format)
    }
    val shownGroups = groups.filter { (g, _, _) -> buckets.any { (it.people[g] ?: 0) > 0 } }
    val maxTotal = (buckets.maxOfOrNull { it.total } ?: 0).coerceAtLeast(1)
    var hovered by remember(buckets) { mutableStateOf<Int?>(null) }
    val draw = rememberStatsDraw(buckets)
    val plot = statsPlotHeight(if (isPhone) 200.dp else 240.dp)

    val platformContext = LocalPlatformContext.current
    val density = LocalDensity.current
    val totalName = stringResource(Res.string.total)
    val export = rememberEntriesExport(title) { type ->
        val series = shownGroups.map { (g, name, color) ->
            GraphSeriesExport(name, buckets.mapIndexed { i, b -> DataPoint(labels[i], (b.people[g] ?: 0).toFloat(), stamps[i]) }, colorArgb = color.toArgb())
        } + GraphSeriesExport(totalName, buckets.mapIndexed { i, b -> DataPoint(labels[i], b.total.toFloat(), stamps[i]) })
        GraphExportBridge.exportLineGraph(platformContext, title, series, period, density, if (type == ExportType.XLSX) GraphExportType.XLSX else GraphExportType.JPG)
    }

    StatsCard(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        shape = RoundedCornerShape(16.dp),
        colors = cardColors(isPhone),
        elevation = cardElevation(isPhone),
        title = title,
        info = description,
        onExport = export,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(if (isPhone) 16.dp else 20.dp).padding(vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            CardHeader(title, description, isPhone)
            val index = hovered?.takeIf { it in buckets.indices }
            val readout = if (index == null) {
                entriesPeopleText(buckets.sumOf { it.total })
            } else {
                val pick = buckets[index]
                val parts = shownGroups.mapNotNull { (g, name, _) -> (pick.people[g] ?: 0).takeIf { it > 0 }?.let { "$name $it" } }
                (listOf(labels[index], entriesPeopleText(pick.total)) + parts).joinToString(" · ")
            }
            Text(readout, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(Modifier.fillMaxWidth().height(plot), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Column(
                    Modifier.width(statsAxisWidth()).fillMaxHeight().padding(end = 4.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.End,
                ) {
                    listOf(maxTotal.toString(), if (maxTotal % 2 == 0) "${maxTotal / 2}" else "", "0").forEach {
                        Text(it, style = MaterialTheme.typography.labelSmall, color = statsAxisColor(), fontSize = statsAxisFont(), maxLines = 1)
                    }
                }
                val gap = if (buckets.size > 20) 2.dp else 5.dp
                Row(
                    Modifier.weight(1f).fillMaxHeight().pointerInput(buckets) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                val at = event.changes.firstOrNull()?.position
                                hovered = if (event.type == PointerEventType.Exit || at == null || size.width <= 0) {
                                    null
                                } else {
                                    ((at.x / size.width) * buckets.size).toInt().coerceIn(0, buckets.lastIndex)
                                }
                            }
                        }
                    },
                    horizontalArrangement = Arrangement.spacedBy(gap),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    val progress = draw()
                    buckets.forEachIndexed { i, bucket ->
                        val dim = hovered != null && hovered != i
                        Column(
                            Modifier.weight(1f).clip(RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp)),
                            verticalArrangement = Arrangement.Bottom,
                        ) {
                            shownGroups.asReversed().forEach { (g, _, color) ->
                                val n = bucket.people[g] ?: 0
                                if (n > 0) {
                                    Box(
                                        Modifier.fillMaxWidth()
                                            .height(plot * (n.toFloat() / maxTotal * progress))
                                            .background(if (dim) color.copy(alpha = 0.4f) else color),
                                    )
                                }
                            }
                        }
                    }
                }
            }
            BarDates(labels, Modifier.padding(start = statsAxisWidth() + 4.dp))
            StatsLegend {
                shownGroups.forEach { (_, name, color) ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(Modifier.size(8.dp).background(color, CircleShape))
                        Text(name, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                }
            }
        }
    }
}

/** Up to six dates under the bars, each centred below its own bar. */
@Composable
private fun BarDates(labels: List<String>, modifier: Modifier) {
    if (labels.isEmpty()) return
    val shown = if (labels.size <= 6) labels.indices.toList() else (0..5).map { it * labels.lastIndex / 5 }.distinct()
    Layout(
        content = {
            shown.forEach { Text(labels[it], style = MaterialTheme.typography.labelSmall, color = statsAxisColor(), fontSize = statsAxisFont(), maxLines = 1) }
        },
        modifier = modifier.fillMaxWidth(),
    ) { measurables, constraints ->
        val placeables = measurables.map { it.measure(Constraints()) }
        val width = constraints.maxWidth
        layout(width, placeables.maxOfOrNull { it.height } ?: 0) {
            placeables.forEachIndexed { k, label ->
                val center = width * (shown[k] + 0.5f) / labels.size
                label.place((center - label.width / 2f).roundToInt().coerceIn(0, (width - label.width).coerceAtLeast(0)), 0)
            }
        }
    }
}

/** Présence des listes temporaires: a line of one point per night; a single night is shown as its figure. */
@Composable
private fun EntriesPresenceCard(stats: EntriesStats, isPhone: Boolean, now: Long) {
    val title = stringResource(Res.string.stats_entries_temporary_presence)
    val description = stringResource(Res.string.stats_entries_temporary_presence_info)
    val presence = stats.presence
    if (presence.isEmpty()) return
    if (presence.size == 1) {
        val night = presence.single()
        PosHighlightCard(
            title = title,
            icon = Icons.Default.Percent,
            isPhone = isPhone,
            value = "${night.percent.roundToInt()}%",
            subtitle = "${night.entered} / ${night.expected}",
            emptyText = "",
            info = description,
        )
        return
    }
    val points = remember(presence, now) {
        val stamps = presence.map { dayMillis(it.day) }
        val format = formatGraphDateLabel(TimePeriod.ONE_MONTH, stamps.first(), now)
        presence.mapIndexed { i, p -> DataPoint(format(stamps[i]), p.percent, stamps[i]) }
    }
    GraphCardWithExport(
        title = title,
        icon = Icons.Default.Percent,
        dataPoints = points,
        timePeriod = TimePeriod.ONE_MONTH,
        isPhone = isPhone,
        valueFormatter = { "${it.roundToInt()}%" },
        description = description,
        valueCap = 100f,
    )
}

/** +1 par soirée: how many +1 came in each night; a single night is shown as its figure. */
@Composable
private fun EntriesPlusOnesCard(stats: EntriesStats, isPhone: Boolean, now: Long) {
    val title = stringResource(Res.string.stats_entries_plus_ones)
    val description = stringResource(Res.string.stats_entries_plus_ones_info)
    val nights = stats.companions
    if (nights.isEmpty()) return
    if (nights.size == 1) {
        PosHighlightCard(
            title = title,
            icon = Icons.Default.PersonAdd,
            isPhone = isPhone,
            value = nights.single().plusOnes.toString(),
            subtitle = null,
            emptyText = "",
            info = description,
        )
        return
    }
    val points = remember(nights, now) {
        val stamps = nights.map { dayMillis(it.day) }
        val format = formatGraphDateLabel(TimePeriod.ONE_MONTH, stamps.first(), now)
        nights.mapIndexed { i, n -> DataPoint(format(stamps[i]), n.plusOnes.toFloat(), stamps[i]) }
    }
    GraphCardWithExport(
        title = title,
        icon = Icons.Default.PersonAdd,
        dataPoints = points,
        timePeriod = TimePeriod.ONE_MONTH,
        isPhone = isPhone,
        description = description,
    )
}

/**
 * Accompagné·e·s: the share of people let in who came with at least one +1, over the period with the
 * +1 per accompanied person, then per night when there are several.
 */
@Composable
private fun EntriesAccompaniedCard(stats: EntriesStats, isPhone: Boolean, now: Long) {
    val title = stringResource(Res.string.stats_entries_accompanied)
    val description = stringResource(Res.string.stats_entries_accompanied_info)
    val nights = stats.companions.filter { it.hosts > 0 }
    if (nights.isEmpty()) return
    val total = remember(nights) { nights.summary() }
    PosHighlightCard(
        title = title,
        icon = Icons.Default.Percent,
        isPhone = isPhone,
        value = "${total.percent.roundToInt()}%",
        subtitle = stringResource(
            Res.string.stats_entries_accompanied_detail,
            total.accompanied,
            total.hosts,
            String.format(java.util.Locale.getDefault(), "%.1f", total.average),
        ),
        emptyText = "",
        info = description,
    )
    if (nights.size < 2) return
    val points = remember(nights, now) {
        val stamps = nights.map { dayMillis(it.day) }
        val format = formatGraphDateLabel(TimePeriod.ONE_MONTH, stamps.first(), now)
        nights.mapIndexed { i, n -> DataPoint(format(stamps[i]), n.percent, stamps[i]) }
    }
    GraphCardWithExport(
        title = stringResource(Res.string.stats_entries_accompanied_per_night),
        icon = Icons.Default.Percent,
        dataPoints = points,
        timePeriod = TimePeriod.ONE_MONTH,
        isPhone = isPhone,
        valueFormatter = { "${it.roundToInt()}%" },
        description = description,
        valueCap = 100f,
    )
}

/** Heures d'arrivée: people by hour, 18h to 6h, as the POS peak hours. */
@Composable
private fun EntriesHoursCard(stats: EntriesStats, isPhone: Boolean) {
    val points = remember(stats.hours) { stats.hours.toHourGraphPoints() }
    if (points.size < 2) return
    GraphCardWithExport(
        title = stringResource(Res.string.stats_entries_hours),
        icon = Icons.Default.AccessTime,
        dataPoints = points,
        timePeriod = TimePeriod.ONE_WEEK,
        isPhone = isPhone,
        description = stringResource(Res.string.stats_entries_hours_info),
    )
}

@Composable
private fun viaLabel(via: EntryVia): String = stringResource(
    when (via) {
        EntryVia.QR -> Res.string.stats_entries_via_qr
        EntryVia.NFC -> Res.string.stats_entries_via_nfc
        EntryVia.PORTAL_QR -> Res.string.stats_entries_via_portal
        EntryVia.GUEST_LIST -> Res.string.stats_entries_via_list
        EntryVia.SEARCH -> Res.string.stats_entries_via_search
    },
)

/** Moyen d'entrée: the share of every pass by the way the person was found. */
@Composable
private fun EntriesViaCard(stats: EntriesStats, isPhone: Boolean) {
    val total = stats.via.sumOf { it.second }.coerceAtLeast(1)
    val names = EntryVia.entries.associateWith { viaLabel(it) }
    val slices = stats.via.mapIndexed { i, (via, count) ->
        val pct = count * 100f / total
        PieSlice(label = names.getValue(via), percentage = pct, color = SlicePalette[i % SlicePalette.size], detail = "$count (${formatPct(pct)})", count = count)
    }
    StatsPieCard(
        title = stringResource(Res.string.stats_entries_via),
        icon = Icons.Default.QrCodeScanner,
        slices = slices,
        isPhone = isPhone,
        emptyText = stringResource(Res.string.stats_entries_empty),
        description = stringResource(Res.string.stats_entries_via_info),
    )
}

/** Habitué·e·s: the ten people with the most nights, full names, with a bar for their count. */
@Composable
private fun EntriesRegularsCard(stats: EntriesStats, isPhone: Boolean) {
    val title = stringResource(Res.string.stats_entries_toc_regulars)
    val description = stringResource(Res.string.stats_entries_regulars_info)
    val regulars = stats.regulars
    if (regulars.isEmpty()) return
    val most = regulars.maxOf { it.nights }.coerceAtLeast(1)
    val nights = stats.nights.coerceAtLeast(1)
    val color = MaterialTheme.colorScheme.primary
    val platformContext = LocalPlatformContext.current
    val draw = rememberStatsDraw(regulars)
    val export = rememberEntriesExport(title) { type ->
        if (type == ExportType.XLSX) {
            GraphExportBridge.exportDistributionXlsx(
                platformContext = platformContext,
                fileNamePrefix = "habitues",
                sheetName = title.take(31),
                title = title,
                firstColumnHeader = title,
                rows = regulars.map { DistributionExportRow(it.name, it.nights, it.nights * 100f / nights) },
            )
        } else {
            GraphExportBridge.exportBarChartJpg(
                platformContext = platformContext,
                title = title,
                bars = regulars.map { BarExportItem(it.name, it.nights.toFloat(), it.nights, color.toArgb()) },
            )
        }
    }
    StatsCard(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        shape = RoundedCornerShape(16.dp),
        colors = cardColors(isPhone),
        elevation = cardElevation(isPhone),
        title = title,
        info = description,
        onExport = export,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(if (isPhone) 16.dp else 20.dp).padding(vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CardHeader(title, description, isPhone)
            Text(
                stringResource(Res.string.stats_entries_toc_nights),
                Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                maxLines = 1,
            )
            val progress = draw()
            regulars.forEachIndexed { i, regular ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("${i + 1}", Modifier.width(20.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(regular.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(color.copy(alpha = 0.15f))) {
                            Box(Modifier.fillMaxWidth(regular.nights.toFloat() / most * progress).fillMaxHeight().background(color))
                        }
                    }
                    Text("${regular.nights}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }
    }
}

/** "1 personne" or "N personnes". */
@Composable
private fun entriesPeopleText(count: Int): String =
    if (count == 1) stringResource(Res.string.stats_entries_people_one) else stringResource(Res.string.stats_entries_people, count)

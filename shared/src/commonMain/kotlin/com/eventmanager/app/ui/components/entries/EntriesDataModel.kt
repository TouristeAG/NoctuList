package com.eventmanager.app.ui.components.entries

import com.eventmanager.app.data.models.EntryKind
import com.eventmanager.app.data.models.EntryRecord
import com.eventmanager.app.data.models.EntryVia
import com.eventmanager.app.ui.screens.dashboard.EntryGroup
import com.eventmanager.app.ui.screens.dashboard.entryGroup
import com.eventmanager.app.ui.screens.dashboard.entryGroupSplit
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/** The filters of "Données d'entrées". Empty [groups] = everyone; null dates = no bound. */
internal data class EntriesFilter(
    val from: LocalDate? = null,
    val to: LocalDate? = null,
    val groups: Set<EntryGroup> = emptySet(),
    val venue: String? = null,
    val via: EntryVia? = null,
    val query: String = "",
    val hideRepeats: Boolean = false,
)

/** The group an entry is filed under in the history: its main person's ([EntryKind.FRIEND] = +1). */
internal fun EntryRecord.historyGroup(): EntryGroup = entryGroup(kind)

internal fun filterEntries(entries: List<EntryRecord>, filter: EntriesFilter): List<EntryRecord> {
    val from = filter.from?.toString()
    val to = filter.to?.toString()
    val query = filter.query.trim()
    return entries.filter { e ->
        (from == null || e.day >= from) &&
            (to == null || e.day <= to) &&
            (filter.groups.isEmpty() || e.historyGroup() in filter.groups ||
                (EntryGroup.PlusOne in filter.groups && e.people > 1)) &&
            (filter.venue == null || e.venueName == filter.venue) &&
            (filter.via == null || e.via == filter.via) &&
            (query.isEmpty() || e.personName.contains(query, ignoreCase = true)) &&
            (!filter.hideRepeats || !e.repeat)
    }
}

/** One bar of the chart: a night, or a week or a month over a long range. */
internal data class EntriesDataBar(val start: LocalDate, val people: Map<EntryGroup, Int>) {
    val total: Int get() = people.values.sum()
}

/** The figures on top of the page, for the filtered entries. Second passes never count as people. */
internal data class EntriesDataFigures(
    val people: Int,
    val nights: Int,
    val distinctPeople: Int,
    val plusOnes: Int,
    /** Share of the people let in (not counting +1) who brought at least one +1, 0..100. */
    val accompaniedPercent: Int,
    /** The hour most people came in (0..23), with its share 0..100; null without entries. */
    val peakHour: Int?,
    val peakHourPercent: Int,
    val byGroup: Map<EntryGroup, Int>,
    val bars: List<EntriesDataBar>,
) {
    val perNight: Int get() = if (nights == 0) 0 else Math.round(people.toFloat() / nights)
}

internal fun computeEntriesDataFigures(
    entries: List<EntryRecord>,
    groups: Set<EntryGroup>,
    zone: ZoneId,
    maxBars: Int = 40,
): EntriesDataFigures {
    val firstPasses = entries.filter { !it.repeat }
    fun split(e: EntryRecord) = entryGroupSplit(e).filter { groups.isEmpty() || it.first in groups }
    val byGroup = EntryGroup.entries.associateWith { 0 }.toMutableMap()
    firstPasses.forEach { e -> split(e).forEach { (g, n) -> byGroup[g] = byGroup.getValue(g) + n } }
    val people = byGroup.values.sum()
    val hosts = firstPasses.filter { it.kind != EntryKind.FRIEND }
    val friendsOf = firstPasses.filter { it.kind == EntryKind.FRIEND }.map { it.day to it.personId }.toSet()
    val hostKeys = hosts.map { it.day to it.personId }.toSet()
    val accompanied = hostKeys.count { key -> key in friendsOf || hosts.any { it.day == key.first && it.personId == key.second && it.people > 1 } }
    val hours = IntArray(24)
    firstPasses.forEach { e ->
        val n = split(e).sumOf { it.second }
        if (n > 0) hours[Instant.ofEpochMilli(e.at).atZone(zone).hour] += n
    }
    val peak = hours.indices.maxByOrNull { hours[it] }?.takeIf { hours[it] > 0 }
    return EntriesDataFigures(
        people = people,
        nights = firstPasses.map { it.day }.distinct().size,
        distinctPeople = hosts.map { it.personId }.distinct().size,
        plusOnes = byGroup.getValue(EntryGroup.PlusOne),
        accompaniedPercent = if (hostKeys.isEmpty()) 0 else Math.round(accompanied * 100f / hostKeys.size),
        peakHour = peak,
        peakHourPercent = if (peak == null || people == 0) 0 else Math.round(hours[peak] * 100f / people),
        byGroup = byGroup,
        bars = entriesBars(firstPasses, ::split, maxBars),
    )
}

/** Night bars, or weeks then months when there would be more than [maxBars]. Only nights with entries. */
private fun entriesBars(
    entries: List<EntryRecord>,
    split: (EntryRecord) -> List<Pair<EntryGroup, Int>>,
    maxBars: Int,
): List<EntriesDataBar> {
    val days = entries.mapNotNull { runCatching { LocalDate.parse(it.day) }.getOrNull() }
    if (days.isEmpty()) return emptyList()
    val nights = days.distinct().size
    val first = days.min()
    val last = days.max()
    val weeks = ChronoUnit.WEEKS.between(first, last) + 1
    val bucket: (LocalDate) -> LocalDate = when {
        nights <= maxBars -> { d -> d }
        weeks <= maxBars -> { d -> d.with(TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY)) }
        else -> { d -> d.withDayOfMonth(1) }
    }
    val bars = sortedMapOf<LocalDate, MutableMap<EntryGroup, Int>>()
    entries.forEach { e ->
        val day = runCatching { LocalDate.parse(e.day) }.getOrNull() ?: return@forEach
        val target = bars.getOrPut(bucket(day)) { mutableMapOf() }
        split(e).forEach { (g, n) -> target[g] = (target[g] ?: 0) + n }
    }
    return bars.map { (start, people) -> EntriesDataBar(start, people) }
}

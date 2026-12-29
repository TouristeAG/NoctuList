package com.eventmanager.app.ui.screens.dashboard

import com.eventmanager.app.data.models.EntryKind
import com.eventmanager.app.data.models.EntryRecord
import com.eventmanager.app.data.models.EntryVia
import com.eventmanager.app.data.models.Guest
import com.eventmanager.app.data.utils.PosDashboardStats
import com.eventmanager.app.data.utils.PosHourPoint
import com.eventmanager.app.ui.components.TimePeriod
import com.eventmanager.app.data.entries.entryPersonId
import com.eventmanager.app.data.models.temporaryEntryValidated
import com.eventmanager.app.ui.screens.billetterie.isAllowancePlusOne
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/*
 * The figures of the "Entrées" statistics, from the entries record (Firebase only). Everything is
 * counted in people ([EntryRecord.people]), and a second pass of the same night (repeat) adds nobody,
 * as on the Billetterie homes. Only "Moyen d'entrée" counts every pass at the door, repeats too.
 */

/**
 * The four groups of the charts. A [EntryKind.VOLUNTEER_GUEST] is the volunteer let in through
 * their benefit row of the Guest List (person id = the volunteer), so it counts with the volunteers.
 * [PlusOne] is every companion: a volunteer's friend, and the +n who came in with anyone.
 */
internal enum class EntryGroup { Volunteers, Permanent, Temporary, PlusOne }

/** The group of the entry's main person; a [EntryKind.FRIEND] entry is all companions. */
internal fun entryGroup(kind: EntryKind): EntryGroup = when (kind) {
    EntryKind.VOLUNTEER, EntryKind.VOLUNTEER_GUEST -> EntryGroup.Volunteers
    EntryKind.PERMANENT_GUEST -> EntryGroup.Permanent
    EntryKind.TEMPORARY_GUEST -> EntryGroup.Temporary
    EntryKind.FRIEND -> EntryGroup.PlusOne
}

/**
 * The people of one entry by group: the main person in their own group and the others (people - 1)
 * as +1; a friend entry is all +1. A list guest in with 3 people is 1 Permanent·e and 2 +1.
 */
internal fun entryGroupSplit(entry: EntryRecord): List<Pair<EntryGroup, Int>> {
    val people = entry.people.coerceAtLeast(1)
    val main = entryGroup(entry.kind)
    return if (main == EntryGroup.PlusOne || people == 1) {
        listOf(main to people)
    } else {
        listOf(main to 1, EntryGroup.PlusOne to people - 1)
    }
}

/** What one bar of "Entrées par soirée" covers: a night, or a week or a month on long periods. */
internal enum class EntriesStep { Night, Week, Month }

/** One bar: the night (or first day of the week / month) [start] and its people by group. */
internal data class EntriesBucket(val start: LocalDate, val people: Map<EntryGroup, Int>) {
    val total: Int get() = people.values.sum()
}

/** One of the "Habitué·e·s": [nights] with an entry in the period. */
internal data class EntriesRegular(val personId: String, val name: String, val nights: Int)

/** One night of "Présence des listes temporaires": [entered] temporary guests of that night out of the [expected] invited. */
internal data class EntriesPresence(val day: LocalDate, val entered: Int, val expected: Int) {
    val percent: Float get() = if (expected <= 0) 0f else (entered * 100f / expected).coerceIn(0f, 100f)
}

/**
 * The +1 of one night: [hosts] people let in (the +1 left out), [accompanied] of them came with at
 * least one +1, [plusOnes] +1 came in that night, [accompaniedPlusOnes] of them with those hosts.
 */
internal data class EntriesCompanions(
    val day: LocalDate,
    val hosts: Int,
    val accompanied: Int,
    val plusOnes: Int,
    val accompaniedPlusOnes: Int,
) {
    val percent: Float get() = if (hosts <= 0) 0f else (accompanied * 100f / hosts).coerceIn(0f, 100f)
}

/** The +1 figures of the whole period: share of people accompanied and +1 per accompanied person. */
internal class EntriesCompanionsSummary(val hosts: Int, val accompanied: Int, val plusOnes: Int, val accompaniedPlusOnes: Int) {
    val percent: Float get() = if (hosts <= 0) 0f else (accompanied * 100f / hosts).coerceIn(0f, 100f)
    val average: Float get() = if (accompanied <= 0) 0f else accompaniedPlusOnes.toFloat() / accompanied
}

internal fun List<EntriesCompanions>.summary(): EntriesCompanionsSummary =
    EntriesCompanionsSummary(sumOf { it.hosts }, sumOf { it.accompanied }, sumOf { it.plusOnes }, sumOf { it.accompaniedPlusOnes })

internal class EntriesStats(
    val passes: Int,
    /** Nights with at least one entry. */
    val nights: Int,
    val step: EntriesStep,
    val buckets: List<EntriesBucket>,
    val hours: List<PosHourPoint>,
    val via: List<Pair<EntryVia, Int>>,
    val regulars: List<EntriesRegular>,
    val presence: List<EntriesPresence>,
    /** Per night with an entry: the +1 and who brought them. */
    val companions: List<EntriesCompanions> = emptyList(),
) {
    val isEmpty: Boolean get() = passes == 0
}

/** The first night the period covers; [TimePeriod.MAX] reaches back to before the record existed. */
internal fun entriesFromDay(period: TimePeriod, today: LocalDate): LocalDate =
    if (period.days <= 0L) LocalDate.of(2000, 1, 1) else today.minusDays(period.days - 1)

/** A night per bar up to a month, then a week per bar up to six months, then a month per bar. */
internal fun entriesStep(from: LocalDate, to: LocalDate): EntriesStep {
    val days = ChronoUnit.DAYS.between(from, to) + 1
    return when {
        days <= 31 -> EntriesStep.Night
        days <= 186 -> EntriesStep.Week
        else -> EntriesStep.Month
    }
}

private fun bucketStart(day: LocalDate, step: EntriesStep): LocalDate = when (step) {
    EntriesStep.Night -> day
    EntriesStep.Week -> day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    EntriesStep.Month -> day.withDayOfMonth(1)
}

private fun nextBucket(start: LocalDate, step: EntriesStep): LocalDate = when (step) {
    EntriesStep.Night -> start.plusDays(1)
    EntriesStep.Week -> start.plusWeeks(1)
    EntriesStep.Month -> start.plusMonths(1)
}

/**
 * Every figure of the section. [entries] are those of the nights [from] to [to]. From [guests] only
 * the temporary guests are used: each is dated on its own night, so their presence is true history.
 */
internal fun computeEntriesStats(
    entries: List<EntryRecord>,
    guests: List<Guest>,
    zone: ZoneId,
    from: LocalDate,
    to: LocalDate,
): EntriesStats {
    val byDay = entries.mapNotNull { e -> runCatching { LocalDate.parse(e.day) }.getOrNull()?.let { it to e } }
        .filter { (day, _) -> !day.isBefore(from) && !day.isAfter(to) }
    if (byDay.isEmpty()) {
        return EntriesStats(0, 0, EntriesStep.Night, emptyList(), emptyList(), emptyList(), emptyList(), emptyList())
    }
    val first = byDay.minOf { it.first }
    val last = byDay.maxOf { it.first }
    // The bars follow the nights that have entries, so a long period with a few recent nights still shows nights.
    val step = entriesStep(first, last)
    val firstPasses = byDay.filter { !it.second.repeat }

    // Entrées par soirée: nights with an entry only; on weeks and months every bar between the first and the last.
    val sums = firstPasses.groupBy { bucketStart(it.first, step) }.mapValues { (_, list) ->
        list.flatMap { entryGroupSplit(it.second) }.groupBy({ it.first }, { it.second }).mapValues { (_, l) -> l.sum() }
    }
    val buckets = if (step == EntriesStep.Night) {
        sums.keys.sorted().map { EntriesBucket(it, sums.getValue(it)) }
    } else {
        generateSequence(bucketStart(first, step)) { nextBucket(it, step) }
            .takeWhile { !it.isAfter(last) }
            .map { EntriesBucket(it, sums[it].orEmpty()) }
            .toList()
    }

    // Heures d'arrivée: the POS peak hours axis, 18h to 5h.
    val hourCounts = IntArray(24)
    firstPasses.forEach { (_, e) -> hourCounts[Instant.ofEpochMilli(e.at).atZone(zone).hour] += e.people.coerceAtLeast(1) }
    val hours = PosDashboardStats.PEAK_HOURS.map { PosHourPoint(it, hourCounts[it].toDouble()) }

    // Moyen d'entrée: every pass, only the ways that occur.
    // A +1 of a person's +n was not looked up: it has the host's way in, so it is left out.
    val viaCounts = byDay.filter { !it.second.isAllowancePlusOne }.groupingBy { it.second.via }.eachCount()
    val via = EntryVia.entries.mapNotNull { v -> viaCounts[v]?.takeIf { it > 0 }?.let { v to it } }

    // Habitué·e·s: nights with an entry per person; friends are not the volunteer who brought them.
    val regulars = byDay.asSequence()
        .filter { it.second.kind != EntryKind.FRIEND && it.second.personId.isNotBlank() }
        .groupBy { it.second.personId }
        .map { (id, list) ->
            val name = list.sortedByDescending { it.second.at }.firstNotNullOfOrNull { it.second.personName.trim().ifBlank { null } }.orEmpty()
            EntriesRegular(id, name, list.map { it.first }.distinct().size)
        }
        .filter { it.name.isNotBlank() }
        .sortedWith(compareByDescending<EntriesRegular> { it.nights }.thenBy { it.name.lowercase() })
        .take(10)

    // Présence des listes temporaires: per night, the temporary guests invited for it and those who came in
    // (a TEMPORARY entry that night, or validated by an old app version). Nights without a temporary list are left out.
    val temporaryIn = byDay.asSequence()
        .filter { it.second.kind == EntryKind.TEMPORARY_GUEST && it.second.personId.isNotBlank() }
        .map { it.first to it.second.personId }
        .toSet()
    val presence = guests.asSequence()
        .filter { it.isTemporaryGuest }
        .mapNotNull { g -> g.temporaryEventDate?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }?.let { it to g } }
        .filter { (day, _) -> !day.isBefore(from) && !day.isAfter(to) }
        .groupBy({ it.first }, { it.second })
        .toSortedMap()
        .map { (day, list) ->
            val entered = list.count { g -> g.temporaryEntryValidated || (day to entryPersonId(g, null)) in temporaryIn }
            EntriesPresence(day, entered, list.size)
        }

    // +1: per night, the companions (a friend entry, the people - 1 of an older entry) and the share of
    // people let in who brought at least one, each +1 counted with the person who brought them.
    val companions = firstPasses.groupBy({ it.first }, { it.second }).toSortedMap().map { (day, list) ->
        val hostIds = list.asSequence().filter { it.kind != EntryKind.FRIEND && it.personId.isNotBlank() }.map { it.personId }.toSet()
        val byHost = mutableMapOf<String, Int>()
        var plusOnes = 0
        list.forEach { e ->
            val n = if (e.kind == EntryKind.FRIEND) e.people.coerceAtLeast(1) else e.people.coerceAtLeast(1) - 1
            if (n > 0) {
                plusOnes += n
                byHost[e.personId] = (byHost[e.personId] ?: 0) + n
            }
        }
        val accompanied = hostIds.filter { (byHost[it] ?: 0) > 0 }
        EntriesCompanions(day, hostIds.size, accompanied.size, plusOnes, accompanied.sumOf { byHost.getValue(it) })
    }

    return EntriesStats(byDay.size, byDay.map { it.first }.distinct().size, step, buckets, hours, via, regulars, presence, companions)
}

package com.eventmanager.app.data.entries

import com.eventmanager.app.data.models.EntryKind
import com.eventmanager.app.data.models.EntryReason
import com.eventmanager.app.data.models.EntryRecord
import com.eventmanager.app.data.models.EntryVia
import com.eventmanager.app.ui.components.entries.EntriesFilter
import com.eventmanager.app.ui.components.entries.computeEntriesDataFigures
import com.eventmanager.app.ui.components.entries.filterEntries
import com.eventmanager.app.ui.screens.dashboard.EntryGroup
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class EntriesHistoryTest {
    private val today = LocalDate.parse("2026-12-28")

    private fun entry(
        id: String,
        day: String,
        person: String = "p$id",
        kind: EntryKind = EntryKind.PERMANENT_GUEST,
        people: Int = 1,
        repeat: Boolean = false,
        hour: Int = 23,
        venue: String = "Le Romandie",
        via: EntryVia = EntryVia.QR,
        name: String = "Camille Rochat",
    ) = EntryRecord(
        id = id, orgId = "org", day = day,
        at = LocalDate.parse(day).atTime(hour, 0).toInstant(ZoneOffset.UTC).toEpochMilli(),
        kind = kind, personId = person, personName = name, people = people,
        reason = EntryReason.GUEST_LIST, via = via, venueName = venue, repeat = repeat,
    )

    @Test
    fun deleteAllTakesEverything() {
        val all = listOf(entry("1", "2020-01-01"), entry("2", "2026-12-28"))
        assertEquals(all, entriesOlderThan(all, null, today))
    }

    @Test
    fun deleteOlderThanOneYearKeepsTheLastYear() {
        val old = entry("1", "2025-12-27")
        val edge = entry("2", "2025-12-28")
        val recent = entry("3", "2026-06-01")
        assertEquals(listOf(old), entriesOlderThan(listOf(old, edge, recent), EntriesAge.YEAR_1, today))
    }

    @Test
    fun oneWeekAndMonthsCount() {
        assertEquals(LocalDate.parse("2026-12-21"), EntriesAge.WEEK_1.firstKeptDay(today))
        assertEquals(LocalDate.parse("2026-09-28"), EntriesAge.MONTH_3.firstKeptDay(today))
        assertEquals(LocalDate.parse("2016-12-28"), EntriesAge.YEAR_10.firstKeptDay(today))
    }

    @Test
    fun retentionParsesStoredValues() {
        assertEquals(EntriesAge.YEAR_2, EntriesAge.parse("YEAR_2"))
        assertNull(EntriesAge.parse(EntriesAge.FOREVER))
        assertNull(EntriesAge.parse(""))
        assertEquals(null, EntriesAge.retentionChoices.last())
        assertEquals(null, EntriesAge.deleteSteps.first())
    }

    @Test
    fun personHistoryHoldsTheirCompanions() {
        val own = entry("1", "2026-12-20", person = "vol")
        val friend = entry("2", "2026-12-20", person = "vol", kind = EntryKind.FRIEND)
        val other = entry("3", "2026-12-20", person = "someone")
        assertEquals(listOf(own, friend), entriesOfPeople(listOf(own, friend, other), listOf("vol", " ")))
        assertEquals(emptyList(), entriesOfPeople(listOf(own), emptyList()))
    }

    @Test
    fun filtersCombine() {
        val a = entry("1", "2026-12-20", venue = "Le Romandie", name = "Camille Rochat")
        val b = entry("2", "2026-12-21", venue = "Salle du Bourg", name = "Noah Bernasconi", via = EntryVia.NFC)
        val c = entry("3", "2026-12-21", kind = EntryKind.FRIEND, name = "+1 de Lucas Favre", repeat = true)
        val all = listOf(a, b, c)
        assertEquals(listOf(b, c), filterEntries(all, EntriesFilter(from = LocalDate.parse("2026-12-21"))))
        assertEquals(listOf(b), filterEntries(all, EntriesFilter(venue = "Salle du Bourg")))
        assertEquals(listOf(b), filterEntries(all, EntriesFilter(via = EntryVia.NFC)))
        assertEquals(listOf(a), filterEntries(all, EntriesFilter(query = "rochat")))
        assertEquals(listOf(c), filterEntries(all, EntriesFilter(groups = setOf(EntryGroup.PlusOne))))
        assertEquals(listOf(a, b), filterEntries(all, EntriesFilter(hideRepeats = true)))
    }

    @Test
    fun figuresCountPeopleOnceAndSplitCompanions() {
        val host = entry("1", "2026-12-20", person = "lucas", hour = 0)
        val plusOne = entry("2", "2026-12-20", person = "lucas", kind = EntryKind.FRIEND, hour = 0)
        val oldStyle = entry("3", "2026-12-21", person = "ines", people = 2, kind = EntryKind.VOLUNTEER, hour = 1)
        val alone = entry("4", "2026-12-21", person = "noah", kind = EntryKind.TEMPORARY_GUEST, hour = 0)
        val again = entry("5", "2026-12-21", person = "noah", kind = EntryKind.TEMPORARY_GUEST, repeat = true, hour = 2)
        val f = computeEntriesDataFigures(listOf(host, plusOne, oldStyle, alone, again), emptySet(), ZoneOffset.UTC)
        assertEquals(5, f.people)
        assertEquals(2, f.nights)
        assertEquals(3, f.distinctPeople)
        assertEquals(2, f.plusOnes)
        // lucas and ines came with a +1, noah alone.
        assertEquals(67, f.accompaniedPercent)
        assertEquals(0, f.peakHour)
        assertEquals(mapOf(EntryGroup.Volunteers to 1, EntryGroup.Permanent to 1, EntryGroup.Temporary to 1, EntryGroup.PlusOne to 2), f.byGroup)
        assertEquals(2, f.bars.size)
    }
}

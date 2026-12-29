package com.eventmanager.app.ui.screens.dashboard

import com.eventmanager.app.data.models.EntryKind
import com.eventmanager.app.data.models.EntryReason
import com.eventmanager.app.data.models.EntryRecord
import com.eventmanager.app.data.models.EntryVia
import com.eventmanager.app.data.models.Guest
import com.eventmanager.app.ui.components.TimePeriod
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DashboardEntriesStatsTest {
    private val zone = ZoneId.of("Europe/Zurich")
    private val night = LocalDate.of(2026, 12, 19)
    private var n = 0

    private fun entry(
        day: LocalDate,
        kind: EntryKind,
        person: String,
        people: Int = 1,
        via: EntryVia = EntryVia.QR,
        repeat: Boolean = false,
        hour: Int = 23,
        name: String = "Name $person",
    ): EntryRecord {
        val time = if (hour < 6) day.plusDays(1).atTime(hour, 10) else day.atTime(hour, 10)
        return EntryRecord(
            id = "e${n++}", orgId = "o", day = day.toString(), at = time.atZone(zone).toInstant().toEpochMilli(),
            kind = kind, personId = person, personName = name, people = people, reason = EntryReason.GUEST_LIST, via = via, repeat = repeat,
        )
    }

    private fun stats(entries: List<EntryRecord>, guests: List<Guest> = emptyList(), from: LocalDate = night.minusDays(6), to: LocalDate = night) =
        computeEntriesStats(entries, guests, zone, from, to)

    @Test
    fun nightsAreStackedInPeopleByGroupWithoutRepeats() {
        val s = stats(
            listOf(
                entry(night, EntryKind.VOLUNTEER, "v1", people = 2),
                entry(night, EntryKind.VOLUNTEER_GUEST, "v2"),
                entry(night, EntryKind.FRIEND, "v1"),
                entry(night, EntryKind.PERMANENT_GUEST, "g1", people = 3),
                entry(night, EntryKind.PERMANENT_GUEST, "g1", people = 3, repeat = true),
                entry(night.minusDays(1), EntryKind.TEMPORARY_GUEST, "t1", people = 2),
            ),
        )
        assertEquals(EntriesStep.Night, s.step)
        assertEquals(listOf(night.minusDays(1), night), s.buckets.map { it.start })
        val tonight = s.buckets.last()
        // The main person in their group, every companion as +1: v1 with 2 people is 1 + 1, the
        // friend is +1, g1 with 3 people is 1 Permanent·e and 2 +1.
        assertEquals(2, tonight.people[EntryGroup.Volunteers])
        assertEquals(4, tonight.people[EntryGroup.PlusOne])
        assertEquals(1, tonight.people[EntryGroup.Permanent])
        assertEquals(7, tonight.total)
        assertEquals(1, s.buckets.first().people[EntryGroup.Temporary])
        assertEquals(1, s.buckets.first().people[EntryGroup.PlusOne])
        assertEquals(2, s.buckets.first().total)
        assertEquals(6, s.passes)
        assertEquals(2, s.nights)
    }

    @Test
    fun arrivalHoursFollowThePeakHoursAxis() {
        val s = stats(
            listOf(
                entry(night, EntryKind.PERMANENT_GUEST, "g1", people = 2, hour = 23),
                entry(night, EntryKind.PERMANENT_GUEST, "g2", hour = 2),
                entry(night, EntryKind.PERMANENT_GUEST, "g2", hour = 3, repeat = true),
                entry(night, EntryKind.PERMANENT_GUEST, "g3", hour = 12),
            ),
        )
        assertEquals(listOf(18, 19, 20, 21, 22, 23, 0, 1, 2, 3, 4, 5), s.hours.map { it.hour })
        assertEquals(2.0, s.hours.first { it.hour == 23 }.value)
        assertEquals(1.0, s.hours.first { it.hour == 2 }.value)
        assertEquals(0.0, s.hours.first { it.hour == 3 }.value)
        assertEquals(3.0, s.hours.sumOf { it.value })
    }

    @Test
    fun waysInCountEveryPassAndOnlyThoseThatOccur() {
        val s = stats(
            listOf(
                entry(night, EntryKind.VOLUNTEER, "v1", via = EntryVia.NFC),
                entry(night, EntryKind.VOLUNTEER, "v1", via = EntryVia.NFC, repeat = true),
                entry(night, EntryKind.PERMANENT_GUEST, "g1", via = EntryVia.GUEST_LIST),
                entry(night, EntryKind.PERMANENT_GUEST, "g2", via = EntryVia.SEARCH),
            ),
        )
        assertEquals(listOf(EntryVia.NFC to 2, EntryVia.SEARCH to 1, EntryVia.GUEST_LIST to 1), s.via)
    }

    @Test
    fun regularsCountNightsNotPassesAndLeaveFriendsOut() {
        val entries = buildList {
            (0L..2L).forEach { add(entry(night.minusDays(it), EntryKind.VOLUNTEER, "v1", name = "Léa Martin")) }
            add(entry(night, EntryKind.VOLUNTEER, "v1", repeat = true, name = "Léa Martin"))
            add(entry(night, EntryKind.FRIEND, "v9"))
            add(entry(night, EntryKind.FRIEND, "v9"))
            (0L..1L).forEach { add(entry(night.minusDays(it), EntryKind.PERMANENT_GUEST, "g1", name = "Tom Roux")) }
            (0L..1L).forEach { add(entry(night.minusDays(it), EntryKind.PERMANENT_GUEST, "g0", name = "Ana Blanc")) }
            (1..12).forEach { add(entry(night, EntryKind.PERMANENT_GUEST, "p$it", name = "Zed $it")) }
        }
        val s = stats(entries)
        assertEquals(10, s.regulars.size)
        assertEquals(EntriesRegular("v1", "Léa Martin", 3), s.regulars[0])
        assertEquals(listOf("Ana Blanc", "Tom Roux"), s.regulars.subList(1, 3).map { it.name })
        assertTrue(s.regulars.none { it.personId == "v9" })
    }

    @Test
    fun regularsKeepTheLatestName() {
        val s = stats(
            listOf(
                entry(night.minusDays(1), EntryKind.VOLUNTEER, "v1", name = "Lea M."),
                entry(night, EntryKind.VOLUNTEER, "v1", name = "Léa Martin"),
            ),
        )
        assertEquals("Léa Martin", s.regulars.single().name)
    }

    private fun temporary(id: String, day: LocalDate, validated: Boolean = false) = Guest(
        nanoId = id, name = "Temp $id", invitations = 1, venueName = "Groove", isTemporaryGuest = true,
        temporaryEventDate = day.atTime(21, 0).atZone(zone).toInstant().toEpochMilli(),
        temporaryEntryValidatedAt = if (validated) 1L else 0L,
    )

    @Test
    fun temporaryPresenceIsWhoCameInOutOfWhoWasInvitedThatNight() {
        val guests = listOf(
            temporary("t1", night),
            temporary("t2", night),
            temporary("t3", night, validated = true),
            temporary("t4", night),
            temporary("t5", night.minusDays(2)),
            temporary("old", night.minusDays(40), validated = true),
            Guest(nanoId = "g1", name = "Ana", invitations = 1, venueName = "Groove"),
        )
        val s = stats(
            listOf(
                entry(night, EntryKind.TEMPORARY_GUEST, "t1", people = 2),
                entry(night, EntryKind.TEMPORARY_GUEST, "t1", people = 2, repeat = true),
                // An entry on another night does not count for this one.
                entry(night.minusDays(1), EntryKind.TEMPORARY_GUEST, "t2"),
                entry(night, EntryKind.PERMANENT_GUEST, "g1", people = 2),
            ),
            guests,
        )
        assertEquals(listOf(night.minusDays(2), night), s.presence.map { it.day })
        val tonight = s.presence.last()
        assertEquals(2, tonight.entered)
        assertEquals(4, tonight.expected)
        assertEquals(50f, tonight.percent)
        assertEquals(0, s.presence.first().entered)
        assertEquals(1, s.presence.first().expected)
    }

    @Test
    fun temporaryPresenceSkipsNightsWithoutATemporaryList() {
        val s = stats(listOf(entry(night, EntryKind.VOLUNTEER, "v1")), listOf(Guest(nanoId = "g1", name = "Ana", invitations = 1, venueName = "Groove")))
        assertTrue(s.presence.isEmpty())
    }

    @Test
    fun longSpansGoByWeekThenByMonthWithEmptyBarsBetween() {
        assertEquals(EntriesStep.Night, entriesStep(night.minusDays(30), night))
        assertEquals(EntriesStep.Week, entriesStep(night.minusDays(59), night))
        assertEquals(EntriesStep.Month, entriesStep(night.minusDays(364), night))

        val s = stats(
            listOf(
                entry(night.minusDays(50), EntryKind.VOLUNTEER, "v1"),
                entry(night, EntryKind.VOLUNTEER, "v1", people = 2),
            ),
            from = night.minusDays(179),
        )
        // The bars cover the nights that have entries in the period, so 51 days go by week.
        assertEquals(EntriesStep.Week, s.step)
        assertEquals(listOf(1, 0, 0, 0, 0, 0, 0, 2), s.buckets.map { it.total })
        assertTrue(s.buckets.all { it.start.dayOfWeek == java.time.DayOfWeek.MONDAY })
    }

    @Test
    fun allTimeStepFollowsTheFirstEntryNotTheStartOfTheRecordRange() {
        val from = entriesFromDay(TimePeriod.MAX, night)
        assertEquals(LocalDate.of(2000, 1, 1), from)
        val s = stats(listOf(entry(night.minusDays(3), EntryKind.VOLUNTEER, "v1"), entry(night, EntryKind.VOLUNTEER, "v2")), from = from)
        assertEquals(EntriesStep.Night, s.step)
    }

    @Test
    fun periodStartAndEmptyPeriod() {
        assertEquals(night.minusDays(6), entriesFromDay(TimePeriod.ONE_WEEK, night))
        assertEquals(night.minusDays(29), entriesFromDay(TimePeriod.ONE_MONTH, night))
        val s = stats(listOf(entry(night.minusDays(20), EntryKind.VOLUNTEER, "v1")))
        assertTrue(s.isEmpty)
        assertTrue(s.buckets.isEmpty())
        assertTrue(stats(emptyList()).isEmpty)
    }

    @Test
    fun volunteerGuestCountsWithVolunteers() {
        assertEquals(EntryGroup.Volunteers, entryGroup(EntryKind.VOLUNTEER_GUEST))
        assertEquals(EntryGroup.PlusOne, entryGroup(EntryKind.FRIEND))
    }

    @Test
    fun anEntrySplitsIntoItsPersonAndItsPlusOnes() {
        assertEquals(listOf(EntryGroup.Permanent to 1, EntryGroup.PlusOne to 2), entryGroupSplit(entry(night, EntryKind.PERMANENT_GUEST, "g1", people = 3)))
        assertEquals(listOf(EntryGroup.Temporary to 1), entryGroupSplit(entry(night, EntryKind.TEMPORARY_GUEST, "t1")))
        assertEquals(listOf(EntryGroup.PlusOne to 1), entryGroupSplit(entry(night, EntryKind.FRIEND, "v1")))
    }

    @Test
    fun plusOnesAndAccompaniedPeoplePerNight() {
        val s = stats(
            listOf(
                entry(night, EntryKind.VOLUNTEER, "v1"),
                entry(night, EntryKind.FRIEND, "v1"),
                entry(night, EntryKind.FRIEND, "v1"),
                entry(night, EntryKind.PERMANENT_GUEST, "g1", people = 2),
                entry(night, EntryKind.PERMANENT_GUEST, "g2"),
                entry(night, EntryKind.PERMANENT_GUEST, "g3"),
                entry(night, EntryKind.PERMANENT_GUEST, "g3", repeat = true),
                entry(night.minusDays(1), EntryKind.TEMPORARY_GUEST, "t1"),
            ),
        )
        assertEquals(listOf(night.minusDays(1), night), s.companions.map { it.day })
        val tonight = s.companions.last()
        assertEquals(4, tonight.hosts)
        assertEquals(2, tonight.accompanied)
        assertEquals(3, tonight.plusOnes)
        assertEquals(50f, tonight.percent)
        val before = s.companions.first()
        assertEquals(1, before.hosts)
        assertEquals(0, before.accompanied)
        assertEquals(0f, before.percent)
        val total = s.companions.summary()
        assertEquals(5, total.hosts)
        assertEquals(2, total.accompanied)
        assertEquals(1.5f, total.average)
        assertEquals(40f, total.percent)
    }
}

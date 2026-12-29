package com.eventmanager.app.ui.screens.billetterie

import com.eventmanager.app.data.models.EntryKind
import com.eventmanager.app.data.models.EntryReason
import com.eventmanager.app.data.models.EntryRecord
import com.eventmanager.app.data.models.EntryVia
import com.eventmanager.app.data.models.Guest
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals

class BilleterieTonightEntriesTest {
    private val zone = ZoneId.of("Europe/Zurich")
    private val today = LocalDate.of(2026, 12, 28)

    private fun entry(id: String, personId: String, kind: EntryKind, people: Int, at: Long, day: String = today.toString(), repeat: Boolean = false) =
        EntryRecord(
            id = id, orgId = "o1", day = day, at = at, kind = kind, personId = personId, personName = personId,
            people = people, reason = EntryReason.GUEST_LIST, via = EntryVia.QR, repeat = repeat,
        )

    private val benefitRow = Guest(name = "Luca", invitations = 1, isVolunteerBenefit = true, volunteerId = "vol1", venueName = "Club", firebaseOrgId = "o1")
    private val permanent = Guest(nanoId = "g1", name = "Ana", invitations = 2, venueName = "Club", firebaseOrgId = "o1")
    private val permanent2 = Guest(nanoId = "g2", name = "Bo", invitations = 0, venueName = "Club", firebaseOrgId = "o1")

    @Test
    fun tonightEntriesAreNewestFirstAndOnlyTonight() {
        val list = billeterieEntriesOfTonight(
            listOf(
                entry("a", "g1", EntryKind.PERMANENT_GUEST, 1, at = 10),
                entry("b", "vol1", EntryKind.VOLUNTEER, 1, at = 30),
                entry("c", "g2", EntryKind.PERMANENT_GUEST, 1, at = 50, day = "2026-12-27"),
            ),
            today,
        )
        assertEquals(listOf("b", "a"), list.map { it.id })
    }

    @Test
    fun figuresAreCountedInPeopleOnBothSides() {
        val tonight = listOf(
            entry("a", "vol1", EntryKind.VOLUNTEER, 2, at = 40),
            entry("b", "vol1", EntryKind.FRIEND, 1, at = 30),
            entry("c", "g1", EntryKind.PERMANENT_GUEST, 3, at = 20),
            entry("d", "g1", EntryKind.PERMANENT_GUEST, 3, at = 10, repeat = true),
            entry("e", "someone-else", EntryKind.VOLUNTEER, 1, at = 5),
        )
        // Expected: Luca + 1, Ana + 2, Bo = 6 people: 1 volunteer, 2 permanent, 3 +1.
        val all = billeterieEntriesFigures(listOf(benefitRow, permanent, permanent2), tonight, zone, today)
        assertEquals(2 + 1 + 3 + 1, all.people)
        // A walk-in raises its group: the total is the sum of the groups shown, never below who is in.
        assertEquals(8, all.onList)
        assertEquals(all.onList, all.volunteers + all.permanent + all.temporary + all.plusOne)
        // Each entry is one person of its group, its other people and the friend are +1.
        assertEquals(2, all.volunteersIn)
        assertEquals(2, all.volunteers)
        assertEquals(1, all.permanentIn)
        assertEquals(2, all.permanent)
        assertEquals(4, all.plusOneIn)
        assertEquals(4, all.plusOne)
        assertEquals(3, all.plusOnePlanned)
        assertEquals(all.people, all.volunteersIn + all.permanentIn + all.temporaryIn + all.plusOneIn)

        // A chosen venue: only the people of that list count.
        val listed = billeterieEntriesFigures(listOf(benefitRow, permanent, permanent2), tonight, zone, today, onlyListed = true)
        assertEquals(2 + 1 + 3, listed.people)
        assertEquals(7, listed.onList)
        assertEquals(1, listed.volunteersIn)
        assertEquals(1, listed.volunteers)
        assertEquals(4, listed.plusOneIn)
    }

    @Test
    fun friendsAreNotTheirOwnEntry() {
        val ids = billeterieEnteredIds(listOf(entry("b", "vol1", EntryKind.FRIEND, 1, at = 30)))
        assertEquals(emptySet(), ids)
    }
}

package com.eventmanager.app.ui.screens.billetterie

import com.eventmanager.app.data.models.EntryKind
import com.eventmanager.app.data.models.EntryReason
import com.eventmanager.app.data.models.EntryRecord
import com.eventmanager.app.data.models.EntryVia
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FicheEntryTest {
    private fun rec(
        at: Long,
        kind: EntryKind = EntryKind.VOLUNTEER,
        reason: EntryReason = EntryReason.FREE_ENTRY,
        person: String = "v1",
        day: String = "2026-12-28",
        people: Int = 1,
        jobId: String? = null,
    ) = EntryRecord(
        id = "e$at", orgId = "o", day = day, at = at, kind = kind, personId = person, personName = "Léa Martin",
        people = people, reason = reason, via = EntryVia.GUEST_LIST, jobId = jobId,
    )

    @Test
    fun lastOwnEntryOfTheNightIsKept() {
        val entries = listOf(
            rec(100),
            rec(300, kind = EntryKind.FRIEND, reason = EntryReason.PLUS_ONE),
            rec(200, reason = EntryReason.UNIQUE_ENTRY, people = 3),
            rec(400, person = "other"),
            rec(500, day = "2026-12-27"),
        )
        val e = ficheEntryOf(entries, "v1", "2026-12-28")!!
        assertEquals(200, e.at)
        assertEquals(3, e.people)
        assertTrue(e.unique)
        assertNull(ficheEntryOf(entries, "nobody", "2026-12-28"))
        assertNull(ficheEntryOf(entries, "", "2026-12-28"))
    }

    @Test
    fun friendsAreListedOldestFirst() {
        val entries = listOf(
            rec(300, kind = EntryKind.FRIEND, reason = EntryReason.PLUS_ONE, jobId = "job1"),
            rec(100),
            rec(250, kind = EntryKind.FRIEND, reason = EntryReason.PLUS_ONE, jobId = "job1"),
            rec(260, kind = EntryKind.FRIEND, reason = EntryReason.PLUS_ONE, day = "2026-12-27", jobId = "job1"),
            // A +1 of the allowed +n has no job: not a friend let in with a single entry.
            rec(270, kind = EntryKind.FRIEND, reason = EntryReason.PLUS_ONE),
        )
        assertEquals(listOf(250L, 300L), ficheFriendsOf(entries, "v1", "2026-12-28"))
    }

    @Test
    fun plusOnesOfTheAllowanceAreCountedApart() {
        val entries = listOf(
            rec(100),
            rec(200, kind = EntryKind.FRIEND, reason = EntryReason.PLUS_ONE),
            rec(210, kind = EntryKind.FRIEND, reason = EntryReason.PLUS_ONE),
            rec(220, kind = EntryKind.FRIEND, reason = EntryReason.PLUS_ONE, jobId = "job1"),
            rec(230, kind = EntryKind.FRIEND, reason = EntryReason.PLUS_ONE, day = "2026-12-27"),
            rec(240, kind = EntryKind.FRIEND, reason = EntryReason.PLUS_ONE, person = "other"),
        )
        assertEquals(2, plusOnesOf(entries, "v1", "2026-12-28"))
        assertEquals(0, plusOnesOf(entries, "", "2026-12-28"))
    }

    @Test
    fun thePlusOneButtonUsesTheAllowanceFirstThenASingleEntry() {
        assertEquals(PlusOneMode.Allowance, plusOneModeOf(allowed = 2, entered = 1, uniqueLeft = 3))
        assertEquals(PlusOneMode.UniqueEntry, plusOneModeOf(allowed = 2, entered = 2, uniqueLeft = 3))
        assertEquals(PlusOneMode.UniqueEntry, plusOneModeOf(allowed = 0, entered = 0, uniqueLeft = 1))
        assertEquals(PlusOneMode.None, plusOneModeOf(allowed = 1, entered = 1, uniqueLeft = 0))
    }

    @Test
    fun anEnteredVolunteerStaysListedWhileSingleEntriesAreLeft() {
        assertTrue(doorRowListed(entered = false, uniqueLeft = 0, searching = false))
        assertTrue(doorRowListed(entered = true, uniqueLeft = 2, searching = false))
        assertTrue(!doorRowListed(entered = true, uniqueLeft = 0, searching = false))
        assertTrue(doorRowListed(entered = true, uniqueLeft = 0, searching = true))
        // Anyone in with a +1 still to come stays listed too.
        assertTrue(doorRowListed(entered = true, uniqueLeft = 0, searching = false, plusLeft = 1))
    }

    @Test
    fun plusOnesAllowedFollowTheEntryAndTheTicketNight() {
        assertEquals(3, plusOnesAllowed(plus = 3, entryPeople = 1, uniqueEntry = false, ticketTonight = true))
        // An older version recorded the person with 2 of their +n already.
        assertEquals(1, plusOnesAllowed(plus = 3, entryPeople = 3, uniqueEntry = false, ticketTonight = true))
        assertEquals(0, plusOnesAllowed(plus = 3, entryPeople = 1, uniqueEntry = true, ticketTonight = true))
        assertEquals(0, plusOnesAllowed(plus = 3, entryPeople = 1, uniqueEntry = false, ticketTonight = false))
    }

    @Test
    fun anyoneInTonightShowsTheBannerNotTheSwipe() {
        fun state(temp: Boolean = false, validated: Boolean = false, just: Boolean = false, entered: Boolean = false, free: Boolean = false, unique: Int = 0) =
            ficheStateOf(temp, validated, just, entered, free, unique)
        assertEquals(FicheState.Granted, state(free = true))
        assertEquals(FicheState.Entered, state(free = true, entered = true))
        assertEquals(FicheState.Unique, state(unique = 2))
        assertEquals(FicheState.Entered, state(unique = 1, entered = true))
        // The last single entry spent: the person is in, not "no entry".
        assertEquals(FicheState.Entered, state(unique = 0, entered = true))
        assertEquals(FicheState.Refused, state())
        assertEquals(FicheState.Pending, state(temp = true))
        // A temporary guest just validated here is shown in, even before the guest row updates.
        assertEquals(FicheState.JustValidated, state(temp = true, just = true))
        assertEquals(FicheState.Used, state(temp = true, validated = true, entered = true))
    }

    @Test
    fun coverTimeline() {
        val start = coverFrame(0f, motion = true)
        assertEquals(0f, start.reveal); assertEquals(0f, start.disc); assertEquals(0f, start.check); assertEquals(1f, start.alpha)
        val mid = coverFrame(1000f, motion = true)
        assertEquals(1f, mid.reveal); assertEquals(1f, mid.disc); assertEquals(1f, mid.check); assertEquals(1f, mid.text); assertEquals(1f, mid.alpha)
        assertTrue(coverFrame(1500f, motion = true).alpha in 0.01f..0.99f)
        assertEquals(0f, coverFrame(EntryCoverMillis.toFloat(), motion = true).alpha)
        // The disc overshoots a little on its way, like a spring.
        assertTrue((180..560 step 10).any { coverFrame(it.toFloat(), motion = true).disc > 1f })
        // Without motion: all there at once, for the same time, no fade.
        val still = coverFrame(0f, motion = false)
        assertEquals(1f, still.reveal); assertEquals(1f, still.check); assertEquals(1f, still.text); assertEquals(1f, still.alpha)
        assertEquals(1f, coverFrame(1500f, motion = false).alpha)
        assertEquals(0f, coverFrame(EntryCoverMillis.toFloat(), motion = false).alpha)
    }
}

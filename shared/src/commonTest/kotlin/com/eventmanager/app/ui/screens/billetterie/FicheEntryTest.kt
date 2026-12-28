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
    ) = EntryRecord(
        id = "e$at", orgId = "o", day = day, at = at, kind = kind, personId = person, personName = "Léa Martin",
        people = people, reason = reason, via = EntryVia.GUEST_LIST,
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
            rec(300, kind = EntryKind.FRIEND, reason = EntryReason.PLUS_ONE),
            rec(100),
            rec(250, kind = EntryKind.FRIEND, reason = EntryReason.PLUS_ONE),
            rec(260, kind = EntryKind.FRIEND, reason = EntryReason.PLUS_ONE, day = "2026-12-27"),
        )
        assertEquals(listOf(250L, 300L), ficheFriendsOf(entries, "v1", "2026-12-28"))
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

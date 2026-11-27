package com.eventmanager.app.portal

import com.eventmanager.app.data.models.Guest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GuestListCoverageTest {
    private val day = 86_400_000L
    private val now = 1_800_000_000_000L
    private val offset = 8
    private val today = GuestListDays.todayKey(now, offset)

    private fun k(n: Int) = GuestListDays.plusDays(today, n)
    private fun at(n: Int) = GuestListDays.start(k(n))!! + 12 * 3_600_000L

    private fun grant(id: String, from: Int, until: Int = from, venue: String = "", unlimited: Boolean = false, revokedAt: Long = 0L) =
        GuestListGrant(
            id = id, eventDateMillis = at(from), venueName = venue,
            untilDateMillis = if (until == from) 0L else at(until), unlimited = unlimited, revokedAt = revokedAt,
        )

    private fun of(vararg grants: GuestListGrant) = GuestListCoverage.of(grants.toList(), now, offset)

    @Test
    fun pastDaysDropped() {
        val c = of(grant("G1", -3, 1))
        assertEquals(setOf(k(0), k(1)), c.days.keys)
        assertNull(c.on(k(-1)))
        assertEquals(today, c.todayKey)
        assertEquals(k(1), c.lastFiniteKey())
    }

    @Test
    fun allVenuesWinsOverVenue() {
        val c = of(grant("G1", 2, venue = "Groove"), grant("G2", 2))
        val cover = c.on(k(2))!!
        assertTrue(cover.venueNames.isEmpty())
        assertTrue(cover.allows("Terreau"))
        assertEquals("G1", cover.grantId)
    }

    @Test
    fun unionOfVenues() {
        val c = of(grant("U1", 0, venue = "A", unlimited = true), grant("G1", 5, venue = "B"))
        assertEquals(setOf("A", "B"), c.on(k(5))!!.venueNames)
        assertEquals(setOf("A"), c.on(k(6))!!.venueNames)
        assertEquals("U1", c.on(k(5))!!.grantId)
        assertEquals(setOf("A"), c.unlimited!!.venueNames)
        assertNull(c.on(k(-1)))
    }

    @Test
    fun finiteAllVenuesWinsOverUnlimitedVenue() {
        val c = of(grant("U1", 0, venue = "A", unlimited = true), grant("G1", 3))
        assertTrue(c.on(k(3))!!.venueNames.isEmpty())
        assertEquals(setOf("A"), c.on(k(4))!!.venueNames)
    }

    @Test
    fun unlimitedAllVenuesWinsOverFiniteVenue() {
        val c = of(grant("U1", 0, unlimited = true), grant("G1", 3, venue = "B"))
        assertTrue(c.on(k(3))!!.venueNames.isEmpty())
        assertTrue(c.on(k(4))!!.venueNames.isEmpty())
    }

    @Test
    fun venueCompareIgnoresCase() {
        val cover = of(grant("G1", 1, venue = "Groove"), grant("G2", 1, venue = "GROOVE")).on(k(1))!!
        assertEquals(setOf("Groove"), cover.venueNames)
        assertTrue(cover.allows("groove "))
        assertFalse(cover.allows("Terreau"))
        assertFalse(cover.allows(""))
    }

    @Test
    fun revokedGrantIgnored() {
        val c = of(grant("G1", 1, revokedAt = 5L), grant("U1", 0, unlimited = true, revokedAt = 5L))
        assertTrue(c.isEmpty)
        assertNull(c.on(k(1)))
        assertNull(c.lastFiniteKey())
    }

    @Test
    fun gapIsNotCovered() {
        val c = of(grant("G1", 0, 1), grant("G2", 3, 4))
        assertNull(c.on(k(2)))
        assertEquals("G2", c.on(k(3))!!.grantId)
        assertEquals(4, c.days.size)
    }

    @Test
    fun coversGuestOfTheDayAndVenue() {
        val cover = DayCover(setOf("Groove"), "G1")
        val g = Guest(
            nanoId = "A1", name = "Ann", invitations = 0, venueName = "Main",
            isTemporaryGuest = true, temporaryEventDate = at(2), temporaryVenueName = "groove",
        )
        assertTrue(GuestListCoverage.coversGuest(k(2), cover, g))
        assertFalse(GuestListCoverage.coversGuest(k(3), cover, g))
        assertFalse(GuestListCoverage.coversGuest(k(2), DayCover(setOf("Terreau"), "G1"), g))
        assertFalse(GuestListCoverage.coversGuest(k(2), cover, g.copy(isTemporaryGuest = false)))
        assertTrue(GuestListCoverage.coversGuest(k(2), DayCover(emptySet(), "G1"), g.copy(temporaryVenueName = "")))
    }
}

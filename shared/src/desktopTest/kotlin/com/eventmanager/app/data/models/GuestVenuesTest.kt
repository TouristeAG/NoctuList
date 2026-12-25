package com.eventmanager.app.data.models

import com.eventmanager.app.data.remote.MultiOrgMerge
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GuestVenuesTest {
    private val all = listOf("Grand Salon", "Cave", "Terrasse")
    private val permanent = Guest(name = "Léa Martin", invitations = 1, venueName = "BOTH")
    private val temporary = Guest(name = "Noah Keller", invitations = 1, venueName = "BOTH", isTemporaryGuest = true, temporaryArtistName = "Nébula", temporaryEventDate = 1_000L)

    @Test
    fun oneVenueStaysInTheSingleField() {
        val g = permanent.withEntryVenues(listOf("Cave"), all)
        assertEquals("Cave", g.venueName)
        assertEquals("", g.venueNames)
        assertEquals(listOf("Cave"), g.entryVenues())
    }

    @Test
    fun everyVenueIsBoth() {
        val g = permanent.withEntryVenues(all, all)
        assertEquals("BOTH", g.venueName)
        assertEquals("", g.venueNames)
        assertNull(g.entryVenues())
    }

    @Test
    fun severalVenuesKeepThePermissiveFallback() {
        val g = permanent.withEntryVenues(listOf("Grand Salon", "Cave"), all)
        // Older versions only read venueName: they let the person in everywhere.
        assertEquals("BOTH", g.venueName)
        assertEquals(listOf("Grand Salon", "Cave"), g.entryVenues())
        assertEquals("Grand Salon, Cave", g.entryVenueValue())
    }

    @Test
    fun aSingleVenueWinsOverAStaleList() {
        val g = permanent.withEntryVenues(listOf("Grand Salon", "Cave"), all).copy(venueName = "Terrasse")
        assertEquals(listOf("Terrasse"), g.entryVenues())
    }

    @Test
    fun temporaryListVenues() {
        val several = temporary.withListVenues(listOf("Cave", "Terrasse"), all)
        assertEquals("", several.temporaryVenueName)
        assertEquals(listOf("Cave", "Terrasse"), several.listVenues())
        assertNull(temporary.withListVenues(all, all).listVenues())
        assertEquals(listOf("Cave"), temporary.withListVenues(listOf("Cave"), all).listVenues())
    }

    @Test
    fun batchKeySeparatesListsOnDifferentVenues() {
        val a = temporary.withListVenues(listOf("Cave", "Terrasse"), all)
        val b = temporary.withListVenues(listOf("Terrasse", "Cave"), all)
        val c = temporary.withListVenues(listOf("Grand Salon", "Cave"), all)
        assertEquals(a.temporaryBatchKey(), b.temporaryBatchKey())
        assertNotEquals(a.temporaryBatchKey(), c.temporaryBatchKey())
        assertNotEquals(a.temporaryBatchKey(), temporary.temporaryBatchKey())
    }

    @Test
    fun venueFilterFollowsTheList() {
        val two = permanent.withEntryVenues(listOf("Grand Salon", "Cave"), all)
        assertTrue(MultiOrgMerge.matchesGuestVenueSelection(two, "Cave", emptyList(), false))
        assertFalse(MultiOrgMerge.matchesGuestVenueSelection(two, "Terrasse", emptyList(), false))
        assertFalse(MultiOrgMerge.matchesGuestVenueSelection(two, "BOTH", emptyList(), false))
        assertTrue(MultiOrgMerge.matchesGuestVenueSelection(permanent, "BOTH", emptyList(), false))
        assertTrue(MultiOrgMerge.matchesGuestVenueSelection(permanent, "Terrasse", emptyList(), false))
        val list = temporary.withListVenues(listOf("Cave"), all)
        assertTrue(MultiOrgMerge.matchesVenueSelection(list.allowedVenues(), "", "Cave", emptyList(), false))
        assertFalse(MultiOrgMerge.matchesVenueSelection(list.allowedVenues(), "", "Terrasse", emptyList(), false))
    }
}

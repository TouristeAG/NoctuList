package com.eventmanager.app.data.cloakroom

import com.eventmanager.app.data.models.CloakroomCard
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CloakroomInventoryTest {
    private fun card(number: Int, uid: String = "", lostAt: Long = 0L) =
        CloakroomCard(firebaseOrgId = "org1", venueName = "Room 58", number = number, activeUid = uid, lostAt = lostAt)

    private val empty = CloakroomInventory("org1", "Room 58")

    @Test
    fun validScanCountsOnce() {
        val c = card(1, "AA11")
        var inv = CloakroomInventoryCalc.record(empty, CloakroomVerdict.Valid(c), "AA11", 1L)
        inv = CloakroomInventoryCalc.record(inv, CloakroomVerdict.Valid(c), "AA11", 2L)
        assertEquals(1, CloakroomInventoryCalc.summary(inv, listOf(c)).scanned)
    }

    @Test
    fun missingListsUnscannedActiveNumbers() {
        val cards = listOf(
            card(1, "A1"), card(2, "A2", lostAt = 5L), card(3, "A3"), card(4), card(5, "A5"),
        )
        val inv = empty.copy(scanned = setOf(1))
        val s = CloakroomInventoryCalc.summary(inv, cards)
        assertEquals(3, s.expected)
        assertEquals(1, s.scanned)
        assertEquals(listOf(3, 5), s.missing)
        assertEquals(listOf(2), s.lost)
        assertEquals(listOf(4), s.empty)
    }

    @Test
    fun anomalyDeduplicatedByUid() {
        var inv = CloakroomInventoryCalc.record(empty, CloakroomVerdict.Unknown, "aa bb", 1L)
        inv = CloakroomInventoryCalc.record(inv, CloakroomVerdict.Unknown, "AA:BB", 2L)
        assertEquals(1, inv.anomalies.size)
        assertEquals("UNKNOWN", inv.anomalies.single().kind)
        assertEquals("AABB", inv.anomalies.single().uid)
    }

    @Test
    fun lostVerdictKeepsNumber() {
        val inv = CloakroomInventoryCalc.record(empty, CloakroomVerdict.Lost(card(7, "A7", 3L)), "A7", 1L)
        assertEquals(7, inv.anomalies.single().number)
        assertEquals("LOST", inv.anomalies.single().kind)
    }

    @Test
    fun corruptJsonDecodesToNull() {
        assertNull(CloakroomInventoryCalc.decode("{"))
        assertNull(CloakroomInventoryCalc.decode(""))
    }

    @Test
    fun roundTrip() {
        val inv = CloakroomInventoryCalc.record(
            empty.copy(scanned = setOf(1, 2)), CloakroomVerdict.Ambiguous, "AA11", 9L,
        )
        assertEquals(inv, CloakroomInventoryCalc.decode(CloakroomInventoryCalc.encode(inv)))
    }
}

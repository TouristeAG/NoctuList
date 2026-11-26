package com.eventmanager.app.portal

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GuestListGrantsTest {
    private val OFFSET = 8
    private val event = 1_800_000_000_000L
    private val until = TemporaryGuestPortalProjectionBuilder.visibleUntil(event, OFFSET)

    private fun grant(id: String, date: Long = event, venue: String = "") =
        GuestListGrant(id = id, eventDateMillis = date, venueName = venue, grantedBy = "Admin", grantedAt = 1L)

    @Test
    fun activeUntilEightNextDay() {
        val g = grant("A")
        assertTrue(g.isActive(until - 1, OFFSET))
        assertFalse(g.isActive(until, OFFSET))
        val raw = GuestListGrants.add("", g)
        assertEquals(listOf("A"), GuestListGrants.active(raw, until - 1, OFFSET).map { it.id })
        assertEquals(listOf("A"), GuestListGrants.history(raw, until, OFFSET).map { it.id })
    }

    @Test
    fun revokedGoesToHistory() {
        var raw = GuestListGrants.add("", grant("A"))
        raw = GuestListGrants.add(raw, grant("B", date = event + 86_400_000L))
        raw = GuestListGrants.revoke(raw, "A", "Admin", 5L)
        assertEquals(listOf("B"), GuestListGrants.active(raw, event, OFFSET).map { it.id })
        val history = GuestListGrants.history(raw, event, OFFSET)
        assertEquals(listOf("A"), history.map { it.id })
        assertEquals(5L, history.single().revokedAt)
        assertEquals("Admin", history.single().revokedBy)
        // Revoking twice keeps the first revocation.
        assertEquals(5L, GuestListGrants.decode(GuestListGrants.revoke(raw, "A", "Other", 9L)).first { it.id == "A" }.revokedAt)
    }

    @Test
    fun historyNewestFirst() {
        var raw = ""
        listOf(1L, 3L, 2L).forEach { raw = GuestListGrants.add(raw, grant("G$it", date = event - it * 10 * 86_400_000L)) }
        assertEquals(listOf("G1", "G2", "G3"), GuestListGrants.history(raw, event, OFFSET).map { it.id })
    }

    @Test
    fun mergeAcrossRowsOfOneAccount() {
        val a = GuestListGrants.add("", grant("A"))
        val ab = GuestListGrants.add(a, grant("B"))
        val revokedA = GuestListGrants.revoke(a, "A", "Admin", 3L)
        val merged = GuestListGrants.decode(GuestListGrants.merge(listOf(ab, revokedA, "")))
        assertEquals(listOf("A", "B"), merged.map { it.id }.sorted())
        assertEquals(3L, merged.first { it.id == "A" }.revokedAt, "a revocation on any row wins")
    }

    @Test
    fun decodeIgnoresGarbage() {
        assertEquals(emptyList(), GuestListGrants.decode(""))
        assertEquals(emptyList(), GuestListGrants.decode("not json"))
        assertEquals(emptyList(), GuestListGrants.decode("""[{"id":"","eventDateMillis":5}]"""))
    }

    private fun geneva(y: Int, m: Int, d: Int, h: Int = 0): Long =
        com.eventmanager.app.data.utils.DateTimeUtils.createGenevaCalendar(y, m - 1, d, h, 0).timeInMillis

    @Test
    fun periodGrantActiveUntilLastDay() {
        val g = GuestListGrant(id = "P", eventDateMillis = geneva(2026, 12, 1), untilDateMillis = geneva(2026, 12, 10))
        assertTrue(g.isActive(geneva(2026, 12, 10, 23), OFFSET))
        assertFalse(g.isActive(TemporaryGuestPortalProjectionBuilder.visibleUntil(geneva(2026, 12, 10), OFFSET), OFFSET))
        assertEquals("20261210", g.lastDayKey())
    }

    @Test
    fun unlimitedGrantAlwaysActiveUntilRevoked() {
        val g = GuestListGrant(id = "U", eventDateMillis = geneva(2026, 12, 1), unlimited = true)
        assertTrue(g.isActive(geneva(2040, 1, 1), OFFSET))
        assertNull(g.lastDayKey())
        assertFalse(g.copy(revokedAt = 5L).isActive(geneva(2026, 12, 2), OFFSET))
    }

    @Test
    fun oldSingleDayJsonStillDecodes() {
        val raw = """[{"id":"A","eventDateMillis":$event,"venueName":"","grantedBy":"Admin","grantedAt":1,"revokedAt":0,"revokedBy":""}]"""
        val g = GuestListGrants.decode(raw).single()
        assertEquals(0L, g.untilDateMillis)
        assertFalse(g.unlimited)
        assertEquals(GuestListDays.key(event), g.lastDayKey())
    }

    @Test
    fun revokeShiftIsIdempotent() {
        val day = geneva(2026, 12, 5)
        var raw = GuestListGrants.revokeShift("", "job1", day, "Admin", 10L)
        raw = GuestListGrants.revokeShift(raw, "job1", day, "Other", 20L)
        val list = GuestListGrants.decode(raw)
        assertEquals(1, list.size)
        assertEquals("shift:job1", list.single().id)
        assertEquals(10L, list.single().revokedAt)
        assertEquals(setOf("job1"), GuestListGrants.revokedShiftJobs(raw))
    }

    @Test
    fun newGrantBuildsDatePeriodAndUnlimited() {
        val a = geneva(2026, 12, 1)
        val b = geneva(2026, 12, 10)
        val one = GuestListGrants.newGrant("N1", a, null, false, " Venue ", "Admin", 5L)!!
        assertEquals(a, one.eventDateMillis)
        assertEquals(0L, one.untilDateMillis)
        assertEquals("Venue", one.venueName)
        assertEquals("Admin", one.grantedBy)
        assertEquals(5L, one.grantedAt)
        val period = GuestListGrants.newGrant("N2", a, b, false, "", "Admin", 5L)!!
        assertEquals(b, period.untilDateMillis)
        assertEquals("20261210", period.lastDayKey())
        val same = GuestListGrants.newGrant("N3", a, a, false, "", "Admin", 5L)!!
        assertEquals(a, same.untilDateMillis)
        val unlimited = GuestListGrants.newGrant("N4", a, b, true, "", "Admin", 5L)!!
        assertTrue(unlimited.unlimited)
        assertEquals(0L, unlimited.untilDateMillis)
        assertNull(unlimited.lastDayKey())
    }

    @Test
    fun newGrantRefusesUntilBeforeFrom() {
        assertNull(GuestListGrants.newGrant("N", geneva(2026, 12, 10), geneva(2026, 12, 1), false, "", "Admin", 5L))
    }
}

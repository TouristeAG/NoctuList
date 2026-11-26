package com.eventmanager.app.portal

import com.eventmanager.app.data.models.Job
import com.eventmanager.app.data.models.JobType
import com.eventmanager.app.data.models.JobTypeConfig
import com.eventmanager.app.data.models.ShiftTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ShiftGuestListGrantsTest {
    private fun day(key: String): Long = GuestListDays.start(key)!! + 12 * 3_600_000L

    private fun job(id: String, key: String, type: String = "Bar") = Job(
        jobNanoId = id,
        volunteerId = "v1",
        jobType = JobType.BAR,
        jobTypeName = type,
        venueName = "Venue",
        date = day(key),
        shiftTime = ShiftTime.BEFORE_MIDNIGHT,
    )

    private fun config(name: String = "Bar", days: Int, active: Boolean = true) =
        JobTypeConfig(name = name, isActive = active, guestListAccessDays = days)

    @Test
    fun shiftDayOnly() {
        val grants = ShiftGuestListGrants.of(listOf(job("j1", "20261205")), listOf(config(days = 1)), "", 0)
        assertEquals(1, grants.size)
        val g = grants.single()
        assertEquals("shift:j1", g.id)
        assertEquals("j1", g.jobNanoId)
        assertEquals(GuestListDays.start("20261205"), g.eventDateMillis)
        assertEquals(GuestListDays.start("20261205"), g.untilDateMillis)
        assertEquals("", g.venueName)
        assertEquals("", g.grantedBy)
    }

    @Test
    fun mandate365Days() {
        val g = ShiftGuestListGrants.of(listOf(job("j1", "20261203")), listOf(config(days = 365)), "", 0).single()
        assertEquals("20271202", GuestListDays.key(g.untilDateMillis))
    }

    @Test
    fun inactiveOrMissingTypeGivesNothing() {
        val jobs = listOf(job("j1", "20261205"))
        assertTrue(ShiftGuestListGrants.of(jobs, listOf(config(days = 1, active = false)), "", 0).isEmpty())
        assertTrue(ShiftGuestListGrants.of(jobs, listOf(config(name = "Other", days = 1)), "", 0).isEmpty())
        assertTrue(ShiftGuestListGrants.of(jobs, emptyList(), "", 0).isEmpty())
    }

    @Test
    fun zeroDaysGivesNothing() {
        assertTrue(ShiftGuestListGrants.of(listOf(job("j1", "20261205")), listOf(config(days = 0)), "", 0).isEmpty())
    }

    @Test
    fun typeMatchIgnoresCaseAndSpaces() {
        val grants = ShiftGuestListGrants.of(listOf(job("j1", "20261205", " bar ")), listOf(config(name = "BAR", days = 2)), "", 0)
        assertEquals(1, grants.size)
    }

    @Test
    fun revokedJobGivesNothing() {
        val raw = GuestListGrants.revokeShift("", "j1", day("20261205"), "admin", 1L)
        val grants = ShiftGuestListGrants.of(
            listOf(job("j1", "20261205"), job("j2", "20261206")),
            listOf(config(days = 1)),
            raw,
            0,
        )
        assertEquals(listOf("shift:j2"), grants.map { it.id })
    }

    @Test
    fun revocationSurvivesJobDateChange() {
        val raw = GuestListGrants.revokeShift("", "j1", day("20261205"), "admin", 1L)
        assertTrue(ShiftGuestListGrants.of(listOf(job("j1", "20261220")), listOf(config(days = 1)), raw, 0).isEmpty())
    }

    @Test
    fun typeNameOfFindsTheJob() {
        val jobs = listOf(job("j1", "20261205", "Bar"))
        val g = ShiftGuestListGrants.of(jobs, listOf(config(days = 1)), "", 0).single()
        assertEquals("Bar", ShiftGuestListGrants.typeNameOf(g, jobs))
        assertNull(ShiftGuestListGrants.typeNameOf(g.copy(jobNanoId = "zz"), jobs))
    }

    @Test
    fun orgScopeKeepsOwnAndUntaggedRows() {
        val jobs = listOf(
            job("a", "20261205").copy(firebaseOrgId = "org1"),
            job("b", "20261205").copy(firebaseOrgId = "org2"),
            job("c", "20261205"),
        )
        val configs = listOf(config(days = 1).copy(firebaseOrgId = "org2"), config(days = 3).copy(firebaseOrgId = "org1"))
        assertEquals(listOf("a", "c"), GuestListHolderGrants.jobsOfOrg("org1", jobs).map { it.jobNanoId })
        assertEquals(listOf(3), GuestListHolderGrants.configsOfOrg("org1", configs).map { it.guestListAccessDays })
    }
}

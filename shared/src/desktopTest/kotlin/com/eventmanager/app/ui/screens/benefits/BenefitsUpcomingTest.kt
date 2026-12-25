package com.eventmanager.app.ui.screens.benefits

import com.eventmanager.app.data.models.Job
import com.eventmanager.app.data.models.JobType
import com.eventmanager.app.data.models.JobTypeConfig
import com.eventmanager.app.data.models.ShiftTime
import com.eventmanager.app.data.models.Volunteer
import com.eventmanager.app.data.models.VolunteerRank
import com.eventmanager.app.data.utils.AppTimeZone
import com.eventmanager.app.data.utils.ShiftNights
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** "À venir" lists only benefits a volunteer does not have now, from the evening they start. */
class BenefitsUpcomingTest {
    private val offset = 6
    private val now = System.currentTimeMillis()
    private val today = ShiftNights.nightOf(now, offset)
    private val bar = JobTypeConfig(name = "Bar")
    private val committee = JobTypeConfig(name = "Comité", isShiftJob = false, isOrionJob = true, requiresShiftTime = false)
    private val configs = listOf(bar, committee)

    private fun volunteer(id: String) = Volunteer(id = id, name = id, lastNameAbbreviation = "", email = "", phoneNumber = "")
    private fun evening(days: Long) = today.plusDays(days).atTime(21, 0).atZone(AppTimeZone.zoneId).toInstant().toEpochMilli()
    private fun shift(id: String, days: Long, type: JobTypeConfig = bar) =
        Job(volunteerId = id, jobType = JobType.OTHER, jobTypeName = type.name, venueName = "Groove", date = evening(days), shiftTime = ShiftTime.BEFORE_MIDNIGHT)

    private fun upcoming(id: String, jobs: List<Job>): List<UpcomingBenefit> =
        BenefitsOverview.build(listOf(volunteer(id)), jobs, configs, emptyMap(), offset, now).rows.single().upcoming

    @Test
    fun aPlannedThirdShiftBringsGalaxieThatEvening() {
        val result = upcoming("a", listOf(shift("a", -10), shift("a", -5), shift("a", 7)))
        assertEquals(listOf(UpcomingBenefit(VolunteerRank.GALAXIE, today.plusDays(7))), result)
    }

    @Test
    fun aPlannedShiftBringsNovaToSomeoneWithoutBenefits() {
        assertEquals(listOf(UpcomingBenefit(VolunteerRank.NOVA, today.plusDays(3))), upcoming("b", listOf(shift("b", 3))))
    }

    @Test
    fun anOrionSeesTheVeteranYearAhead() {
        val result = upcoming("c", listOf(shift("c", -200, committee)))
        assertEquals(listOf(VolunteerRank.VETERAN), result.map { it.rank })
        assertTrue(result.single().day.isAfter(today.plusDays(160)) && result.single().day.isBefore(today.plusDays(170)))
    }

    @Test
    fun aRankAlreadyActiveIsNotUpcoming() {
        // Galaxie now, and still Galaxie on the next shift: nothing new.
        assertEquals(emptyList(), upcoming("d", listOf(shift("d", -3), shift("d", -2), shift("d", -1), shift("d", 2))))
        assertEquals(emptyList(), upcoming("e", listOf(shift("e", -40))))
    }
}

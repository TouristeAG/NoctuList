package com.eventmanager.app.data.utils

import com.eventmanager.app.data.models.Job
import com.eventmanager.app.data.models.JobType
import com.eventmanager.app.data.models.JobTypeConfig
import com.eventmanager.app.data.models.ShiftTime
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ShiftNightsTest {
    private val configs = listOf(
        JobTypeConfig(name = "BAR", isShiftJob = true),
        JobTypeConfig(name = "COMITE", isShiftJob = false, isOrionJob = true),
    )

    private fun at(y: Int, m: Int, d: Int, h: Int, min: Int = 0): Long =
        LocalDate.of(y, m, d).atTime(h, min).atZone(AppTimeZone.zoneId).toInstant().toEpochMilli()

    private fun job(date: Long, type: String = "BAR", volunteer: String = "v1") = Job(
        volunteerId = volunteer,
        jobType = JobType.OTHER,
        jobTypeName = type,
        venueName = "Groove",
        date = date,
        shiftTime = ShiftTime.BEFORE_MIDNIGHT,
    )

    @Test
    fun aShiftAfterMidnightBelongsToTheEveningBeforeTheDayChange() {
        assertEquals(LocalDate.of(2026, 12, 19), ShiftNights.nightOf(at(2026, 12, 20, 2), offsetHours = 6))
        assertEquals(LocalDate.of(2026, 12, 20), ShiftNights.nightOf(at(2026, 12, 20, 2), offsetHours = 0))
    }

    @Test
    fun groupsByNightNewestFirst() {
        val nights = ShiftNights.group(
            listOf(job(at(2026, 12, 12, 21)), job(at(2026, 12, 19, 22)), job(at(2026, 12, 20, 1), volunteer = "v2")),
            offsetHours = 6,
        )
        assertEquals(listOf(LocalDate.of(2026, 12, 19), LocalDate.of(2026, 12, 12)), nights.map { it.day })
        assertEquals(2, nights.first().jobs.size)
    }

    @Test
    fun theThirdShiftInThirtyDaysReachesGalaxieAndTheFourthDoesNot() {
        val jobs = listOf(at(2026, 12, 1, 0), at(2026, 12, 8, 0), at(2026, 12, 15, 0), at(2026, 12, 19, 0)).map { job(it) }
        assertFalse(ShiftNights.reachesGalaxie(jobs[1], jobs, configs, 0))
        assertTrue(ShiftNights.reachesGalaxie(jobs[2], jobs, configs, 0))
        assertFalse(ShiftNights.reachesGalaxie(jobs[3], jobs, configs, 0))
    }

    @Test
    fun aShiftTypeThatDoesNotCountNeverReachesGalaxie() {
        val jobs = listOf(job(at(2026, 12, 1, 0)), job(at(2026, 12, 8, 0)), job(at(2026, 12, 15, 0), type = "COMITE"))
        assertFalse(ShiftNights.reachesGalaxie(jobs[2], jobs, configs, 0))
    }

    @Test
    fun standingTellsWhenGalaxieEnds() {
        val jobs = listOf(at(2026, 12, 1, 0), at(2026, 12, 8, 0), at(2026, 12, 15, 0)).map { job(it) }
        val now = at(2026, 12, 20, 12)
        val standing = ShiftNights.standing(jobs, configs, now, 0)
        assertEquals(3, standing.contributions)
        assertEquals(0, standing.missing)
        assertEquals(GalaxieRule.countsUntil(DateTimeUtils.getStartOfDayWithOffset(jobs[0].date, 0)), standing.keepsUntil)

        val short = ShiftNights.standing(jobs.take(2), configs, now, 0)
        assertEquals(1, short.missing)
        assertNull(short.keepsUntil)
    }
}

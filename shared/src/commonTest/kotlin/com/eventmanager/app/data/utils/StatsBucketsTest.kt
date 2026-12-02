package com.eventmanager.app.data.utils

import com.eventmanager.app.data.models.Job
import com.eventmanager.app.data.models.JobType
import com.eventmanager.app.data.models.ShiftTime
import com.eventmanager.app.data.models.Volunteer
import java.util.Calendar
import java.util.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class StatsBucketsTest {

    private val dayMs = 24L * 60 * 60 * 1000

    private fun zurich(year: Int, month: Int, day: Int, hour: Int, minute: Int = 0): Long {
        val calendar = Calendar.getInstance(TimeZone.getTimeZone("Europe/Zurich"))
        calendar.clear()
        calendar.set(year, month - 1, day, hour, minute, 0)
        return calendar.timeInMillis
    }

    private fun job(volunteerId: String, date: Long, venue: String = "Main") = Job(
        volunteerId = volunteerId,
        jobType = JobType.BAR,
        jobTypeName = "Bar",
        venueName = venue,
        date = date,
        shiftTime = ShiftTime.BEFORE_MIDNIGHT,
    )

    private fun volunteer(id: String) = Volunteer(
        id = id,
        name = id,
        lastNameAbbreviation = id.take(1),
        email = "$id@example.com",
        phoneNumber = "",
    )

    @Test
    fun dailyBucketsAreWholeDaysEndingWithToday() {
        val now = zurich(2026, 11, 14, 15, 30)
        val buckets = StatsBuckets.build(now - 7 * dayMs, now, dayMs)
        assertEquals(8, buckets.size)
        assertEquals(zurich(2026, 11, 7, 0), buckets.first().start)
        assertEquals(zurich(2026, 11, 14, 0), buckets.last().start)
        assertEquals(zurich(2026, 11, 15, 0), buckets.last().end)
        assertTrue(now in buckets.last())
    }

    @Test
    fun bucketsDoNotDependOnTheTimeOfDay() {
        val morning = zurich(2026, 11, 14, 8)
        val evening = zurich(2026, 11, 14, 23, 45)
        assertEquals(
            StatsBuckets.build(morning - 7 * dayMs, morning, dayMs),
            StatsBuckets.build(evening - 7 * dayMs, evening, dayMs),
        )
    }

    @Test
    fun dateChangeOffsetKeepsTheNightOnTheDayBefore() {
        val nightAfterSaturday = zurich(2026, 11, 15, 2)
        val buckets = StatsBuckets.build(nightAfterSaturday - 2 * dayMs, nightAfterSaturday, dayMs, offsetHours = 6)
        assertEquals(zurich(2026, 11, 14, 6), buckets.last().start)
        assertEquals(zurich(2026, 11, 15, 6), buckets.last().end)
        assertEquals(zurich(2026, 11, 14, 6), StatsBuckets.venueDayStart(nightAfterSaturday, 6))
    }

    @Test
    fun dailyBucketsFollowLocalMidnightAcrossTheClockChange() {
        // Clocks go back on 25.10.2026: that day lasts 25 hours.
        val now = zurich(2026, 10, 27, 12)
        val buckets = StatsBuckets.build(now - 4 * dayMs, now, dayMs)
        assertEquals(
            listOf(23, 24, 25, 26, 27).map { zurich(2026, 10, it, 0) },
            buckets.map { it.start },
        )
    }

    @Test
    fun weeklyBucketsAreFullWeeksEndingWithToday() {
        val now = zurich(2026, 11, 14, 15)
        val buckets = StatsBuckets.build(now - 180 * dayMs, now, 7 * dayMs)
        assertEquals(zurich(2026, 11, 15, 0), buckets.last().end)
        assertEquals(zurich(2026, 11, 8, 0), buckets.last().start)
        assertTrue(buckets.first().start <= now - 180 * dayMs)
        assertTrue(buckets.zipWithNext().all { (a, b) -> a.end == b.start })
    }

    @Test
    fun shiftCountPutsEachShiftOnItsOwnDay() {
        val now = zurich(2026, 11, 14, 23, 30)
        val buckets = StatsBuckets.build(now - 7 * dayMs, now, dayMs)
        val jobs = listOf(
            job("a", zurich(2026, 11, 13, 10)),
            job("a", zurich(2026, 11, 13, 23), venue = "Club"),
            job("b", zurich(2026, 11, 14, 21)),
            job("b", zurich(2026, 11, 16, 21)),
        )
        val total = VolunteerDashboardStats.shiftCountSeries(jobs, buckets).associate { it.timestamp to it.value }
        assertEquals(2.0, total[zurich(2026, 11, 13, 0)])
        assertEquals(1.0, total[zurich(2026, 11, 14, 0)])
        assertEquals(0.0, total[zurich(2026, 11, 12, 0)])
        assertEquals(3.0, total.values.sum())
        val club = VolunteerDashboardStats.shiftCountSeries(jobs, buckets, "club")
        assertEquals(1.0, club.sumOf { it.value })
    }

    @Test
    fun activeVolunteersNeedAShiftInTheYearBefore() {
        val now = zurich(2026, 11, 14, 12)
        val buckets = StatsBuckets.build(now - 2 * dayMs, now, dayMs)
        val volunteers = listOf(volunteer("recent"), volunteer("old"), volunteer("never"), volunteer("today"))
        val jobs = listOf(
            job("recent", zurich(2026, 5, 1, 20)),
            job("old", zurich(2025, 3, 1, 20)),
            job("today", zurich(2026, 11, 14, 9)),
        )
        val series = VolunteerDashboardStats.activeVolunteersSeries(volunteers, jobs, buckets)
        assertEquals(listOf(1.0, 1.0, 2.0), series.map { it.value })
    }
}

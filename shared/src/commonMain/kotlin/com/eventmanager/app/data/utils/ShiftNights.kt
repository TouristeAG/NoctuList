package com.eventmanager.app.data.utils

import com.eventmanager.app.data.models.BenefitCalculator
import com.eventmanager.app.data.models.Job
import com.eventmanager.app.data.models.JobTypeConfig
import java.time.Instant
import java.time.LocalDate

/** One evening of shifts: every shift whose date falls on that event day. */
data class ShiftNight(val day: LocalDate, val jobs: List<Job>) {
    val venueNames: List<String> get() = jobs.map { it.venueName }.distinct()
}

/** Where one volunteer stands with Galaxie at a given moment. */
data class GalaxieStanding(
    /** Contributions inside the rolling 30-day window. */
    val contributions: Int,
    /** When Galaxie ends without a new contribution; null while the volunteer does not have it. */
    val keepsUntil: Long?,
) {
    val missing: Int get() = (GalaxieRule.REQUIRED_CONTRIBUTIONS - contributions).coerceAtLeast(0)
}

object ShiftNights {

    /** The event day a shift belongs to: a shift dated after midnight but before the day change still counts for the evening before. */
    fun nightOf(date: Long, offsetHours: Int): LocalDate =
        Instant.ofEpochMilli(date).atZone(AppTimeZone.zoneId).minusHours(offsetHours.toLong()).toLocalDate()

    /** Shifts grouped by event day, most recent evening first. */
    fun group(jobs: List<Job>, offsetHours: Int): List<ShiftNight> =
        jobs.groupBy { nightOf(it.date, offsetHours) }
            .map { (day, list) -> ShiftNight(day, list) }
            .sortedByDescending { it.day }

    fun standing(
        volunteerJobs: List<Job>,
        jobTypeConfigs: List<JobTypeConfig>,
        now: Long,
        offsetHours: Int,
    ): GalaxieStanding {
        val days = BenefitCalculator.galaxieContributionDaysAt(volunteerJobs, jobTypeConfigs, now, offsetHours)
        val required = GalaxieRule.REQUIRED_CONTRIBUTIONS
        val until = if (days.size >= required) GalaxieRule.countsUntil(days[required - 1]) else null
        return GalaxieStanding(days.size, until)
    }

    /**
     * True when [job] is the shift that brings its volunteer to Galaxie: counted on its own day,
     * it makes the third contribution within 30 days, and the volunteer had fewer than three without that day.
     */
    fun reachesGalaxie(
        job: Job,
        volunteerJobs: List<Job>,
        jobTypeConfigs: List<JobTypeConfig>,
        offsetHours: Int,
    ): Boolean {
        val day = DateTimeUtils.getStartOfDayWithOffset(job.date, offsetHours)
        val days = BenefitCalculator.galaxieContributionDaysAt(volunteerJobs, jobTypeConfigs, day, offsetHours)
        if (day !in days) return false
        val required = GalaxieRule.REQUIRED_CONTRIBUTIONS
        return days.size >= required && days.count { it != day } < required
    }
}

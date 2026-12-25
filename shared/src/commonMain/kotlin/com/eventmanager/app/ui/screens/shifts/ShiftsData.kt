package com.eventmanager.app.ui.screens.shifts

import com.eventmanager.app.data.models.fullName
import com.eventmanager.app.data.models.BenefitCalculator
import com.eventmanager.app.data.models.Job
import com.eventmanager.app.data.models.JobTypeConfig
import com.eventmanager.app.data.models.ShiftTime
import com.eventmanager.app.data.models.VenueEntity
import com.eventmanager.app.data.models.Volunteer
import com.eventmanager.app.data.models.VolunteerRank
import com.eventmanager.app.data.utils.AppTimeZone
import com.eventmanager.app.data.utils.GalaxieStanding
import com.eventmanager.app.data.utils.ShiftNight
import com.eventmanager.app.data.utils.ShiftNights
import com.eventmanager.app.ui.util.isShiftTimeRelevantForJob
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** Everything the shifts screens read, computed once per change of the data. */
internal class ShiftsData(
    val jobs: List<Job>,
    val volunteers: List<Volunteer>,
    val configs: List<JobTypeConfig>,
    val venues: List<VenueEntity>,
    val offsetHours: Int,
    val now: Long = System.currentTimeMillis(),
) {
    val zone: ZoneId = AppTimeZone.zoneId
    val today: LocalDate = ShiftNights.nightOf(now, offsetHours)
    val volunteersById: Map<String, Volunteer> = volunteers.associateBy { it.id }
    val nights: List<ShiftNight> = ShiftNights.group(jobs, offsetHours)
    val nightsByDay: Map<LocalDate, ShiftNight> = nights.associateBy { it.day }
    val jobsByVolunteer: Map<String, List<Job>> = jobs.groupBy { it.volunteerId }
    val activeConfigs: List<JobTypeConfig> = configs.filter { it.isActive }
    private val configsByName: Map<String, JobTypeConfig> by lazy { configs.associateBy { it.name } }
    fun configOf(job: Job): JobTypeConfig? = configsByName[job.jobTypeName]

    private val ranks = HashMap<String, VolunteerRank?>()
    private val standings = HashMap<String, GalaxieStanding>()
    private val reaching = HashMap<LocalDate, Set<String>>()

    fun nightOf(job: Job): LocalDate = ShiftNights.nightOf(job.date, offsetHours)

    fun jobsOf(volunteerId: String): List<Job> = jobsByVolunteer[volunteerId].orEmpty()

    fun rankOf(volunteerId: String): VolunteerRank? {
        if (ranks.containsKey(volunteerId)) return ranks[volunteerId]
        val volunteer = volunteersById[volunteerId]
        val rank = volunteer?.let {
            BenefitCalculator.calculateVolunteerBenefitStatusFromVolunteerJobs(it, jobsOf(volunteerId), configs, now, offsetHours).rank
        }
        ranks[volunteerId] = rank
        return rank
    }

    fun standingOf(volunteerId: String): GalaxieStanding =
        standings.getOrPut(volunteerId) { ShiftNights.standing(jobsOf(volunteerId), configs, now, offsetHours) }

    /** Volunteers for whom a shift of this night is the one that brings them to Galaxie. */
    fun reachingGalaxie(night: ShiftNight): Set<String> = reaching.getOrPut(night.day) {
        night.jobs.filter { ShiftNights.reachesGalaxie(it, jobsOf(it.volunteerId), configs, offsetHours) }
            .map { it.volunteerId }
            .toSet()
    }

    fun profitRelevant(job: Job): Boolean = isShiftTimeRelevantForJob(job, configs)

    fun isProfited(job: Job): Boolean = job.shiftTime == ShiftTime.BEFORE_MIDNIGHT

    fun volunteerName(job: Job): String = volunteersById[job.volunteerId]?.fullName ?: ""

    /** The time of day a new shift of [day] gets: the one most shifts of that night already use, else 20:00. */
    fun dateForNight(day: LocalDate): Long {
        nightsByDay[day]?.jobs?.groupingBy { it.date }?.eachCount()?.maxByOrNull { it.value }?.key?.let { return it }
        return day.atTime(20, 0).atZone(zone).toInstant().toEpochMilli()
    }

    /** [job]'s date moved to [day], keeping its time of day. */
    fun moveTo(job: Job, day: LocalDate): Long {
        val shifted = Instant.ofEpochMilli(job.date).atZone(zone).minusHours(offsetHours.toLong())
        return shifted.with(day).plusHours(offsetHours.toLong()).toInstant().toEpochMilli()
    }

    /** Shift counts of one volunteer for the 12 months ending with the current one, oldest first. */
    fun monthlyCounts(volunteerId: String): List<Pair<YearMonth, Int>> {
        val current = YearMonth.from(today)
        val counts = jobsOf(volunteerId).groupingBy { YearMonth.from(nightOf(it)) }.eachCount()
        return (11 downTo 0).map { back -> current.minusMonths(back.toLong()).let { it to (counts[it] ?: 0) } }
    }

    /** The venue most shifts of this night use, for shifts added to it. */
    fun mainVenue(night: ShiftNight?): String =
        night?.jobs?.groupingBy { it.venueName }?.eachCount()?.maxByOrNull { it.value }?.key
            ?: venues.firstOrNull { it.isActive }?.name
            ?: "BOTH"

    /** The shift type most used this night, for shifts added to it. */
    fun mainType(jobs: List<Job>): JobTypeConfig? {
        val name = jobs.groupingBy { it.jobTypeName }.eachCount().maxByOrNull { it.value }?.key
        return activeConfigs.firstOrNull { it.name == name } ?: activeConfigs.firstOrNull()
    }
}

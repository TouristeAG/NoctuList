package com.eventmanager.app.ui.screens.benefits

import com.eventmanager.app.data.models.AccountHolderKey
import com.eventmanager.app.data.models.AccountHolderType
import com.eventmanager.app.data.models.BenefitCalculator
import com.eventmanager.app.data.models.Job
import com.eventmanager.app.data.models.JobTypeConfig
import com.eventmanager.app.data.models.Volunteer
import com.eventmanager.app.data.models.VolunteerRank
import com.eventmanager.app.data.models.VolunteerBenefitStatus
import com.eventmanager.app.data.utils.DateTimeUtils
import com.eventmanager.app.data.utils.GuestListOccupancy
import com.eventmanager.app.data.utils.ShiftNights
import com.eventmanager.app.data.utils.groupFutureEntriesByInvites
import java.time.LocalDate

/** Benefits of [rank] that a volunteer does not have now and will get from the evening of [day]. */
internal data class UpcomingBenefit(val rank: VolunteerRank, val day: LocalDate)

/** What one volunteer gets right now, what is still owed to them later, and the new benefits to come. */
internal data class VolunteerBenefitsRow(
    val volunteer: Volunteer,
    /** The rank the benefits come from; null when the volunteer has no active benefit. */
    val rank: VolunteerRank?,
    val freeEntry: Boolean,
    val companions: Int,
    /** Highest discount percentage, 0 when none. */
    val discount: Int,
    val extraordinary: Boolean,
    val credit: Double,
    /** Entries already earned, to be used at later events. */
    val futureEntries: Int,
    val futureCompanions: Int,
    /** New benefits, the soonest first: none of them is active now. */
    val upcoming: List<UpcomingBenefit> = emptyList(),
) {
    val active: Boolean get() = rank != null
    val hasUpcoming: Boolean get() = upcoming.isNotEmpty()
}

/** Sums over a group of volunteers. */
internal data class BenefitTotals(
    val volunteers: Int = 0,
    val entries: Int = 0,
    val companions: Int = 0,
    val discounted: Int = 0,
    val extraordinary: Int = 0,
    val credit: Double = 0.0,
    val futureEntries: Int = 0,
    val futureCompanions: Int = 0,
) {
    operator fun plus(row: VolunteerBenefitsRow) = BenefitTotals(
        volunteers = volunteers + 1,
        entries = entries + if (row.freeEntry) 1 else 0,
        companions = companions + row.companions,
        discounted = discounted + if (row.discount > 0) 1 else 0,
        extraordinary = extraordinary + if (row.extraordinary) 1 else 0,
        credit = credit + row.credit,
        futureEntries = futureEntries + row.futureEntries,
        futureCompanions = futureCompanions + row.futureCompanions,
    )
}

internal data class RankGroup(val rank: VolunteerRank?, val totals: BenefitTotals)

internal class BenefitsOverview(
    val rows: List<VolunteerBenefitsRow>,
) {
    val all: BenefitTotals = rows.fold(BenefitTotals()) { acc, row -> acc + row }
    val active: BenefitTotals = rows.filter { it.active }.fold(BenefitTotals()) { acc, row -> acc + row }
    val activeCount: Int get() = active.volunteers
    val withUpcomingCount: Int = rows.count { it.hasUpcoming }
    val withoutCount: Int = rows.count { !it.active }

    /** How many volunteers will get each rank's benefits, which they do not have now. */
    val upcomingByRank: Map<VolunteerRank, Int> = rows.flatMap { row -> row.upcoming.map { it.rank } }.groupingBy { it }.eachCount()

    /** Most common discount among volunteers who have one, used for the "50%" wording. */
    val mainDiscount: Int = rows.filter { it.discount > 0 }.groupingBy { it.discount }.eachCount()
        .maxByOrNull { it.value }?.key ?: 0

    /** One group per rank that has volunteers, in the order of the benefits guide, then the volunteers without benefits. */
    val groups: List<RankGroup> = buildList {
        RankOrder.forEach { rank ->
            val members = rows.filter { it.rank == rank }
            // A rank nobody has yet still gets its line when someone will reach it.
            if (members.isNotEmpty() || (upcomingByRank[rank] ?: 0) > 0) add(RankGroup(rank, members.fold(BenefitTotals()) { acc, row -> acc + row }))
        }
        add(RankGroup(null, rows.filter { !it.active }.fold(BenefitTotals()) { acc, row -> acc + row }))
    }

    companion object {
        val RankOrder = listOf(
            VolunteerRank.ORION,
            VolunteerRank.VETERAN,
            VolunteerRank.GALAXIE,
            VolunteerRank.NOVA,
            VolunteerRank.SPECIAL,
        )

        fun build(
            volunteers: List<Volunteer>,
            jobs: List<Job>,
            jobTypeConfigs: List<JobTypeConfig>,
            balances: Map<AccountHolderKey, Double>,
            offsetHours: Int,
            now: Long = System.currentTimeMillis(),
        ): BenefitsOverview {
            val jobsByVolunteer = jobs.groupBy { it.volunteerId }
            val configsByName = jobTypeConfigs.associateBy { it.name }
            val rows = volunteers.map { volunteer ->
                val own = jobsByVolunteer[volunteer.id].orEmpty()
                val status = BenefitCalculator.calculateVolunteerBenefitStatus(
                    volunteer, jobs = own, jobTypeConfigs = jobTypeConfigs, currentTime = now, offsetHours = offsetHours,
                )
                // Etoile is no longer handed out; old records count as Nova.
                val rank = status.rank?.let { if (it == VolunteerRank.ETOILE) VolunteerRank.NOVA else it }
                val benefit = status.benefits
                val live = rank != null && benefit.isActive
                val orion = BenefitCalculator.isVolunteerOrionActive(own, jobTypeConfigs, now, offsetHours)
                val future = groupFutureEntriesByInvites(own, configsByName, now, offsetHours, orion)
                val upcoming = upcomingBenefits(volunteer, own, jobTypeConfigs, status, now, offsetHours)
                VolunteerBenefitsRow(
                    volunteer = volunteer,
                    rank = rank,
                    freeEntry = live && benefit.freeEntry,
                    companions = if (live) GuestListOccupancy.friendInvitesFromBenefit(benefit) else 0,
                    discount = if (live) benefit.barDiscount else 0,
                    extraordinary = live && benefit.extraordinaryBenefits,
                    credit = (balances[AccountHolderKey(AccountHolderType.VOLUNTEER, volunteer.id)] ?: 0.0).coerceAtLeast(0.0),
                    futureEntries = future.sumOf { it.totalRemaining },
                    futureCompanions = future.sumOf { it.totalRemaining * it.invites },
                    upcoming = upcoming,
                )
            }
            return BenefitsOverview(rows)
        }

        private const val YearMs = 365L * 24 * 60 * 60 * 1000

        /**
         * New benefits ahead of a volunteer: the Veteran year that follows an Orion mandate, and the
         * rank a planned shift brings on its evening (Nova, or Galaxie with a third shift in 30 days).
         * Each moment where something can change is worked out with the usual calculation, and only
         * ranks the volunteer does not have now are kept, at the first evening they come.
         */
        fun upcomingBenefits(
            volunteer: Volunteer,
            own: List<Job>,
            jobTypeConfigs: List<JobTypeConfig>,
            status: VolunteerBenefitStatus,
            currentTime: Long,
            offsetHours: Int,
        ): List<UpcomingBenefit> {
            fun VolunteerRank.plain() = if (this == VolunteerRank.ETOILE) VolunteerRank.NOVA else this
            val activeNow = (status.activeBenefits.filter { it.isActive }.mapNotNull { it.rank } + listOfNotNull(status.rank)).map { it.plain() }.toSet()
            val moments = sortedSetOf<Long>()
            // A planned shift counts from the start of its event day.
            own.forEach { job ->
                val start = DateTimeUtils.getStartOfDayWithOffset(job.date, offsetHours)
                if (start > currentTime) moments += start
            }
            // The Veteran year starts one year after the latest Orion mandate began.
            val orionNames = jobTypeConfigs.filter { it.isOrionJob && it.isActive }.map { it.name }.toSet()
            own.filter { it.jobTypeName in orionNames }.maxByOrNull { it.date }?.let { latest ->
                val veteranFrom = DateTimeUtils.getStartOfDayWithOffset(latest.date, offsetHours) + YearMs
                if (veteranFrom > currentTime) moments += veteranFrom
            }
            val found = linkedMapOf<VolunteerRank, LocalDate>()
            moments.forEach { at ->
                val rank = BenefitCalculator.calculateVolunteerBenefitStatusFromVolunteerJobs(volunteer, own, jobTypeConfigs, at, offsetHours).rank?.plain()
                if (rank != null && rank !in activeNow && rank !in found) found[rank] = ShiftNights.nightOf(at, offsetHours)
            }
            return found.map { (rank, day) -> UpcomingBenefit(rank, day) }
        }
    }
}

package com.eventmanager.app.ui.screens.benefits

import com.eventmanager.app.data.models.AccountHolderKey
import com.eventmanager.app.data.models.AccountHolderType
import com.eventmanager.app.data.models.BenefitCalculator
import com.eventmanager.app.data.models.Job
import com.eventmanager.app.data.models.JobTypeConfig
import com.eventmanager.app.data.models.Volunteer
import com.eventmanager.app.data.models.VolunteerRank
import com.eventmanager.app.data.utils.GuestListOccupancy
import com.eventmanager.app.data.utils.groupFutureEntriesByInvites

/** What one volunteer gets right now, and what is still owed to them later. */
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
    val futureEntries: Int,
    val futureCompanions: Int,
) {
    val active: Boolean get() = rank != null
    val hasFuture: Boolean get() = futureEntries > 0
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
    val withFutureCount: Int = rows.count { it.hasFuture }
    val withoutCount: Int = rows.count { !it.active }

    /** Most common discount among volunteers who have one, used for the "50%" wording. */
    val mainDiscount: Int = rows.filter { it.discount > 0 }.groupingBy { it.discount }.eachCount()
        .maxByOrNull { it.value }?.key ?: 0

    /** One group per rank that has volunteers, in the order of the benefits guide, then the volunteers without benefits. */
    val groups: List<RankGroup> = buildList {
        RankOrder.forEach { rank ->
            val members = rows.filter { it.rank == rank }
            if (members.isNotEmpty()) add(RankGroup(rank, members.fold(BenefitTotals()) { acc, row -> acc + row }))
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
                )
            }
            return BenefitsOverview(rows)
        }
    }
}

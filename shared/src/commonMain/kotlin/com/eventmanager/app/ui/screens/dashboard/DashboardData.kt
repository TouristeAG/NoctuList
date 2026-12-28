package com.eventmanager.app.ui.screens.dashboard

import com.eventmanager.app.data.models.listVenueValue
import com.eventmanager.app.data.models.fullName
import com.eventmanager.app.data.models.AccountHolderKey
import com.eventmanager.app.data.models.AccountHolderType
import com.eventmanager.app.data.models.AccountTransfer
import com.eventmanager.app.data.models.AccountTransferType
import com.eventmanager.app.data.models.BenefitCalculator
import com.eventmanager.app.data.models.Guest
import com.eventmanager.app.data.models.Job
import com.eventmanager.app.data.models.JobTypeConfig
import com.eventmanager.app.data.models.Volunteer
import com.eventmanager.app.data.models.affectsAccountLedger
import com.eventmanager.app.data.utils.GuestListOccupancy
import com.eventmanager.app.data.utils.ShiftNights
import com.eventmanager.app.data.utils.VolunteerActivityManager
import java.time.LocalDate

/** How far the dashboard looks: a week back for shifts and credits, a week ahead for lists and plans. */
internal const val DashboardWindowDays = 7L

internal data class TemporaryList(val day: LocalDate, val artist: String, val venue: String, val people: Int, val invites: Int)

internal data class ShiftTeam(val type: String, val names: List<String>)

/** The shifts of one event day, by type. */
internal data class ShiftDay(val day: LocalDate, val teams: List<ShiftTeam>) {
    val count: Int get() = teams.sumOf { it.names.size }
}

internal data class ComingDay(val day: LocalDate, val artists: List<String>, val temporaryGuests: Int, val shifts: Int)

internal data class SalesSummary(val cash: Double, val credit: Double, val count: Int)

/** Everything the "today" page shows, computed once per change of the data. */
internal data class TodayData(
    val today: LocalDate,
    val occupancy: GuestListOccupancy.Snapshot,
    /** Temporary lists from today to [DashboardWindowDays] days ahead, by day. */
    val lists: List<TemporaryList>,
    /** The last [DashboardWindowDays] event days with shifts, today included, most recent first. */
    val shiftDays: List<ShiftDay>,
    /** The next [DashboardWindowDays] days with something planned. */
    val coming: List<ComingDay>,
    val volunteers: Int,
    val activeVolunteers: Int,
    val freeDrinks: Int,
) {
    val shiftCount: Int get() = shiftDays.sumOf { it.count }
}

internal fun todayData(
    today: LocalDate,
    now: Long,
    guests: List<Guest>,
    volunteers: List<Volunteer>,
    jobs: List<Job>,
    configs: List<JobTypeConfig>,
    offsetHours: Int,
): TodayData {
    val temporary = guests.filter { it.isTemporaryGuest && it.temporaryEventDate != null }
        .groupBy { GuestListOccupancy.eventLocalDate(it.temporaryEventDate!!) }
    val nights = jobs.groupBy { ShiftNights.nightOf(it.date, offsetHours) }
    val names = volunteers.associate { it.id to it.fullName }
    val byVolunteer = VolunteerActivityManager.groupJobsByVolunteerId(jobs)
    val lastAhead = today.plusDays(DashboardWindowDays)
    val firstBack = today.minusDays(DashboardWindowDays - 1)
    return TodayData(
        today = today,
        occupancy = GuestListOccupancy.snapshot(
            guests = guests,
            volunteers = volunteers,
            jobs = jobs,
            jobTypeConfigs = configs,
            currentTime = now,
            offsetHours = offsetHours,
            isTemporaryOnList = { it == today },
        ),
        lists = temporary.filterKeys { !it.isBefore(today) && !it.isAfter(lastAhead) }.toSortedMap().flatMap { (day, people) ->
            people.groupBy { it.temporaryArtistName.trim() to it.listVenueValue().ifEmpty { it.venueName.trim() } }
                .map { (key, list) -> TemporaryList(day, key.first, key.second, list.size, list.sumOf { it.invitations.coerceAtLeast(0) }) }
                .sortedByDescending { it.people + it.invites }
        },
        shiftDays = nights.filterKeys { !it.isBefore(firstBack) && !it.isAfter(today) }.toSortedMap(compareByDescending { it }).map { (day, list) ->
            ShiftDay(
                day,
                list.groupBy { it.jobTypeName }
                    .map { (type, shifts) -> ShiftTeam(type, shifts.map { names[it.volunteerId].orEmpty().ifBlank { "?" } }.sorted()) }
                    .sortedWith(compareByDescending<ShiftTeam> { it.names.size }.thenBy { it.type }),
            )
        },
        coming = (temporary.keys + nights.keys).filter { it.isAfter(today) && !it.isAfter(lastAhead) }.distinct().sorted().map { day ->
            val list = temporary[day].orEmpty()
            ComingDay(
                day = day,
                artists = list.map { it.temporaryArtistName.trim() }.filter { it.isNotEmpty() }.distinct(),
                temporaryGuests = list.size,
                shifts = nights[day].orEmpty().size,
            )
        },
        volunteers = volunteers.size,
        activeVolunteers = volunteers.count { VolunteerActivityManager.isVolunteerActive(it, byVolunteer[it.id]) },
        freeDrinks = BenefitCalculator.calculateTotalFreeDrinks(volunteers, jobs, configs, currentTime = now, offsetHours = offsetHours),
    )
}

/**
 * POS sales of the last [DashboardWindowDays] event days, today included: a sale at two in the
 * morning still belongs to the evening before.
 */
internal fun recentSales(transfers: List<AccountTransfer>, today: LocalDate, offsetHours: Int): SalesSummary {
    val firstDay = today.minusDays(DashboardWindowDays - 1)
    val sales = transfers.filter {
        it.type == AccountTransferType.POS_SALE && it.affectsAccountLedger() &&
            ShiftNights.nightOf(it.createdAt, offsetHours).let { day -> !day.isBefore(firstDay) && !day.isAfter(today) }
    }
    return SalesSummary(sales.sumOf { it.cashAmountPaid ?: 0.0 }, sales.sumOf { it.creditAmountPaid ?: 0.0 }, sales.size)
}

internal fun volunteerCredits(balances: Map<AccountHolderKey, Double>): Double =
    balances.entries.filter { it.key.holderType == AccountHolderType.VOLUNTEER }.sumOf { it.value }

/**
 * Credits used on each of the last [DashboardWindowDays] event days, the oldest first and today last,
 * for the small bars of the phone card. Same days and same rule as [recentSales].
 */
internal fun dailyCredits(transfers: List<AccountTransfer>, today: LocalDate, offsetHours: Int): List<Double> {
    val firstDay = today.minusDays(DashboardWindowDays - 1)
    val byDay = transfers.asSequence()
        .filter { it.type == AccountTransferType.POS_SALE && it.affectsAccountLedger() }
        .map { ShiftNights.nightOf(it.createdAt, offsetHours) to (it.creditAmountPaid ?: 0.0) }
        .filter { (day, _) -> !day.isBefore(firstDay) && !day.isAfter(today) }
        .groupBy({ it.first }, { it.second })
    return (0 until DashboardWindowDays.toInt()).map { i -> byDay[firstDay.plusDays(i.toLong())].orEmpty().sum() }
}

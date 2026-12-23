package com.eventmanager.app.ui.screens.dashboard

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

internal data class TemporaryList(val artist: String, val venue: String, val people: Int, val invites: Int)

internal data class ShiftTeam(val type: String, val names: List<String>)

internal data class ComingDay(val day: LocalDate, val artists: List<String>, val temporaryGuests: Int, val shifts: Int)

internal data class SalesToday(val cash: Double, val credit: Double, val count: Int)

/** Everything the "today" page shows, computed once per change of the data. */
internal data class TodayData(
    val today: LocalDate,
    val occupancy: GuestListOccupancy.Snapshot,
    val lists: List<TemporaryList>,
    val teams: List<ShiftTeam>,
    val coming: List<ComingDay>,
    val volunteers: Int,
    val activeVolunteers: Int,
    val freeDrinks: Int,
) {
    val shiftCount: Int get() = teams.sumOf { it.names.size }
}

internal fun todayData(
    today: LocalDate,
    now: Long,
    guests: List<Guest>,
    volunteers: List<Volunteer>,
    jobs: List<Job>,
    configs: List<JobTypeConfig>,
    offsetHours: Int,
    maxComingDays: Int = 4,
): TodayData {
    val temporary = guests.filter { it.isTemporaryGuest && it.temporaryEventDate != null }
        .groupBy { GuestListOccupancy.eventLocalDate(it.temporaryEventDate!!) }
    val nights = jobs.groupBy { ShiftNights.nightOf(it.date, offsetHours) }
    val names = volunteers.associate { it.id to it.fullName }
    val byVolunteer = VolunteerActivityManager.groupJobsByVolunteerId(jobs)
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
        lists = temporary[today].orEmpty()
            .groupBy { it.temporaryArtistName.trim() to it.temporaryVenueName.ifBlank { it.venueName }.trim() }
            .map { (key, list) -> TemporaryList(key.first, key.second, list.size, list.sumOf { it.invitations.coerceAtLeast(0) }) }
            .sortedByDescending { it.people + it.invites },
        teams = nights[today].orEmpty()
            .groupBy { it.jobTypeName }
            .map { (type, list) -> ShiftTeam(type, list.map { names[it.volunteerId].orEmpty().ifBlank { "?" } }.sorted()) }
            .sortedWith(compareByDescending<ShiftTeam> { it.names.size }.thenBy { it.type }),
        coming = (temporary.keys + nights.keys).filter { it > today }.distinct().sorted().take(maxComingDays).map { day ->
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

/** Sales of the current event day: a sale at two in the morning still belongs to the evening before. */
internal fun salesToday(transfers: List<AccountTransfer>, today: LocalDate, offsetHours: Int): SalesToday {
    val sales = transfers.filter {
        it.type == AccountTransferType.POS_SALE && it.affectsAccountLedger() && ShiftNights.nightOf(it.createdAt, offsetHours) == today
    }
    return SalesToday(sales.sumOf { it.cashAmountPaid ?: 0.0 }, sales.sumOf { it.creditAmountPaid ?: 0.0 }, sales.size)
}

internal fun volunteerCredits(balances: Map<AccountHolderKey, Double>): Double =
    balances.entries.filter { it.key.holderType == AccountHolderType.VOLUNTEER }.sumOf { it.value }

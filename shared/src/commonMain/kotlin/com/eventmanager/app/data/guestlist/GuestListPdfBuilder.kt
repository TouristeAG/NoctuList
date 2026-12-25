package com.eventmanager.app.data.guestlist

import com.eventmanager.app.data.models.listVenues
import com.eventmanager.app.data.models.entryVenues
import com.eventmanager.app.data.models.Benefit
import com.eventmanager.app.data.models.BenefitCalculator
import com.eventmanager.app.data.models.Guest
import com.eventmanager.app.data.models.Job
import com.eventmanager.app.data.models.JobTypeConfig
import com.eventmanager.app.data.models.Volunteer
import com.eventmanager.app.data.models.VenueAccess
import com.eventmanager.app.data.models.VenueAccessCatalog
import com.eventmanager.app.data.models.VolunteerRank
import com.eventmanager.app.data.models.temporaryAccessIdSet
import com.eventmanager.app.data.utils.DateTimeUtils
import com.eventmanager.app.data.utils.GuestListOccupancy
import java.text.Normalizer
import java.time.LocalDate
import java.time.ZoneId

/** Pure selection rules of the guest list PDF (spec section 6). Read only. */
object GuestListPdfBuilder {

    /**
     * Sorted by name, ignoring accents and case. `applyExclusions = false` for the on-screen list.
     * [checkCancelled] runs once per volunteer; it may throw to stop a computation that is no longer wanted.
     */
    fun build(
        guests: List<Guest>,
        volunteers: List<Volunteer>,
        jobs: List<Job>,
        jobTypeConfigs: List<JobTypeConfig>,
        venueAccesses: List<VenueAccess>,
        selection: GuestListSelection,
        nowMillis: Long,
        offsetHours: Int,
        applyExclusions: Boolean = true,
        zone: ZoneId = ZoneId.of("Europe/Zurich"),
        checkCancelled: () -> Unit = {},
    ): List<GuestListEntry> {
        val first = minOf(selection.startDay, selection.endDay)
        val last = maxOf(selection.startDay, selection.endDay)
        val days = generateSequence(first) { it.plusDays(1) }.takeWhile { !it.isAfter(last) }.toList()
        val isSingleDay = first == last

        val entries = mutableListOf<GuestListEntry>()
        if (selection.includePermanent) {
            entries += permanentEntries(guests, selection.venueName)
        }
        if (selection.includeTemporary) {
            entries += temporaryEntries(guests, venueAccesses, selection.venueName, first, last, isSingleDay, zone)
        }
        if (selection.includeVolunteers) {
            entries += volunteerEntries(
                volunteers, jobs, jobTypeConfigs, selection, days, nowMillis, offsetHours, zone, checkCancelled,
            )
        }
        entries += externalEntries(selection.externals)

        return entries
            .asSequence()
            .filter { selection.includePartial || it.validity !is GuestListValidity.Days }
            .filter { !applyExclusions || it.id !in selection.excludedIds }
            .sortedWith(compareBy<GuestListEntry> { sortKey(it.name) }.thenBy { it.id })
            .toList()
    }

    fun totals(entries: List<GuestListEntry>): GuestListTotals {
        val volunteers = entries.count { it.countsAsVolunteer }
        return GuestListTotals(
            people = entries.size,
            plusOnes = entries.sumOf { it.plusOnes },
            volunteers = volunteers,
            guests = entries.size - volunteers,
        )
    }

    // region guests

    private fun permanentEntries(guests: List<Guest>, venueName: String?): List<GuestListEntry> =
        guests
            .filter { !it.isTemporaryGuest && !it.isVolunteerBenefit }
            .filter { venueMatches(venueName, it.entryVenues()) }
            .map { guest ->
                GuestListEntry(
                    id = "g:${guest.nanoId}",
                    name = displayName(guest.name, guest.lastNameAbbreviation),
                    kind = GuestListEntryKind.PERMANENT_GUEST,
                    typeLabel = "",
                    plusOnes = guest.invitations.coerceAtLeast(0),
                    validity = GuestListValidity.Full,
                    remark = "",
                    countsAsVolunteer = false,
                )
            }

    private fun temporaryEntries(
        guests: List<Guest>,
        venueAccesses: List<VenueAccess>,
        venueName: String?,
        first: LocalDate,
        last: LocalDate,
        isSingleDay: Boolean,
        zone: ZoneId,
    ): List<GuestListEntry> = guests
        .filter { it.isTemporaryGuest }
        .mapNotNull { guest ->
            val eventDay = guest.temporaryEventDate
                ?.let { GuestListOccupancy.eventLocalDate(it, zone) }
                ?: return@mapNotNull null
            if (eventDay.isBefore(first) || eventDay.isAfter(last)) return@mapNotNull null
            if (!venueMatches(venueName, guest.listVenues())) return@mapNotNull null
            GuestListEntry(
                id = "g:${guest.nanoId}",
                name = displayName(guest.name, guest.lastNameAbbreviation),
                kind = GuestListEntryKind.TEMPORARY_GUEST,
                typeLabel = guest.temporaryArtistName.trim(),
                plusOnes = guest.invitations.coerceAtLeast(0),
                validity = if (isSingleDay) GuestListValidity.Full else GuestListValidity.Days(listOf(eventDay)),
                remark = VenueAccessCatalog.resolve(venueAccesses, guest.temporaryAccessIdSet())
                    .joinToString(", ") { it.name },
                countsAsVolunteer = false,
            )
        }

    /** With a single venue chosen, "BOTH" and an empty venue stay (they are valid everywhere). */
    /** [guestVenues] null or empty: the person is on every venue's list, as before. */
    private fun venueMatches(selected: String?, guestVenues: List<String>?): Boolean {
        val wanted = selected?.trim().orEmpty()
        if (wanted.isEmpty()) return true
        if (guestVenues.isNullOrEmpty()) return true
        return guestVenues.any { it.trim().equals(wanted, ignoreCase = true) }
    }

    // endregion

    // region volunteers

    private fun volunteerEntries(
        volunteers: List<Volunteer>,
        jobs: List<Job>,
        jobTypeConfigs: List<JobTypeConfig>,
        selection: GuestListSelection,
        days: List<LocalDate>,
        nowMillis: Long,
        offsetHours: Int,
        zone: ZoneId,
        checkCancelled: () -> Unit,
    ): List<GuestListEntry> {
        val jobsByVolunteer = jobs.groupBy { it.volunteerId }
        val dayContexts = days.map { day -> day to eveningContexts(day, jobTypeConfigs, offsetHours, zone) }
        val nowContext by lazy { BenefitCalculator.CalculationContext(jobTypeConfigs, nowMillis, offsetHours) }
        val ranks = selection.ranks.map(::effectiveRank).toSet()

        // The stored Volunteer.isActive flag is not read: the door does not read it either.
        return volunteers.mapNotNull { volunteer ->
            checkCancelled()
            val volunteerJobs = jobsByVolunteer[volunteer.id] ?: return@mapNotNull null

            var hasAnyAccessDay = false
            val accessDays = mutableListOf<LocalDate>()
            var plusOnes = 0
            for ((day, contexts) in dayContexts) {
                val withAccess = contexts.flatMap { ctx ->
                    val status = BenefitCalculator.calculateWithContext(volunteer, volunteerJobs, ctx)
                    status.activeBenefits.filter { benefit ->
                        benefit.guestListAccess && benefit.isActive &&
                            (benefit.validUntil == null || ctx.currentTime <= benefit.validUntil)
                    }
                }
                if (withAccess.isEmpty()) continue
                hasAnyAccessDay = true
                val qualifying = withAccess.filter { effectiveRank(it.rank) in ranks }
                if (qualifying.isEmpty()) continue
                accessDays += day
                plusOnes = maxOf(plusOnes, qualifying.maxOf(::friendInvites))
            }

            val validity: GuestListValidity
            if (accessDays.isNotEmpty()) {
                validity = if (accessDays.size == days.size) GuestListValidity.Full else GuestListValidity.Days(accessDays)
            } else {
                // Unique entries only for volunteers with no access day at all, not for those the rank filter removed.
                if (hasAnyAccessDay || !selection.includeUniqueEntries) return@mapNotNull null
                val status = BenefitCalculator.calculateWithContext(volunteer, volunteerJobs, nowContext)
                val remaining = (status.activeBenefits + status.benefits)
                    .maxOfOrNull { it.futureEventEntriesRemaining ?: 0 } ?: 0
                if (remaining <= 0) return@mapNotNull null
                validity = GuestListValidity.UniqueEntries(remaining)
                plusOnes = 0
            }

            GuestListEntry(
                id = "v:${volunteer.id}",
                name = displayName(volunteer.name, volunteer.lastNameAbbreviation),
                kind = GuestListEntryKind.VOLUNTEER,
                typeLabel = "",
                plusOnes = plusOnes,
                validity = validity,
                remark = "",
                countsAsVolunteer = true,
            )
        }
    }

    /**
     * Two sample instants per evening: 23:59:59 of the calendar day, as the door sees the evening,
     * and the end of the venue day (offset included), so a shift of that evening is counted. The
     * end of the venue day alone can fall after a Galaxie window closes and lose the access the
     * door still grants that evening.
     */
    private fun eveningContexts(
        day: LocalDate,
        jobTypeConfigs: List<JobTypeConfig>,
        offsetHours: Int,
        zone: ZoneId,
    ): List<BenefitCalculator.CalculationContext> {
        val lateEvening = day.atTime(23, 59, 59).atZone(zone).toInstant().toEpochMilli()
        val endOfVenueDay = DateTimeUtils.getEndOfDayWithOffset(
            day.atTime(12, 0).atZone(zone).toInstant().toEpochMilli(),
            offsetHours,
        ).timeInMillis
        return listOf(lateEvening, endOfVenueDay).distinct().map { time ->
            BenefitCalculator.CalculationContext(jobTypeConfigs, time, offsetHours)
        }
    }

    private fun friendInvites(benefit: Benefit): Int = GuestListOccupancy.friendInvitesFromBenefit(benefit)

    /** ETOILE (legacy) and an unknown rank are filed with NOVA. */
    private fun effectiveRank(rank: VolunteerRank?): VolunteerRank = when (rank) {
        null, VolunteerRank.ETOILE -> VolunteerRank.NOVA
        else -> rank
    }

    // endregion

    private fun externalEntries(externals: List<GuestListExternalPerson>): List<GuestListEntry> =
        externals.filter { it.included }.map { person ->
            GuestListEntry(
                id = "x:${person.id}",
                name = person.name.trim(),
                kind = GuestListEntryKind.EXTERNAL,
                typeLabel = if (person.type == GuestListExternalType.CUSTOM) person.customType.trim() else "",
                plusOnes = person.plusOnes.coerceAtLeast(0),
                validity = GuestListValidity.Full,
                remark = person.remark.trim(),
                countsAsVolunteer = person.type == GuestListExternalType.VOLUNTEER,
            )
        }

    private fun displayName(name: String, lastNameAbbreviation: String): String =
        "$name $lastNameAbbreviation".trim()

    private fun sortKey(name: String): String =
        Normalizer.normalize(name, Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .lowercase()
}

package com.eventmanager.app.ui.screens.guestlist

import com.eventmanager.app.data.models.listVenueValue
import com.eventmanager.app.data.models.fullName
import com.eventmanager.app.data.models.Guest
import com.eventmanager.app.data.models.Job
import com.eventmanager.app.data.models.JobTypeConfig
import com.eventmanager.app.data.models.VenueAccess
import com.eventmanager.app.data.models.Volunteer
import com.eventmanager.app.data.models.VolunteerRank
import com.eventmanager.app.data.models.temporaryAccessIdSet
import com.eventmanager.app.data.models.temporaryBatchKey
import com.eventmanager.app.data.models.temporaryEntryValidated
import com.eventmanager.app.data.models.BenefitCalculator
import com.eventmanager.app.ui.utils.GuestListDefaultZoneId
import java.text.Collator
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

/** One artist's (or one portal holder's) temporary list for one day. */
internal data class TemporaryList(
    val key: String,
    val name: String,
    val venueName: String,
    val day: LocalDate,
    val guests: List<Guest>,
) {
    val entered: Int get() = guests.count { it.temporaryEntryValidated }
}

/** Who may enter, read once per change of the data. Nothing here talks to the door: entries are only read. */
internal class GuestListData(
    val guests: List<Guest>,
    val volunteers: List<Volunteer>,
    private val jobs: List<Job>,
    private val configs: List<JobTypeConfig>,
    accessCatalog: List<VenueAccess>,
    val today: LocalDate,
    private val offsetHours: Int,
    private val now: Long = System.currentTimeMillis(),
    val zone: ZoneId = GuestListDefaultZoneId,
) {
    val volunteersById: Map<String, Volunteer> = volunteers.associateBy { it.id }
    private val accessesById: Map<String, VenueAccess> = accessCatalog.associateBy { it.id }
    private val jobsByVolunteer: Map<String, List<Job>> = jobs.groupBy { it.volunteerId }
    private val ranks = HashMap<String, VolunteerRank?>()

    val permanents: List<Guest> = guests.filter { !it.isTemporaryGuest && !it.isVolunteerBenefit }.sortedBy { it.name.lowercase() }
    val volunteerGuests: List<Guest> = guests.filter { it.isVolunteerBenefit }.sortedBy { displayName(it).lowercase() }
    private val temporaries: List<Guest> = guests.filter { it.isTemporaryGuest && it.temporaryEventDate != null }

    val temporariesByDay: Map<LocalDate, List<Guest>> = temporaries.groupBy { dayOf(it.temporaryEventDate!!) }

    fun dayOf(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()

    fun temporariesOn(day: LocalDate): List<Guest> = temporariesByDay[day].orEmpty().sortedBy { it.name.lowercase() }

    fun listsOn(day: LocalDate): List<TemporaryList> =
        temporariesByDay[day].orEmpty()
            .groupBy { it.temporaryBatchKey() }
            .map { (key, members) ->
                val first = members.first()
                TemporaryList(
                    key = key,
                    name = first.temporaryArtistName.ifBlank { first.name },
                    venueName = first.listVenueValue().ifEmpty { first.venueName },
                    day = day,
                    guests = members.sortedBy { it.name.lowercase() },
                )
            }
            .sortedBy { it.name.lowercase() }

    /** Lower-cased names that appear more than once among the temporaries of [day]. */
    fun duplicateNamesOn(day: LocalDate): Set<String> =
        temporariesByDay[day].orEmpty()
            .groupingBy { normalized(it.name) }
            .eachCount()
            .filterValues { it > 1 }
            .keys

    fun isDuplicate(guest: Guest, day: LocalDate): Boolean = normalized(guest.name) in duplicateNamesOn(day)

    fun listNameOf(guest: Guest): String = guest.temporaryArtistName.ifBlank { guest.name }

    fun accessNames(guest: Guest): List<String> =
        guest.temporaryAccessIdSet().mapNotNull { accessesById[it]?.name }.sorted()

    fun volunteerOf(guest: Guest): Volunteer? = guest.volunteerId?.let { volunteersById[it] }

    fun displayName(guest: Guest): String = volunteerOf(guest)?.fullName ?: guest.fullName

    fun rankOf(guest: Guest): VolunteerRank? {
        val id = guest.volunteerId ?: return null
        if (ranks.containsKey(id)) return ranks[id]
        val rank = volunteersById[id]?.let {
            BenefitCalculator.calculateVolunteerBenefitStatusFromVolunteerJobs(it, jobsByVolunteer[id].orEmpty(), configs, now, offsetHours).rank
        }
        ranks[id] = rank
        return rank
    }

    /** Temporaries of [day] with no e-mail anywhere: their QR code cannot be mailed. */
    fun withoutEmailOn(day: LocalDate): List<Guest> =
        temporariesByDay[day].orEmpty().filter { it.email.isBlank() && it.temporaryContactEmail.isBlank() }

    /** Everyone who may enter on [day]: permanents, volunteers with an entry benefit and that day's temporaries. */
    fun countOn(day: LocalDate): Int = permanents.size + volunteerGuests.size + temporariesByDay[day].orEmpty().size

    fun invitationsOn(day: LocalDate): Int = permanents.sumOf { it.invitations } + volunteerGuests.sumOf { it.invitations }

    /**
     * [rows] in the order of [sort]. Names follow the language's own alphabet (É next to E), and
     * equal values fall back to the name.
     */
    fun sorted(rows: List<Guest>, sort: GuestSort, locale: Locale = Locale.getDefault()): List<Guest> {
        if (sort == GuestSort.Type) return rows
        val collator = Collator.getInstance(locale).apply { strength = Collator.SECONDARY }
        val byName = Comparator<Guest> { a, b -> collator.compare(displayName(a).trim(), displayName(b).trim()) }
        return rows.sortedWith(
            when (sort) {
                GuestSort.Type, GuestSort.Venue, GuestSort.NameAsc -> byName
                GuestSort.NameDesc -> byName.reversed()
                GuestSort.Invitations -> compareByDescending<Guest> { it.invitations }.then(byName)
            },
        )
    }

    companion object {
        fun normalized(name: String): String = name.trim().replace(Regex("\\s+"), " ").lowercase()
    }
}

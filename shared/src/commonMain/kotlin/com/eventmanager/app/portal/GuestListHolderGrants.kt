package com.eventmanager.app.portal

import com.eventmanager.app.data.models.Guest
import com.eventmanager.app.data.models.Job
import com.eventmanager.app.data.models.JobTypeConfig
import com.eventmanager.app.data.models.Volunteer

/**
 * The guest list grants of every portal profile: the manual ones and, for a volunteer, those of
 * their shifts (spec 2026-11-26 guest list periods §5.3). Shared by the publisher and the edit
 * processor so both see the same covered days. Callers pass the rows of one organization.
 */
object GuestListHolderGrants {
    /** One portal profile row, the name it goes by and the grants it carries. */
    data class Holder(val uid: String, val name: String, val grants: List<GuestListGrant>)

    fun holders(
        volunteers: List<Volunteer>,
        guests: List<Guest>,
        jobs: List<Job>,
        configs: List<JobTypeConfig>,
        offsetHours: Int,
    ): List<Holder> {
        // Volunteer.id is the QR secret: used here to find the jobs, never written anywhere.
        val jobsByVolunteer = jobs.groupBy { it.volunteerId }
        return volunteers.filter { it.portalEnabled && it.portalUid.isNotBlank() }.map { v ->
            Holder(
                v.portalUid,
                "${v.name} ${v.lastNameAbbreviation}".trim(),
                GuestListGrants.decode(v.guestListGrantsJson) +
                    ShiftGuestListGrants.of(jobsByVolunteer[v.id].orEmpty(), configs, v.guestListGrantsJson, offsetHours),
            )
        } + guests.filter { it.portalEnabled && it.portalUid.isNotBlank() }.map { g ->
            Holder(g.portalUid, "${g.name} ${g.lastNameAbbreviation}".trim(), GuestListGrants.decode(g.guestListGrantsJson))
        }
    }

    /** Every grant of each account, by uid; accounts without any grant are left out. */
    fun byUid(
        volunteers: List<Volunteer>,
        guests: List<Guest>,
        jobs: List<Job>,
        configs: List<JobTypeConfig>,
        offsetHours: Int,
    ): Map<String, List<GuestListGrant>> =
        holders(volunteers, guests, jobs, configs, offsetHours)
            .groupBy({ it.uid }, { it.grants })
            .mapValues { (_, lists) -> lists.flatten() }
            .filterValues { it.isNotEmpty() }
}

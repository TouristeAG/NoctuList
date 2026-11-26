package com.eventmanager.app.portal

import com.eventmanager.app.data.models.Guest
import com.eventmanager.app.data.models.Job
import com.eventmanager.app.data.models.JobTypeConfig
import com.eventmanager.app.data.models.Volunteer

/**
 * The guest list grants of every portal profile: the manual ones and, for a volunteer, those of
 * their shifts (spec 2026-11-26 guest list periods §5.3). Shared by the publisher and the edit
 * processor so both see the same covered days. Callers pass the profile rows of one organization;
 * jobs and shift types are scoped to [orgId] here, since shift types are matched by name only.
 */
object GuestListHolderGrants {
    /** One portal profile row, the name it goes by and the grants it carries. */
    data class Holder(val uid: String, val name: String, val grants: List<GuestListGrant>)

    /** Jobs of [orgId] (rows without an org are kept). */
    fun jobsOfOrg(orgId: String, jobs: List<Job>): List<Job> =
        jobs.filter { it.firebaseOrgId.isBlank() || it.firebaseOrgId == orgId }

    /** Shift types of [orgId] (rows without an org are kept); types are matched by name only, so scope first. */
    fun configsOfOrg(orgId: String, configs: List<JobTypeConfig>): List<JobTypeConfig> =
        configs.filter { it.firebaseOrgId.isBlank() || it.firebaseOrgId == orgId }

    fun holders(
        orgId: String,
        volunteers: List<Volunteer>,
        guests: List<Guest>,
        jobs: List<Job>,
        configs: List<JobTypeConfig>,
        offsetHours: Int,
    ): List<Holder> {
        val orgConfigs = configsOfOrg(orgId, configs)
        // Volunteer.id is the QR secret: used here to find the jobs, never written anywhere.
        val jobsByVolunteer = jobsOfOrg(orgId, jobs).groupBy { it.volunteerId }
        return volunteers.filter { it.portalEnabled && it.portalUid.isNotBlank() }.map { v ->
            Holder(
                v.portalUid,
                "${v.name} ${v.lastNameAbbreviation}".trim(),
                GuestListGrants.decode(v.guestListGrantsJson) +
                    ShiftGuestListGrants.of(jobsByVolunteer[v.id].orEmpty(), orgConfigs, v.guestListGrantsJson, offsetHours),
            )
        } + guests.filter { it.portalEnabled && it.portalUid.isNotBlank() }.map { g ->
            Holder(g.portalUid, "${g.name} ${g.lastNameAbbreviation}".trim(), GuestListGrants.decode(g.guestListGrantsJson))
        }
    }

    /** Every grant of each account, by uid; accounts without any grant are left out. */
    fun byUid(
        orgId: String,
        volunteers: List<Volunteer>,
        guests: List<Guest>,
        jobs: List<Job>,
        configs: List<JobTypeConfig>,
        offsetHours: Int,
    ): Map<String, List<GuestListGrant>> =
        holders(orgId, volunteers, guests, jobs, configs, offsetHours)
            .groupBy({ it.uid }, { it.grants })
            .mapValues { (_, lists) -> lists.flatten() }
            .filterValues { it.isNotEmpty() }
}

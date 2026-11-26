package com.eventmanager.app.portal

import com.eventmanager.app.data.models.Job
import com.eventmanager.app.data.models.JobTypeConfig

/**
 * Guest list grants given by shift types: computed from the jobs of a profile, never stored.
 * Only the revocations are kept (see [GuestListGrants.revokeShift]).
 */
object ShiftGuestListGrants {
    /**
     * One grant per job whose type is active and has `guestListAccessDays > 0`, unless that job was revoked.
     * Past grants are kept: [GuestListGrant.isActive] decides what is still visible.
     */
    @Suppress("UNUSED_PARAMETER")
    fun of(jobs: List<Job>, configs: List<JobTypeConfig>, grantsJson: String, offsetHours: Int): List<GuestListGrant> {
        val daysByType = configs.filter { it.isActive && it.guestListAccessDays > 0 }
            .associate { it.name.trim().lowercase() to it.guestListAccessDays }
        if (daysByType.isEmpty()) return emptyList()
        val revoked = GuestListGrants.revokedShiftJobs(grantsJson)
        return jobs.mapNotNull { job ->
            if (job.jobNanoId.isBlank() || job.jobNanoId in revoked) return@mapNotNull null
            val days = daysByType[job.jobTypeName.trim().lowercase()] ?: return@mapNotNull null
            val key = GuestListDays.key(job.date)
            val start = GuestListDays.start(key) ?: return@mapNotNull null
            val until = GuestListDays.start(GuestListDays.plusDays(key, days - 1)) ?: return@mapNotNull null
            GuestListGrant(
                id = SHIFT_GRANT_PREFIX + job.jobNanoId,
                eventDateMillis = start,
                untilDateMillis = until,
                jobNanoId = job.jobNanoId,
            )
        }
    }

    /** Name of the job type behind a shift grant, for the app dialog. */
    fun typeNameOf(grant: GuestListGrant, jobs: List<Job>): String? =
        jobs.firstOrNull { it.jobNanoId == grant.jobNanoId && grant.jobNanoId.isNotBlank() }?.jobTypeName
}

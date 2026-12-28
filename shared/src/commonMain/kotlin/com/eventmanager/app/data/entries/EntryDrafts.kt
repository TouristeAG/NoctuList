package com.eventmanager.app.data.entries

import com.eventmanager.app.data.models.EntryKind
import com.eventmanager.app.data.models.EntryReason
import com.eventmanager.app.data.models.EntryVia
import com.eventmanager.app.data.models.Guest
import com.eventmanager.app.data.models.Job
import com.eventmanager.app.data.models.Volunteer
import com.eventmanager.app.data.models.entryVenueValue
import com.eventmanager.app.data.models.fullName
import com.eventmanager.app.data.models.listVenueValue

/*
 * One builder per way in, so every door screen records the same person the same way. A volunteer is
 * always keyed by their volunteer id, also through their benefit row of the Guest List, so a scan and
 * a list mark of the same person are seen as the same person.
 */

/** The id an entry of this Guest List person is kept under (see [EntryRecord.personId]). */
fun entryPersonId(guest: Guest?, volunteer: Volunteer?): String =
    volunteer?.id?.takeIf { it.isNotBlank() }
        ?: guest?.takeIf { it.isVolunteerBenefit }?.volunteerId?.takeIf { it.isNotBlank() }
        ?: guest?.nanoId.orEmpty()

/** A volunteer with free entry tonight; [invites] is their +n. */
fun volunteerFreeEntry(volunteer: Volunteer, invites: Int, via: EntryVia): EntryDraft = EntryDraft(
    kind = EntryKind.VOLUNTEER,
    personId = volunteer.id,
    personName = volunteer.fullName,
    reason = EntryReason.FREE_ENTRY,
    via = via,
    people = 1 + invites.coerceAtLeast(0),
    orgId = volunteer.firebaseOrgId,
)

/**
 * A person on tonight's list: a permanent guest, or a volunteer's benefit row ([volunteer] when it is
 * known). Temporary guests go through [temporaryGuestEntry].
 */
fun guestListEntry(guest: Guest, volunteer: Volunteer?, via: EntryVia): EntryDraft = EntryDraft(
    kind = if (guest.isVolunteerBenefit) EntryKind.VOLUNTEER_GUEST else EntryKind.PERMANENT_GUEST,
    personId = entryPersonId(guest, volunteer),
    personName = volunteer?.fullName ?: guest.fullName,
    reason = EntryReason.GUEST_LIST,
    via = via,
    people = 1 + guest.invitations.coerceAtLeast(0),
    orgId = guest.firebaseOrgId.ifBlank { volunteer?.firebaseOrgId.orEmpty() },
    venueName = guest.entryVenueValue(),
)

/**
 * A volunteer already in tonight let in again without spending a single entry: one person, kept with
 * the [reason] of their first pass. The recorder flags it as a repeat.
 */
fun volunteerRepeatEntry(volunteer: Volunteer, reason: EntryReason, via: EntryVia): EntryDraft = EntryDraft(
    kind = EntryKind.VOLUNTEER,
    personId = volunteer.id,
    personName = volunteer.fullName,
    reason = reason,
    via = via,
    people = 1,
    orgId = volunteer.firebaseOrgId,
)

fun temporaryGuestEntry(guest: Guest, via: EntryVia): EntryDraft = EntryDraft(
    kind = EntryKind.TEMPORARY_GUEST,
    personId = guest.nanoId,
    personName = guest.fullName,
    reason = EntryReason.TEMPORARY,
    via = via,
    people = 1 + guest.invitations.coerceAtLeast(0),
    orgId = guest.firebaseOrgId,
    venueName = guest.listVenueValue(),
)

/**
 * A single-use entry spent: the volunteer and its +[invites], or with [friend] one extra person the
 * volunteer brings (kept under the volunteer's id). [fallbackName] is used when [volunteer] is unknown
 * or has no name, so an entry never keeps an empty name.
 */
fun benefitEntry(
    volunteer: Volunteer?,
    job: Job,
    invites: Int,
    friend: Boolean,
    via: EntryVia,
    fallbackName: String = "",
): EntryDraft = EntryDraft(
    kind = if (friend) EntryKind.FRIEND else EntryKind.VOLUNTEER,
    personId = job.volunteerId,
    personName = volunteer?.fullName?.takeIf { it.isNotBlank() } ?: fallbackName,
    reason = if (friend) EntryReason.PLUS_ONE else EntryReason.UNIQUE_ENTRY,
    via = via,
    people = if (friend) 1 else 1 + invites.coerceAtLeast(0),
    orgId = volunteer?.firebaseOrgId?.ifBlank { null } ?: job.firebaseOrgId,
    jobId = job.jobNanoId,
)

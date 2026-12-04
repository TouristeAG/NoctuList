package com.eventmanager.app.data.cloakroom

import com.eventmanager.app.data.models.CloakroomCard
import com.eventmanager.app.data.models.VenueEntity

data class CloakroomVenueRef(val orgId: String, val venueName: String)

/** Active venues of [orgIds], plus venue names that only exist on cards, sorted by org then name. */
fun cloakroomVenueOptions(
    venues: List<VenueEntity>,
    cards: List<CloakroomCard>,
    orgIds: Set<String>,
): List<CloakroomVenueRef> {
    val fromVenues = venues
        .filter { it.isActive && it.firebaseOrgId in orgIds && it.name.isNotBlank() }
        .map { CloakroomVenueRef(it.firebaseOrgId, it.name.trim()) }
    val fromCards = cards
        .filter { it.firebaseOrgId in orgIds && it.venueName.isNotBlank() }
        .map { CloakroomVenueRef(it.firebaseOrgId, it.venueName) }
    return (fromVenues + fromCards)
        .distinct()
        .sortedWith(compareBy({ it.orgId }, { it.venueName.lowercase() }, { it.venueName }))
}

/**
 * The only option there is, else null: with several venues every device asks once, whatever
 * cards already exist, so two devices never start on different venues without anyone choosing.
 */
fun defaultCloakroomVenue(options: List<CloakroomVenueRef>): CloakroomVenueRef? = options.singleOrNull()

/**
 * The venue to save as this device's choice when the screen falls back to [shown]: only when
 * nothing was saved yet. A saved venue missing from the options (org view switched, venues not
 * loaded yet) is kept, so the door device is never re-pointed silently.
 */
fun cloakroomVenueToPersist(saved: CloakroomVenueRef?, shown: CloakroomVenueRef?): CloakroomVenueRef? =
    if (saved == null) shown else null

fun List<CloakroomCard>.forVenue(ref: CloakroomVenueRef): List<CloakroomCard> =
    filter { it.firebaseOrgId == ref.orgId && it.venueName == ref.venueName }.sortedBy { it.number }

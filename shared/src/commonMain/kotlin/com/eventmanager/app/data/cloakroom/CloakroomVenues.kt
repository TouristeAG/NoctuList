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

/** The single option that has cards, else null. */
fun defaultCloakroomVenue(options: List<CloakroomVenueRef>, cards: List<CloakroomCard>): CloakroomVenueRef? =
    options.filter { ref -> cards.any { it.firebaseOrgId == ref.orgId && it.venueName == ref.venueName } }
        .singleOrNull()

fun List<CloakroomCard>.forVenue(ref: CloakroomVenueRef): List<CloakroomCard> =
    filter { it.firebaseOrgId == ref.orgId && it.venueName == ref.venueName }.sortedBy { it.number }

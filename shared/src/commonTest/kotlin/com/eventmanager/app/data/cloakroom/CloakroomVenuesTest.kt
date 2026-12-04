package com.eventmanager.app.data.cloakroom

import com.eventmanager.app.data.models.CloakroomCard
import com.eventmanager.app.data.models.VenueEntity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CloakroomVenuesTest {
    private fun venue(name: String, org: String = "org1", active: Boolean = true) =
        VenueEntity(name = name, isActive = active, firebaseOrgId = org)

    private fun card(venueName: String, org: String = "org1", number: Int = 1) =
        CloakroomCard(firebaseOrgId = org, venueName = venueName, number = number)

    @Test
    fun optionsListActiveVenuesOfOrg() {
        val options = cloakroomVenueOptions(
            listOf(venue("B"), venue("A"), venue("Closed", active = false)),
            emptyList(),
            setOf("org1"),
        )
        assertEquals(listOf(CloakroomVenueRef("org1", "A"), CloakroomVenueRef("org1", "B")), options)
    }

    @Test
    fun renamedVenueStaysVisible() {
        val options = cloakroomVenueOptions(listOf(venue("New name")), listOf(card("Old name")), setOf("org1"))
        assertEquals(
            listOf(CloakroomVenueRef("org1", "New name"), CloakroomVenueRef("org1", "Old name")),
            options,
        )
    }

    @Test
    fun otherOrgExcluded() {
        val options = cloakroomVenueOptions(
            listOf(venue("A"), venue("B", org = "org2")),
            listOf(card("C", org = "org2")),
            setOf("org1"),
        )
        assertEquals(listOf(CloakroomVenueRef("org1", "A")), options)
    }

    @Test
    fun defaultIsTheOnlyVenueWithCards() {
        val cards = listOf(card("B"))
        val options = cloakroomVenueOptions(listOf(venue("A"), venue("B")), cards, setOf("org1"))
        assertEquals(CloakroomVenueRef("org1", "B"), defaultCloakroomVenue(options, cards))
    }

    @Test
    fun noDefaultWhenTwoVenuesHaveCards() {
        val cards = listOf(card("A"), card("B"))
        val options = cloakroomVenueOptions(listOf(venue("A"), venue("B")), cards, setOf("org1"))
        assertNull(defaultCloakroomVenue(options, cards))
    }

    @Test
    fun fallbackIsPersistedOnlyWhenNothingWasSaved() {
        val a = CloakroomVenueRef("org1", "A")
        val b = CloakroomVenueRef("org1", "B")
        assertEquals(a, cloakroomVenueToPersist(saved = null, shown = a))
        assertNull(cloakroomVenueToPersist(saved = null, shown = null))
        assertNull(cloakroomVenueToPersist(saved = b, shown = a))
        assertNull(cloakroomVenueToPersist(saved = a, shown = a))
    }
}

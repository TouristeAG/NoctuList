package com.eventmanager.app.onboarding

import com.eventmanager.app.data.models.Volunteer
import com.eventmanager.app.portal.PortalGrantResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CardCreationOutcomesTest {
    private val typed = Volunteer(id = "typed", name = "Léa", lastNameAbbreviation = "MARTIN", email = "lea@example.org", phoneNumber = "", dateOfBirth = "")
    private val saved = typed.copy(id = "v1")

    @Test
    fun aPasswordWaitsUntilShown() {
        val o = CardCreationOutcomes()
        o.record(o.generation, "p1", typed, saved, marked = true, grant = PortalGrantResult.Created("secret"))
        assertEquals(saved to PortalGrantResult.Created("secret"), o.grant.value)
        o.consumeGrant()
        assertNull(o.grant.value)
    }

    @Test
    fun twoResultsAreShownOneAfterTheOther() {
        val o = CardCreationOutcomes()
        val other = saved.copy(id = "v2", name = "Hugo")
        o.record(o.generation, "p1", typed, saved, marked = true, grant = PortalGrantResult.Created("first"))
        o.record(o.generation, "p2", typed, other, marked = true, grant = PortalGrantResult.Created("second"))
        // The second result waits behind the first one instead of replacing it.
        assertEquals(saved to PortalGrantResult.Created("first"), o.grant.value)
        o.consumeGrant()
        assertEquals(other to PortalGrantResult.Created("second"), o.grant.value)
        o.consumeGrant()
        assertNull(o.grant.value)
        // A clear empties every held result.
        o.record(o.generation, "p1", typed, saved, marked = true, grant = PortalGrantResult.Created("third"))
        o.record(o.generation, "p2", typed, other, marked = true, grant = PortalGrantResult.Created("fourth"))
        o.clear()
        assertNull(o.grant.value)
        o.consumeGrant()
        assertNull(o.grant.value)
    }

    @Test
    fun everythingIsForgottenOnClear() {
        val o = CardCreationOutcomes()
        o.record(o.generation, "p1", typed, saved, marked = false, grant = PortalGrantResult.Created("secret"))
        o.clear()
        assertNull(o.grant.value)
        assertTrue(o.unlinked.value.isEmpty())
    }

    @Test
    fun aResultArrivingAfterAClearIsDropped() {
        val o = CardCreationOutcomes()
        val started = o.generation
        o.clear()
        o.record(started, "p1", typed, saved, marked = false, grant = PortalGrantResult.Created("secret"))
        assertNull(o.grant.value)
        assertTrue(o.unlinked.value.isEmpty())
    }

    @Test
    fun aSavedVolunteerWhoseCardWasNotMarkedWaitsForItsLink() {
        val o = CardCreationOutcomes()
        // The access failed after the save, and the card was not marked: both are kept.
        o.record(o.generation, "p1", typed, saved, marked = false, grant = PortalGrantResult.Failed("HTTP_500"))
        assertEquals(mapOf("p1" to "v1"), o.unlinked.value)
        assertEquals(saved to PortalGrantResult.Failed("HTTP_500"), o.grant.value)
        o.forget("p1")
        assertTrue(o.unlinked.value.isEmpty())
    }

    @Test
    fun nothingSavedLeavesNoLine() {
        val o = CardCreationOutcomes()
        o.record(o.generation, "p1", typed, null, marked = false, grant = PortalGrantResult.Failed("SAVE_FAILED"))
        assertTrue(o.unlinked.value.isEmpty())
        // The window still says the volunteer was not saved, with the name as typed.
        assertEquals(typed to PortalGrantResult.Failed("SAVE_FAILED"), o.grant.value)
    }

    @Test
    fun aMarkedCardHasNoLine() {
        val o = CardCreationOutcomes()
        o.record(o.generation, "p1", typed, saved, marked = false, grant = null)
        o.record(o.generation, "p1", typed, saved.copy(id = "v2"), marked = true, grant = null)
        assertTrue(o.unlinked.value.isEmpty())
        assertNull(o.grant.value)
    }
}

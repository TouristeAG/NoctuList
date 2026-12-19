package com.eventmanager.app.ui.screens.onboarding

import com.eventmanager.app.portal.SignupFormView
import com.eventmanager.app.portal.VolunteerSignupForm
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class OnboardingSendFormLinkTest {
    private val now = 1_000_000L

    private fun form(status: String, expires: Long = now + 60_000L) = SignupFormView(
        formId = "f1", status = status, guest = false, createdAt = now - 1_000L, expiresAtMillis = expires,
        submittedAt = 0L, reviewedAt = 0L, refusedAt = 0L, reviewRequired = true, onboardingPersonId = "p1",
        prefill = emptyMap(), uid = "", email = "", firstName = "", lastName = "", phone = "", dateOfBirth = "",
        gender = "", photoPath = "",
    )

    @Test
    fun anOpenFormInDateKeepsItsLink() {
        assertNull(linkClosure("f1", form(VolunteerSignupForm.STATUS_OPEN), seen = true, loaded = true, createdExpiry = 0L, now = now))
        assertNull(linkClosure(null, null, seen = false, loaded = true, createdExpiry = 0L, now = now))
    }

    @Test
    fun anAnsweredFormSaysSo() {
        listOf(VolunteerSignupForm.STATUS_REVIEW, VolunteerSignupForm.STATUS_SUBMITTED, VolunteerSignupForm.STATUS_PROCESSING).forEach {
            assertEquals(LinkClosure.ANSWERED, linkClosure("f1", form(it), seen = true, loaded = true, createdExpiry = 0L, now = now), it)
        }
    }

    @Test
    fun aCancelledRefusedOrExpiredFormIsGone() {
        listOf(VolunteerSignupForm.STATUS_CANCELLED, VolunteerSignupForm.STATUS_REFUSED).forEach {
            assertEquals(LinkClosure.GONE, linkClosure("f1", form(it), seen = true, loaded = true, createdExpiry = 0L, now = now), it)
        }
        assertEquals(LinkClosure.GONE, linkClosure("f1", form(VolunteerSignupForm.STATUS_OPEN, expires = now), seen = true, loaded = true, createdExpiry = 0L, now = now))
    }

    @Test
    fun aFormJustCreatedIsNotGoneBeforeTheListHasIt() {
        // Created, not in the list yet: still shown.
        assertNull(linkClosure("f1", null, seen = false, loaded = true, createdExpiry = now + 60_000L, now = now))
        // Seen once, then removed (cancelled and deleted by another admin): gone.
        assertEquals(LinkClosure.GONE, linkClosure("f1", null, seen = true, loaded = true, createdExpiry = now + 60_000L, now = now))
        // The list is not loaded (offline start): nothing concluded.
        assertNull(linkClosure("f1", null, seen = true, loaded = false, createdExpiry = now + 60_000L, now = now))
        // Past its date by its own creation time.
        assertEquals(LinkClosure.GONE, linkClosure("f1", null, seen = false, loaded = false, createdExpiry = now, now = now))
    }
}

package com.eventmanager.app.onboarding

import com.eventmanager.app.data.models.Volunteer
import com.eventmanager.app.portal.SignupFormView
import com.eventmanager.app.portal.VolunteerSignupForm
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OnboardingAccountLogicTest {
    private val sentAt = 1_766_000_000_000L
    private val expires = sentAt + VolunteerSignupForm.VALIDITY_MILLIS

    private fun account(state: OnboardingAccountState, formId: String = "form-1") =
        OnboardingAccount(state = state, formId = formId, at = sentAt)

    private fun form(status: String, formId: String = "form-1") = SignupFormView(
        formId = formId, status = status, guest = false, createdAt = sentAt, expiresAtMillis = expires,
        submittedAt = 0L, reviewedAt = 0L, refusedAt = 0L, reviewRequired = true, onboardingPersonId = "p1",
        prefill = emptyMap(), uid = "", email = "", firstName = "", lastName = "",
        phone = "", dateOfBirth = "", gender = "", photoPath = "",
    )

    private val sent = account(OnboardingAccountState.FORM_SENT)

    @Test
    fun anOpenFormIsFormSent() {
        assertEquals(AccountDisplay.FORM_SENT, accountState(sent, form("OPEN"), true, sentAt + 1))
        assertEquals(AccountDisplay.FORM_SENT, accountState(sent, form("OPEN"), true, expires - 1))
    }

    @Test
    fun anOpenFormPastItsDateIsExpired() {
        assertEquals(AccountDisplay.LINK_EXPIRED, accountState(sent, form("OPEN"), true, expires))
    }

    @Test
    fun aFormInReviewIsToReview() {
        assertEquals(AccountDisplay.TO_REVIEW, accountState(sent, form("REVIEW"), true, sentAt + 1))
        // A form in review never expires: it waits for an admin without limit.
        assertEquals(AccountDisplay.TO_REVIEW, accountState(sent, form("REVIEW"), true, expires + 1))
        assertEquals(AccountDisplay.TO_REVIEW, accountState(account(OnboardingAccountState.TO_REVIEW), form("REVIEW"), true, sentAt))
    }

    @Test
    fun aValidatedFormIsCreatingUntilItIsGone() {
        assertEquals(AccountDisplay.CREATING, accountState(sent, form("SUBMITTED"), true, sentAt + 1))
        assertEquals(AccountDisplay.CREATING, accountState(sent, form("PROCESSING"), true, sentAt + 1))
        assertEquals(AccountDisplay.FORM_SENT, accountState(sent, null, true, sentAt + 1))
    }

    @Test
    fun anActiveCardStaysActiveWhateverTheFormSays() {
        val active = OnboardingAccount(OnboardingAccountState.ACTIVE, "form-1", "vol-1", sentAt, "")
        for (status in listOf("OPEN", "REVIEW", "SUBMITTED", "PROCESSING", "REFUSED", "CANCELLED")) {
            assertEquals(AccountDisplay.ACTIVE, accountState(active, form(status), true, expires + 1), status)
        }
        assertEquals(AccountDisplay.ACTIVE, accountState(active, null, true, expires + 1))
        assertEquals(AccountDisplay.ACTIVE, accountState(active, null, false, sentAt))
        assertEquals(AccountDisplay.NONE, accountState(OnboardingAccount(), form("REVIEW"), true, sentAt))
        val refused = OnboardingAccount(OnboardingAccountState.REFUSED, "form-1", "", sentAt, "")
        assertEquals(AccountDisplay.REFUSED, accountState(refused, form("OPEN"), true, sentAt))
        assertEquals(AccountDisplay.REFUSED, accountState(refused, null, false, sentAt))
    }

    @Test
    fun aFormRemovedBeforeItsDateStaysFormSent() {
        assertEquals(AccountDisplay.FORM_SENT, accountState(sent, null, true, expires - 1))
    }

    @Test
    fun aFormRemovedAfterSevenDaysIsExpired() {
        assertEquals(AccountDisplay.LINK_EXPIRED, accountState(sent, null, true, expires))
        assertEquals(AccountDisplay.LINK_EXPIRED, accountState(account(OnboardingAccountState.TO_REVIEW), null, true, expires))
    }

    @Test
    fun aRefusedFormShowsRefusedBeforeTheCardSaysSo() {
        assertEquals(AccountDisplay.REFUSED, accountState(sent, form("REFUSED"), true, sentAt + 1))
        assertEquals(AccountDisplay.REFUSED, accountState(account(OnboardingAccountState.TO_REVIEW), form("REFUSED"), true, sentAt + 1))
    }

    @Test
    fun aFormOfAnotherCardIsIgnored() {
        // A form whose id is not the card's (a stale or misrouted document) says nothing about this card.
        for (status in listOf("OPEN", "REVIEW", "SUBMITTED", "PROCESSING", "REFUSED", "CANCELLED")) {
            val other = form(status, formId = "form-2")
            assertEquals(accountState(sent, null, true, sentAt + 1), accountState(sent, other, true, sentAt + 1), status)
            assertEquals(accountState(sent, null, true, expires), accountState(sent, other, true, expires), status)
            assertEquals(accountState(sent, null, false, sentAt + 1), accountState(sent, other, false, sentAt + 1), status)
        }
        assertEquals(AccountDisplay.FORM_SENT, accountState(sent, form("REVIEW", formId = "form-2"), true, sentAt + 1))
    }

    @Test
    fun aCancelledFormIsExpired() {
        assertEquals(AccountDisplay.LINK_EXPIRED, accountState(sent, form("CANCELLED"), true, sentAt + 1))
    }

    @Test
    fun nothingIsGuessedBeforeTheFormsAreLoaded() {
        assertEquals(AccountDisplay.FORM_SENT, accountState(sent, null, false, expires + 1))
        assertEquals(AccountDisplay.TO_REVIEW, accountState(account(OnboardingAccountState.TO_REVIEW), null, false, expires + 1))
    }

    @Test
    fun twoDevicesWithTheSameDocumentsShowTheSameState() {
        val forms = listOf(null, form("OPEN"), form("REVIEW"), form("SUBMITTED"), form("PROCESSING"), form("REFUSED"), form("CANCELLED"))
        val accounts = OnboardingAccountState.entries.map { account(it) }
        for (a in accounts) for (f in forms) for (loaded in listOf(true, false)) for (now in listOf(sentAt, expires)) {
            assertEquals(accountState(a, f, loaded, now), accountState(a, f, loaded, now))
        }
    }

    @Test
    fun patchesCarryAllFiveKeys() {
        val active = activePatch("form-1", "vol-1", 7L)
        assertEquals(
            mapOf(
                "noctulist" to mapOf("state" to "ACTIVE", "formId" to "form-1", "volunteerId" to "vol-1", "at" to 7.0, "uid" to ""),
                "lastModified" to 7.0,
            ),
            active,
        )
        assertEquals(
            mapOf(
                "noctulist" to mapOf("state" to "REFUSED", "formId" to "form-1", "volunteerId" to "", "at" to 8.0, "uid" to ""),
                "lastModified" to 8.0,
            ),
            refusedPatch("form-1", 8L),
        )
    }

    // ---- Duplicates ----

    private val fields = listOf(
        OnboardingField("f_email", "E-mail", OnboardingTarget.EMAIL, true, true, ""),
        OnboardingField("f_phone", "Téléphone", OnboardingTarget.PHONE, true, true, ""),
    )

    private fun card(email: String, phone: String) = OnboardingPerson(
        id = "p1", status = OnboardingStatus.ACTIVE, columnId = "c", order = 0.0, seen = true,
        createdAt = 1L, archivedAt = 0L, lastModified = 1L, source = OnboardingSource(OnboardingSourceKind.MANUAL),
        fields = mapOf("f_email" to email, "f_phone" to phone), edited = emptySet(), checks = emptyMap(), note = "",
    )

    private fun volunteer(id: String, email: String = "", phone: String = "", org: String = "org-a") =
        Volunteer(id = id, name = id, lastNameAbbreviation = "", email = email, phoneNumber = phone, firebaseOrgId = org)

    @Test
    fun sameEmailInAnotherCaseIsADuplicate() {
        assertEquals("lea@example.org", emailKey("  Lea@Example.ORG "))
        val matches = volunteerMatches(card("Lea@Example.org", ""), fields, listOf(volunteer("v1", email = " lea@example.ORG")), "org-a")
        assertEquals(listOf("v1" to DuplicateReason.EMAIL), matches.map { it.volunteer.id to it.reason })
    }

    @Test
    fun anInternationalAndANationalNumberMatch() {
        assertEquals("41795550142", phoneKey("+41 79 555 01 42"))
        assertEquals("795550142", phoneKey("079 555 01 42"))
        assertEquals("41795550142", phoneKey("0041795550142"))
        assertTrue(phonesMatch("+41 79 555 01 42", "079 555 01 42"))
        assertTrue(phonesMatch("0041795550142", "+41 79 555 01 42"))
        assertTrue(phonesMatch("079 555 01 42", "0041795550142"))
        val matches = volunteerMatches(card("", "079 555 01 42"), fields, listOf(volunteer("v1", phone = "+41795550142")), "org-a")
        assertEquals(listOf("v1" to DuplicateReason.PHONE), matches.map { it.volunteer.id to it.reason })
    }

    @Test
    fun shortNumbersNeverMatchByTheirEnd() {
        assertFalse(phonesMatch("5550142", "+41795550142"))
        assertFalse(phonesMatch("", ""))
        assertFalse(phonesMatch("abc", "abc"))
        assertTrue(phonesMatch("5550142", "555 01 42"))
    }

    @Test
    fun aBlankEmailMatchesNobody() {
        val volunteers = listOf(volunteer("v1", email = ""), volunteer("v2", email = "  "))
        assertTrue(volunteerMatches(card(" ", ""), fields, volunteers, "org-a").isEmpty())
    }

    @Test
    fun aVolunteerOfAnotherOrganisationIsNotADuplicate() {
        val volunteers = listOf(
            volunteer("other", email = "lea@example.org", org = "org-b"),
            volunteer("legacy", email = "lea@example.org", org = ""),
        )
        assertEquals(listOf("legacy"), volunteerMatches(card("lea@example.org", ""), fields, volunteers, "org-a").map { it.volunteer.id })
    }

    @Test
    fun emailMatchesComeFirstAndThreeAtMost() {
        val volunteers = listOf(
            volunteer("phone1", phone = "079 555 01 42"),
            volunteer("mail1", email = "lea@example.org"),
            volunteer("both", email = "LEA@example.org", phone = "+41795550142"),
            volunteer("mail2", email = "lea@example.org"),
            volunteer("none", email = "ana@example.org", phone = "078 000 00 00"),
        )
        val matches = volunteerMatches(card("lea@example.org", "+41 79 555 01 42"), fields, volunteers, "org-a")
        assertEquals(listOf("mail1", "both", "mail2"), matches.map { it.volunteer.id })
        assertEquals(DuplicateReason.BOTH, matches[1].reason)
    }

    // ---- Actions of the block « Comptes » ----

    @Test
    fun aCardWithoutAccountOffersTheFormAndTheHand() {
        assertEquals(listOf(AccountAction.SEND_FORM, AccountAction.CREATE_BY_HAND), accountActions(AccountDisplay.NONE))
    }

    @Test
    fun aSentFormOffersItsLinkAndItsCancellation() {
        assertEquals(
            listOf(AccountAction.SHOW_LINK, AccountAction.CANCEL_FORM, AccountAction.CREATE_BY_HAND),
            accountActions(AccountDisplay.FORM_SENT),
        )
    }

    @Test
    fun anExpiredOrRefusedCardOffersToSendAgain() {
        val again = listOf(AccountAction.SEND_FORM, AccountAction.CREATE_BY_HAND)
        assertEquals(again, accountActions(AccountDisplay.LINK_EXPIRED))
        assertEquals(again, accountActions(AccountDisplay.REFUSED))
    }

    @Test
    fun aPendingRequestOnlyOffersToReview() {
        assertEquals(listOf(AccountAction.REVIEW), accountActions(AccountDisplay.TO_REVIEW))
        assertEquals(emptyList(), accountActions(AccountDisplay.CREATING))
    }

    @Test
    fun anActiveCardOffersNothing() {
        assertEquals(emptyList(), accountActions(AccountDisplay.ACTIVE))
    }

    // ---- When the board must look again ----

    private fun cardWith(id: String, account: OnboardingAccount) =
        card("a@example.org", "").copy(id = id, account = account)

    @Test
    fun theBoardWakesAtTheNextExpiry() {
        val early = cardWith("a", sent.copy(formId = "form-1"))
        val late = cardWith("b", sent.copy(formId = "form-2", at = sentAt + 1_000))
        val forms = listOf(form("OPEN"), form("OPEN", "form-2").copy(expiresAtMillis = expires + 1_000))
        assertEquals(expires, nextAccountExpiry(listOf(early, late), forms, true, sentAt + 1))
        // Past the first one, the second is next; past both, nothing.
        assertEquals(expires + 1_000, nextAccountExpiry(listOf(early, late), forms, true, expires))
        assertEquals(null, nextAccountExpiry(listOf(early, late), forms, true, expires + 1_000))
    }

    @Test
    fun aBoardWithoutSentFormsNeverWakes() {
        val none = cardWith("a", OnboardingAccount())
        val review = cardWith("b", sent)
        assertEquals(null, nextAccountExpiry(listOf(none, review), listOf(form("REVIEW")), true, sentAt + 1))
        // Forms not loaded: the card's own date decides.
        assertEquals(sentAt + VolunteerSignupForm.VALIDITY_MILLIS, nextAccountExpiry(listOf(review), emptyList(), false, sentAt + 1))
    }
}

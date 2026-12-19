package com.eventmanager.app.onboarding

import com.eventmanager.app.portal.SignupFormView
import com.eventmanager.app.portal.VolunteerSignupForm
import kotlin.test.Test
import kotlin.test.assertEquals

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
}

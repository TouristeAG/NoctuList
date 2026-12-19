package com.eventmanager.app.onboarding

import com.eventmanager.app.data.remote.firestoreMillis
import com.eventmanager.app.portal.SignupFormView
import com.eventmanager.app.portal.VolunteerSignupForm

/** What the card shows of the person's NoctuList account. */
enum class AccountDisplay { NONE, FORM_SENT, LINK_EXPIRED, TO_REVIEW, CREATING, ACTIVE, REFUSED }

/**
 * The card's account as shown, from the stored [account] and its form document ([form], null when
 * absent). Pure: two devices with the same documents show the same state. Before the forms are
 * loaded ([formsLoaded] false) nothing is guessed from an absent form.
 */
fun accountState(account: OnboardingAccount, form: SignupFormView?, formsLoaded: Boolean, now: Long): AccountDisplay {
    val waiting = when (account.state) {
        OnboardingAccountState.NONE -> return AccountDisplay.NONE
        OnboardingAccountState.ACTIVE -> return AccountDisplay.ACTIVE
        OnboardingAccountState.REFUSED -> return AccountDisplay.REFUSED
        OnboardingAccountState.FORM_SENT -> AccountDisplay.FORM_SENT
        OnboardingAccountState.TO_REVIEW -> AccountDisplay.TO_REVIEW
    }
    if (form != null) {
        return when (form.status) {
            VolunteerSignupForm.STATUS_OPEN ->
                if (now < form.expiresAtMillis) AccountDisplay.FORM_SENT else AccountDisplay.LINK_EXPIRED
            VolunteerSignupForm.STATUS_REVIEW -> AccountDisplay.TO_REVIEW
            VolunteerSignupForm.STATUS_SUBMITTED, VolunteerSignupForm.STATUS_PROCESSING -> AccountDisplay.CREATING
            VolunteerSignupForm.STATUS_REFUSED -> AccountDisplay.REFUSED
            VolunteerSignupForm.STATUS_CANCELLED -> AccountDisplay.LINK_EXPIRED
            else -> waiting
        }
    }
    if (!formsLoaded) return waiting
    return if (now >= account.at + VolunteerSignupForm.VALIDITY_MILLIS) AccountDisplay.LINK_EXPIRED else AccountDisplay.FORM_SENT
}

/** Merge patch of the card: all five keys of `noctulist`, so no stale value survives, and `lastModified`. */
fun accountPatch(account: OnboardingAccount, now: Long): Map<String, Any?> = mapOf(
    "noctulist" to accountToMap(account),
    "lastModified" to firestoreMillis(now),
)

fun activePatch(formId: String, volunteerId: String, now: Long): Map<String, Any?> =
    accountPatch(OnboardingAccount(OnboardingAccountState.ACTIVE, formId, volunteerId, now, ""), now)

fun refusedPatch(formId: String, now: Long): Map<String, Any?> =
    accountPatch(OnboardingAccount(OnboardingAccountState.REFUSED, formId, "", now, ""), now)

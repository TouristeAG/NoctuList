package com.eventmanager.app.onboarding

import com.eventmanager.app.data.models.Volunteer
import com.eventmanager.app.data.remote.firestoreMillis
import com.eventmanager.app.portal.SignupFormView
import com.eventmanager.app.portal.VolunteerSignupForm

/** What the card shows of the person's NoctuList account. */
enum class AccountDisplay { NONE, FORM_SENT, LINK_EXPIRED, TO_REVIEW, CREATING, ACTIVE, REFUSED }

/**
 * The card's account as shown, from the stored [account] and its form document ([form], null when
 * absent). Pure: two devices with the same documents show the same state. Before the forms are
 * loaded ([formsLoaded] false) nothing is guessed from an absent form. A [form] whose id is not the card's
 * `formId` counts as absent.
 */
fun accountState(account: OnboardingAccount, form: SignupFormView?, formsLoaded: Boolean, now: Long): AccountDisplay {
    val own = form?.takeIf { it.formId == account.formId }
    val waiting = when (account.state) {
        OnboardingAccountState.NONE -> return AccountDisplay.NONE
        OnboardingAccountState.ACTIVE -> return AccountDisplay.ACTIVE
        OnboardingAccountState.REFUSED -> return AccountDisplay.REFUSED
        OnboardingAccountState.FORM_SENT -> AccountDisplay.FORM_SENT
        OnboardingAccountState.TO_REVIEW -> AccountDisplay.TO_REVIEW
    }
    if (own != null) {
        return when (own.status) {
            VolunteerSignupForm.STATUS_OPEN ->
                if (now < own.expiresAtMillis) AccountDisplay.FORM_SENT else AccountDisplay.LINK_EXPIRED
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

/**
 * The next moment a card shown « Formulaire envoyé » turns « Lien expiré », after [now]; null when no card waits
 * for one. The board looks at the clock again only then.
 */
fun nextAccountExpiry(people: List<OnboardingPerson>, forms: List<SignupFormView>, formsLoaded: Boolean, now: Long): Long? {
    val byId = forms.associateBy { it.formId }
    return people.mapNotNull { person ->
        val account = person.account
        val form = account.formId.takeIf { it.isNotBlank() }?.let { byId[it] }
        if (accountState(account, form, formsLoaded, now) != AccountDisplay.FORM_SENT) return@mapNotNull null
        val end = if (form != null && form.status == VolunteerSignupForm.STATUS_OPEN) form.expiresAtMillis else account.at + VolunteerSignupForm.VALIDITY_MILLIS
        end.takeIf { it > now }
    }.minOrNull()
}

/** What the block « Comptes » offers for the NoctuList account. */
enum class AccountAction { SEND_FORM, CREATE_BY_HAND, SHOW_LINK, CANCEL_FORM, REVIEW }

/**
 * The actions of the NoctuList row, the first one being the main one. A request in review or being created offers
 * neither « Créer à la main » nor a new form: the view model refuses both while the form is answered.
 */
fun accountActions(display: AccountDisplay): List<AccountAction> = when (display) {
    AccountDisplay.NONE, AccountDisplay.LINK_EXPIRED, AccountDisplay.REFUSED ->
        listOf(AccountAction.SEND_FORM, AccountAction.CREATE_BY_HAND)
    AccountDisplay.FORM_SENT -> listOf(AccountAction.SHOW_LINK, AccountAction.CANCEL_FORM, AccountAction.CREATE_BY_HAND)
    AccountDisplay.TO_REVIEW -> listOf(AccountAction.REVIEW)
    AccountDisplay.CREATING, AccountDisplay.ACTIVE -> emptyList()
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

// ---- Duplicates ----

enum class DuplicateReason { EMAIL, PHONE, BOTH }

data class VolunteerMatch(val volunteer: Volunteer, val reason: DuplicateReason)

private const val MAX_MATCHES = 3
private const val MIN_PHONE_SUFFIX = 8

fun emailKey(text: String): String = text.trim().lowercase()

/** Digits only, without a leading `00`, then without one leading `0`. */
fun phoneKey(text: String): String = text.filter { it in '0'..'9' }.removePrefix("00").removePrefix("0")

/** Both keys non-empty, and equal, or the longer ends with the shorter when the shorter has at least 8 digits. */
fun phonesMatch(a: String, b: String): Boolean {
    val x = phoneKey(a)
    val y = phoneKey(b)
    if (x.isEmpty() || y.isEmpty()) return false
    if (x == y) return true
    val (shorter, longer) = if (x.length <= y.length) x to y else y to x
    return shorter.length >= MIN_PHONE_SUFFIX && longer.endsWith(shorter)
}

/** Volunteers of [orgId] with the card's e-mail or phone; e-mail matches first, three at most. */
fun volunteerMatches(
    person: OnboardingPerson,
    fields: List<OnboardingField>,
    volunteers: List<Volunteer>,
    orgId: String,
): List<VolunteerMatch> {
    val email = emailKey(valueOf(person, fields, OnboardingTarget.EMAIL))
    val phone = valueOf(person, fields, OnboardingTarget.PHONE)
    return volunteers
        .asSequence()
        .filter { it.firebaseOrgId.isBlank() || it.firebaseOrgId == orgId }
        .mapNotNull { v ->
            val byEmail = email.isNotEmpty() && emailKey(v.email) == email
            val byPhone = phonesMatch(phone, v.phoneNumber)
            when {
                byEmail && byPhone -> VolunteerMatch(v, DuplicateReason.BOTH)
                byEmail -> VolunteerMatch(v, DuplicateReason.EMAIL)
                byPhone -> VolunteerMatch(v, DuplicateReason.PHONE)
                else -> null
            }
        }
        .sortedBy { if (it.reason == DuplicateReason.PHONE) 1 else 0 }
        .take(MAX_MATCHES)
        .toList()
}

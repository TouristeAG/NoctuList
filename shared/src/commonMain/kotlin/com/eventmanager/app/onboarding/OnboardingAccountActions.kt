package com.eventmanager.app.onboarding

import com.eventmanager.app.data.models.Volunteer
import com.eventmanager.app.portal.FormOnServer
import com.eventmanager.app.portal.PortalHolderKind
import com.eventmanager.app.portal.ReviewReadiness
import com.eventmanager.app.portal.SignupFormOptions
import com.eventmanager.app.portal.SignupFormView
import com.eventmanager.app.portal.VolunteerSignupForm
import com.eventmanager.app.portal.reviewRequiredFor
import kotlinx.coroutines.flow.StateFlow

/** What the actions need from the portal service; VolunteerPortalService implements it. */
interface SignupFormsPort {
    val signupForms: StateFlow<List<SignupFormView>>
    val signupFormsLoaded: StateFlow<Boolean>
    suspend fun createSignupForm(
        holderType: PortalHolderKind = PortalHolderKind.VOLUNTEER,
        venueName: String = "",
        options: SignupFormOptions = SignupFormOptions(),
    ): VolunteerSignupForm?

    /** False when the form was not cancelled: answered meanwhile, or offline, refused, update lock. */
    suspend fun cancelSignupForm(formId: String): Boolean

    /** The form read from the server, not from the listener's (possibly cached) snapshot. */
    suspend fun signupFormOnServer(formId: String): FormOnServer
}

/** What « Créer le lien » did. */
sealed interface SendFormResult {
    data class Sent(val form: VolunteerSignupForm, val reviewRequired: Boolean) : SendFormResult

    /** [code]: [UNAVAILABLE], [ANSWERED], [NOT_CREATED] or [CARD_NOT_SAVED]. */
    data class Failed(val code: String) : SendFormResult

    companion object {
        /** Writing is off here (update lock, no server, not the admin area), or the card is unknown or active. */
        const val UNAVAILABLE = "UNAVAILABLE"

        /** The card's form was answered: the request must be validated or refused first. */
        const val ANSWERED = "ANSWERED"

        /** The form document could not be written. */
        const val NOT_CREATED = "NOT_CREATED"

        /** The card could not be marked; the new form was cancelled. */
        const val CARD_NOT_SAVED = "CARD_NOT_SAVED"
    }
}

/**
 * The account actions of an Intégration card. The view model gives the guards: [canWrite] is false outside the admin
 * area, under the update lock, while the server is out of reach, or once [service] or [forms] is no longer the one of
 * the organisation shown. [readiness] tells whether the published site and rules can honour a validation;
 * [reviewSetting] is `volunteer_signup_review_enabled`. The card's form is always the one whose id is the card's
 * `formId`. Logs nothing.
 */
class OnboardingAccountActions(
    private val service: OnboardingService,
    private val forms: SignupFormsPort,
    private val canWrite: () -> Boolean,
    private val readiness: suspend () -> ReviewReadiness,
    private val reviewSetting: () -> Boolean,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private fun card(personId: String): OnboardingPerson? = service.people.value.firstOrNull { it.id == personId }

    /** The card's form as the listener shows it; null when the card has none or it is gone. */
    private fun formOf(person: OnboardingPerson): SignupFormView? {
        val formId = person.account.formId.trim()
        if (formId.isEmpty()) return null
        return forms.signupForms.value.firstOrNull { it.formId == formId }
    }

    /** Neither OPEN nor being cancelled: the person answered (in review, validated, being processed or refused). */
    private fun answered(form: SignupFormView?): Boolean =
        form != null && form.status != VolunteerSignupForm.STATUS_OPEN && form.status != VolunteerSignupForm.STATUS_CANCELLED

    /** Read from the server: the person answered (neither OPEN nor being cancelled). */
    private suspend fun answeredOnServer(formId: String): Boolean {
        if (formId.isBlank()) return false
        val read = forms.signupFormOnServer(formId) as? FormOnServer.Present ?: return false
        return read.status != VolunteerSignupForm.STATUS_OPEN && read.status != VolunteerSignupForm.STATUS_CANCELLED
    }

    /**
     * Why the guarded card write of [sendForm] did not land, from the server: the card still names [expected] (or
     * cannot be read), so the write failed; or another form took its place, answered or not.
     */
    private suspend fun lostWriteCode(personId: String, expected: String): String {
        val stored = service.accountOnServer(personId) ?: return SendFormResult.CARD_NOT_SAVED
        val formId = stored.formId.trim()
        if (formId == expected) return SendFormResult.CARD_NOT_SAVED
        return if (answeredOnServer(formId)) SendFormResult.ANSWERED else SendFormResult.UNAVAILABLE
    }

    /** A request that waits for an admin or is turning into a volunteer. */
    private fun pending(form: SignupFormView?): Boolean = form?.status in PENDING

    /**
     * Creates a form for the card, marks the card, then cancels the card's previous OPEN form. [prefill] is written in
     * the form only (the view model passes an empty map when the site is outdated or the prefill switch is off).
     */
    suspend fun sendForm(personId: String, prefill: Map<String, String>): SendFormResult {
        if (!canWrite() || !forms.signupFormsLoaded.value) return SendFormResult.Failed(SendFormResult.UNAVAILABLE)
        val person = card(personId) ?: return SendFormResult.Failed(SendFormResult.UNAVAILABLE)
        if (person.account.state == OnboardingAccountState.ACTIVE) return SendFormResult.Failed(SendFormResult.UNAVAILABLE)
        val previous = formOf(person)
        if (answered(previous)) return SendFormResult.Failed(SendFormResult.ANSWERED)
        // The card is written only over the form read here: two admins at once leave one form on it.
        val expected = person.account.formId.trim()
        val settingOn = reviewSetting()
        // The check reads the site and probes the rules: not asked when neither validation nor a prefill needs it.
        val ready = if (settingOn || prefill.isNotEmpty()) readiness() else null
        val review = settingOn && ready != null && reviewRequiredFor(settingOn, ready)
        // An old page ignores `prefill`: the values would only be stored for nothing.
        val sentPrefill = if (ready == ReviewReadiness.SITE_OUTDATED) emptyMap() else prefill
        // The check may take seconds: the organisation, the lock or the server may have changed meanwhile.
        if (!canWrite()) return SendFormResult.Failed(SendFormResult.UNAVAILABLE)
        val created = forms.createSignupForm(
            PortalHolderKind.VOLUNTEER,
            "",
            SignupFormOptions(reviewRequired = review, prefill = sentPrefill, onboardingPersonId = person.id),
        ) ?: return SendFormResult.Failed(SendFormResult.NOT_CREATED)
        val marked = service.setAccountIfFormId(
            person.id,
            expected,
            OnboardingAccount(OnboardingAccountState.FORM_SENT, created.formId, "", now(), ""),
        )
        if (!marked) {
            forms.cancelSignupForm(created.formId)
            return SendFormResult.Failed(lostWriteCode(person.id, expected))
        }
        if (previous != null && previous.status == VolunteerSignupForm.STATUS_OPEN && previous.formId != created.formId) {
            if (!forms.cancelSignupForm(previous.formId) && answeredOnServer(previous.formId)) {
                // The person answered the old link meanwhile: the card goes back to it, the new link goes.
                service.setAccountIfFormId(person.id, created.formId, person.account)
                forms.cancelSignupForm(created.formId)
                return SendFormResult.Failed(SendFormResult.ANSWERED)
            }
            // Otherwise a failure leaves the old link working until it expires; the card points to the new one.
        }
        return SendFormResult.Sent(created, review)
    }

    /** Cancels the card's OPEN form, then puts the card back to NONE. False, with nothing written, when it is not OPEN. */
    suspend fun cancelForm(personId: String): Boolean {
        if (!canWrite() || !forms.signupFormsLoaded.value) return false
        val person = card(personId) ?: return false
        if (person.account.state == OnboardingAccountState.ACTIVE) return false
        val form = formOf(person) ?: return false
        if (form.status != VolunteerSignupForm.STATUS_OPEN) return false
        if (!forms.cancelSignupForm(form.formId)) return false
        return service.setAccount(person.id, OnboardingAccount(OnboardingAccountState.NONE, "", "", now(), ""))
    }

    /**
     * True when the card may be marked ACTIVE by hand: writing is on, the card is known, and its form, if any, is not
     * a request waiting for validation or turning into a volunteer. The view model asks before creating a volunteer.
     */
    fun mayMarkActive(personId: String): Boolean {
        if (!canWrite()) return false
        val person = card(personId) ?: return false
        if (person.account.formId.isNotBlank() && !forms.signupFormsLoaded.value) return false
        return !pending(formOf(person))
    }

    /** « Créer à la main »: the volunteer was saved in the app. */
    suspend fun markCreatedByHand(personId: String, volunteerId: String): Boolean = markActive(personId, volunteerId)

    /** « Lier à ce profil »: the person already is a volunteer. */
    suspend fun linkToVolunteer(personId: String, volunteerId: String): Boolean = markActive(personId, volunteerId)

    private suspend fun markActive(personId: String, volunteerId: String): Boolean {
        val volunteer = volunteerId.trim()
        if (volunteer.isEmpty() || !mayMarkActive(personId)) return false
        val person = card(personId) ?: return false
        val form = formOf(person)
        val account = person.account
        val marked = service.setAccount(
            person.id,
            OnboardingAccount(OnboardingAccountState.ACTIVE, account.formId, volunteer, now(), account.uid),
        )
        if (!marked) return false
        // A failure (answered meanwhile, offline) leaves the form; an answer then waits in « Comptes à valider ».
        if (form?.status == VolunteerSignupForm.STATUS_OPEN) forms.cancelSignupForm(form.formId)
        return true
    }

    /**
     * Sets ACTIVE on cards whose form is gone and whose volunteer exists: the volunteer whose `portalUid` is the
     * card's uid, else the volunteer of this organisation with an account whose e-mail is the card's. Only for stored
     * FORM_SENT (or TO_REVIEW) with a form id, once the forms are loaded. How many were repaired.
     */
    suspend fun reconcile(volunteers: List<Volunteer>): Int {
        if (!canWrite() || !forms.signupFormsLoaded.value) return 0
        val formIds = forms.signupForms.value.mapTo(HashSet()) { it.formId }
        val ours = volunteers.filter { it.firebaseOrgId.isBlank() || it.firebaseOrgId == service.orgId }
        val fields = service.fields.value
        var repaired = 0
        for (person in service.people.value) {
            val account = person.account
            if (account.state != OnboardingAccountState.FORM_SENT && account.state != OnboardingAccountState.TO_REVIEW) continue
            val formId = account.formId.trim()
            if (formId.isEmpty() || formId in formIds) continue
            val uid = account.uid.trim()
            val email = emailKey(valueOf(person, fields, OnboardingTarget.EMAIL))
            val found = (if (uid.isNotEmpty()) ours.firstOrNull { it.portalUid.trim() == uid } else null)
                ?: if (email.isNotEmpty()) ours.firstOrNull { it.portalUid.isNotBlank() && emailKey(it.email) == email } else null
            if (found == null) continue
            // The listener may serve a cached snapshot: only a server that answers "no such form" counts.
            if (forms.signupFormOnServer(formId) != FormOnServer.Absent) continue
            // Re-checked per card: the organisation or the lock may change during the loop.
            if (!canWrite()) break
            val done = service.setAccountIfFormId(
                person.id,
                account.formId,
                OnboardingAccount(OnboardingAccountState.ACTIVE, account.formId, found.id, now(), account.uid),
            )
            if (done) repaired++
        }
        return repaired
    }

    private companion object {
        val PENDING = setOf(
            VolunteerSignupForm.STATUS_REVIEW,
            VolunteerSignupForm.STATUS_SUBMITTED,
            VolunteerSignupForm.STATUS_PROCESSING,
        )
    }
}

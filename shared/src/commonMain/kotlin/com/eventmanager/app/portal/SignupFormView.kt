package com.eventmanager.app.portal

import com.eventmanager.app.data.models.Volunteer
import com.eventmanager.app.onboarding.emailKey
import com.eventmanager.app.onboarding.phoneKey
import com.eventmanager.app.onboarding.phonesMatch

/** One document of volunteerSignupForms as the admin screens read it. Never logged. */
data class SignupFormView(
    val formId: String,
    val status: String,
    val guest: Boolean,
    val createdAt: Long,
    val expiresAtMillis: Long,
    val submittedAt: Long,
    val reviewedAt: Long,
    val refusedAt: Long,
    val reviewRequired: Boolean,
    val onboardingPersonId: String,
    val prefill: Map<String, String>,
    val uid: String,
    val email: String,
    val firstName: String,
    val lastName: String,
    val phone: String,
    val dateOfBirth: String,
    val gender: String,
    val photoPath: String,
)

/** A form document as a server read finds it. */
sealed interface FormOnServer {
    data class Present(val status: String) : FormOnServer

    /** The server answered: no such document. */
    data object Absent : FormOnServer

    /** No answer (offline, refused, update lock): nothing can be concluded. */
    data object Unreadable : FormOnServer
}

/** The keys a form may be prefilled with, as the public page reads them. */
val SIGNUP_PREFILL_KEYS: Set<String> = setOf("firstName", "lastName", "email", "phone", "dateOfBirth", "gender")

/**
 * `prefill` as written when a form is validated, refused or cancelled: every known key set to "". A merge write
 * overwrites each value whether it merges maps key by key or replaces the map, so no prefilled value survives.
 */
fun emptiedPrefill(): Map<String, String> = SIGNUP_PREFILL_KEYS.associateWith { "" }

/** True when [prefill] (a raw `prefill` field) holds at least one non-blank value. */
fun hasPrefilledValue(prefill: Any?): Boolean = (prefill as? Map<*, *>)?.values?.any { it is String && it.isNotBlank() } == true

private fun Any?.text(): String = this as? String ?: ""

private fun Any?.millis(): Long = firestoreMillisOf(this) ?: 0L

/** Null for the readiness probe's document and for a map without a status. */
fun signupFormViewFromMap(formId: String, map: Map<String, Any?>): SignupFormView? {
    if (formId == VolunteerSignupForm.RULES_PROBE) return null
    val status = (map["status"] as? String)?.takeIf { it.isNotBlank() } ?: return null
    val prefill = (map["prefill"] as? Map<*, *>)
        ?.entries
        ?.mapNotNull { (k, v) -> if (k is String && k in SIGNUP_PREFILL_KEYS && v is String && v.isNotBlank()) k to v else null }
        ?.toMap()
        ?: emptyMap()
    return SignupFormView(
        formId = formId,
        status = status,
        // Same test as the rules: only "GUEST" makes a guest link.
        guest = map["holderType"] == PortalHolderKind.GUEST.name,
        createdAt = map["createdAt"].millis(),
        expiresAtMillis = map["expiresAtMillis"].millis(),
        submittedAt = map["submittedAt"].millis(),
        reviewedAt = map["reviewedAt"].millis(),
        refusedAt = map["refusedAt"].millis(),
        reviewRequired = map["reviewRequired"] == true,
        onboardingPersonId = map["onboardingPersonId"].text(),
        prefill = prefill,
        uid = map["submittedUid"].text(),
        email = map["email"].text(),
        firstName = map["firstName"].text(),
        lastName = map["lastName"].text(),
        phone = map["phone"].text(),
        dateOfBirth = map["dateOfBirth"].text(),
        gender = map["gender"].text(),
        photoPath = map["photoPath"].text(),
    )
}

/** Volunteer forms waiting for validation, oldest answer first. */
fun reviewQueue(forms: List<SignupFormView>): List<SignupFormView> =
    forms
        .filter { !it.guest && it.status == VolunteerSignupForm.STATUS_REVIEW }
        .sortedWith(compareBy<SignupFormView>({ it.submittedAt }, { it.formId }))

/** The lines of the review window, in this order. */
enum class ReviewField { NAME, EMAIL, PHONE, BIRTH_DATE, GENDER }

/**
 * One line of the review window. [value] is the answer as given ([ReviewField.BIRTH_DATE] as the form stores it,
 * [ReviewField.GENDER] as the gender's code): the window formats both. [changed]: the prefill had a value for it
 * and the answer differs.
 */
data class ReviewRow(val field: ReviewField, val value: String, val changed: Boolean)

private fun cleanText(text: String): String = text.trim().replace(Regex("\\s+"), " ").lowercase()

/** True when the prefill held [key] and [answer] is not [same] as it. */
private fun SignupFormView.differs(key: String, answer: String, same: (String, String) -> Boolean): Boolean {
    val before = prefill[key]?.takeIf { it.isNotBlank() } ?: return false
    return !same(before, answer)
}

private fun sameText(a: String, b: String): Boolean = cleanText(a) == cleanText(b)

private fun sameEmail(a: String, b: String): Boolean = emailKey(a) == emailKey(b)

/** The rule of the duplicates check: `+41 79 555 01 42` is `079 555 01 42`. */
private fun samePhone(a: String, b: String): Boolean = phoneKey(a) == phoneKey(b) || phonesMatch(a, b)

/** The answers of [form] as the review window lists them, each marked when the person changed its prefill. */
fun reviewRows(form: SignupFormView): List<ReviewRow> = listOf(
    ReviewRow(
        ReviewField.NAME,
        listOf(form.firstName, form.lastName).map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" "),
        form.differs("firstName", form.firstName, ::sameText) || form.differs("lastName", form.lastName, ::sameText),
    ),
    ReviewRow(ReviewField.EMAIL, form.email.trim(), form.differs("email", form.email, ::sameEmail)),
    ReviewRow(ReviewField.PHONE, form.phone.trim(), form.differs("phone", form.phone, ::samePhone)),
    ReviewRow(ReviewField.BIRTH_DATE, form.dateOfBirth.trim(), form.differs("dateOfBirth", form.dateOfBirth, ::sameText)),
    ReviewRow(ReviewField.GENDER, form.gender.trim(), form.differs("gender", form.gender, ::sameText)),
)

/** What validating [SignupFormView] will do with a volunteer already on the roster. */
sealed interface ExistingProfile {
    /** The account is attached to this volunteer's profile. */
    data class WillLink(val name: String) : ExistingProfile

    /** This volunteer has the e-mail with another account: a second profile is created. */
    data class WillDuplicate(val name: String) : ExistingProfile
}

private fun Volunteer.shownName(): String =
    listOf(name, lastNameAbbreviation).map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" ")

/**
 * The volunteer the processing of [form] will meet, as `VolunteerPortalService` decides: the one already holding the
 * form's uid, else one of [orgId] with the form's e-mail and no account (both linked), else one of [orgId] with the
 * e-mail and another account (a second profile). Null when nobody matches.
 */
fun existingProfile(
    form: SignupFormView,
    volunteers: List<Volunteer>,
    orgId: String,
): ExistingProfile? {
    if (form.uid.isNotBlank()) {
        volunteers.firstOrNull {
            it.portalUid == form.uid && (it.firebaseOrgId.isBlank() || it.firebaseOrgId == orgId)
        }?.let { return ExistingProfile.WillLink(it.shownName()) }
    }
    val email = emailKey(form.email)
    if (email.isEmpty()) return null
    val sameEmail = volunteers.filter {
        emailKey(it.email) == email && (it.firebaseOrgId.isBlank() || it.firebaseOrgId == orgId)
    }
    sameEmail.firstOrNull { it.portalUid.isBlank() }?.let { return ExistingProfile.WillLink(it.shownName()) }
    return sameEmail.firstOrNull()?.let { ExistingProfile.WillDuplicate(it.shownName()) }
}

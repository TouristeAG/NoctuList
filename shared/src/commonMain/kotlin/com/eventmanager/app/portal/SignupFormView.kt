package com.eventmanager.app.portal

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

/** The keys a form may be prefilled with, as the public page reads them. */
val SIGNUP_PREFILL_KEYS: Set<String> = setOf("firstName", "lastName", "email", "phone", "dateOfBirth", "gender")

private fun Any?.text(): String = this as? String ?: ""

private fun Any?.millis(): Long = firestoreMillisOf(this) ?: 0L

/** Null for the readiness probe's document and for a map without a status. */
fun signupFormViewFromMap(formId: String, map: Map<String, Any?>): SignupFormView? {
    if (formId == VolunteerSignupForm.RULES_PROBE) return null
    val status = (map["status"] as? String)?.takeIf { it.isNotBlank() } ?: return null
    val prefill = (map["prefill"] as? Map<*, *>)
        ?.entries
        ?.mapNotNull { (k, v) -> if (k is String && k in SIGNUP_PREFILL_KEYS && v is String) k to v else null }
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

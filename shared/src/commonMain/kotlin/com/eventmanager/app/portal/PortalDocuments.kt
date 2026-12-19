package com.eventmanager.app.portal

import com.eventmanager.app.data.models.Gender
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * Single-use registration link `orgs/{orgId}/volunteerSignupForms/{formId}`, opened at
 * `/s/{orgId}/{formId}`. Firestore rules let the public side flip it once to SUBMITTED.
 */
@Serializable
data class VolunteerSignupForm(
    val formId: String,
    val orgId: String,
    val createdAt: Long,
    val expiresAtMillis: Long,
    val photosEnabled: Boolean,
    /** Who the link registers: a volunteer, or a permanent guest (no birth date nor gender). */
    val holderType: PortalHolderKind = PortalHolderKind.VOLUNTEER,
    /** GUEST links: venue of the guest created from the answer, chosen by the admin. */
    val venueName: String = "",
    /** VOLUNTEER links only: the answer waits for an admin's validation (status REVIEW). */
    val reviewRequired: Boolean = false,
    /** VOLUNTEER links sent from an Intégration card: the card's id. Empty otherwise. */
    val onboardingPersonId: String = "",
) {
    fun isExpiredAt(now: Long): Boolean = now >= expiresAtMillis

    /**
     * The document written at creation. [prefill] keeps only the keys of [SIGNUP_PREFILL_KEYS] with a value; it is
     * never stored in this class, so the device-local list holds no prefilled value. A GUEST link never carries
     * `reviewRequired`, `onboardingPersonId` nor `prefill`.
     */
    fun toFirestoreMap(associationName: String, prefill: Map<String, String> = emptyMap()): Map<String, Any?> {
        val map = linkedMapOf<String, Any?>(
            "formId" to formId,
            "status" to STATUS_OPEN,
            "photosEnabled" to photosEnabled,
            "associationName" to associationName.trim().take(80),
            "holderType" to holderType.name,
            "venueName" to venueName,
            "createdAt" to createdAt,
            "expiresAtMillis" to expiresAtMillis,
            "lastModified" to createdAt,
        )
        if (holderType == PortalHolderKind.GUEST) return map
        if (reviewRequired) map["reviewRequired"] = true
        if (onboardingPersonId.isNotBlank()) map["onboardingPersonId"] = onboardingPersonId
        val kept = prefill.filter { (key, value) -> key in SIGNUP_PREFILL_KEYS && value.isNotBlank() }
        if (kept.isNotEmpty()) map["prefill"] = kept
        return map
    }

    val photoStoragePath: String get() = photoStoragePath(orgId, formId)

    companion object {
        const val COLLECTION = "volunteerSignupForms"
        const val STATUS_OPEN = "OPEN"
        const val STATUS_SUBMITTED = "SUBMITTED"
        /** Answered, waiting for an admin's validation. Never claimed. */
        const val STATUS_REVIEW = "REVIEW"
        /** Refused by an admin: cleaned, never claimed nor processed. */
        const val STATUS_REFUSED = "REFUSED"
        /** Replaced or withdrawn while still OPEN. */
        const val STATUS_CANCELLED = "CANCELLED"
        /** Claim status set by the device or server that processes a SUBMITTED form. */
        const val STATUS_PROCESSING = "PROCESSING"
        /** Id of the document the readiness probe writes; never a form. */
        const val RULES_PROBE = "rulesProbe"
        const val VALIDITY_MILLIS: Long = 7L * 24 * 60 * 60 * 1000

        fun photoStoragePath(orgId: String, formId: String): String =
            "orgs/${orgId.trim()}/portalSignupPhotos/${formId.trim()}.jpg"

        private val json = Json { ignoreUnknownKeys = true }

        fun encodeList(forms: List<VolunteerSignupForm>): String =
            json.encodeToString(ListSerializer(serializer()), forms)

        fun decodeList(raw: String): List<VolunteerSignupForm> =
            if (raw.isBlank()) emptyList()
            else runCatching { json.decodeFromString(ListSerializer(serializer()), raw) }.getOrDefault(emptyList())
    }
}

/** A registration answered on the public page, validated again on the device. */
data class SignupSubmission(
    val formId: String,
    val uid: String,
    val email: String,
    val firstName: String,
    val lastName: String,
    val phone: String,
    /** Empty for a guest. */
    val dateOfBirth: String,
    /** Not asked of a guest: [Gender.PREFER_NOT_TO_DISCLOSE] there, never used. */
    val gender: Gender,
    val photoPath: String,
    val lang: String,
    val holderType: PortalHolderKind = PortalHolderKind.VOLUNTEER,
    /** GUEST only: the venue stored on the link by the app (the public side cannot change it). */
    val venueName: String = "",
)

enum class PortalRequestType { PROFILE, QR_EMAIL, CLAIM, GOOGLE_LINK, GOOGLE_UNLINK, GUEST_PROFILE, GUEST_QR_EMAIL, TEMP_GUEST_NAME, CERTIFICATE_EMAIL }

enum class PortalGoogleClaimType { ADMIN_MATCH, LINK_CODE }

/** `orgs/{orgId}/portalGoogleClaims/{googleUid}` written by a signed-in association Google account. */
data class PortalGoogleClaim(
    val googleUid: String,
    val type: PortalGoogleClaimType,
    val status: String,
    val email: String,
    /** LINK_CODE only: the plaintext one-time link code. */
    val code: String = "",
) {
    companion object {
        const val COLLECTION = "portalGoogleClaims"
    }
}

/** `orgs/{orgId}/portalGoogleAccounts/{googleUid}` maps a Google account to a volunteer. */
object PortalGoogleAccount {
    const val COLLECTION = "portalGoogleAccounts"
}

/**
 * `orgs/{orgId}/portalServer/status`, written by the Cloud Functions after each run. [mail] and [photoBoothRunAt]
 * come with the PhotoBooth's hourly task; a server published before it leaves them null.
 */
data class PortalServerStatus(
    val version: String,
    val lastRunAt: Long,
    /** False when the server cannot send e-mail. */
    val mail: Boolean? = null,
    /** Last run of the PhotoBooth's hourly task. */
    val photoBoothRunAt: Long? = null,
) {
    companion object {
        const val COLLECTION = "portalServer"
        const val DOC = "status"

        /**
         * A server published for the PhotoBooth alone may never have run a portal trigger: only its hourly task wrote
         * the document, without `lastRunAt`. Its last run then stands for the server's.
         */
        fun fromMap(data: Map<String, Any?>): PortalServerStatus? {
            val photoBoothRunAt = firestoreMillisOf(data["photoBoothRunAt"])
            val at = firestoreMillisOf(data["lastRunAt"]) ?: photoBoothRunAt ?: return null
            return PortalServerStatus(
                version = data["version"]?.toString().orEmpty(),
                lastRunAt = at,
                mail = data["mail"] as? Boolean,
                photoBoothRunAt = photoBoothRunAt,
            )
        }
    }
}

/** `orgs/{orgId}/portalRequests/{uid}_{type}` written by a signed-in portal account. */
data class PortalRequest(
    val requestId: String,
    val uid: String,
    val type: PortalRequestType,
    val status: String,
    val email: String,
    val firstName: String = "",
    val lastName: String = "",
    val phone: String = "",
    /** PROFILE and GUEST_PROFILE only: a new photo waits in `portalPhotoUploads/{uid}.jpg`. */
    val photo: Boolean = false,
    /** PROFILE only, when the portal sends one: the new gender. Null keeps the current one. */
    val gender: Gender? = null,
    /** GOOGLE_LINK only: SHA-256 hex of the one-time link code. */
    val codeHash: String = "",
    /** TEMP_GUEST_NAME only: the guest's key on the account's temporary page, never its id. */
    val guestKey: String = "",
    /** CERTIFICATE_EMAIL only: the period (yyyy-MM-dd, from <= to) and the job type names to certify. */
    val from: String = "",
    val to: String = "",
    val jobTypes: List<String> = emptyList(),
) {
    companion object {
        const val COLLECTION = "portalRequests"
        const val STATUS_PENDING = "PENDING"
        const val STATUS_PROCESSING = "PROCESSING"
        const val STATUS_DONE = "DONE"
        const val STATUS_REJECTED = "REJECTED"
        const val STATUS_PENDING_REVIEW = "PENDING_REVIEW"
        const val STATUS_APPROVED = "APPROVED"

        /** A device that claimed a request and vanished frees it after this long. */
        const val PROCESSING_STALE_MILLIS: Long = 5L * 60 * 1000
    }
}

/**
 * Parses and re-validates what the public pages wrote. Firestore rules already enforce the same
 * shapes; the device checks again so a rules mistake can never put garbage on a profile.
 */
object PortalInputValidator {
    private val NAME = Regex("^[^<>{}\\\\]{1,60}$")
    private val PHONE = Regex("^[0-9+() .-]{4,32}$")
    private val DATE = Regex("^(19|20)[0-9]{2}-(0[1-9]|1[0-2])-(0[1-9]|[12][0-9]|3[01])$")
    private val EMAIL = Regex("^[^@\\s]{1,64}@[^@\\s]{1,190}\\.[^@\\s]{2,}$")
    private val UID = Regex("^[A-Za-z0-9]{6,128}$")
    private val CODE_HASH = Regex("^[0-9a-f]{64}$")
    private val GUEST_KEY = Regex("^[0-9a-f]{16}$")
    private val LINK_CODE = Regex("^[A-Za-z0-9_-]{32,64}$")
    private val LANGS = setOf("fr", "en", "es", "de", "it")

    /** What a CERTIFICATE_EMAIL request may carry: the portal's fields and the ones a claim adds. */
    private val CERTIFICATE_FIELDS = setOf(
        "uid", "type", "status", "requestedAt", "email", "from", "to", "jobTypes",
        "processingAt", "processingDevice", "processedAt", "reason",
        "approvalId", "approvedAt", "note", "reviewAt",
    )
    private const val MAX_CERTIFICATE_TYPES = 50
    private const val MAX_CERTIFICATE_TYPE_NAME = 80

    fun cleanName(raw: Any?): String? {
        val value = (raw as? String)?.trim()?.replace(Regex("\\s+"), " ") ?: return null
        return value.takeIf { it.isNotEmpty() && NAME.matches(it) }
    }

    fun cleanPhone(raw: Any?): String? {
        val value = (raw as? String)?.trim() ?: return null
        return value.takeIf { PHONE.matches(it) }
    }

    fun cleanEmail(raw: Any?): String? {
        val value = (raw as? String)?.trim()?.lowercase() ?: return null
        return value.takeIf { it.length <= 254 && EMAIL.matches(it) }
    }

    fun parseSignup(formId: String, orgId: String, data: Map<String, Any?>): SignupSubmission? {
        if (data["status"]?.toString() != VolunteerSignupForm.STATUS_SUBMITTED) return null
        val uid = (data["submittedUid"] as? String)?.takeIf { UID.matches(it) } ?: return null
        val email = cleanEmail(data["email"]) ?: return null
        val firstName = cleanName(data["firstName"]) ?: return null
        val lastName = cleanName(data["lastName"]) ?: return null
        val phone = cleanPhone(data["phone"]) ?: return null
        // Same test as the rules: only "GUEST" makes a guest link, anything else is a volunteer one.
        val holderType = if (data["holderType"] == PortalHolderKind.GUEST.name) PortalHolderKind.GUEST else PortalHolderKind.VOLUNTEER
        val guest = holderType == PortalHolderKind.GUEST
        val dateOfBirth = if (guest) "" else (data["dateOfBirth"] as? String)?.takeIf { DATE.matches(it) } ?: return null
        val gender = if (guest) {
            Gender.PREFER_NOT_TO_DISCLOSE
        } else {
            runCatching { Gender.valueOf(data["gender"].toString()) }.getOrNull() ?: return null
        }
        if (data["consent"] != true) return null
        val photoPath = (data["photoPath"] as? String).orEmpty()
        // Only ever trust the path this form owns, whatever the document says.
        val ownPhoto = VolunteerSignupForm.photoStoragePath(orgId, formId)
        val lang = (data["lang"] as? String)?.takeIf { it in LANGS } ?: "fr"
        return SignupSubmission(
            formId = formId,
            uid = uid,
            email = email,
            firstName = firstName,
            lastName = lastName,
            phone = phone,
            dateOfBirth = dateOfBirth,
            gender = gender,
            photoPath = if (photoPath == ownPhoto) ownPhoto else "",
            lang = lang,
            holderType = holderType,
            venueName = if (guest) (data["venueName"] as? String).orEmpty().trim() else "",
        )
    }

    fun parseRequest(requestId: String, data: Map<String, Any?>): PortalRequest? {
        val uid = (data["uid"] as? String)?.takeIf { UID.matches(it) } ?: return null
        val type = runCatching { PortalRequestType.valueOf(data["type"].toString()) }.getOrNull() ?: return null
        if (requestId != "${uid}_${type.name}") return null
        val email = cleanEmail(data["email"]) ?: return null
        val status = data["status"]?.toString().orEmpty()
        return when (type) {
            PortalRequestType.PROFILE, PortalRequestType.GUEST_PROFILE -> PortalRequest(
                requestId = requestId,
                uid = uid,
                type = type,
                status = status,
                email = email,
                firstName = cleanName(data["firstName"]) ?: return null,
                lastName = cleanName(data["lastName"]) ?: return null,
                phone = cleanPhone(data["phone"]) ?: return null,
                photo = data["photo"] == true,
                gender = when (val raw = data["gender"]) {
                    null -> null
                    // Guests have no gender; a volunteer's must be one of the app's values.
                    else -> if (type != PortalRequestType.PROFILE || raw !is String) return null
                    else Gender.entries.firstOrNull { it.name == raw } ?: return null
                },
            )
            PortalRequestType.TEMP_GUEST_NAME -> {
                // One of the two may be left empty; a non-empty one must be a valid name.
                fun optional(v: Any?): String? = if ((v as? String).orEmpty().trim().isEmpty()) "" else cleanName(v)
                val first = optional(data["firstName"]) ?: return null
                val last = optional(data["lastName"]) ?: return null
                if (first.isEmpty() && last.isEmpty()) return null
                PortalRequest(
                    requestId = requestId,
                    uid = uid,
                    type = type,
                    status = status,
                    email = email,
                    firstName = first,
                    lastName = last,
                    guestKey = (data["guestKey"] as? String)?.takeIf { GUEST_KEY.matches(it) } ?: return null,
                )
            }
            PortalRequestType.CERTIFICATE_EMAIL -> {
                if (!CERTIFICATE_FIELDS.containsAll(data.keys)) return null
                val from = (data["from"] as? String)?.takeIf { DATE.matches(it) } ?: return null
                val to = (data["to"] as? String)?.takeIf { DATE.matches(it) } ?: return null
                if (from > to) return null
                val raw = data["jobTypes"] as? List<*> ?: return null
                if (raw.size !in 1..MAX_CERTIFICATE_TYPES) return null
                val names = raw.map { name ->
                    val trimmed = (name as? String)?.trim() ?: return null
                    if (trimmed.length !in 1..MAX_CERTIFICATE_TYPE_NAME) return null
                    trimmed
                }
                PortalRequest(requestId = requestId, uid = uid, type = type, status = status, email = email, from = from, to = to, jobTypes = names)
            }
            PortalRequestType.GOOGLE_LINK -> PortalRequest(
                requestId = requestId,
                uid = uid,
                type = type,
                status = status,
                email = email,
                codeHash = (data["codeHash"] as? String)?.takeIf { CODE_HASH.matches(it) } ?: return null,
            )
            else -> PortalRequest(requestId = requestId, uid = uid, type = type, status = status, email = email)
        }
    }

    fun parseGoogleClaim(googleUid: String, data: Map<String, Any?>): PortalGoogleClaim? {
        if (!UID.matches(googleUid)) return null
        val type = runCatching { PortalGoogleClaimType.valueOf(data["type"].toString()) }.getOrNull() ?: return null
        val email = cleanEmail(data["email"]) ?: return null
        val status = data["status"]?.toString().orEmpty()
        val code = when (type) {
            PortalGoogleClaimType.LINK_CODE -> (data["code"] as? String)?.takeIf { LINK_CODE.matches(it) } ?: return null
            PortalGoogleClaimType.ADMIN_MATCH -> ""
        }
        return PortalGoogleClaim(googleUid, type, status, email, code)
    }
}

/** Firestore timestamps arrive as platform objects; numbers as millis. Null when unknown. */
internal fun firestoreMillisOf(value: Any?): Long? {
    when (value) {
        null -> return null
        is Number -> return value.toLong()
        is String -> return value.toDoubleOrNull()?.toLong()
        is java.util.Date -> return value.time
    }
    return runCatching {
        val toDate = value.javaClass.methods.firstOrNull { it.name == "toDate" && it.parameterCount == 0 }
        if (toDate != null) return (toDate.invoke(value) as? java.util.Date)?.time
        val seconds = value.javaClass.methods.firstOrNull {
            (it.name == "getSeconds" || it.name == "seconds") && it.parameterCount == 0
        }?.invoke(value) as? Number
        seconds?.toLong()?.times(1000)
    }.getOrNull()
}

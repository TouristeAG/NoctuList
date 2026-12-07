package com.eventmanager.app.photobooth.share

import com.eventmanager.app.data.remote.firestoreMillis
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Names, limits and addresses of shared photos and links. The keys of the two document maps below are checked one
 * by one by the Firestore rules (rules 24), so a key added here must be added there.
 */
object PhotoBoothShare {
    const val PHOTOS_COLLECTION = "photoBoothPhotos"
    const val LINKS_COLLECTION = "photoBoothLinks"
    const val STORAGE_FOLDER = "photoBooth"
    const val MAX_LIFETIME_MS = 31L * 24 * 60 * 60 * 1000
    const val MAX_PHOTOS_PER_LINK = 20
    const val MAX_EMAILS_PER_SESSION = 3
    const val SCHEMA = 1L
    const val STATUS_OPEN = "OPEN"
    const val STATUS_CLOSED = "CLOSED"
    const val ORG_NAME_MAX = 80

    /**
     * The group's answer about the use of a photo, written on its record after the upload (rules 25): the
     * organisation may use it, or it is for the group alone. No field means nobody answered.
     */
    const val USE_FIELD = "use"
    const val USE_YES = "yes"
    const val USE_NO = "no"

    private val NAME_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd-HHmm", Locale.ROOT)

    fun photoPath(orgId: String, uploadId: String): String = "orgs/$orgId/$STORAGE_FOLDER/$uploadId.jpg"

    fun thumbPath(orgId: String, uploadId: String): String = "orgs/$orgId/$STORAGE_FOLDER/${uploadId}_t.jpg"

    /** `photobooth-20261206-2341-1.jpg`: local time of the shot in [zone], ASCII only; [index] is 1-based. */
    fun downloadName(takenAtMillis: Long, index: Int, zone: ZoneId): String =
        "photobooth-${NAME_TIME.format(Instant.ofEpochMilli(takenAtMillis).atZone(zone))}-$index.jpg"
}

/** One uploaded photo. Millisecond and size values are doubles so the rules see numbers. */
data class PhotoBoothPhotoDoc(
    val takenAtMillis: Long,
    val mode: String,
    val look: String,
    val width: Int,
    val height: Int,
    val sizeBytes: Long,
    val openUntil: Long,
    val createdAtMillis: Long,
) {
    fun toFirestoreMap(): Map<String, Any?> = mapOf(
        "schema" to PhotoBoothShare.SCHEMA,
        "takenAtMillis" to firestoreMillis(takenAtMillis),
        "mode" to mode,
        "look" to look,
        "width" to width.toLong(),
        "height" to height.toLong(),
        "sizeBytes" to firestoreMillis(sizeBytes),
        "openUntil" to firestoreMillis(openUntil),
        "createdAtMillis" to firestoreMillis(createdAtMillis),
    )
}

data class PhotoBoothLinkPhoto(val id: String, val width: Int, val height: Int)

/** The link to a download page. [orgName] is trimmed and cut to 80 characters on a code point boundary. */
data class PhotoBoothLinkDoc(
    val createdAtMillis: Long,
    val expiresAtMillis: Long,
    val bucket: String,
    val orgName: String,
    val photos: List<PhotoBoothLinkPhoto>,
) {
    fun toFirestoreMap(): Map<String, Any?> {
        val name = orgName.trim()
        val cut = if (name.codePointCount(0, name.length) <= PhotoBoothShare.ORG_NAME_MAX) name
        else name.substring(0, name.offsetByCodePoints(0, PhotoBoothShare.ORG_NAME_MAX))
        return mapOf(
            "schema" to PhotoBoothShare.SCHEMA,
            "status" to PhotoBoothShare.STATUS_OPEN,
            "createdAtMillis" to firestoreMillis(createdAtMillis),
            "expiresAtMillis" to firestoreMillis(expiresAtMillis),
            "bucket" to bucket,
            "orgName" to cut,
            "photos" to photos.map { mapOf("id" to it.id, "w" to it.width.toLong(), "h" to it.height.toLong()) },
        )
    }
}

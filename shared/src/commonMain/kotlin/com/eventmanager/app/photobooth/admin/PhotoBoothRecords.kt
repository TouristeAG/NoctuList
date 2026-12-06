package com.eventmanager.app.photobooth.admin

import com.eventmanager.app.photobooth.share.PhotoBoothLinkPhoto
import com.eventmanager.app.photobooth.share.PhotoBoothShare

private val PHOTO_ID = Regex("^[A-Za-z0-9_-]{21}$")
private val LINK_ID = Regex("^[A-Za-z0-9]{24}$")

private fun Any?.asLong(): Long? = (this as? Number)?.toLong()

private fun Any?.asInt(): Int? = (this as? Number)?.toInt()

/** A photo record of the `photoBoothPhotos` collection, as the admin side reads it. */
data class PhotoBoothPhotoRecord(
    val id: String,
    val takenAtMillis: Long,
    val mode: String,
    val look: String,
    val width: Int,
    val height: Int,
    val sizeBytes: Long,
    val openUntil: Long,
    val createdAtMillis: Long,
    /** The group's answer about the use of the photo: true allowed, false for the group alone, null never answered. */
    val useAllowed: Boolean? = null,
) {
    companion object {
        /** Null for a probe document, a missing or mistyped field, or an id of the wrong shape. Numbers may be Long or Double. */
        fun fromMap(id: String, map: Map<String, Any?>): PhotoBoothPhotoRecord? {
            if (!PHOTO_ID.matches(id)) return null
            return PhotoBoothPhotoRecord(
                id = id,
                takenAtMillis = map["takenAtMillis"].asLong() ?: return null,
                mode = map["mode"] as? String ?: return null,
                look = map["look"] as? String ?: return null,
                width = map["width"].asInt() ?: return null,
                height = map["height"].asInt() ?: return null,
                sizeBytes = map["sizeBytes"].asLong() ?: return null,
                openUntil = map["openUntil"].asLong() ?: return null,
                createdAtMillis = map["createdAtMillis"].asLong() ?: return null,
                useAllowed = when (map[PhotoBoothShare.USE_FIELD]) {
                    PhotoBoothShare.USE_YES -> true
                    PhotoBoothShare.USE_NO -> false
                    else -> null
                },
            )
        }
    }
}

/** A link document of the `photoBoothLinks` collection. [closedAtMillis] is set once an admin closed it. */
data class PhotoBoothLinkRecord(
    val id: String,
    val status: String,
    val createdAtMillis: Long,
    val expiresAtMillis: Long,
    val bucket: String,
    val photos: List<PhotoBoothLinkPhoto>,
    val closedAtMillis: Long?,
) {
    fun isOpen(nowMillis: Long): Boolean = status == PhotoBoothShare.STATUS_OPEN && nowMillis < expiresAtMillis

    companion object {
        fun fromMap(id: String, map: Map<String, Any?>): PhotoBoothLinkRecord? {
            if (!LINK_ID.matches(id)) return null
            val rawPhotos = map["photos"] as? List<*> ?: return null
            val photos = rawPhotos.map { entry ->
                val m = entry as? Map<*, *> ?: return null
                val photoId = m["id"] as? String ?: return null
                if (!PHOTO_ID.matches(photoId)) return null
                PhotoBoothLinkPhoto(photoId, m["w"].asInt() ?: return null, m["h"].asInt() ?: return null)
            }
            return PhotoBoothLinkRecord(
                id = id,
                status = map["status"] as? String ?: return null,
                createdAtMillis = map["createdAtMillis"].asLong() ?: return null,
                expiresAtMillis = map["expiresAtMillis"].asLong() ?: return null,
                bucket = map["bucket"] as? String ?: return null,
                photos = photos,
                closedAtMillis = map["closedAtMillis"].asLong(),
            )
        }
    }
}

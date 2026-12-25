package com.eventmanager.app.data.announcements

import com.eventmanager.app.data.models.VenueEntity

/** The space a device sent an announcement from. Null on announcements from old versions or Sheets. */
enum class AnnouncementSpace {
    ADMIN,
    TICKETING,
    POS,
    CLOAKROOM;

    companion object {
        fun fromCode(code: String?): AnnouncementSpace? =
            entries.firstOrNull { it.name == code?.trim() }
    }
}

/**
 * One announcement as every screen sees it. [id] is "<senderDeviceId>-<sentAt>", the same for the
 * Firestore document and for the copy an old version reads in the venue fields, so both fold into one.
 */
data class Announcement(
    val id: String,
    val orgId: String,
    val title: String,
    val message: String,
    val sentAt: Long,
    val senderDeviceId: String,
    val senderSpace: AnnouncementSpace?,
    val venueNames: List<String>,
    val allVenues: Boolean,
)

/** `orgs/{org}/announcements/{id}`: plain fields, venue names on separate lines. */
object AnnouncementDocs {
    const val COLLECTION = "announcements"

    fun idFor(deviceId: String, sentAt: Long): String = "$deviceId-$sentAt"

    fun toMap(a: Announcement): Map<String, Any?> = mapOf(
        "title" to a.title,
        "message" to a.message,
        "sentAt" to a.sentAt,
        "senderDeviceId" to a.senderDeviceId,
        "senderSpace" to a.senderSpace?.name.orEmpty(),
        "venueNames" to a.venueNames.joinToString("\n"),
        "allVenues" to a.allVenues,
        "lastModified" to a.sentAt,
    )

    fun fromMap(orgId: String, docId: String, data: Map<String, Any?>): Announcement? {
        val title = (data["title"] as? String)?.trim().orEmpty()
        if (title.isEmpty()) return null
        val sentAt = millis(data["sentAt"]) ?: return null
        return Announcement(
            id = docId,
            orgId = orgId,
            title = title,
            message = (data["message"] as? String)?.trim().orEmpty(),
            sentAt = sentAt,
            senderDeviceId = (data["senderDeviceId"] as? String).orEmpty(),
            senderSpace = AnnouncementSpace.fromCode(data["senderSpace"] as? String),
            venueNames = (data["venueNames"] as? String).orEmpty().split('\n').map { it.trim() }.filter { it.isNotEmpty() },
            allVenues = data["allVenues"] == true || (data["allVenues"] as? String)?.equals("true", ignoreCase = true) == true,
        )
    }

    /** The desktop gateway may hand numbers back as doubles or digit strings. */
    private fun millis(value: Any?): Long? = when (value) {
        is Long -> value
        is Int -> value.toLong()
        is Double -> value.toLong()
        is Float -> value.toLong()
        is Number -> value.toLong()
        is String -> value.trim().toDoubleOrNull()?.toLong()
        else -> null
    }?.takeIf { it > 0L }
}

/** The one-slot announcement each venue still carries, for old versions and the Sheets backend. */
fun announcementsFromVenues(venues: List<VenueEntity>): List<Announcement> =
    venues.mapNotNull { venue ->
        if (venue.announcementSentAt <= 0L) return@mapNotNull null
        val title = venue.announcementTitle.trim()
        val message = venue.announcementMessage.trim()
        if (title.isEmpty() && message.isEmpty()) return@mapNotNull null
        Announcement(
            id = AnnouncementDocs.idFor(venue.announcementSenderDeviceId, venue.announcementSentAt),
            orgId = venue.firebaseOrgId,
            // Old versions accepted a message without a title.
            title = title.ifEmpty { message },
            message = if (title.isEmpty()) "" else message,
            sentAt = venue.announcementSentAt,
            senderDeviceId = venue.announcementSenderDeviceId,
            senderSpace = null,
            venueNames = listOf(venue.name),
            allVenues = false,
        )
    }

/**
 * One entry per send, newest first. Documents win over venue copies of the same send; copies of
 * one send in several venues (or documents of one send in several organisations) add their venues up.
 */
fun mergeAnnouncements(documents: List<Announcement>, fromVenues: List<Announcement>): List<Announcement> {
    val byId = LinkedHashMap<String, Announcement>()
    for (a in documents + fromVenues) {
        val existing = byId[a.id]
        byId[a.id] = if (existing == null) {
            a
        } else {
            existing.copy(
                venueNames = (existing.venueNames + a.venueNames).distinct(),
                allVenues = existing.allVenues || a.allVenues,
                senderSpace = existing.senderSpace ?: a.senderSpace,
            )
        }
    }
    return byId.values.sortedByDescending { it.sentAt }
}

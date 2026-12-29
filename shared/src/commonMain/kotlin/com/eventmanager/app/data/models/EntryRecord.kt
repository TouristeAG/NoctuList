package com.eventmanager.app.data.models

/** Who came in. [VOLUNTEER_GUEST] is a volunteer let in through their benefit row of the Guest List. */
enum class EntryKind { VOLUNTEER, PERMANENT_GUEST, VOLUNTEER_GUEST, TEMPORARY_GUEST, FRIEND }

/** Why the door let them in. */
enum class EntryReason { FREE_ENTRY, UNIQUE_ENTRY, GUEST_LIST, TEMPORARY, PLUS_ONE }

/** How the person was found at the door. */
enum class EntryVia { QR, NFC, PORTAL_QR, SEARCH, GUEST_LIST }

/**
 * One pass at the door, kept forever in `orgs/{orgId}/entries/{id}` (Firebase only).
 *
 * [id] is made once per door action, so an offline retry writes the same document again instead of
 * a second entry. [day] is the night it belongs to ("yyyy-MM-dd", after the date change offset), the
 * key the Guest List uses for "today". [personId] is the volunteer or guest NanoID; for [EntryKind.FRIEND]
 * it is the volunteer who brought them. [personName] is a copy of the full name at that time.
 * [people] counts the person and their companions. [repeat] marks a person already in that night.
 */
data class EntryRecord(
    val id: String,
    val orgId: String,
    val day: String,
    val at: Long,
    val kind: EntryKind,
    val personId: String,
    val personName: String,
    val people: Int,
    val reason: EntryReason,
    val via: EntryVia,
    val venueName: String = "",
    val jobId: String? = null,
    val deviceId: String = "",
    val byEmail: String = "",
    val repeat: Boolean = false,
)

package com.eventmanager.app.data.entries

import com.eventmanager.app.data.models.EntryKind
import com.eventmanager.app.data.models.EntryReason
import com.eventmanager.app.data.models.EntryRecord
import com.eventmanager.app.data.models.EntryVia
import com.eventmanager.app.data.remote.firestoreMillis
import java.time.Instant
import java.time.ZoneId

/** Shape of `orgs/{orgId}/entries/{id}`, checked by the Firestore rules (people is an int 1..50). */
object EntryDocs {
    const val COLLECTION = "entries"
    const val MAX_PEOPLE = 50

    /** The night [at] belongs to, as "yyyy-MM-dd": the clock moved back by the date change offset, like the Guest List "today". */
    fun dayOf(at: Long, zone: ZoneId, offsetHours: Int): String =
        Instant.ofEpochMilli(at).atZone(zone).toLocalDateTime().minusHours(offsetHours.toLong()).toLocalDate().toString()

    fun toMap(entry: EntryRecord): Map<String, Any?> = buildMap {
        put("orgId", entry.orgId)
        put("day", entry.day)
        // A double: GitLive can store a Long as a digit string, which the rules refuse.
        put("at", firestoreMillis(entry.at))
        put("kind", entry.kind.name)
        put("personId", entry.personId)
        put("personName", entry.personName)
        put("people", entry.people.coerceIn(1, MAX_PEOPLE))
        put("reason", entry.reason.name)
        put("via", entry.via.name)
        put("venueName", entry.venueName)
        put("jobId", entry.jobId.orEmpty())
        put("deviceId", entry.deviceId)
        put("byEmail", entry.byEmail)
        put("repeat", entry.repeat)
    }

    /** Null when the document is not an entry this version understands. */
    fun fromMap(orgId: String, docId: String, data: Map<String, Any?>): EntryRecord? {
        val day = (data["day"] as? String)?.trim().orEmpty()
        val personId = (data["personId"] as? String)?.trim().orEmpty()
        if (docId.isBlank() || day.isEmpty() || personId.isEmpty()) return null
        val kind = enumOrNull<EntryKind>(data["kind"]) ?: return null
        return EntryRecord(
            id = docId,
            orgId = (data["orgId"] as? String)?.trim()?.ifEmpty { null } ?: orgId,
            day = day,
            at = number(data["at"]) ?: 0L,
            kind = kind,
            personId = personId,
            personName = (data["personName"] as? String).orEmpty(),
            people = (number(data["people"])?.toInt() ?: 1).coerceIn(1, MAX_PEOPLE),
            reason = enumOrNull<EntryReason>(data["reason"]) ?: EntryReason.GUEST_LIST,
            via = enumOrNull<EntryVia>(data["via"]) ?: EntryVia.GUEST_LIST,
            venueName = (data["venueName"] as? String).orEmpty(),
            jobId = (data["jobId"] as? String)?.trim()?.ifEmpty { null },
            deviceId = (data["deviceId"] as? String).orEmpty(),
            byEmail = (data["byEmail"] as? String).orEmpty(),
            repeat = data["repeat"] == true || (data["repeat"] as? String)?.equals("true", ignoreCase = true) == true,
        )
    }

    private inline fun <reified E : Enum<E>> enumOrNull(value: Any?): E? {
        val raw = (value as? String)?.trim()?.uppercase() ?: return null
        return enumValues<E>().firstOrNull { it.name == raw }
    }

    /** The gateways hand numbers back as Long, Double or digit strings. */
    private fun number(value: Any?): Long? = when (value) {
        is Number -> value.toLong()
        is String -> value.trim().toDoubleOrNull()?.toLong()
        else -> null
    }
}

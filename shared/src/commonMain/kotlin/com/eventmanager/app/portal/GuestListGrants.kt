package com.eventmanager.app.portal

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** Id prefix of the grants that come from a shift type (revocations of those are kept per job). */
const val SHIFT_GRANT_PREFIX = "shift:"

/**
 * Access to the whole temporary guest list of one date (and optionally one venue), given by an
 * admin to a profile with a portal account (spec 2026-11-21 guest list access §5.1).
 */
@Serializable
data class GuestListGrant(
    val id: String,
    val eventDateMillis: Long,
    /** Empty: every venue of the date. */
    val venueName: String = "",
    val grantedBy: String = "",
    val grantedAt: Long = 0L,
    /** 0 while the grant is not revoked. */
    val revokedAt: Long = 0L,
    val revokedBy: String = "",
    /** Last day of a period grant; 0 for a single day. */
    val untilDateMillis: Long = 0L,
    /** No end date: active until revoked. */
    val unlimited: Boolean = false,
    /** Set on the revocation entry of a shift grant. */
    val jobNanoId: String = "",
) {
    /** Key of the last day of the grant, null when it has no end. */
    fun lastDayKey(): String? =
        if (unlimited) null else GuestListDays.key(if (untilDateMillis > 0L) maxOf(untilDateMillis, eventDateMillis) else eventDateMillis)

    /** Until the last day ends (synced day-change offset), unless revoked. */
    fun isActive(now: Long, offsetHours: Int): Boolean {
        if (revokedAt != 0L) return false
        if (unlimited) return true
        val lastDay = GuestListDays.start(lastDayKey() ?: return true) ?: return false
        return now < TemporaryGuestPortalProjectionBuilder.visibleUntil(lastDay, offsetHours)
    }
}

/** The JSON list a profile carries in `guestListGrantsJson`. */
object GuestListGrants {
    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = ListSerializer(GuestListGrant.serializer())

    fun decode(raw: String): List<GuestListGrant> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return emptyList()
        return runCatching { json.decodeFromString(serializer, trimmed) }.getOrElse { emptyList() }
            .filter { it.id.isNotBlank() && it.eventDateMillis > 0L }
    }

    fun encode(list: List<GuestListGrant>): String = if (list.isEmpty()) "" else json.encodeToString(serializer, list)

    /**
     * A manual grant: one date ([untilMillis] null), a period, or unlimited (the end is ignored).
     * Null when the period ends before it starts.
     */
    fun newGrant(
        id: String,
        fromMillis: Long,
        untilMillis: Long?,
        unlimited: Boolean,
        venueName: String,
        by: String,
        at: Long,
    ): GuestListGrant? {
        if (!unlimited && untilMillis != null && untilMillis < fromMillis) return null
        return GuestListGrant(
            id = id,
            eventDateMillis = fromMillis,
            venueName = venueName.trim(),
            grantedBy = by,
            grantedAt = at,
            untilDateMillis = if (unlimited) 0L else untilMillis ?: 0L,
            unlimited = unlimited,
        )
    }

    fun add(raw: String, grant: GuestListGrant): String =
        encode(decode(raw).filterNot { it.id == grant.id } + grant)

    /** One list from several rows of one account; a revocation on any row wins. */
    fun merge(raws: List<String>): String =
        encode(
            raws.flatMap { decode(it) }.groupBy { it.id }.values.map { same ->
                same.firstOrNull { it.revokedAt != 0L } ?: same.first()
            },
        )

    /** Marks [id] revoked; a grant already revoked keeps its first revocation. */
    fun revoke(raw: String, id: String, by: String, now: Long): String =
        encode(decode(raw).map { if (it.id == id && it.revokedAt == 0L) it.copy(revokedAt = now, revokedBy = by) else it })

    /** Records that the shift grant of [jobNanoId] was revoked; the first revocation is kept. */
    fun revokeShift(raw: String, jobNanoId: String, shiftDayMillis: Long, by: String, now: Long): String {
        val id = "$SHIFT_GRANT_PREFIX$jobNanoId"
        val list = decode(raw)
        if (list.any { it.id == id && it.revokedAt != 0L }) return encode(list)
        return encode(
            list.filterNot { it.id == id } +
                GuestListGrant(
                    id = id,
                    eventDateMillis = shiftDayMillis,
                    jobNanoId = jobNanoId,
                    revokedAt = now,
                    revokedBy = by,
                ),
        )
    }

    fun revokedShiftJobs(raw: String): Set<String> =
        decode(raw).filter { it.id.startsWith(SHIFT_GRANT_PREFIX) && it.revokedAt != 0L && it.jobNanoId.isNotBlank() }
            .map { it.jobNanoId }.toSet()

    fun active(raw: String, now: Long, offsetHours: Int): List<GuestListGrant> =
        decode(raw).filter { it.isActive(now, offsetHours) }.sortedBy { it.eventDateMillis }

    /** Past or revoked grants, newest event first. */
    fun history(raw: String, now: Long, offsetHours: Int): List<GuestListGrant> =
        decode(raw).filter { !it.isActive(now, offsetHours) }.sortedByDescending { it.eventDateMillis }
}

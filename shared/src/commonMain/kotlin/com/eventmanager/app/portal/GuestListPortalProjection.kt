package com.eventmanager.app.portal

import com.eventmanager.app.data.models.Guest
import com.eventmanager.app.data.models.GuestForm
import com.eventmanager.app.data.models.VenueAccess
import com.eventmanager.app.data.models.listVenueLabel
import com.eventmanager.app.data.models.temporaryEntryValidated
import com.eventmanager.app.data.utils.DateTimeUtils
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * `guestListPortal/{uid}` (summary of the covered days) and `guestListPortalDays/{uid}_{key}` (the
 * temporary guest list of one covered day), spec 2026-11-26 guest list periods §5.5 and §5.6.
 * Never a nanoId, never a QR code.
 */
object GuestListPortalProjectionBuilder {
    const val COLLECTION = "guestListPortal"
    const val DAYS_COLLECTION = "guestListPortalDays"
    const val SCHEMA = 3

    /** Schema of the single page [build] still writes until the publisher moves to day pages. */
    private const val LEGACY_SCHEMA = 2
    private const val UNLIMITED_EXPIRY_DAYS = 400L
    private const val DAY_MILLIS = 86_400_000L

    fun dayDocId(uid: String, key: String) = "${uid}_$key"

    private fun day(millis: Long) = DateTimeUtils.getStartOfDayWithOffset(millis, 0)

    internal fun venueOf(g: Guest): String = g.temporaryVenueName.ifBlank { g.venueName }.trim()

    /** Whether [g] is on the list [grant] covers. */
    fun covers(grant: GuestListGrant, g: Guest): Boolean =
        g.isTemporaryGuest && g.temporaryEventDate != null && day(g.temporaryEventDate!!) == day(grant.eventDateMillis) &&
            (grant.venueName.isBlank() || venueOf(g).equals(grant.venueName.trim(), ignoreCase = true))

    /** Active grants, one per date and venue; an "every venue" grant absorbs the venue ones of its date. */
    fun effective(grants: List<GuestListGrant>, now: Long, offsetHours: Int): List<GuestListGrant> =
        grants.filter { it.isActive(now, offsetHours) }
            .groupBy { day(it.eventDateMillis) }
            .flatMap { (_, sameDay) ->
                val all = sameDay.firstOrNull { it.venueName.isBlank() }
                all?.let { listOf(it) } ?: sameDay.distinctBy { it.venueName.trim().lowercase() }
            }
            .sortedWith(compareBy({ it.eventDateMillis }, { it.venueName.lowercase() }))

    fun build(
        grants: List<GuestListGrant>,
        guests: List<Guest>,
        accesses: List<VenueAccess>,
        associationName: String,
        now: Long,
        offsetHours: Int,
        reviewForms: List<GuestForm> = emptyList(),
        holderNames: Map<String, String> = emptyMap(),
        reviewsEnabled: Boolean = false,
        orgId: String = "",
    ): PortalProjection? {
        val active = effective(grants, now, offsetHours)
        if (active.isEmpty()) return null
        val label = PortalProjectionBuilder.MAX_LABEL
        val accessNames = accesses.associate { it.id to it.name }
        val payload = buildJsonObject {
            put("association", associationName.trim().take(label))
            put("grants", JsonArray(active.map { grant ->
                val members = sortedMembers(guests.filter { covers(grant, it) })
                buildJsonObject {
                    put("grantId", grant.id)
                    put("eventDate", grant.eventDateMillis)
                    put("venueName", grant.venueName.trim())
                    put("visibleUntil", TemporaryGuestPortalProjectionBuilder.visibleUntil(grant.eventDateMillis, offsetHours))
                    put("lists", listsJson(members))
                    put("accesses", JsonArray(
                        accesses.filter { grant.venueName.isBlank() || it.venueName.trim().equals(grant.venueName.trim(), ignoreCase = true) }
                            .map { a -> buildJsonObject { put("id", a.id); put("name", a.name); put("venueName", a.venueName) } },
                    ))
                    put("guests", guestsJson(members, accessNames))
                    if (reviewsEnabled) {
                        put("reviews", JsonArray(GuestListReviews.covered(grant, reviewForms, orgId).map {
                            GuestListReviews.toJson(it, reviewForms, guests, holderNames)
                        }))
                    }
                }
            }))
        }.toString()
        return PortalProjection(
            payload = payload,
            contentHash = PortalProjectionBuilder.sha256(payload),
            schema = LEGACY_SCHEMA,
            extraFields = mapOf(
                "expiresAtMillis" to active.maxOf { TemporaryGuestPortalProjectionBuilder.visibleUntil(it.eventDateMillis, offsetHours) },
                "grantDates" to active.map { it.eventDateMillis },
            ),
        )
    }

    fun buildSummary(
        coverage: GuestListCoverage,
        dayKeysWithContent: List<String>,
        accesses: List<VenueAccess>,
        associationName: String,
        now: Long,
        offsetHours: Int,
    ): PortalProjection? {
        if (coverage.isEmpty) return null
        val label = PortalProjectionBuilder.MAX_LABEL
        val unlimited = coverage.unlimited
        val covers = coverage.days.values + listOfNotNull(unlimited)
        val venues = GuestListCoverage.joinVenues(covers)
        val offered = accesses.filter { a -> venues.isEmpty() || venues.any { it.equals(a.venueName.trim(), ignoreCase = true) } }
        val payload = buildJsonObject {
            put("association", associationName.trim().take(label))
            put("todayKey", coverage.todayKey)
            if (unlimited == null) {
                put("unlimited", JsonNull)
            } else {
                put("unlimited", buildJsonObject {
                    put("venueNames", venueNamesJson(unlimited))
                    put("grantId", unlimited.grantId)
                })
            }
            put("ranges", JsonArray(ranges(coverage.days).map { (from, until, cover) ->
                buildJsonObject {
                    put("fromKey", from)
                    put("untilKey", until)
                    put("venueNames", venueNamesJson(cover))
                    put("grantId", cover.grantId)
                }
            }))
            put("accesses", JsonArray(offered.map { a -> buildJsonObject { put("id", a.id); put("name", a.name); put("venueName", a.venueName) } }))
            put("daysWithContent", JsonArray(dayKeysWithContent.distinct().sorted().map { JsonPrimitive(it) }))
        }.toString()
        val firstFinite = coverage.days.keys.minOrNull()
        val coverFrom = listOfNotNull(coverage.todayKey.takeIf { unlimited != null }, firstFinite).min()
        val expiresAt = if (unlimited != null) {
            now + UNLIMITED_EXPIRY_DAYS * DAY_MILLIS
        } else {
            TemporaryGuestPortalProjectionBuilder.visibleUntil(GuestListDays.start(coverage.lastFiniteKey()!!)!!, offsetHours)
        }
        return PortalProjection(
            payload = payload,
            contentHash = PortalProjectionBuilder.sha256(payload),
            schema = SCHEMA,
            extraFields = mapOf(
                "expiresAtMillis" to expiresAt,
                "coverFromKey" to coverFrom,
                "coverUntilKey" to if (unlimited != null) "" else coverage.lastFiniteKey()!!,
                "coverUnlimited" to (unlimited != null),
            ),
        )
    }

    /** One page per covered day that has temporary guests or (when on) requests to review, by day key. */
    fun buildDays(
        uid: String,
        coverage: GuestListCoverage,
        guests: List<Guest>,
        accesses: List<VenueAccess>,
        now: Long,
        offsetHours: Int,
        reviewForms: List<GuestForm> = emptyList(),
        holderNames: Map<String, String> = emptyMap(),
        reviewsEnabled: Boolean = false,
        orgId: String = "",
    ): Map<String, PortalProjection> {
        if (coverage.isEmpty) return emptyMap()
        val accessNames = accesses.associate { it.id to it.name }
        // Group once by day key: the cost follows the guests and forms, not the covered days.
        val guestsByDay = guests.filter { it.isTemporaryGuest && it.temporaryEventDate != null }
            .groupBy { GuestListDays.key(it.temporaryEventDate!!) }
        val formsByDay = if (reviewsEnabled) reviewForms.groupBy { GuestListDays.key(it.eventDateMillis) } else emptyMap()
        val candidates = (guestsByDay.keys + formsByDay.keys).filter { it >= coverage.todayKey }.sorted()
        val out = linkedMapOf<String, PortalProjection>()
        for (key in candidates) {
            val cover = coverage.on(key) ?: continue
            val start = GuestListDays.start(key) ?: continue
            val members = sortedMembers(guestsByDay[key].orEmpty().filter { cover.allows(venueOf(it)) })
            val reviews = GuestListReviews.coveredOn(key, cover, formsByDay[key].orEmpty(), orgId)
            if (members.isEmpty() && reviews.isEmpty()) continue
            val visibleUntil = TemporaryGuestPortalProjectionBuilder.visibleUntil(start, offsetHours)
            val payload = buildJsonObject {
                put("dayKey", key)
                put("date", start)
                put("venueNames", venueNamesJson(cover))
                put("grantId", cover.grantId)
                put("visibleUntil", visibleUntil)
                put("lists", listsJson(members))
                put("guests", guestsJson(members, accessNames))
                if (reviewsEnabled) {
                    put("reviews", JsonArray(reviews.map { GuestListReviews.toJson(it, reviewForms, guests, holderNames) }))
                }
            }.toString()
            out[key] = PortalProjection(
                payload = payload,
                contentHash = PortalProjectionBuilder.sha256(payload),
                schema = SCHEMA,
                extraFields = mapOf("uid" to uid, "expiresAtMillis" to visibleUntil),
            )
        }
        return out
    }

    /**
     * Runs of consecutive days with the same venues, as (from, until, cover); a run keeps the grant
     * of its first day (the device looks the covering grant up again on each edit).
     */
    private fun ranges(days: Map<String, DayCover>): List<Triple<String, String, DayCover>> {
        val out = mutableListOf<Triple<String, String, DayCover>>()
        days.toSortedMap().forEach { (key, cover) ->
            val last = out.lastOrNull()
            if (last != null && GuestListDays.plusDays(last.second, 1) == key && last.third.sameVenues(cover)) {
                out[out.lastIndex] = last.copy(second = key)
            } else {
                out += Triple(key, key, cover)
            }
        }
        return out
    }

    private fun venueNamesJson(cover: DayCover) = JsonArray(cover.sortedVenueNames().map { JsonPrimitive(it) })

    private fun sortedMembers(members: List<Guest>): List<Guest> =
        members.sortedWith(compareBy({ it.temporaryArtistName.trim().lowercase() }, { it.name.trim().lowercase() }, { it.lastNameAbbreviation.lowercase() }))

    private fun listsJson(members: List<Guest>): JsonArray {
        val label = PortalProjectionBuilder.MAX_LABEL
        return JsonArray(
            members.map { it.temporaryArtistName.trim() to listVenueLabel(venueOf(it)) }.distinct().map { (name, venue) ->
                buildJsonObject { put("name", name.take(label)); put("venueName", venue.take(label)) }
            },
        )
    }

    private fun guestsJson(members: List<Guest>, accessNames: Map<String, String>): JsonArray {
        val label = PortalProjectionBuilder.MAX_LABEL
        return JsonArray(members.map { g ->
            val ids = PortalInviteAllowance.accessIdList(g)
            buildJsonObject {
                put("guestKey", TemporaryGuestPortalQrDocument.guestKey(g))
                put("firstName", g.name.trim())
                put("lastName", g.lastNameAbbreviation.trim())
                put("listName", g.temporaryArtistName.trim().take(label))
                put("venueName", listVenueLabel(venueOf(g)).take(label))
                put("accessIds", JsonArray(ids.map { JsonPrimitive(it) }))
                put("accessNames", JsonArray(ids.mapNotNull { accessNames[it] }.map { JsonPrimitive(it) }))
                put("entryUsed", g.temporaryEntryValidated)
                put("emergencyPhone", g.temporaryContactPhone.trim())
            }
        })
    }
}

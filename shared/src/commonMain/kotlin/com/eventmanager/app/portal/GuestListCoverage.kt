package com.eventmanager.app.portal

import com.eventmanager.app.data.models.Guest

/** The venues an account may manage on one day, and the grant that gives it. */
data class DayCover(
    /** Empty: every venue. Compared without case; the first spelling seen is kept. */
    val venueNames: Set<String>,
    val grantId: String,
) {
    fun allows(venue: String): Boolean =
        venueNames.isEmpty() || venueNames.any { it.equals(venue.trim(), ignoreCase = true) }

    /** Venue names sorted without case, for a stable payload. */
    fun sortedVenueNames(): List<String> = venueNames.sortedWith(compareBy({ it.lowercase() }, { it }))

    internal fun sameVenues(other: DayCover): Boolean =
        venueNames.map { it.lowercase() }.toSet() == other.venueNames.map { it.lowercase() }.toSet()
}

/**
 * The days an account covers (spec 2026-11-26 guest list periods §5.4), used by the publisher and
 * by the edit processor alike. Past days are never included.
 */
data class GuestListCoverage(
    /** Finite covered days still visible, by day key. */
    val days: Map<String, DayCover>,
    /** Set while an unlimited grant is active: every day from [todayKey] on is covered. */
    val unlimited: DayCover?,
    val todayKey: String,
    /** Grant ids in cover order (event date, then id), to pick the grant of a merged day. */
    private val grantOrder: List<String> = emptyList(),
) {
    val isEmpty: Boolean get() = days.isEmpty() && unlimited == null

    fun lastFiniteKey(): String? = days.keys.maxOrNull()

    /** The cover of [key]: the finite day and the unlimited cover joined; "every venue" wins. */
    fun on(key: String): DayCover? {
        val finite = days[key]
        val open = unlimited?.takeIf { key >= todayKey }
        if (finite == null || open == null) return finite ?: open
        val first = listOf(finite.grantId, open.grantId).minByOrNull { grantOrder.indexOf(it).let { i -> if (i < 0) Int.MAX_VALUE else i } }!!
        return DayCover(joinVenues(listOf(finite, open)), first)
    }

    companion object {
        fun of(grants: List<GuestListGrant>, now: Long, offsetHours: Int): GuestListCoverage {
            val today = GuestListDays.todayKey(now, offsetHours)
            val active = grants.filter { it.isActive(now, offsetHours) }
                .sortedWith(compareBy({ it.eventDateMillis }, { it.id }))
            val perDay = linkedMapOf<String, MutableList<GuestListGrant>>()
            active.filterNot { it.unlimited }.forEach { grant ->
                val last = grant.lastDayKey() ?: return@forEach
                var key = firstKey(grant, today)
                while (key <= last) {
                    perDay.getOrPut(key) { mutableListOf() }.add(grant)
                    val next = GuestListDays.plusDays(key, 1)
                    if (next <= key) break
                    key = next
                }
            }
            val days = perDay.toSortedMap().mapValues { (_, list) -> coverOf(list) }
            val unlimited = active.filter { it.unlimited }.takeIf { it.isNotEmpty() }?.let { coverOf(it) }
            return GuestListCoverage(days, unlimited, today, active.map { it.id })
        }

        /**
         * Id of the first active grant (event date, then id) that covers [key] and [venue], for the
         * journal; a null [venue] takes any venue. Never used to allow or refuse an edit.
         */
        fun grantIdFor(grants: List<GuestListGrant>, key: String, venue: String?, now: Long, offsetHours: Int): String? {
            val today = GuestListDays.todayKey(now, offsetHours)
            return grants.filter { it.isActive(now, offsetHours) }
                .sortedWith(compareBy({ it.eventDateMillis }, { it.id }))
                .firstOrNull { grant ->
                    coversDay(grant, key, today) && (venue == null || DayCover(setOfNotBlank(grant.venueName), grant.id).allows(venue))
                }?.id
        }

        /** First day [grant] covers: its own first day, never before [today]. Unlimited grants start [today]. */
        private fun firstKey(grant: GuestListGrant, today: String): String =
            if (grant.unlimited) today else maxOf(GuestListDays.key(grant.eventDateMillis), today)

        /** Whether [grant] covers [key], with the same bounds [of] walks. */
        private fun coversDay(grant: GuestListGrant, key: String, today: String): Boolean =
            key >= firstKey(grant, today) && grant.lastDayKey().let { last -> last == null || key <= last }

        /** Whether [g] is a temporary guest of [key] in a venue [cover] allows. */
        fun coversGuest(key: String, cover: DayCover, g: Guest): Boolean {
            val date = g.temporaryEventDate ?: return false
            return g.isTemporaryGuest && GuestListDays.key(date) == key &&
                cover.allows(GuestListPortalProjectionBuilder.venueOf(g))
        }

        private fun coverOf(sorted: List<GuestListGrant>): DayCover =
            DayCover(joinVenues(sorted.map { DayCover(setOfNotBlank(it.venueName), it.id) }), sorted.first().id)

        private fun setOfNotBlank(venue: String): Set<String> = venue.trim().takeIf { it.isNotEmpty() }?.let { setOf(it) }.orEmpty()

        /** Union of venues without case, first spelling kept; any "every venue" cover gives an empty set. */
        internal fun joinVenues(covers: List<DayCover>): Set<String> {
            if (covers.any { it.venueNames.isEmpty() }) return emptySet()
            val byLower = linkedMapOf<String, String>()
            covers.flatMap { it.venueNames }.forEach { byLower.getOrPut(it.trim().lowercase()) { it.trim() } }
            return byLower.values.toSet()
        }
    }
}

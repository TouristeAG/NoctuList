package com.eventmanager.app.data.announcements

import java.time.Instant
import java.time.ZoneId

/** One line of tonight's list. [mine]: sent from this device. [unread]: received and not read yet. */
data class AnnouncementItem(
    val announcement: Announcement,
    val mine: Boolean,
    val unread: Boolean,
)

/**
 * [tonight]: the Annonces list, newest first. [unreadCount]: the bell badge. [cards]: the unread ones
 * still young enough to pop up, oldest first.
 */
data class AnnouncementInboxState(
    val tonight: List<AnnouncementItem> = emptyList(),
    val unreadCount: Int = 0,
    val cards: List<AnnouncementItem> = emptyList(),
)

/**
 * What this device decided. [followedVenueNames] null: every venue. [legacySeenByVenueName]: the last
 * time the previous version closed an announcement of that venue, so nothing it showed comes back.
 */
data class AnnouncementInboxRules(
    val deviceId: String,
    val receptionEnabled: Boolean,
    val followedVenueNames: Set<String>?,
    val keepMillis: Long,
    val dayStartMillis: Long,
    val readIds: Set<String>,
    val legacySeenByVenueName: Map<String, Long>,
)

fun buildAnnouncementInbox(all: List<Announcement>, rules: AnnouncementInboxRules, now: Long): AnnouncementInboxState {
    val followed = rules.followedVenueNames
    val tonight = all
        .filter { it.sentAt >= rules.dayStartMillis }
        .mapNotNull { a ->
            val mine = a.senderDeviceId == rules.deviceId
            val reaches = a.allVenues || a.venueNames.isEmpty() || followed == null || a.venueNames.any { it in followed }
            if (!mine && !reaches) return@mapNotNull null
            val legacySeen = a.venueNames.maxOfOrNull { rules.legacySeenByVenueName[it] ?: 0L } ?: 0L
            val unread = !mine && rules.receptionEnabled && a.id !in rules.readIds && a.sentAt > legacySeen
            AnnouncementItem(a, mine, unread)
        }
        .sortedByDescending { it.announcement.sentAt }
    val cards = tonight
        .filter { it.unread && now - it.announcement.sentAt <= rules.keepMillis }
        .sortedBy { it.announcement.sentAt }
    return AnnouncementInboxState(tonight, tonight.count { it.unread }, cards)
}

/** Start of the night being worked: midnight moved by the date-change offset of the dashboard. */
fun serviceDayStartMillis(now: Long, zone: ZoneId, offsetHours: Int): Long {
    val shifted = Instant.ofEpochMilli(now).atZone(zone).minusHours(offsetHours.toLong())
    return shifted.toLocalDate().atStartOfDay(zone).plusHours(offsetHours.toLong()).toInstant().toEpochMilli()
}

/** Read announcements kept on the device as "<sentAt>|<id>", forgotten after two days. */
object AnnouncementReadIds {
    const val MAX_AGE_MS = 48L * 3_600_000L

    fun decode(raw: Set<String>): Map<String, Long> =
        raw.mapNotNull { entry ->
            val sep = entry.indexOf('|')
            if (sep <= 0) return@mapNotNull null
            val at = entry.substring(0, sep).toLongOrNull() ?: return@mapNotNull null
            entry.substring(sep + 1).takeIf { it.isNotEmpty() }?.let { it to at }
        }.toMap()

    fun encode(map: Map<String, Long>): Set<String> = map.map { (id, at) -> "$at|$id" }.toSet()

    fun prune(map: Map<String, Long>, now: Long): Map<String, Long> =
        map.filterValues { now - it <= MAX_AGE_MS }
}

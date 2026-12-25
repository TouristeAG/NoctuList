package com.eventmanager.app.data.announcements

import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AnnouncementInboxTest {
    private val minute = 60_000L
    private val now = 10_000L * minute
    private val dayStart = now - 300 * minute

    private fun a(
        id: String,
        minutesAgo: Long,
        device: String = "other",
        venues: List<String> = listOf("Grande salle"),
        all: Boolean = false,
        space: AnnouncementSpace? = AnnouncementSpace.POS,
    ) = Announcement(id, "org", "Titre $id", "", now - minutesAgo * minute, device, space, venues, all)

    private fun rules(
        reception: Boolean = true,
        followed: Set<String>? = null,
        keepMinutes: Long = 60,
        read: Set<String> = emptySet(),
        legacy: Map<String, Long> = emptyMap(),
    ) = AnnouncementInboxRules(
        deviceId = "me",
        receptionEnabled = reception,
        followedVenueNames = followed,
        keepMillis = keepMinutes * minute,
        dayStartMillis = dayStart,
        readIds = read,
        legacySeenByVenueName = legacy,
    )

    @Test
    fun tonightIsNewestFirstAndStartsAtServiceDay() {
        val inbox = buildAnnouncementInbox(listOf(a("old", 400), a("b", 20), a("c", 5)), rules(), now)
        assertEquals(listOf("c", "b"), inbox.tonight.map { it.announcement.id })
    }

    @Test
    fun mineIsListedButNeverUnread() {
        val inbox = buildAnnouncementInbox(listOf(a("mine", 5, device = "me")), rules(), now)
        val item = inbox.tonight.single()
        assertTrue(item.mine)
        assertFalse(item.unread)
        assertEquals(0, inbox.unreadCount)
        assertTrue(inbox.cards.isEmpty())
    }

    @Test
    fun unfollowedVenueIsHiddenButAllVenuesAlwaysReach() {
        val list = listOf(
            a("salle", 5, venues = listOf("Grande salle")),
            a("tous", 6, venues = emptyList(), all = true),
            a("renamed", 7, venues = listOf("Ancien nom")),
            a("club", 8, venues = listOf("Grande salle", "Club")),
        )
        val inbox = buildAnnouncementInbox(list, rules(followed = setOf("Club")), now)
        assertEquals(listOf("tous", "club"), inbox.tonight.map { it.announcement.id })
        assertEquals(2, inbox.unreadCount)
    }

    @Test
    fun cardsAreUnreadInsideKeepWindowOldestFirst() {
        val inbox = buildAnnouncementInbox(listOf(a("late", 90), a("recent", 10), a("mid", 30)), rules(keepMinutes = 60), now)
        assertEquals(listOf("mid", "recent"), inbox.cards.map { it.announcement.id })
        assertEquals(3, inbox.unreadCount)
        assertTrue(inbox.tonight.first { it.announcement.id == "late" }.unread)
    }

    @Test
    fun futureSentAtStillCounts() {
        val inbox = buildAnnouncementInbox(listOf(a("ahead", -3)), rules(), now)
        assertEquals(1, inbox.unreadCount)
        assertEquals(listOf("ahead"), inbox.cards.map { it.announcement.id })
    }

    @Test
    fun readIdsAndOldLastSeenCountAsRead() {
        val legacyOne = a("legacy", 20, space = null)
        val inbox = buildAnnouncementInbox(
            listOf(a("read", 10), legacyOne, a("fresh", 5)),
            rules(read = setOf("read"), legacy = mapOf("Grande salle" to legacyOne.sentAt)),
            now,
        )
        assertEquals(listOf("fresh"), inbox.tonight.filter { it.unread }.map { it.announcement.id })
        assertEquals(1, inbox.unreadCount)
    }

    @Test
    fun receptionOffMeansNoBadgeNoCard() {
        val inbox = buildAnnouncementInbox(listOf(a("x", 5)), rules(reception = false), now)
        assertEquals(0, inbox.unreadCount)
        assertTrue(inbox.cards.isEmpty())
        assertEquals(1, inbox.tonight.size)
    }

    @Test
    fun serviceDayStartUsesOffset() {
        val zone = ZoneId.of("Europe/Zurich")
        fun at(day: Int, hour: Int) = ZonedDateTime.of(2026, 12, day, hour, 0, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals(at(24, 6), serviceDayStartMillis(at(25, 3), zone, 6))
        assertEquals(at(25, 6), serviceDayStartMillis(at(25, 7), zone, 6))
        assertEquals(at(25, 0), serviceDayStartMillis(at(25, 7), zone, 0))
    }

    @Test
    fun readIdsRoundTrip() {
        val map = mapOf("dev-1" to 1L, "dev-2" to 2L)
        assertEquals(map, AnnouncementReadIds.decode(AnnouncementReadIds.encode(map)))
    }

    @Test
    fun readIdsPruneAfter48h() {
        val hour = 3_600_000L
        val pruned = AnnouncementReadIds.prune(mapOf("old" to now - 49 * hour, "new" to now - hour), now)
        assertEquals(setOf("new"), pruned.keys)
    }
}

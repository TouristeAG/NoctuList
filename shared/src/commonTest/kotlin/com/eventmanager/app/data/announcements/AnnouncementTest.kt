package com.eventmanager.app.data.announcements

import com.eventmanager.app.data.models.VenueEntity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AnnouncementTest {
    private val sample = Announcement(
        id = "dev1-1766700000000",
        orgId = "org1",
        title = "Besoin de monnaie",
        message = "Des pièces de 2 francs au bar",
        sentAt = 1_766_700_000_000L,
        senderDeviceId = "dev1",
        senderSpace = AnnouncementSpace.POS,
        venueNames = listOf("Grande salle", "Club"),
        allVenues = false,
    )

    @Test
    fun idJoinsDeviceAndTime() {
        assertEquals("dev1-42", AnnouncementDocs.idFor("dev1", 42L))
    }

    @Test
    fun mapRoundTrip() {
        val map = AnnouncementDocs.toMap(sample)
        assertEquals("Grande salle\nClub", map["venueNames"])
        assertEquals("POS", map["senderSpace"])
        assertTrue(map["sentAt"] is Long)
        assertEquals(sample, AnnouncementDocs.fromMap("org1", sample.id, map))
    }

    @Test
    fun fromMapAcceptsStringAndDoubleTimes() {
        val base = AnnouncementDocs.toMap(sample)
        val fromString = AnnouncementDocs.fromMap("org1", sample.id, base + ("sentAt" to "1766700000000"))
        assertEquals(1_766_700_000_000L, fromString?.sentAt)
        val fromDouble = AnnouncementDocs.fromMap("org1", sample.id, base + ("sentAt" to 1.7667E12))
        assertEquals(1_766_700_000_000L, fromDouble?.sentAt)
        assertNull(AnnouncementDocs.fromMap("org1", sample.id, base + ("title" to "  ")))
        assertNull(AnnouncementDocs.fromMap("org1", sample.id, base - "sentAt"))
    }

    @Test
    fun unknownSpaceIsNull() {
        val parsed = AnnouncementDocs.fromMap("org1", sample.id, AnnouncementDocs.toMap(sample) + ("senderSpace" to "KITCHEN"))
        assertNull(parsed?.senderSpace)
    }

    @Test
    fun venuesWithoutAnnouncementAreSkipped() {
        val venues = listOf(
            VenueEntity(name = "Grande salle"),
            VenueEntity(name = "Club", announcementSentAt = 5L, announcementSenderDeviceId = "dev2"),
        )
        assertTrue(announcementsFromVenues(venues).isEmpty())
    }

    @Test
    fun documentAndVenueCopyFoldIntoOne() {
        val venueCopy = VenueEntity(
            name = "Grande salle",
            announcementTitle = sample.title,
            announcementMessage = sample.message,
            announcementSentAt = sample.sentAt,
            announcementSenderDeviceId = "dev1",
            firebaseOrgId = "org1",
        )
        val merged = mergeAnnouncements(listOf(sample), announcementsFromVenues(listOf(venueCopy)))
        assertEquals(1, merged.size)
        assertEquals(AnnouncementSpace.POS, merged.single().senderSpace)
        assertEquals(listOf("Grande salle", "Club"), merged.single().venueNames)
    }

    @Test
    fun oldVersionMultiVenueSendFolds() {
        fun venue(name: String) = VenueEntity(
            name = name,
            announcementTitle = "Salle pleine",
            announcementSentAt = 900L,
            announcementSenderDeviceId = "old",
        )
        val merged = mergeAnnouncements(emptyList(), announcementsFromVenues(listOf(venue("Grande salle"), venue("Club"))))
        assertEquals(1, merged.size)
        assertEquals(listOf("Grande salle", "Club"), merged.single().venueNames)
        assertNull(merged.single().senderSpace)
        assertEquals("old-900", merged.single().id)
    }

    @Test
    fun mergeIsNewestFirst() {
        val older = sample.copy(id = "a-1", sentAt = 1L)
        val newer = sample.copy(id = "a-2", sentAt = 2L)
        assertEquals(listOf("a-2", "a-1"), mergeAnnouncements(listOf(older, newer), emptyList()).map { it.id })
    }
}

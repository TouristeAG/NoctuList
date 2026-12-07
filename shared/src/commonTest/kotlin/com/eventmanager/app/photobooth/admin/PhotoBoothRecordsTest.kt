package com.eventmanager.app.photobooth.admin

import com.eventmanager.app.photobooth.share.PhotoBoothLinkPhoto
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PhotoBoothRecordsTest {
    private val photoId = "A".repeat(21)
    private val linkId = "b".repeat(24)

    private fun photoMap(): Map<String, Any?> = mapOf(
        "schema" to 1L, "takenAtMillis" to 1_700_000_000_000.0, "mode" to "SINGLE", "look" to "classic",
        "width" to 800L, "height" to 1200.0, "sizeBytes" to 345_678.0, "openUntil" to 1_700_086_400_000L,
        "createdAtMillis" to 1_700_000_001_000.0,
    )

    private fun linkMap(): Map<String, Any?> = mapOf(
        "schema" to 1L, "status" to "OPEN", "createdAtMillis" to 1_000.0, "expiresAtMillis" to 5_000L,
        "bucket" to "b.appspot.com", "orgName" to "Club",
        "photos" to listOf(mapOf("id" to photoId, "w" to 800L, "h" to 1200.0)),
    )

    @Test fun theAnswerAboutTheUseIsReadFromTheRecord() {
        assertNull(PhotoBoothPhotoRecord.fromMap(photoId, photoMap())!!.useAllowed)
        assertEquals(true, PhotoBoothPhotoRecord.fromMap(photoId, photoMap() + ("use" to "yes"))!!.useAllowed)
        assertEquals(false, PhotoBoothPhotoRecord.fromMap(photoId, photoMap() + ("use" to "no"))!!.useAllowed)
        assertNull(PhotoBoothPhotoRecord.fromMap(photoId, photoMap() + ("use" to "other"))!!.useAllowed)
    }

    @Test fun aRecordParsesFromLongsAndDoubles() {
        val photo = assertNotNull(PhotoBoothPhotoRecord.fromMap(photoId, photoMap()))
        assertEquals(1_700_000_000_000L, photo.takenAtMillis)
        assertEquals(1200, photo.height)
        assertEquals(345_678L, photo.sizeBytes)
        assertEquals(1_700_086_400_000L, photo.openUntil)
        val link = assertNotNull(PhotoBoothLinkRecord.fromMap(linkId, linkMap()))
        assertEquals(listOf(PhotoBoothLinkPhoto(photoId, 800, 1200)), link.photos)
        assertNull(link.closedAtMillis)
        val closed = assertNotNull(PhotoBoothLinkRecord.fromMap(linkId, linkMap() + mapOf("status" to "CLOSED", "closedAtMillis" to 3_000.0)))
        assertEquals(3_000L, closed.closedAtMillis)
    }

    @Test fun aProbeAndABrokenRecordGiveNull() {
        assertNull(PhotoBoothPhotoRecord.fromMap(photoId, mapOf("probe" to true)))
        assertNull(PhotoBoothPhotoRecord.fromMap(photoId, emptyMap()))
        assertNull(PhotoBoothPhotoRecord.fromMap(photoId, photoMap() + ("width" to "800")))
        assertNull(PhotoBoothPhotoRecord.fromMap(photoId, photoMap() - "openUntil"))
        assertNull(PhotoBoothPhotoRecord.fromMap("short", photoMap()))
        assertNull(PhotoBoothLinkRecord.fromMap(linkId, mapOf("probe" to true)))
        assertNull(PhotoBoothLinkRecord.fromMap(linkId, linkMap() + ("photos" to "none")))
        assertNull(PhotoBoothLinkRecord.fromMap(linkId, linkMap() + ("photos" to listOf(mapOf("id" to "bad", "w" to 1L, "h" to 1L)))))
        assertNull(PhotoBoothLinkRecord.fromMap(linkId, linkMap() - "bucket"))
        assertNull(PhotoBoothLinkRecord.fromMap("x".repeat(21), linkMap()))
    }

    @Test fun aLinkIsOpenOnlyWhileOpenAndNotExpired() {
        val open = assertNotNull(PhotoBoothLinkRecord.fromMap(linkId, linkMap()))
        assertTrue(open.isOpen(4_999))
        assertFalse(open.isOpen(5_000))
        assertFalse(open.copy(status = "CLOSED").isOpen(2_000))
    }
}

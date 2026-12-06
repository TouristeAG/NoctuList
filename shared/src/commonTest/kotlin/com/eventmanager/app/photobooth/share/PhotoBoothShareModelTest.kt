package com.eventmanager.app.photobooth.share

import com.eventmanager.app.data.sync.SettingsManager
import com.eventmanager.app.data.sync.SpacesMemoryStorage
import com.eventmanager.app.data.utils.NanoIdGenerator
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PhotoBoothShareModelTest {
    @Test fun photoAndThumbPaths() {
        assertEquals("orgs/o1/photoBooth/abc.jpg", PhotoBoothShare.photoPath("o1", "abc"))
        assertEquals("orgs/o1/photoBooth/abc_t.jpg", PhotoBoothShare.thumbPath("o1", "abc"))
    }

    @Test fun downloadNameUsesLocalTime() {
        // 2026-12-06T22:41:00Z is 23:41 in Zurich (UTC+1 in winter).
        val millis = java.time.Instant.parse("2026-12-06T22:41:00Z").toEpochMilli()
        assertEquals("photobooth-20261206-2341-1.jpg", PhotoBoothShare.downloadName(millis, 1, ZoneId.of("Europe/Zurich")))
        assertEquals("photobooth-20261206-2241-12.jpg", PhotoBoothShare.downloadName(millis, 12, ZoneId.of("UTC")))
    }

    @Test fun photoDocMapHasExactlyTheRuleKeys() {
        val map = PhotoBoothPhotoDoc(1_000L, "STRIP", "camera:x", 800, 1200, 345_678L, 2_000L, 3_000L).toFirestoreMap()
        assertEquals(
            setOf("schema", "takenAtMillis", "mode", "look", "width", "height", "sizeBytes", "openUntil", "createdAtMillis"),
            map.keys,
        )
        assertEquals(1L, map["schema"])
        assertEquals("STRIP", map["mode"])
        assertEquals("camera:x", map["look"])
        assertEquals(800L, map["width"])
        assertEquals(1200L, map["height"])
        for (k in listOf("takenAtMillis", "sizeBytes", "openUntil", "createdAtMillis")) assertTrue(map[k] is Double, k)
        assertEquals(345_678.0, map["sizeBytes"])
    }

    @Test fun linkDocMapHasExactlyTheRuleKeys() {
        val doc = PhotoBoothLinkDoc(
            1_000L, 2_000L, "bucket-x", "  " + "é".repeat(100) + "  ",
            listOf(PhotoBoothLinkPhoto("p1", 800, 1200), PhotoBoothLinkPhoto("p2", 600, 600)),
        )
        val map = doc.toFirestoreMap()
        assertEquals(setOf("schema", "status", "createdAtMillis", "expiresAtMillis", "bucket", "orgName", "photos"), map.keys)
        assertEquals(1L, map["schema"])
        assertEquals("OPEN", map["status"])
        assertEquals(1_000.0, map["createdAtMillis"])
        assertEquals(2_000.0, map["expiresAtMillis"])
        assertEquals("bucket-x", map["bucket"])
        assertEquals("é".repeat(80), map["orgName"])
        val photos = map["photos"] as List<*>
        assertEquals(listOf(mapOf("id" to "p1", "w" to 800L, "h" to 1200L), mapOf("id" to "p2", "w" to 600L, "h" to 600L)), photos)
    }

    @Test fun orgNameIsCutOnACodePointBoundary() {
        val name = "😀".repeat(100) // emoji, 2 chars each
        val cut = PhotoBoothLinkDoc(0, 0, "b", name, emptyList()).toFirestoreMap()["orgName"] as String
        assertEquals(80, cut.codePointCount(0, cut.length))
    }

    @Test fun linkIdIs24LettersOrDigits() {
        repeat(50) {
            val id = NanoIdGenerator.generatePhotoBoothLinkId()
            assertEquals(24, id.length)
            assertTrue(id.all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' }, id)
        }
    }

    @Test fun linkUrlIsBuiltOnTheSiteAddress() {
        val s = SettingsManager(SpacesMemoryStorage())
        assertEquals("", s.photoBoothLinkUrl("org1", "link1"))
        s.setFirebaseProjectId("my-proj")
        assertEquals("https://my-proj.web.app/b/org1/link1", s.photoBoothLinkUrl("org1", "link1"))
        assertEquals("", s.photoBoothLinkUrl("org1", ""))
    }
}

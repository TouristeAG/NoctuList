package com.eventmanager.app.photobooth

import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PhotoBoothSessionTest {
    private val dir = File(System.getProperty("java.io.tmpdir"), "pb-test-${System.nanoTime()}")
    private val store = SessionPhotoStore(dir)
    private val session = PhotoBoothSession(store)
    private fun photo(id: String): SessionPhoto {
        val (f, t) = store.save(id, byteArrayOf(1, 2), byteArrayOf(3))!!
        return SessionPhoto(id, PhotoBoothMode.SINGLE, f, t, 10, 10, 0L)
    }
    @AfterTest fun cleanup() { dir.deleteRecursively() }

    @Test fun addDiscardAndSelection() {
        assertTrue(session.add(photo("a"))); assertTrue(session.add(photo("b")))
        session.toggleSelected("a"); assertEquals(setOf("a"), session.selectedIds.value)
        session.toggleSelected("a"); assertTrue(session.selectedIds.value.isEmpty())
        session.toggleSelected("b"); session.discard("b")
        assertEquals(listOf("a"), session.photos.value.map { it.id }); assertTrue(session.selectedIds.value.isEmpty())
        assertFalse(File(dir, "b.jpg").exists()); assertFalse(File(dir, "b_t.jpg").exists())
    }
    @Test fun refusesTheThirtyFirstPhoto() {
        repeat(30) { assertTrue(session.add(photo("p$it"))) }
        assertTrue(session.isFull); assertFalse(session.add(photo("extra")))
        assertEquals(30, session.photos.value.size)
    }
    @Test fun endWipesEverything() {
        session.add(photo("a")); session.toggleSelected("a"); session.end()
        assertTrue(session.photos.value.isEmpty()); assertTrue(session.selectedIds.value.isEmpty())
        assertTrue(dir.listFiles().isNullOrEmpty())
    }
    @Test fun theChoiceIsClearedWhenTheSessionEnds() {
        assertNull(session.chosenCameraId)
        session.chooseCamera("leica_m3")
        assertEquals("leica_m3", session.chosenCameraId); assertEquals("leica_m3", session.chosenCamera.value)
        session.chooseCamera(null); assertNull(session.chosenCameraId)
        session.chooseCamera("polaroid_sx70"); session.end()
        assertNull(session.chosenCameraId); assertNull(session.chosenCamera.value)
    }
    @Test fun purgeDeletesLeftovers() {
        store.save("old", byteArrayOf(1), byteArrayOf(1)); SessionPhotoStore.purge(dir)
        assertTrue(dir.listFiles().isNullOrEmpty())
    }
    @Test fun purgeOfAMissingFolderDoesNothing() { SessionPhotoStore.purge(File(dir, "nope")) }
    @Test fun saveFailureReturnsNull() {
        val blocked = File(dir, "file").apply { parentFile.mkdirs(); writeText("x") }
        assertNull(SessionPhotoStore(blocked).save("a", byteArrayOf(1), byteArrayOf(1)))
    }

    @Test fun shareStateIsKeptUntilTheGroupLeaves() {
        assertTrue(session.markUploaded("a", "u1", session.epoch))
        assertEquals(1_000L, session.fixShareEnd(1_000L, session.epoch))
        assertEquals(1_000L, session.fixShareEnd(9_000L, session.epoch))
        assertTrue(session.noteShareBucket("b1", session.epoch)); assertTrue(session.noteShareBucket("b2", session.epoch))
        assertEquals(mapOf("a" to "u1"), session.uploadedIds); assertEquals("b1", session.shareBucket)
        val old = session.epoch
        session.end()
        assertTrue(session.uploadedIds.isEmpty()); assertNull(session.shareExpiresAtMillis); assertNull(session.shareBucket)
        assertFalse(session.markUploaded("a", "u1", old)); assertNull(session.fixShareEnd(5L, old)); assertFalse(session.noteShareBucket("b", old))
        assertTrue(session.uploadedIds.isEmpty()); assertNull(session.shareExpiresAtMillis); assertNull(session.shareBucket)
    }

    @Test fun refusedThirtyFirstPhotoLeavesNoFiles() {
        repeat(30) { session.add(photo("p$it")) }
        assertFalse(session.add(photo("extra")))
        assertFalse(File(dir, "extra.jpg").exists()); assertFalse(File(dir, "extra_t.jpg").exists())
    }
    @Test fun photoOfAGroupThatLeftIsRefusedAndWiped() {
        val epochAtStart = session.epoch
        val late = photo("late")
        session.end()
        assertFalse(session.add(late, epochAtStart))
        assertFalse(File(dir, "late.jpg").exists()); assertFalse(File(dir, "late_t.jpg").exists())
        assertTrue(session.photos.value.isEmpty())
    }
    @Test fun epochIncreasesAtEachEnd() {
        assertEquals(0, session.epoch); session.end(); assertEquals(1, session.epoch); session.end(); assertEquals(2, session.epoch)
    }
    @Test fun sessionIsReusableAfterEnd() {
        session.end()
        assertTrue(session.add(photo("next")))
        assertEquals(listOf("next"), session.photos.value.map { it.id })
    }
    @Test fun folderIsEmptyAfterEnd() {
        session.add(photo("a")); session.add(photo("b")); session.end()
        assertTrue(dir.listFiles().isNullOrEmpty())
    }

    @Test fun emailCountIsKeptUntilTheGroupLeaves() {
        assertEquals(0, session.emailsSent)
        assertTrue(session.noteEmailSent(session.epoch)); assertTrue(session.noteEmailSent(session.epoch))
        assertEquals(2, session.emailsSent)
        val old = session.epoch
        session.end()
        assertEquals(0, session.emailsSent)
        assertFalse(session.noteEmailSent(old)); assertEquals(0, session.emailsSent)
    }
}

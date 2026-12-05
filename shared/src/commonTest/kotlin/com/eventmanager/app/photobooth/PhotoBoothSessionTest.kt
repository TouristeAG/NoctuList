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
    @Test fun purgeDeletesLeftovers() {
        store.save("old", byteArrayOf(1), byteArrayOf(1)); SessionPhotoStore.purge(dir)
        assertTrue(dir.listFiles().isNullOrEmpty())
    }
    @Test fun purgeOfAMissingFolderDoesNothing() { SessionPhotoStore.purge(File(dir, "nope")) }
    @Test fun saveFailureReturnsNull() {
        val blocked = File(dir, "file").apply { parentFile.mkdirs(); writeText("x") }
        assertNull(SessionPhotoStore(blocked).save("a", byteArrayOf(1), byteArrayOf(1)))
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
}

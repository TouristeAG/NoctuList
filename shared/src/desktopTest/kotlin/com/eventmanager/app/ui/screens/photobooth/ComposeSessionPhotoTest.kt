package com.eventmanager.app.ui.screens.photobooth

import com.eventmanager.app.photobooth.PhotoBoothAppearance
import com.eventmanager.app.photobooth.PhotoBoothMode
import com.eventmanager.app.photobooth.PhotoComposer
import com.eventmanager.app.photobooth.PhotoOverlays
import com.eventmanager.app.photobooth.PhotoFrameOps
import com.eventmanager.app.photobooth.SessionPhotoStore
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

/** The step that turns the raw shots into the two saved files of a session photo. */
class ComposeSessionPhotoTest {
    private val root = File(System.getProperty("java.io.tmpdir"), "pb-compose-${System.nanoTime()}")

    @AfterTest fun cleanup() { root.deleteRecursively() }

    @Test fun aStripIsComposedAndSavedWithItsThumbnail() = runBlocking {
        val store = SessionPhotoStore(File(root, SessionPhotoStore.DIR_NAME))
        val shots = List(4) { PhotoFrameOps.filled(640, 480, 0xFF808080.toInt()) }
        val photo = assertNotNull(composeSessionPhoto(PhotoBoothMode.STRIP, shots, PhotoBoothAppearance.DEFAULT, PhotoOverlays(), store))
        assertEquals(PhotoComposer.STRIP_WIDTH to PhotoComposer.STRIP_HEIGHT, photo.width to photo.height)
        assertTrue(photo.file.isFile && photo.file.length() > 0)
        assertTrue(photo.thumbFile.isFile && photo.thumbFile.length() > 0)
        assertEquals(PhotoBoothMode.STRIP, photo.mode)
        assertEquals(PhotoBoothAppearance.DEFAULT.encode(), photo.look)
    }

    @Test fun aFolderThatCannotBeWrittenGivesNoPhotoAndNoFile() = runBlocking {
        // A file where the folder should be: nothing can be saved.
        root.mkdirs()
        val blocked = File(root, SessionPhotoStore.DIR_NAME).apply { writeText("x") }
        val store = SessionPhotoStore(blocked)
        val shots = listOf(PhotoFrameOps.filled(640, 480, 0xFF808080.toInt()))
        assertNull(composeSessionPhoto(PhotoBoothMode.SINGLE, shots, PhotoBoothAppearance.DEFAULT, PhotoOverlays(), store))
        assertEquals(listOf(blocked.name), root.list()!!.toList())
    }

    @Test fun theWrongNumberOfShotsGivesNoPhoto() = runBlocking {
        val store = SessionPhotoStore(File(root, SessionPhotoStore.DIR_NAME))
        val shots = List(3) { PhotoFrameOps.filled(640, 480, 0xFF808080.toInt()) }
        assertNull(composeSessionPhoto(PhotoBoothMode.STRIP, shots, PhotoBoothAppearance.DEFAULT, PhotoOverlays(), store))
        assertTrue(File(root, SessionPhotoStore.DIR_NAME).listFiles().isNullOrEmpty())
    }
}

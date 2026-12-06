package com.eventmanager.app.photobooth.admin

import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopPhotoSaverTest {
    private fun folder(): File = Files.createTempDirectory("photobooth-save").toFile().also { it.deleteOnExit() }

    private fun toSave(n: Int) = PhotoToSave("id$n", "photobooth-20261206-2341-$n.jpg", 0)

    @Test
    fun aFileThatIsThereIsNeverReplaced() {
        val dir = folder()
        val name = "photobooth-20261206-2341-1.jpg"
        File(dir, name).writeBytes(byteArrayOf(1))

        val second = writeNewFile(dir, name, byteArrayOf(2))
        val third = writeNewFile(dir, name, byteArrayOf(3))

        assertEquals("photobooth-20261206-2341-1 (2).jpg", second?.name)
        assertEquals("photobooth-20261206-2341-1 (3).jpg", third?.name)
        assertContentEquals(byteArrayOf(1), File(dir, name).readBytes())
        assertContentEquals(byteArrayOf(2), second!!.readBytes())
        assertContentEquals(byteArrayOf(3), third!!.readBytes())
    }

    @Test
    fun aFolderThatIsNotThereGivesNoFile() {
        assertNull(writeNewFile(File(folder(), "gone"), "a.jpg", byteArrayOf(1)))
    }

    @Test
    fun onePhotoGoesToTheFileChosenInTheSaveWindow() = runBlocking<Unit> {
        val dir = folder()
        val asked = mutableListOf<String>()
        val saver = DesktopPhotoSaver(
            pickFile = { title, name -> asked += "$title|$name"; File(dir, "mine.jpg") },
            pickFolder = { error("no folder for one photo") },
        )

        val target = saver.open(listOf(toSave(1)), "Save the photo")!!

        assertTrue(target.save(toSave(1), byteArrayOf(9, 9)))
        assertEquals(listOf("Save the photo|photobooth-20261206-2341-1.jpg"), asked)
        assertContentEquals(byteArrayOf(9, 9), File(dir, "mine.jpg").readBytes())
    }

    @Test
    fun severalPhotosFillTheChosenFolderBesideWhatItHolds() = runBlocking<Unit> {
        val dir = folder()
        File(dir, toSave(1).name).writeBytes(byteArrayOf(0))
        val saver = DesktopPhotoSaver(pickFile = { _, _ -> error("no file window for several") }, pickFolder = { dir })

        val target = saver.open(listOf(toSave(1), toSave(2)), "Folder")!!
        assertTrue(target.save(toSave(1), byteArrayOf(1)))
        assertTrue(target.save(toSave(2), byteArrayOf(2)))

        assertEquals(
            setOf("photobooth-20261206-2341-1.jpg", "photobooth-20261206-2341-1 (2).jpg", "photobooth-20261206-2341-2.jpg"),
            dir.list()!!.toSet(),
        )
        assertContentEquals(byteArrayOf(0), File(dir, toSave(1).name).readBytes())
    }

    @Test
    fun aWindowClosedWithoutAChoiceGivesNoTarget() = runBlocking<Unit> {
        val saver = DesktopPhotoSaver(pickFile = { _, _ -> null }, pickFolder = { null })
        assertNull(saver.open(listOf(toSave(1)), "Save"))
        assertNull(saver.open(listOf(toSave(1), toSave(2)), "Folder"))
    }
}

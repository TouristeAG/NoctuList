package com.eventmanager.app.ui.screens.photobooth

import com.eventmanager.app.photobooth.SessionPhotoStore
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertSame
import kotlin.test.assertTrue

class PhotoBoothSessionHolderTest {
    private val dir = File(System.getProperty("java.io.tmpdir"), "pb-holder-${System.nanoTime()}")

    @AfterTest fun cleanup() { dir.deleteRecursively() }

    @Test fun keepsOneSessionAndOneTimer() {
        val holder = PhotoBoothSessionHolder(dir)
        assertSame(holder.session, holder.session)
        assertSame(holder.inactivity, holder.inactivity)
    }

    @Test fun purgeLeftoversEmptiesTheSessionFolder() {
        File(dir, SessionPhotoStore.DIR_NAME).apply { mkdirs(); File(this, "old.jpg").writeText("x") }
        PhotoBoothSessionHolder(dir).purgeLeftovers()
        assertTrue(File(dir, SessionPhotoStore.DIR_NAME).listFiles().isNullOrEmpty())
    }
}

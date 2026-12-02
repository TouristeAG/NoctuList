package com.eventmanager.app.data.guestlist

import com.eventmanager.app.platform.PlatformContext
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class GuestListPartnerLogoStoreTest {
    /** Every test installs its own hooks: the ones found before are put back afterwards. */
    private inline fun withRestoredHooks(block: () -> Unit) {
        val previous = GuestListPartnerLogoStore.hooks()
        try {
            block()
        } finally {
            GuestListPartnerLogoStore.restoreHooks(previous)
        }
    }

    @Test
    fun partnerLogoStoreSavesReadsAndClears() {
        val dir = Files.createTempDirectory("partner-logo").toFile()
        withRestoredHooks {
            try {
                installGuestListPartnerLogoBridge(PlatformContext(dir))
                assertNull(GuestListPartnerLogoStore.read())

                val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 1, 2, 3)
                assertTrue(GuestListPartnerLogoStore.save(png))
                assertContentEquals(png, GuestListPartnerLogoStore.read())
                assertTrue(File(dir, "guestlist_partner_logo.png").exists())

                GuestListPartnerLogoStore.clear()
                assertNull(GuestListPartnerLogoStore.read())
                assertTrue(!File(dir, "guestlist_partner_logo.png").exists())
            } finally {
                dir.deleteRecursively()
            }
        }
    }

    @Test
    fun hooksAreRestoredAfterEachTest() {
        val before = GuestListPartnerLogoStore.hooks()
        partnerLogoSaveReportsAFailingWriter()
        partnerLogoSaveFailsWhenTheFolderCannotBeWritten()
        val after = GuestListPartnerLogoStore.hooks()
        assertSame(before.writer, after.writer)
        assertSame(before.reader, after.reader)
    }

    @Test
    fun partnerLogoSaveReportsAFailingWriter() {
        val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47)
        withRestoredHooks {
            GuestListPartnerLogoStore.installDiskWriter { throw java.io.IOException("disk full") }
            assertFalse(GuestListPartnerLogoStore.save(png))
            GuestListPartnerLogoStore.installDiskWriter { false }
            assertFalse(GuestListPartnerLogoStore.save(png))
        }
    }

    @Test
    fun partnerLogoSaveFailsWhenTheFolderCannotBeWritten() {
        val parent = Files.createTempDirectory("partner-logo-ro").toFile()
        // A plain file where the app folder should be: the logo cannot be written below it.
        val notADirectory = File(parent, "app").apply { writeText("x") }
        withRestoredHooks {
            try {
                installGuestListPartnerLogoBridge(PlatformContext(notADirectory))
                assertFalse(GuestListPartnerLogoStore.save(byteArrayOf(1, 2, 3)))
            } finally {
                parent.deleteRecursively()
            }
        }
    }
}

package com.eventmanager.app.data.guestlist

import com.eventmanager.app.platform.PlatformContext
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GuestListPartnerLogoStoreTest {
    @Test
    fun partnerLogoStoreSavesReadsAndClears() {
        val dir = Files.createTempDirectory("partner-logo").toFile()
        try {
            installGuestListPartnerLogoBridge(PlatformContext(dir))
            assertNull(GuestListPartnerLogoStore.read())

            val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 1, 2, 3)
            GuestListPartnerLogoStore.save(png)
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

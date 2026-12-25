package com.eventmanager.app.data.sync

import com.eventmanager.app.platform.PlatformContext
import com.eventmanager.app.platform.desktopPreferencesNode
import java.nio.file.Files
import java.util.prefs.Preferences
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AnnouncementSettingsTest {
    private val key = InstitutionSettingsKeys.ANNOUNCEMENT_QUICK_MESSAGES

    private fun settings() = SettingsManager(PlatformContext(Files.createTempDirectory("ann-settings").toFile()))

    /** Settings are java.util.prefs on desktop: never the installed app's node, and a clean slate each time. */
    @BeforeTest
    fun cleanSlate() {
        val node = desktopPreferencesNode()
        check(node != "com/eventmanager/app/noctulist") { "Tests must not write the installed app's settings" }
        val prefs = Preferences.userRoot().node(node)
        prefs.keys().filter { "announcement" in it }.forEach(prefs::remove)
        prefs.flush()
    }

    @Test
    fun quickMessagesStartAsDefaults() {
        assertNull(settings().getAnnouncementQuickMessages())
    }

    @Test
    fun quickMessagesSaveAndStampTheSyncedKey() {
        val s = settings()
        s.setAnnouncementQuickMessages(listOf("Merci"))
        assertEquals(listOf("Merci"), s.getAnnouncementQuickMessages())
        assertTrue(s.getInstitutionSettingLastModified(key) > 0L)
        assertEquals("Merci", s.getInstitutionSettingRows().first { it.key == key }.value)
    }

    @Test
    fun quickMessagesArriveFromAnotherDevice() {
        val s = settings()
        s.applyInstitutionSettingFromRemote(key, "On ferme\nMerci", 5L)
        assertEquals(listOf("On ferme", "Merci"), s.getAnnouncementQuickMessages())
    }

    @Test
    fun quickMessagesSyncOnBothBackends() {
        assertTrue(key in InstitutionSettingsKeys.ALL)
        assertTrue(InstitutionSettingsKeys.isSyncedToSheets(key))
    }

    @Test
    fun soundIsOnByDefault() {
        val s = settings()
        assertTrue(s.isAnnouncementsSoundEnabled())
        s.setAnnouncementsSoundEnabled(false)
        assertEquals(false, s.isAnnouncementsSoundEnabled())
    }

    @Test
    fun readAnnouncementsAreKept() {
        val s = settings()
        val now = System.currentTimeMillis()
        s.markAnnouncementRead("dev-1", now)
        s.markAnnouncementRead("dev-2", now - 72L * 3_600_000L)
        assertEquals(setOf("dev-1"), s.getAnnouncementReadIds().keys)
    }
}

package com.eventmanager.app.data.sync

import com.eventmanager.app.platform.AppStorage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SettingsManagerSpacesTest {
    private fun settings() = SettingsManager(SpacesMemoryStorage())

    private fun SettingsManager.rowValue(key: String): String? =
        getInstitutionSettingRows().firstOrNull { it.key == key }?.value

    @Test
    fun defaultsTicketingAndPosOnCloakroomOff() {
        val s = settings()
        assertTrue(s.isTicketingSpaceEnabled())
        assertTrue(s.isPosSpaceEnabled())
        assertFalse(s.isCloakroomSpaceEnabled())
    }

    @Test
    fun togglesRoundTripAsInstitutionRows() {
        val s = settings()
        s.setTicketingSpaceEnabled(false)
        s.setPosSpaceEnabled(false)
        s.setCloakroomSpaceEnabled(true)
        assertEquals("false", s.rowValue(InstitutionSettingsKeys.SPACE_TICKETING_ENABLED))
        assertEquals("false", s.rowValue(InstitutionSettingsKeys.SPACE_POS_ENABLED))
        assertEquals("true", s.rowValue(InstitutionSettingsKeys.SPACE_CLOAKROOM_ENABLED))
        assertTrue(s.getInstitutionSettingLastModified(InstitutionSettingsKeys.SPACE_POS_ENABLED) > 0L)
    }

    @Test
    fun togglesApplyFromAnotherDevice() {
        val s = settings()
        s.applyInstitutionSettingFromRemote(InstitutionSettingsKeys.SPACE_POS_ENABLED, "false", 10L)
        s.applyInstitutionSettingFromRemote(InstitutionSettingsKeys.SPACE_CLOAKROOM_ENABLED, "TRUE", 10L)
        s.applyInstitutionSettingFromRemote(InstitutionSettingsKeys.SPACE_TICKETING_ENABLED, "false", 10L)
        assertFalse(s.isPosSpaceEnabled())
        assertTrue(s.isCloakroomSpaceEnabled())
        assertFalse(s.isTicketingSpaceEnabled())
    }

    @Test
    fun untouchedDefaultsAreNotPushed() {
        val pending = settings().getInstitutionSettingRowsPendingRemotePush().map { it.key }
        assertFalse(InstitutionSettingsKeys.SPACE_TICKETING_ENABLED in pending)
        assertFalse(InstitutionSettingsKeys.SPACE_POS_ENABLED in pending)
        assertFalse(InstitutionSettingsKeys.SPACE_CLOAKROOM_ENABLED in pending)
    }

    @Test
    fun keysAreSyncedAndCloakroomStaysOffSheets() {
        assertEquals("space_ticketing_enabled", InstitutionSettingsKeys.SPACE_TICKETING_ENABLED)
        assertEquals("space_pos_enabled", InstitutionSettingsKeys.SPACE_POS_ENABLED)
        assertEquals("space_cloakroom_enabled", InstitutionSettingsKeys.SPACE_CLOAKROOM_ENABLED)
        listOf(
            InstitutionSettingsKeys.SPACE_TICKETING_ENABLED,
            InstitutionSettingsKeys.SPACE_POS_ENABLED,
            InstitutionSettingsKeys.SPACE_CLOAKROOM_ENABLED,
        ).forEach { assertTrue(it in InstitutionSettingsKeys.ALL) }
        assertTrue(InstitutionSettingsKeys.isSyncedToSheets(InstitutionSettingsKeys.SPACE_TICKETING_ENABLED))
        assertTrue(InstitutionSettingsKeys.isSyncedToSheets(InstitutionSettingsKeys.SPACE_POS_ENABLED))
        assertFalse(InstitutionSettingsKeys.isSyncedToSheets(InstitutionSettingsKeys.SPACE_CLOAKROOM_ENABLED))
    }

    @Test
    fun photoBoothSpaceIsOffByDefaultSyncsAndStaysOffSheets() {
        val s = settings()
        assertFalse(s.isPhotoBoothSpaceEnabled())
        assertFalse(InstitutionSettingsKeys.SPACE_PHOTOBOOTH_ENABLED in s.getInstitutionSettingRowsPendingRemotePush().map { it.key })
        s.setPhotoBoothSpaceEnabled(true)
        assertTrue(s.isPhotoBoothSpaceEnabled())
        assertEquals("true", s.rowValue(InstitutionSettingsKeys.SPACE_PHOTOBOOTH_ENABLED))
        s.applyInstitutionSettingFromRemote(InstitutionSettingsKeys.SPACE_PHOTOBOOTH_ENABLED, "false", Long.MAX_VALUE)
        assertFalse(s.isPhotoBoothSpaceEnabled())
        assertEquals("space_photobooth_enabled", InstitutionSettingsKeys.SPACE_PHOTOBOOTH_ENABLED)
        assertTrue(InstitutionSettingsKeys.SPACE_PHOTOBOOTH_ENABLED in InstitutionSettingsKeys.ALL)
        assertFalse(InstitutionSettingsKeys.isSyncedToSheets(InstitutionSettingsKeys.SPACE_PHOTOBOOTH_ENABLED))
    }

    @Test
    fun aValueFromAnotherDeviceRaisesTheRemoteRevision() {
        val s = settings()
        val before = SettingsManager.remoteInstitutionSettingsRevision.value
        s.applyInstitutionSettingFromRemote(InstitutionSettingsKeys.SPACE_POS_ENABLED, "false", 10L)
        assertTrue(SettingsManager.remoteInstitutionSettingsRevision.value > before)
    }

    @Test
    fun anUnpushedLocalChangeKeptOverAnOlderRemoteValueLeavesTheRevision() {
        val s = settings()
        s.setPosSpaceEnabled(false)
        val before = SettingsManager.remoteInstitutionSettingsRevision.value
        s.applyInstitutionSettingFromRemote(InstitutionSettingsKeys.SPACE_POS_ENABLED, "true", 1L)
        assertEquals(before, SettingsManager.remoteInstitutionSettingsRevision.value)
        assertFalse(s.isPosSpaceEnabled())
    }
}

internal class SpacesMemoryStorage : AppStorage {
    private val values = mutableMapOf<String, Any>()

    override fun getString(key: String, default: String): String = values[key] as? String ?: default
    override fun putString(key: String, value: String) { values[key] = value }
    override fun getBoolean(key: String, default: Boolean): Boolean = values[key] as? Boolean ?: default
    override fun putBoolean(key: String, value: Boolean) { values[key] = value }
    override fun getInt(key: String, default: Int): Int = values[key] as? Int ?: default
    override fun putInt(key: String, value: Int) { values[key] = value }
    override fun getLong(key: String, default: Long): Long = values[key] as? Long ?: default
    override fun putLong(key: String, value: Long) { values[key] = value }
    override fun getFloat(key: String, default: Float): Float = values[key] as? Float ?: default
    override fun putFloat(key: String, value: Float) { values[key] = value }
    override fun remove(key: String) { values.remove(key) }
    override fun contains(key: String): Boolean = values.containsKey(key)

    @Suppress("UNCHECKED_CAST")
    override fun getStringSet(key: String, default: Set<String>): Set<String> =
        values[key] as? Set<String> ?: default

    override fun putStringSet(key: String, value: Set<String>) { values[key] = value }
    override fun clear() { values.clear() }
}

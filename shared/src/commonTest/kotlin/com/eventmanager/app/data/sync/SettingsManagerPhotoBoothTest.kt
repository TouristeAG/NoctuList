package com.eventmanager.app.data.sync

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SettingsManagerPhotoBoothTest {
    private fun settings() = SettingsManager(SpacesMemoryStorage())

    @Test
    fun deviceSettingsHaveTheirDefaults() {
        val s = settings()
        assertFalse(s.isKeepScreenOnPhotoBoothEnabled())
        assertEquals("", s.getPhotoBoothCameraId())
        assertFalse(s.isPhotoBoothExitLockEnabled())
    }

    @Test
    fun deviceSettingsKeepAWrittenValue() {
        val s = settings()
        s.setKeepScreenOnPhotoBoothEnabled(true)
        s.setPhotoBoothCameraId("cam-2")
        s.setPhotoBoothExitLockEnabled(true)
        assertTrue(s.isKeepScreenOnPhotoBoothEnabled())
        assertEquals("cam-2", s.getPhotoBoothCameraId())
        assertTrue(s.isPhotoBoothExitLockEnabled())
    }

    @Test
    fun shareReadinessBelongsToOneOrganisation() {
        val s = settings()
        assertEquals(0, s.getPhotoBoothShareReadyVersion("org1"))
        s.setPhotoBoothShareReadyVersion("org1", 24)
        assertEquals(24, s.getPhotoBoothShareReadyVersion("org1"))
        assertEquals(0, s.getPhotoBoothShareReadyVersion("org2"))
        s.setPhotoBoothShareReadyVersion("org2", 25)
        assertEquals(0, s.getPhotoBoothShareReadyVersion("org1"))
        assertEquals(25, s.getPhotoBoothShareReadyVersion("org2"))
    }
}

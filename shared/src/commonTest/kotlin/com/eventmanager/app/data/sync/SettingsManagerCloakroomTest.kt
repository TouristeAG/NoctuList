package com.eventmanager.app.data.sync

import com.eventmanager.app.data.cloakroom.CloakroomVenueRef
import com.eventmanager.app.platform.AppStorage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SettingsManagerCloakroomTest {
    private fun device() = SettingsManager(CloakroomMemoryStorage())

    @Test
    fun defaults() {
        val s = device()
        assertNull(s.getCloakroomVenue())
        assertTrue(s.isCloakroomSoundEnabled())
        assertTrue(s.isCloakroomVibrationEnabled())
        assertFalse(s.isKeepScreenOnCloakroomEnabled())
    }

    @Test
    fun venueRoundTrip() {
        val s = device()
        s.setCloakroomVenue(CloakroomVenueRef("org1", "Room 58"))
        assertEquals(CloakroomVenueRef("org1", "Room 58"), s.getCloakroomVenue())
    }

    @Test
    fun clearingVenueReturnsNull() {
        val s = device()
        s.setCloakroomVenue(CloakroomVenueRef("org1", "Room 58"))
        s.setCloakroomVenue(null)
        assertNull(s.getCloakroomVenue())
    }

    @Test
    fun togglesPersist() {
        val s = device()
        s.setCloakroomSoundEnabled(false)
        s.setCloakroomVibrationEnabled(false)
        s.setKeepScreenOnCloakroomEnabled(true)
        assertFalse(s.isCloakroomSoundEnabled())
        assertFalse(s.isCloakroomVibrationEnabled())
        assertTrue(s.isKeepScreenOnCloakroomEnabled())
    }
}

private class CloakroomMemoryStorage : AppStorage {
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
    override fun clear() = values.clear()
}

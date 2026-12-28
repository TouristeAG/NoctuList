package com.eventmanager.app.data.sync

import com.eventmanager.app.platform.AppStorage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LookDefaultsV4Test {
    private fun device() = SettingsManager(LookMemoryStorage())

    @Test
    fun freshDeviceUsesTheNewDefaults() {
        val s = device()
        assertEquals("topographic", s.getBackgroundAnimationStyle())
        assertEquals("topographic", s.getBilleterieBackgroundAnimationStyle())
        assertEquals("none", s.getPosBackgroundAnimationStyle())
        assertEquals(0.5f, s.getBackgroundAnimationOpacity())
        assertEquals("none", s.getPosBackgroundAnimationStyle())
        assertEquals(0f, s.getPhotoBoothBackgroundBlur())
        assertEquals(0.65f, s.getCloakroomUiOpacity())
        assertEquals(0.65f, s.getUiOpacity())
    }

    @Test
    fun archesKeepsFullIntensityByDefault() {
        val s = device()
        s.setBackgroundAnimationStyle("arches")
        s.setPosBackgroundAnimationStyle("arches")
        assertEquals(1f, s.getBackgroundAnimationOpacity())
        assertEquals(1f, s.getPosBackgroundAnimationOpacity())
        assertEquals(0f, s.getBackgroundBlur())
        assertEquals(0.65f, s.getPosUiOpacity())
    }

    @Test
    fun version3DoesNotReset() {
        val s = device()
        s.setUiOpacity(0.9f)
        assertFalse(s.applyVersion4LookDefaultsIfNeeded("3.6.0"))
        assertEquals(0.9f, s.getUiOpacity())
    }

    @Test
    fun firstStartOf4ResetsEverySpaceOnceThenKeepsChanges() {
        val s = device()
        s.setBackgroundAnimationStyle("arches")
        s.setPosBackgroundAnimationStyle("topographic")
        s.setBilleterieBackgroundAnimationStyle("none")
        s.setCloakroomBackgroundAnimationOpacity(1f)
        s.setPhotoBoothBackgroundBlur(0.8f)
        s.setPosUiOpacity(1f)
        s.setBilleterieUiOpacity(0.95f)

        assertTrue(s.applyVersion4LookDefaultsIfNeeded("4.0.0"))
        assertEquals("topographic", s.getBackgroundAnimationStyle())
        assertEquals("none", s.getPosBackgroundAnimationStyle())
        assertEquals("topographic", s.getBilleterieBackgroundAnimationStyle())
        assertEquals("topographic", s.getCloakroomBackgroundAnimationStyle())
        assertEquals("topographic", s.getPhotoBoothBackgroundAnimationStyle())
        assertEquals(0.5f, s.getCloakroomBackgroundAnimationOpacity())
        assertEquals(0f, s.getPhotoBoothBackgroundBlur())
        assertEquals(0.65f, s.getPosUiOpacity())
        assertEquals(0.65f, s.getBilleterieUiOpacity())

        s.setPosUiOpacity(0.8f)
        assertFalse(s.applyVersion4LookDefaultsIfNeeded("4.0.1"))
        assertFalse(s.applyVersion4LookDefaultsIfNeeded("4.1.0"))
        assertEquals(0.8f, s.getPosUiOpacity())
    }
}

private class LookMemoryStorage : AppStorage {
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

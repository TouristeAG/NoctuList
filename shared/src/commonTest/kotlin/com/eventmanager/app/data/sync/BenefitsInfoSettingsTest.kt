package com.eventmanager.app.data.sync

import com.eventmanager.app.platform.AppStorage
import com.eventmanager.app.portal.info.InfoBlock
import com.eventmanager.app.portal.info.InfoDoc
import com.eventmanager.app.portal.info.InfoRun
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BenefitsInfoSettingsTest {
    private val values = mutableMapOf<String, Any>()
    private var disk: String? = null

    @BeforeTest
    fun installFakeDisk() {
        disk = null
        BenefitsInfoStore.installDiskWriter { disk = it }
        BenefitsInfoStore.installDiskReader { disk }
    }

    private fun settings() = SettingsManager(BenefitsMemoryStorage(values))

    private fun SettingsManager.rowValue(key: String): String? =
        getInstitutionSettingRows().firstOrNull { it.key == key }?.value

    private val sample = InfoDoc(blocks = listOf(InfoBlock(runs = listOf(InfoRun("Une entrée gratuite", b = true)))))

    @Test
    fun enabledDefaultsToFalse() {
        val s = settings()
        assertFalse(s.isVolunteerPortalBenefitsInfoEnabled())
        assertNull(s.volunteerPortalBenefitsInfo())
    }

    @Test
    fun syncValueRoundTrips() {
        val s = settings()
        s.setVolunteerPortalBenefitsInfoEnabled(true)
        s.saveVolunteerPortalBenefitsInfo(sample)
        assertEquals("true", s.rowValue(InstitutionSettingsKeys.VOLUNTEER_PORTAL_BENEFITS_INFO_ENABLED))
        val json = s.rowValue(InstitutionSettingsKeys.VOLUNTEER_PORTAL_BENEFITS_INFO_DOC)
        assertEquals(sample, json?.let(InfoDoc::parse))
        assertTrue(values.values.filterIsInstance<String>().all { it.length < 64 }, "prefs must not hold the JSON")

        values.clear()
        disk = null
        val other = settings()
        other.applyInstitutionSettingFromRemote(InstitutionSettingsKeys.VOLUNTEER_PORTAL_BENEFITS_INFO_ENABLED, "true", Long.MAX_VALUE)
        other.applyInstitutionSettingFromRemote(InstitutionSettingsKeys.VOLUNTEER_PORTAL_BENEFITS_INFO_DOC, json!!, Long.MAX_VALUE)
        assertTrue(other.isVolunteerPortalBenefitsInfoEnabled())
        assertEquals(sample, other.volunteerPortalBenefitsInfo())
    }

    @Test
    fun unreadableRemoteDocIsIgnored() {
        val s = settings()
        s.saveVolunteerPortalBenefitsInfo(sample)
        s.applyInstitutionSettingFromRemote(InstitutionSettingsKeys.VOLUNTEER_PORTAL_BENEFITS_INFO_DOC, "{not json", Long.MAX_VALUE)
        s.applyInstitutionSettingFromRemote(InstitutionSettingsKeys.VOLUNTEER_PORTAL_BENEFITS_INFO_DOC, "", Long.MAX_VALUE)
        assertEquals(sample, s.volunteerPortalBenefitsInfo())
    }
}

private class BenefitsMemoryStorage(private val values: MutableMap<String, Any>) : AppStorage {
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

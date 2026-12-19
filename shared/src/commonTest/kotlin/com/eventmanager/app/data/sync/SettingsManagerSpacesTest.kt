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
    fun onboardingSpaceIsOffByDefaultSyncsAndStaysOffSheets() {
        val s = settings()
        assertFalse(s.isOnboardingSpaceEnabled())
        assertFalse(InstitutionSettingsKeys.SPACE_ONBOARDING_ENABLED in s.getInstitutionSettingRowsPendingRemotePush().map { it.key })
        s.setOnboardingSpaceEnabled(true)
        assertTrue(s.isOnboardingSpaceEnabled())
        assertEquals("true", s.rowValue(InstitutionSettingsKeys.SPACE_ONBOARDING_ENABLED))
        s.applyInstitutionSettingFromRemote(InstitutionSettingsKeys.SPACE_ONBOARDING_ENABLED, "false", Long.MAX_VALUE)
        assertFalse(s.isOnboardingSpaceEnabled())
        assertEquals("space_onboarding_enabled", InstitutionSettingsKeys.SPACE_ONBOARDING_ENABLED)
        assertTrue(InstitutionSettingsKeys.SPACE_ONBOARDING_ENABLED in InstitutionSettingsKeys.ALL)
        assertFalse(InstitutionSettingsKeys.isSyncedToSheets(InstitutionSettingsKeys.SPACE_ONBOARDING_ENABLED))
    }

    @Test
    fun onboardingServerCheckIsOffByDefaultSyncsAndStaysOffSheets() {
        val s = settings()
        assertEquals("onboarding_server_check", InstitutionSettingsKeys.ONBOARDING_SERVER_CHECK)
        assertFalse(s.isOnboardingServerCheckEnabled())
        assertTrue(InstitutionSettingsKeys.ONBOARDING_SERVER_CHECK in InstitutionSettingsKeys.ALL)
        assertTrue(InstitutionSettingsKeys.ONBOARDING_SERVER_CHECK in InstitutionSettingsKeys.FIREBASE_ONLY_KEYS)
        assertFalse(InstitutionSettingsKeys.isSyncedToSheets(InstitutionSettingsKeys.ONBOARDING_SERVER_CHECK))
        assertFalse(InstitutionSettingsKeys.ONBOARDING_SERVER_CHECK in s.getInstitutionSettingRowsPendingRemotePush().map { it.key })
        s.setOnboardingServerCheckEnabled(true)
        assertTrue(s.isOnboardingServerCheckEnabled())
        assertEquals("true", s.rowValue(InstitutionSettingsKeys.ONBOARDING_SERVER_CHECK))
        s.applyInstitutionSettingFromRemote(InstitutionSettingsKeys.ONBOARDING_SERVER_CHECK, "false", Long.MAX_VALUE)
        assertFalse(s.isOnboardingServerCheckEnabled())
        assertEquals("false", s.rowValue(InstitutionSettingsKeys.ONBOARDING_SERVER_CHECK))
    }

    private fun assertFirebaseOnlySynced(s: SettingsManager, key: String) {
        assertTrue(key in InstitutionSettingsKeys.ALL)
        assertTrue(key in InstitutionSettingsKeys.FIREBASE_ONLY_KEYS)
        assertFalse(InstitutionSettingsKeys.isSyncedToSheets(key))
        assertFalse(key in s.getInstitutionSettingRowsPendingRemotePush().map { it.key })
    }

    @Test
    fun thePrefillSwitchIsOnByDefaultAndSynced() {
        val s = settings()
        assertEquals("onboarding_prefill_enabled", InstitutionSettingsKeys.ONBOARDING_PREFILL_ENABLED)
        assertTrue(s.isOnboardingPrefillEnabled())
        assertFirebaseOnlySynced(s, InstitutionSettingsKeys.ONBOARDING_PREFILL_ENABLED)
        s.setOnboardingPrefillEnabled(false)
        assertFalse(s.isOnboardingPrefillEnabled())
        assertEquals("false", s.rowValue(InstitutionSettingsKeys.ONBOARDING_PREFILL_ENABLED))
        s.applyInstitutionSettingFromRemote(InstitutionSettingsKeys.ONBOARDING_PREFILL_ENABLED, "true", Long.MAX_VALUE)
        assertTrue(s.isOnboardingPrefillEnabled())
        assertEquals("true", s.rowValue(InstitutionSettingsKeys.ONBOARDING_PREFILL_ENABLED))
    }

    @Test
    fun thePrefillFieldsAreSyncedAsText() {
        val s = settings()
        assertEquals("onboarding_prefill_fields", InstitutionSettingsKeys.ONBOARDING_PREFILL_FIELDS)
        assertEquals("FIRST_NAME,LAST_NAME,EMAIL,PHONE", s.getOnboardingPrefillFields())
        assertFirebaseOnlySynced(s, InstitutionSettingsKeys.ONBOARDING_PREFILL_FIELDS)
        s.setOnboardingPrefillFields("EMAIL,GENDER")
        assertEquals("EMAIL,GENDER", s.getOnboardingPrefillFields())
        assertEquals("EMAIL,GENDER", s.rowValue(InstitutionSettingsKeys.ONBOARDING_PREFILL_FIELDS))
        s.applyInstitutionSettingFromRemote(InstitutionSettingsKeys.ONBOARDING_PREFILL_FIELDS, "NONE", Long.MAX_VALUE)
        assertEquals("NONE", s.getOnboardingPrefillFields())
        assertEquals("NONE", s.rowValue(InstitutionSettingsKeys.ONBOARDING_PREFILL_FIELDS))
        s.setOnboardingPrefillFields("X".repeat(500))
        assertEquals(120, s.getOnboardingPrefillFields().length)
        val fresh = settings()
        fresh.applyInstitutionSettingFromRemote(InstitutionSettingsKeys.ONBOARDING_PREFILL_FIELDS, "Y".repeat(500), Long.MAX_VALUE)
        assertEquals(120, fresh.getOnboardingPrefillFields().length)
    }

    @Test
    fun theDuplicatesSwitchIsOnByDefaultAndSynced() {
        val s = settings()
        assertEquals("onboarding_duplicates_enabled", InstitutionSettingsKeys.ONBOARDING_DUPLICATES_ENABLED)
        assertTrue(s.isOnboardingDuplicatesEnabled())
        assertFirebaseOnlySynced(s, InstitutionSettingsKeys.ONBOARDING_DUPLICATES_ENABLED)
        s.setOnboardingDuplicatesEnabled(false)
        assertFalse(s.isOnboardingDuplicatesEnabled())
        assertEquals("false", s.rowValue(InstitutionSettingsKeys.ONBOARDING_DUPLICATES_ENABLED))
        s.applyInstitutionSettingFromRemote(InstitutionSettingsKeys.ONBOARDING_DUPLICATES_ENABLED, "true", Long.MAX_VALUE)
        assertTrue(s.isOnboardingDuplicatesEnabled())
        assertEquals("true", s.rowValue(InstitutionSettingsKeys.ONBOARDING_DUPLICATES_ENABLED))
    }

    @Test
    fun theReviewSwitchIsOnByDefaultAndSynced() {
        val s = settings()
        assertEquals("volunteer_signup_review_enabled", InstitutionSettingsKeys.VOLUNTEER_SIGNUP_REVIEW_ENABLED)
        assertTrue(s.isVolunteerSignupReviewEnabled())
        assertFirebaseOnlySynced(s, InstitutionSettingsKeys.VOLUNTEER_SIGNUP_REVIEW_ENABLED)
        s.setVolunteerSignupReviewEnabled(false)
        assertFalse(s.isVolunteerSignupReviewEnabled())
        assertEquals("false", s.rowValue(InstitutionSettingsKeys.VOLUNTEER_SIGNUP_REVIEW_ENABLED))
        s.applyInstitutionSettingFromRemote(InstitutionSettingsKeys.VOLUNTEER_SIGNUP_REVIEW_ENABLED, "true", Long.MAX_VALUE)
        assertTrue(s.isVolunteerSignupReviewEnabled())
        assertEquals("true", s.rowValue(InstitutionSettingsKeys.VOLUNTEER_SIGNUP_REVIEW_ENABLED))
    }

    @Test
    fun theReviewReadinessIsRememberedPerOrganisation() {
        val s = settings()
        assertEquals(0, s.getSignupReviewReadyVersion("org-a"))
        s.setSignupReviewReadyVersion("org-a", 27)
        assertEquals(27, s.getSignupReviewReadyVersion("org-a"))
        assertEquals(0, s.getSignupReviewReadyVersion("org-b"))
        assertEquals(0, s.getSignupReviewReadyVersion(""))
        s.setSignupReviewReadyVersion("org-b", 28)
        assertEquals(0, s.getSignupReviewReadyVersion("org-a"))
        assertEquals(28, s.getSignupReviewReadyVersion("org-b"))
        // Device-local: never an institution row, and apart from the Intégration rules probe.
        assertTrue(s.getInstitutionSettingRows().none { it.value.contains("org-b") })
        assertEquals(0, s.getOnboardingRulesReadyVersion("org-b"))
    }

    @Test
    fun onboardingArchiveMonthsDefaultsClampsAndIgnoresBadValues() {
        val s = settings()
        assertEquals("onboarding_archive_months", InstitutionSettingsKeys.ONBOARDING_ARCHIVE_MONTHS)
        assertTrue(InstitutionSettingsKeys.ONBOARDING_ARCHIVE_MONTHS in InstitutionSettingsKeys.ALL)
        assertFalse(InstitutionSettingsKeys.isSyncedToSheets(InstitutionSettingsKeys.ONBOARDING_ARCHIVE_MONTHS))
        assertEquals(12, s.getOnboardingArchiveMonths())
        s.applyInstitutionSettingFromRemote(InstitutionSettingsKeys.ONBOARDING_ARCHIVE_MONTHS, "0", Long.MAX_VALUE)
        assertEquals(0, s.getOnboardingArchiveMonths())
        s.setOnboardingArchiveMonths(6)
        assertEquals("6", s.rowValue(InstitutionSettingsKeys.ONBOARDING_ARCHIVE_MONTHS))
        s.setOnboardingArchiveMonths(500)
        assertEquals(120, s.getOnboardingArchiveMonths())
        s.setOnboardingArchiveMonths(-4)
        assertEquals(0, s.getOnboardingArchiveMonths())
        val fresh = settings()
        fresh.applyInstitutionSettingFromRemote(InstitutionSettingsKeys.ONBOARDING_ARCHIVE_MONTHS, "abc", Long.MAX_VALUE)
        assertEquals(12, fresh.getOnboardingArchiveMonths())
        fresh.applyInstitutionSettingFromRemote(InstitutionSettingsKeys.ONBOARDING_ARCHIVE_MONTHS, "-3", Long.MAX_VALUE)
        assertEquals(12, fresh.getOnboardingArchiveMonths())
        fresh.applyInstitutionSettingFromRemote(InstitutionSettingsKeys.ONBOARDING_ARCHIVE_MONTHS, "999", Long.MAX_VALUE)
        assertEquals(120, fresh.getOnboardingArchiveMonths())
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

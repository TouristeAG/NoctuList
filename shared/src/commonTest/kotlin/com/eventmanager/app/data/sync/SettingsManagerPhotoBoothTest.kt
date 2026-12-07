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

    @Test
    fun aStoredBucketBelongsToTheProjectItWasStoredFor() {
        val s = settings()
        s.setFirebaseProjectId("old-project")
        s.setFirebaseStorageBucket("photos.example.org")
        assertEquals("photos.example.org", s.getFirebaseStorageBucket())
        // The device moves to another project without a reset: the old bucket says nothing about the new one.
        s.setFirebaseProjectId("new-project")
        assertEquals("", s.getFirebaseStorageBucket())
        s.setFirebaseProjectId("old-project")
        assertEquals("photos.example.org", s.getFirebaseStorageBucket())
    }

    @Test
    fun aPastedConfigStoresTheBucketForItsOwnProject() {
        val s = settings()
        s.setFirebaseProjectId("old-project")
        // The paste stores the bucket before the project id.
        s.setFirebaseStorageBucket("new-project.firebasestorage.app", "new-project")
        s.setFirebaseProjectId("new-project")
        assertEquals("new-project.firebasestorage.app", s.getFirebaseStorageBucket())
    }

    @Test
    fun aBucketStoredByAnOlderVersionIsJudgedByItsName() {
        // Older versions stored the bucket alone.
        fun stored(bucket: String, project: String) =
            SettingsManager(SpacesMemoryStorage().also { it.putString("firebase_storage_bucket", bucket) })
                .also { it.setFirebaseProjectId(project) }
                .getFirebaseStorageBucket()
        assertEquals("proj.appspot.com", stored("proj.appspot.com", "proj"))
        assertEquals("gs://proj.firebasestorage.app/", stored("gs://proj.firebasestorage.app/", "proj"))
        assertEquals("", stored("old.appspot.com", "proj"))
        assertEquals("", stored("old.firebasestorage.app", "proj"))
        // A name of its own cannot be judged: it is kept, as before.
        assertEquals("photos.example.org", stored("photos.example.org", "proj"))
    }

    @Test
    fun aProvenBucketIsRememberedOnlyWhenNoneIsStored() {
        val s = settings()
        s.rememberFirebaseStorageBucket("proj.appspot.com")
        assertEquals("", s.getFirebaseStorageBucket(), "no project, nothing to tie the bucket to")
        s.setFirebaseProjectId("proj")
        s.rememberFirebaseStorageBucket("proj.appspot.com")
        assertEquals("proj.appspot.com", s.getFirebaseStorageBucket())
        s.rememberFirebaseStorageBucket("proj.firebasestorage.app")
        assertEquals("proj.appspot.com", s.getFirebaseStorageBucket())
        // A stale bucket of another project does not stand in the way.
        s.setFirebaseProjectId("next")
        s.rememberFirebaseStorageBucket("next.firebasestorage.app")
        assertEquals("next.firebasestorage.app", s.getFirebaseStorageBucket())
    }
}

package com.eventmanager.app.photobooth.admin

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

class PhotoBoothAdminStorageTest {
    private val photo = "A".repeat(21)

    @Test fun closingTriesTheThumbnailEvenWhenTheFullFileFailed() = runBlocking<Unit> {
        val calls = mutableListOf<String>()
        val storage = FirebasePhotoBoothAdminStorage(
            platformContext = null, settingsManager = null, orgId = "org1",
            bucketList = { listOf("b1") }, storedBucket = { "b1" },
            setMetadata = { _, path, value ->
                calls += "${if (path.endsWith("_t.jpg")) "thumb" else "full"}:$value"
                if (path.endsWith("_t.jpg")) StorageObjectState.EXISTS else StorageObjectState.FAILED
            },
        )
        assertFalse(storage.setOpenUntil(photo, "0"))
        assertEquals(listOf("full:0", "thumb:0"), calls)
    }

    @Test fun bothFilesClosedGivesTrue() = runBlocking<Unit> {
        val storage = FirebasePhotoBoothAdminStorage(
            platformContext = null, settingsManager = null, orgId = "org1",
            bucketList = { listOf("b1") }, storedBucket = { "b1" },
            setMetadata = { _, _, _ -> StorageObjectState.EXISTS },
        )
        assertTrue(storage.setOpenUntil(photo, "0"))
    }

    private val full = "orgs/org1/photoBooth/$photo.jpg"
    private val thumb = "orgs/org1/photoBooth/${photo}_t.jpg"

    /** Two candidates, no stored bucket: the photos are in "real"; "other" refuses everything. */
    private inner class Buckets(stored: String = "") {
        val calls = mutableListOf<String>()
        val files = mutableMapOf("real" to mutableSetOf(thumb), "other" to mutableSetOf<String>())
        val storage = FirebasePhotoBoothAdminStorage(
            platformContext = null, settingsManager = null, orgId = "org1",
            bucketList = { listOf("other", "real") },
            storedBucket = { stored },
            setMetadata = { bucket, path, value ->
                calls += "set:$bucket:${path.substringAfterLast('/')}:$value"
                when {
                    bucket == "other" -> StorageObjectState.DENIED
                    path in files.getValue(bucket) -> StorageObjectState.EXISTS
                    else -> StorageObjectState.MISSING
                }
            },
            objectState = { bucket, path ->
                calls += "state:$bucket:${path.substringAfterLast('/')}"
                when {
                    bucket == "other" -> StorageObjectState.DENIED
                    path in files.getValue(bucket) -> StorageObjectState.EXISTS
                    else -> StorageObjectState.MISSING
                }
            },
            deleteObject = { bucket, path ->
                calls += "delete:$bucket:${path.substringAfterLast('/')}"
                files.getValue(bucket).remove(path)
                true
            },
            getBytes = { bucket, path ->
                calls += "get:$bucket:${path.substringAfterLast('/')}"
                if (bucket != "other" && path in files.getValue(bucket)) byteArrayOf(1) else null
            },
        )
    }

    @Test fun aHalfUploadedPhotoIsDeletedInTheBucketThatHoldsIt() = runBlocking<Unit> {
        // Thumbnail only: the full file failed to upload. The other candidate refuses; it must not block.
        val b = Buckets()
        assertTrue(b.storage.delete(photo))
        assertTrue(b.files.getValue("real").isEmpty())
        assertTrue(b.calls.none { it.startsWith("delete:other") || it.startsWith("set:other") })
    }

    @Test fun theStoredBucketIsTheOnlyOneUsed() = runBlocking<Unit> {
        val b = Buckets(stored = "gs://real/")
        assertEquals("real", b.storage.bucketFor(emptyList()))
        assertTrue(b.storage.setOpenUntil(photo, "0"))
        assertEquals(StorageObjectState.MISSING, b.storage.state("orgs/org1/photoBooth/probe.jpg"))
        assertTrue(b.calls.none { ":other:" in it })
    }

    @Test fun theBucketIsSettledOnceAndKept() = runBlocking<Unit> {
        val b = Buckets()
        assertEquals("real", b.storage.bucketFor(listOf(photo)))
        b.calls.clear()
        assertEquals(StorageObjectState.MISSING, b.storage.state("orgs/org1/photoBooth/probe.jpg"))
        assertTrue(b.storage.setOpenUntil(photo, "0"))
        assertTrue(b.calls.none { ":other:" in it }, b.calls.toString())
    }

    @Test fun aThumbnailReadSettlesTheBucket() = runBlocking<Unit> {
        val b = Buckets()
        assertTrue(b.storage.thumbBytes(photo) != null)
        b.calls.clear()
        assertEquals("real", b.storage.bucketFor(emptyList()))
        assertTrue(b.calls.isEmpty())
    }

    @Test fun withNoBucketSettledEveryActionFails() = runBlocking<Unit> {
        val b = Buckets()
        b.files.getValue("real").clear()
        assertEquals(null, b.storage.bucketFor(listOf(photo)))
        assertFalse(b.storage.delete(photo))
        assertFalse(b.storage.setOpenUntil(photo, "0"))
        assertEquals(StorageObjectState.FAILED, b.storage.state("orgs/org1/photoBooth/probe.jpg"))
        assertTrue(b.calls.none { it.startsWith("delete:") || it.startsWith("set:") })
    }
}

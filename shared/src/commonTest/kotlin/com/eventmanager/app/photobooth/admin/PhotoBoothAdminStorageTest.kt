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
        assertEquals(OpenUntilResult.FAILED, storage.setOpenUntil(photo, "0"))
        assertEquals(listOf("full:0", "thumb:0"), calls)
    }

    @Test fun bothFilesClosedGivesTrue() = runBlocking<Unit> {
        val storage = FirebasePhotoBoothAdminStorage(
            platformContext = null, settingsManager = null, orgId = "org1",
            bucketList = { listOf("b1") }, storedBucket = { "b1" },
            setMetadata = { _, _, _ -> StorageObjectState.EXISTS },
        )
        assertEquals(OpenUntilResult.DONE, storage.setOpenUntil(photo, "0"))
    }

    private fun answering(full: StorageObjectState, thumb: StorageObjectState) = FirebasePhotoBoothAdminStorage(
        platformContext = null, settingsManager = null, orgId = "org1",
        bucketList = { listOf("b1") }, storedBucket = { "b1" },
        setMetadata = { _, path, _ -> if (path.endsWith("_t.jpg")) thumb else full },
    )

    @Test fun aRefusalIsToldApartFromAFailureWithoutAnAnswer() = runBlocking<Unit> {
        val exists = StorageObjectState.EXISTS
        val denied = StorageObjectState.DENIED
        val failed = StorageObjectState.FAILED
        val missing = StorageObjectState.MISSING
        // The rules refused the end on a file: Storage has answered.
        assertEquals(OpenUntilResult.REFUSED, answering(denied, denied).setOpenUntil(photo, "5"))
        assertEquals(OpenUntilResult.REFUSED, answering(failed, denied).setOpenUntil(photo, "5"))
        // No file left to extend.
        assertEquals(OpenUntilResult.REFUSED, answering(missing, missing).setOpenUntil(photo, "5"))
        // The network, the session: nothing is known.
        assertEquals(OpenUntilResult.FAILED, answering(failed, failed).setOpenUntil(photo, "5"))
        assertEquals(OpenUntilResult.FAILED, answering(exists, failed).setOpenUntil(photo, "5"))
        assertEquals(OpenUntilResult.FAILED, answering(exists, missing).setOpenUntil(photo, "5"))
        // Closing files that are not there is done.
        assertEquals(OpenUntilResult.DONE, answering(missing, missing).setOpenUntil(photo, "0"))
    }

    private val full = "orgs/org1/photoBooth/$photo.jpg"
    private val thumb = "orgs/org1/photoBooth/${photo}_t.jpg"

    /** Two candidates, no stored bucket: the photos are in "real"; "other" refuses everything. */
    private inner class Buckets(stored: String = "") {
        val calls = mutableListOf<String>()
        val remembered = mutableListOf<String>()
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
            remember = { remembered += it },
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
        assertEquals(OpenUntilResult.DONE, b.storage.setOpenUntil(photo, "0"))
        assertEquals(StorageObjectState.MISSING, b.storage.state("orgs/org1/photoBooth/probe.jpg"))
        assertTrue(b.calls.none { ":other:" in it })
    }

    @Test fun theBucketIsSettledOnceAndKept() = runBlocking<Unit> {
        val b = Buckets()
        assertEquals("real", b.storage.bucketFor(listOf(photo)))
        b.calls.clear()
        assertEquals(StorageObjectState.MISSING, b.storage.state("orgs/org1/photoBooth/probe.jpg"))
        assertEquals(OpenUntilResult.DONE, b.storage.setOpenUntil(photo, "0"))
        assertTrue(b.calls.none { ":other:" in it }, b.calls.toString())
    }

    @Test fun aThumbnailReadSettlesTheBucket() = runBlocking<Unit> {
        val b = Buckets()
        assertTrue(b.storage.thumbBytes(photo) != null)
        b.calls.clear()
        assertEquals("real", b.storage.bucketFor(emptyList()))
        assertTrue(b.calls.isEmpty())
    }

    @Test fun aBucketProvenByAFileIsRememberedOnce() = runBlocking<Unit> {
        val found = Buckets()
        assertEquals("real", found.storage.bucketFor(listOf(photo)))
        found.storage.thumbBytes(photo)
        assertEquals(listOf("real"), found.remembered)
        val read = Buckets()
        read.storage.thumbBytes(photo)
        assertEquals(listOf("real"), read.remembered)
    }

    @Test fun nothingIsRememberedWithoutAProof() = runBlocking<Unit> {
        val none = Buckets()
        none.files.getValue("real").clear()
        none.storage.bucketFor(listOf(photo))
        none.storage.thumbBytes(photo)
        assertTrue(none.remembered.isEmpty())
        // A stored bucket is used as it is: there is nothing new to keep.
        val stored = Buckets(stored = "real")
        stored.storage.setOpenUntil(photo, "0")
        assertTrue(stored.remembered.isEmpty())
    }

    @Test fun withNoBucketSettledEveryActionFails() = runBlocking<Unit> {
        val b = Buckets()
        b.files.getValue("real").clear()
        assertEquals(null, b.storage.bucketFor(listOf(photo)))
        assertFalse(b.storage.delete(photo))
        assertEquals(OpenUntilResult.FAILED, b.storage.setOpenUntil(photo, "0"))
        assertEquals(StorageObjectState.FAILED, b.storage.state("orgs/org1/photoBooth/probe.jpg"))
        assertTrue(b.calls.none { it.startsWith("delete:") || it.startsWith("set:") })
    }
}

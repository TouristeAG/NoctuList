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
            bucketList = { listOf("b1") },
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
            bucketList = { listOf("b1") },
            setMetadata = { _, _, _ -> StorageObjectState.EXISTS },
        )
        assertTrue(storage.setOpenUntil(photo, "0"))
    }
}

package com.eventmanager.app.photobooth.admin

import com.eventmanager.app.data.remote.NoOpFirestoreGateway
import com.eventmanager.app.photobooth.share.PhotoBoothLinkPhoto
import com.eventmanager.app.photobooth.share.ShareFailure
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

class PhotoBoothAdminTest {
    private val events = mutableListOf<String>()
    private val writes = mutableListOf<Triple<String, String, Map<String, Any?>>>()
    private val now = 1_000_000L
    private val hour = 3_600_000L

    private fun id(c: Char) = c.toString().repeat(21)
    private fun linkId(c: Char) = c.toString().repeat(24)

    private inner class FakeGateway : NoOpFirestoreGateway() {
        var failWrite: (String, String) -> Throwable? = { _, _ -> null }
        var failDelete = false
        override fun isAvailable() = true
        override suspend fun setPlainDocument(orgId: String, collection: String, docId: String, data: Map<String, Any?>, merge: Boolean) {
            failWrite(collection, docId)?.let { throw it }
            assertEquals("org1", orgId)
            assertTrue(merge || collection == "photoBoothLinks")
            writes += Triple(collection, docId, data)
            events += "doc:$collection:${docId.first()}"
        }
        override suspend fun deleteDocument(orgId: String, collection: String, docId: String) {
            if (failDelete) throw RuntimeException("offline")
            events += "del:$collection:${docId.first()}"
        }
    }

    private inner class FakeStorage : PhotoBoothAdminStorage {
        var failDelete = emptySet<String>()
        var failSet = emptySet<String>()
        /** End values Storage refuses for every photo (a past end, by the server's clock). */
        var refusedValues = emptySet<String>()
        /** End values that get no answer (the network drops on that call). */
        var unansweredValues = emptySet<String>()
        val attempts = mutableListOf<String>()
        var bucket: String? = "bkt"
        var beforeSet: suspend () -> Unit = {}
        override suspend fun thumbBytes(photoId: String): ByteArray? = null
        override suspend fun photoBytes(photoId: String): ByteArray? = null
        override suspend fun delete(photoId: String): Boolean {
            if (photoId in failDelete) return false
            events += "files-del:${photoId.first()}"
            return true
        }
        override suspend fun setOpenUntil(photoId: String, value: String): OpenUntilResult {
            beforeSet()
            // A real call goes over the network and stops there when its coroutine is cancelled.
            currentCoroutineContext().ensureActive()
            attempts += "${photoId.first()}:$value"
            if (photoId in failSet || value in unansweredValues) return OpenUntilResult.FAILED
            if (value in refusedValues) return OpenUntilResult.REFUSED
            events += "files-set:${photoId.first()}:$value"
            return OpenUntilResult.DONE
        }
        override suspend fun state(path: String) = StorageObjectState.EXISTS
        override suspend fun bucketFor(photoIds: Collection<String>): String? = bucket
    }

    private val gateway = FakeGateway()
    private val storage = FakeStorage()
    private val admin = PhotoBoothAdmin(
        gateway = gateway, storage = storage, orgId = "org1", now = { now },
        newLinkId = { linkId('n') }, linkUrl = { "https://x/b/org1/$it" }, orgName = { "Club" },
    )

    private fun photo(c: Char, openUntil: Long = now + hour, taken: Long = 100L) =
        PhotoBoothPhotoRecord(id(c), taken, "SINGLE", "classic", 800, 1200, 1000, openUntil, 50)

    private fun link(c: Char, vararg photos: Char, status: String = "OPEN", expires: Long = now + 5 * hour) =
        PhotoBoothLinkRecord(linkId(c), status, 0, expires, "bkt", photos.map { PhotoBoothLinkPhoto(id(it), 800, 1200) }, null)

    @Test fun deletingRemovesFilesBeforeTheRecord() = runBlocking<Unit> {
        val batch = admin.deletePhotos(listOf(id('A'), id('B')))
        assertEquals(AdminBatch(2, 0), batch)
        assertEquals(
            listOf("files-del:A", "del:photoBoothPhotos:A", "files-del:B", "del:photoBoothPhotos:B"),
            events,
        )
    }

    @Test fun aFailedFileKeepsTheRecord() = runBlocking<Unit> {
        storage.failDelete = setOf(id('A'))
        val batch = admin.deletePhotos(listOf(id('A'), id('B')))
        assertEquals(AdminBatch(1, 1), batch)
        assertEquals(listOf("files-del:B", "del:photoBoothPhotos:B"), events)
        gateway.failDelete = true
        assertEquals(AdminBatch(0, 1), admin.deletePhotos(listOf(id('B'))))
    }

    @Test fun closingWritesTheLinkFirst() = runBlocking<Unit> {
        val l = link('L', 'A')
        assertEquals(CloseOutcome(true, 0), admin.closeLink(l, listOf(l)))
        assertEquals("doc:photoBoothLinks:L", events.first())
        val (collection, docId, data) = writes.first()
        assertEquals("photoBoothLinks", collection)
        assertEquals(linkId('L'), docId)
        assertEquals("CLOSED", data["status"])
        assertEquals(now.toDouble(), data["closedAtMillis"])
    }

    @Test fun aFailedLinkWriteReturnsFalseAndTouchesNothingElse() = runBlocking<Unit> {
        gateway.failWrite = { c, _ -> if (c == "photoBoothLinks") RuntimeException("offline") else null }
        val l = link('L', 'A')
        assertEquals(CloseOutcome(false, 0), admin.closeLink(l, listOf(l)))
        assertTrue(events.isEmpty())
    }

    @Test fun closingZeroesAPhotoNoOtherLinkCovers() = runBlocking<Unit> {
        val l = link('L', 'A')
        admin.closeLink(l, listOf(l, link('M', 'B')))
        assertEquals(listOf("doc:photoBoothLinks:L", "files-set:A:0", "doc:photoBoothPhotos:A"), events)
        val record = writes.last().third
        assertEquals(0.0, record["openUntil"])
        assertEquals(now.toDouble(), record["closedAtMillis"])
    }

    @Test fun closingKeepsAPhotoAnotherOpenLinkCoversUntilThatLinksEnd() = runBlocking<Unit> {
        val l = link('L', 'A')
        val m = link('M', 'A', expires = now + 3 * hour)
        val n = link('N', 'A', expires = now + 2 * hour)
        admin.closeLink(l, listOf(l, m, n))
        val end = now + 3 * hour
        assertEquals(listOf("doc:photoBoothLinks:L", "files-set:A:$end", "doc:photoBoothPhotos:A"), events)
        assertEquals(end.toDouble(), writes.last().third["openUntil"])
        assertFalse(writes.last().third.containsKey("closedAtMillis"))
    }

    @Test fun anExpiredOtherLinkDoesNotCover() = runBlocking<Unit> {
        val l = link('L', 'A')
        val expired = link('M', 'A', expires = now - 1)
        val closed = link('N', 'A', status = "CLOSED")
        admin.closeLink(l, listOf(l, expired, closed))
        assertTrue("files-set:A:0" in events)
    }

    @Test fun creatingExtendsOnlyThePhotosThatEndEarlier() = runBlocking<Unit> {
        val end = now + 24 * hour
        val outcome = admin.createLink(listOf(photo('A', openUntil = now + hour), photo('B', openUntil = end + hour)), 24)
        val ready = assertIs<AdminLinkOutcome.Ready>(outcome)
        assertEquals(end, ready.expiresAtMillis)
        assertEquals(2, ready.photoCount)
        assertEquals(linkId('n'), ready.linkId)
        assertEquals("https://x/b/org1/${linkId('n')}", ready.url)
        assertEquals(listOf("files-set:A:$end", "doc:photoBoothPhotos:A", "doc:photoBoothLinks:n"), events)
        assertEquals(end.toDouble(), writes[0].third["openUntil"])
    }

    @Test fun creatingWritesTheLinkLast() = runBlocking<Unit> {
        admin.createLink(listOf(photo('A', openUntil = 0), photo('B', openUntil = 0)), 1)
        assertEquals("doc:photoBoothLinks:n", events.last())
        val data = writes.last().third
        assertEquals("OPEN", data["status"])
        assertEquals("bkt", data["bucket"])
        assertEquals("Club", data["orgName"])
        assertEquals((now + hour).toDouble(), data["expiresAtMillis"])
    }

    @Test fun creatingRefusesZeroAndTwentyOnePhotos() = runBlocking<Unit> {
        val none = admin.createLink(emptyList(), 24)
        assertEquals(ShareFailure.NOTHING_SELECTED, assertIs<AdminLinkOutcome.Failed>(none).reason)
        val many = admin.createLink((0 until 21).map { photo('a' + it) }, 24)
        assertEquals(ShareFailure.TOO_MANY, assertIs<AdminLinkOutcome.Failed>(many).reason)
        val badHours = admin.createLink(listOf(photo('A')), 5)
        assertIs<AdminLinkOutcome.Failed>(badHours)
        assertTrue(events.isEmpty())
        assertIs<AdminLinkOutcome.Ready>(admin.createLink((0 until 20).map { photo('a' + it) }, 24))
    }

    @Test fun aFailedExtensionGivesNoLink() = runBlocking<Unit> {
        storage.failSet = setOf(id('A'))
        val outcome = admin.createLink(listOf(photo('A', openUntil = 0)), 24)
        assertEquals(ShareFailure.OFFLINE, assertIs<AdminLinkOutcome.Failed>(outcome).reason)
        assertTrue(writes.isEmpty())
        storage.failSet = emptySet()
        gateway.failWrite = { _, _ -> RuntimeException("PERMISSION_DENIED: missing permissions") }
        val denied = admin.createLink(listOf(photo('A', openUntil = 0)), 24)
        assertEquals(ShareFailure.DENIED, assertIs<AdminLinkOutcome.Failed>(denied).reason)
    }

    @Test fun aPhotoThatCouldNotBeClosedIsCounted() = runBlocking<Unit> {
        storage.failSet = setOf(id('A'))
        val l = link('L', 'A', 'B')
        assertEquals(CloseOutcome(true, 1), admin.closeLink(l, listOf(l)))
        assertTrue("files-set:B:0" in events)
        assertTrue(writes.none { it.second == id('A') })
    }

    @Test fun aFailedLinkWriteRestoresTheExtendedPhotos() = runBlocking<Unit> {
        gateway.failWrite = { c, _ -> if (c == "photoBoothLinks") RuntimeException("offline") else null }
        val end = now + 24 * hour
        val outcome = admin.createLink(listOf(photo('A', openUntil = 0), photo('B', openUntil = now + hour), photo('C', openUntil = end + hour)), 24)
        assertEquals(ShareFailure.OFFLINE, assertIs<AdminLinkOutcome.Failed>(outcome).reason)
        assertEquals(
            listOf(
                "files-set:A:$end", "doc:photoBoothPhotos:A", "files-set:B:$end", "doc:photoBoothPhotos:B",
                "files-set:A:0", "doc:photoBoothPhotos:A", "files-set:B:${now + hour}", "doc:photoBoothPhotos:B",
            ),
            events,
        )
        assertEquals(0.0, writes[2].third["openUntil"])
        assertEquals((now + hour).toDouble(), writes[3].third["openUntil"])
    }

    @Test fun aFailedThirdExtensionRestoresTheFirstTwo() = runBlocking<Unit> {
        storage.failSet = setOf(id('C'))
        val end = now + 24 * hour
        val outcome = admin.createLink(listOf(photo('A', openUntil = 0), photo('B', openUntil = now + hour), photo('C', openUntil = 0)), 24)
        assertIs<AdminLinkOutcome.Failed>(outcome)
        assertEquals(
            listOf(
                "files-set:A:$end", "doc:photoBoothPhotos:A", "files-set:B:$end", "doc:photoBoothPhotos:B",
                "files-set:A:0", "doc:photoBoothPhotos:A", "files-set:B:${now + hour}", "doc:photoBoothPhotos:B",
            ),
            events,
        )
        assertTrue(writes.none { it.first == "photoBoothLinks" })
    }

    @Test fun duplicatePhotosCountOnce() = runBlocking<Unit> {
        val ready = assertIs<AdminLinkOutcome.Ready>(admin.createLink(listOf(photo('A'), photo('A'), photo('B')), 24))
        assertEquals(2, ready.photoCount)
        assertEquals(2, (writes.last().third["photos"] as List<*>).size)
        assertIs<AdminLinkOutcome.Ready>(admin.createLink(List(21) { photo('A') }, 24))
    }

    @Test fun aCoveredPhotoThatCouldNotBeUpdatedIsCounted() = runBlocking<Unit> {
        storage.failSet = setOf(id('A'))
        val l = link('L', 'A')
        val m = link('M', 'A', expires = now + 3 * hour)
        assertEquals(CloseOutcome(true, 1), admin.closeLink(l, listOf(l, m)))
    }

    @Test fun aPhotoExtendedOnOneFileOnlyIsRestored() = runBlocking<Unit> {
        val end = now + 24 * hour
        val calls = mutableListOf<String>()
        val realStorage = FirebasePhotoBoothAdminStorage(
            platformContext = null, settingsManager = null, orgId = "org1",
            bucketList = { listOf("b1") }, storedBucket = { "b1" },
            setMetadata = { _, path, value ->
                calls += "${if (path.endsWith("_t.jpg")) "thumb" else "full"}:$value"
                if (path.endsWith("_t.jpg") && value == end.toString()) StorageObjectState.FAILED else StorageObjectState.EXISTS
            },
        )
        val a = PhotoBoothAdmin(
            gateway = gateway, storage = realStorage, orgId = "org1", now = { now },
            newLinkId = { linkId('n') }, linkUrl = { "u" }, orgName = { "Club" },
        )
        val outcome = a.createLink(listOf(photo('A', openUntil = 0)), 24)
        assertIs<AdminLinkOutcome.Failed>(outcome)
        assertEquals(listOf("full:$end", "thumb:$end", "full:0", "thumb:0"), calls)
        assertEquals(0.0, writes.single().third["openUntil"])
        assertTrue(writes.none { it.first == "photoBoothLinks" })
    }

    @Test fun withoutAKnownBucketNoLinkIsCreatedAndNothingIsWritten() = runBlocking<Unit> {
        storage.bucket = null
        val outcome = admin.createLink(listOf(photo('A', openUntil = 0)), 24)
        assertEquals(ShareFailure.OFFLINE, assertIs<AdminLinkOutcome.Failed>(outcome).reason)
        assertTrue(events.isEmpty())
        assertTrue(writes.isEmpty())
    }

    @Test fun aCreationCancelledBeforeItsLinkStillPutsThePhotosBack() = runBlocking<Unit> {
        val linkWriteStarted = CompletableDeferred<Unit>()
        val never = CompletableDeferred<Unit>()
        val blocking = object : NoOpFirestoreGateway() {
            override fun isAvailable() = true
            override suspend fun setPlainDocument(orgId: String, collection: String, docId: String, data: Map<String, Any?>, merge: Boolean) {
                events += "doc:$collection:${docId.first()}"
                if (collection == "photoBoothLinks") {
                    linkWriteStarted.complete(Unit)
                    never.await()
                }
            }
        }
        val a = PhotoBoothAdmin(
            gateway = blocking, storage = storage, orgId = "org1", now = { now },
            newLinkId = { linkId('n') }, linkUrl = { "u" }, orgName = { "Club" },
        )
        val end = now + 24 * hour
        val job = launch(start = CoroutineStart.UNDISPATCHED) { a.createLink(listOf(photo('A', openUntil = 0)), 24) }
        linkWriteStarted.await()
        job.cancel()
        job.join()
        assertEquals(
            listOf("files-set:A:$end", "doc:photoBoothPhotos:A", "doc:photoBoothLinks:n", "files-set:A:0", "doc:photoBoothPhotos:A"),
            events,
        )
    }

    @Test fun aClosingCancelledAfterItsLinkStillResetsEveryPhoto() = runBlocking<Unit> {
        lateinit var job: Job
        storage.beforeSet = { job.cancel() }
        val l = link('L', 'A', 'B')
        job = launch(start = CoroutineStart.LAZY) { admin.closeLink(l, listOf(l)) }
        job.start()
        job.join()
        assertEquals(
            listOf("doc:photoBoothLinks:L", "files-set:A:0", "doc:photoBoothPhotos:A", "files-set:B:0", "doc:photoBoothPhotos:B"),
            events,
        )
    }

    @Test fun anOtherLinkEndTheServerRefusesClosesThePhotoInstead() = runBlocking<Unit> {
        // The device's clock is behind: the other link looks open here, its end is already past for the server.
        val m = link('M', 'A', expires = now + 3 * hour)
        storage.refusedValues = setOf(m.expiresAtMillis.toString())
        val l = link('L', 'A')
        assertEquals(CloseOutcome(true, 0), admin.closeLink(l, listOf(l, m)))
        assertEquals(listOf("doc:photoBoothLinks:L", "files-set:A:0", "doc:photoBoothPhotos:A"), events)
        assertEquals(0.0, writes.last().third["openUntil"])
        assertTrue("closedAtMillis" in writes.last().third)
    }

    @Test fun aNetworkFaultOnTheOtherLinksEndDoesNotCloseThePhoto() = runBlocking<Unit> {
        // Link M is still open and holds photo A. The call that keeps A open until M's end gets no answer.
        val m = link('M', 'A', expires = now + 3 * hour)
        storage.unansweredValues = setOf(m.expiresAtMillis.toString())
        val l = link('L', 'A')
        assertEquals(CloseOutcome(true, 1), admin.closeLink(l, listOf(l, m)))
        // No second call that would close the photo, and its record is left alone.
        assertEquals(listOf("A:${m.expiresAtMillis}"), storage.attempts)
        assertEquals(listOf("doc:photoBoothLinks:L"), events)
    }

    @Test fun aNetworkFaultOnAPhotoNoOtherLinkHoldsIsCountedAsNotClosed() = runBlocking<Unit> {
        storage.unansweredValues = setOf("0")
        val l = link('L', 'A')
        assertEquals(CloseOutcome(true, 1), admin.closeLink(l, listOf(l)))
        assertEquals(listOf("doc:photoBoothLinks:L"), events)
    }

    @Test fun olderThanIsStrict() {
        val photos = listOf(photo('A', taken = 100), photo('B', taken = 200), photo('C', taken = 300))
        assertEquals(listOf(id('A')), PhotoBoothAdmin.olderThan(photos, 200).map { it.id })
    }
}

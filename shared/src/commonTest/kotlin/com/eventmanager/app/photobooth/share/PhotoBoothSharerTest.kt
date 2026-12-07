package com.eventmanager.app.photobooth.share

import com.eventmanager.app.data.remote.NoOpFirestoreGateway
import com.eventmanager.app.data.update.RequiredUpdateLock
import com.eventmanager.app.photobooth.PhotoBoothMode
import com.eventmanager.app.photobooth.PhotoBoothSession
import com.eventmanager.app.photobooth.SessionPhoto
import com.eventmanager.app.photobooth.SessionPhotoStore
import java.io.File
import java.time.ZoneOffset
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

class PhotoBoothSharerTest {
    private val events = mutableListOf<String>()

    private class Write(val collection: String, val docId: String, val data: Map<String, Any?>, val merge: Boolean)

    private inner class FakeGateway : NoOpFirestoreGateway() {
        val writes = mutableListOf<Write>()
        var failOn: (Write) -> Throwable? = { null }
        var onWrite: (Write) -> Unit = {}

        override fun isAvailable(): Boolean = true

        override suspend fun setPlainDocument(orgId: String, collection: String, docId: String, data: Map<String, Any?>, merge: Boolean) {
            assertEquals("org1", orgId)
            val w = Write(collection, docId, data, merge)
            onWrite(w)
            failOn(w)?.let { throw it }
            writes += w
            events += "doc:$collection"
        }
    }

    private class Put(val path: String, val size: Int, val openUntil: Long, val name: String?)

    private inner class FakeStorage : PhotoBoothStorage {
        val puts = mutableListOf<Put>()
        var answer: (Put) -> PhotoBoothPutOutcome = { PhotoBoothPutOutcome.Stored("bucket-a") }
        var onPut: (Put) -> Unit = {}

        override suspend fun put(path: String, jpegBytes: ByteArray, openUntilMillis: Long, downloadName: String?): PhotoBoothPutOutcome {
            val p = Put(path, jpegBytes.size, openUntilMillis, downloadName)
            onPut(p)
            val result = answer(p)
            if (result is PhotoBoothPutOutcome.Stored) {
                puts += p
                events += "file:${p.path.substringAfterLast('/')}"
            }
            return result
        }
    }

    private val dir = File(System.getProperty("java.io.tmpdir"), "pb-share-${System.nanoTime()}")
    private val store = SessionPhotoStore(dir)
    private var session = PhotoBoothSession(store)
    private val gateway = FakeGateway()
    private val storage = FakeStorage()
    private var clock = 1_000_000L
    private var photoIds = 0
    private var linkIds = 0
    private var signedIn = true
    private var org = "org1"
    private val reads = mutableListOf<String>()
    private var lifetime = LIFETIME
    private var asksUse = false

    @AfterTest fun cleanup() {
        dir.deleteRecursively()
    }

    private fun sharer() = PhotoBoothSharer(
        gateway = gateway,
        storage = storage,
        orgId = { org },
        isSignedIn = { signedIn },
        orgName = { "Asso" },
        linkUrl = { o, l -> "https://x.example/p/$o/$l" },
        now = { clock },
        newPhotoId = { "up${++photoIds}" },
        newLinkId = { "link${++linkIds}" },
        readBytes = { reads += it.name; it.readBytes() },
        zone = ZoneOffset.UTC,
        linkLifetimeMs = { lifetime },
        asksUse = { asksUse },
    )

    private fun add(id: String, selected: Boolean = true, taken: Long = 0L): SessionPhoto {
        val (f, t) = store.save(id, ByteArray(100 + id.length), ByteArray(10))!!
        val p = SessionPhoto(id, PhotoBoothMode.SINGLE, f, t, 800, 600, taken, "look")
        assertTrue(session.add(p))
        if (selected) session.toggleSelected(id)
        return p
    }

    private fun share(onProgress: (Int, Int) -> Unit = { _, _ -> }) =
        runBlocking { sharer().share(session, session.epoch, onProgress) }

    private fun useWrites() = gateway.writes.filter { it.data.keys == setOf("use") }

    @Test fun withoutTheQuestionNoAnswerIsWritten() {
        add("a")
        assertTrue(share() is ShareOutcome.Ready)
        assertTrue(useWrites().isEmpty())
    }

    @Test fun theAnswerIsWrittenOnEveryRecordBeforeTheLink() {
        asksUse = true
        add("a"); add("b")
        assertTrue(session.answerUse(false, session.epoch))
        assertTrue(share() is ShareOutcome.Ready)
        val uses = useWrites()
        assertEquals(listOf("up1", "up2"), uses.map { it.docId })
        assertTrue(uses.all { it.merge && it.data["use"] == "no" && it.collection == PhotoBoothShare.PHOTOS_COLLECTION })
        // The link is the last write: no link exists before the answer is on the records.
        assertEquals(PhotoBoothShare.LINKS_COLLECTION, gateway.writes.last().collection)
        assertTrue(session.uploadsWithoutUse.isEmpty())
    }

    @Test fun theLinkWaitsForTheAnswer() {
        asksUse = true
        add("a")
        runBlocking {
            val job = async { sharer().share(session, session.epoch) { _, _ -> } }
            // The photo goes up while nobody has answered; no link yet.
            withTimeout(5_000) { while (storage.puts.size < 2) delay(5) }
            delay(50)
            assertTrue(gateway.writes.none { it.collection == PhotoBoothShare.LINKS_COLLECTION })
            assertFalse(job.isCompleted)
            session.answerUse(true, session.epoch)
            val out = withTimeout(5_000) { job.await() }
            assertTrue(out is ShareOutcome.Ready)
            assertEquals("yes", useWrites().single().data["use"])
        }
    }

    @Test fun aSecondShareOnlyWritesTheAnswerOfItsNewPhotos() {
        asksUse = true
        add("a")
        session.answerUse(true, session.epoch)
        assertTrue(share() is ShareOutcome.Ready)
        add("b")
        assertTrue(share() is ShareOutcome.Ready)
        assertEquals(listOf("up1", "up2"), useWrites().map { it.docId })
    }

    @Test fun rulesThatRefuseTheAnswerStillGiveTheLink() {
        asksUse = true
        add("a")
        session.answerUse(true, session.epoch)
        gateway.failOn = { w -> if (w.data.keys == setOf("use")) RuntimeException("PERMISSION_DENIED: Missing or insufficient permissions.") else null }
        assertTrue(share() is ShareOutcome.Ready)
        assertEquals(listOf("up1"), session.uploadsWithoutUse)
    }

    @Test fun anAnswerOfAGroupThatLeftIsRefused() {
        val old = session.epoch
        session.end()
        assertFalse(session.answerUse(true, old))
        assertNull(session.useAnswer.value)
    }

    @Test fun theLinkLastsTheConfiguredTime() {
        lifetime = 3L * 60 * 60 * 1000
        add("a")
        val out = share() as ShareOutcome.Ready
        assertEquals(clock + 10_800_000L, out.expiresAtMillis)
    }

    @Test fun sharesSelectedPhotosInOrderAndReturnsTheLink() {
        add("a", selected = false, taken = 1_000_000_000_000L); add("skip", selected = false); add("b", selected = false, taken = 1_000_000_060_000L)
        session.toggleSelected("b"); session.toggleSelected("a")
        val out = share()
        val end = 1_000_000L + LIFETIME
        assertEquals(ShareOutcome.Ready("link1", "https://x.example/p/org1/link1", end, 2), out)
        assertEquals(
            listOf(
                "doc:photoBoothPhotos", "file:up1_t.jpg", "file:up1.jpg",
                "doc:photoBoothPhotos", "file:up2_t.jpg", "file:up2.jpg",
                "doc:photoBoothLinks",
            ),
            events,
        )
        val record = gateway.writes[0]
        assertEquals("up1", record.docId); assertFalse(record.merge)
        assertEquals(101L, (record.data["sizeBytes"] as Number).toLong())
        assertEquals(end, (record.data["openUntil"] as Number).toLong())
        assertEquals("SINGLE", record.data["mode"]); assertEquals("look", record.data["look"])
        assertTrue(storage.puts.all { it.openUntil == end })
        assertEquals(listOf(null, "photobooth-20010909-0146-1.jpg", null, "photobooth-20010909-0147-2.jpg"), storage.puts.map { it.name })
        assertEquals(listOf(10, 101, 10, 101), storage.puts.map { it.size })
        assertEquals("orgs/org1/photoBooth/up1_t.jpg", storage.puts[0].path)
        val link = gateway.writes.last()
        assertEquals(PhotoBoothShare.LINKS_COLLECTION, link.collection); assertFalse(link.merge)
        assertEquals("bucket-a", link.data["bucket"]); assertEquals("Asso", link.data["orgName"])
        assertEquals(end, (link.data["expiresAtMillis"] as Number).toLong())
        val photos = link.data["photos"] as List<*>
        assertEquals(listOf("up1", "up2"), photos.map { (it as Map<*, *>)["id"] })
        assertEquals(listOf(800L to 600L, 800L to 600L), photos.map { (it as Map<*, *>).let { m -> (m["w"] as Number).toLong() to (m["h"] as Number).toLong() } })
        assertEquals(mapOf("a" to "up1", "b" to "up2"), session.uploadedIds)
    }

    @Test fun unselectedFilesAreNeverRead() {
        add("a"); add("skip", selected = false)
        share()
        assertTrue(reads.isNotEmpty()); assertTrue(reads.none { it.startsWith("skip") })
    }

    @Test fun cancellationIsNotSwallowed() {
        add("a")
        storage.onPut = { throw kotlinx.coroutines.CancellationException("stop") }
        assertFailsWith<kotlinx.coroutines.CancellationException> { share() }
        storage.onPut = {}
        gateway.failOn = { throw kotlinx.coroutines.CancellationException("stop") }
        assertFailsWith<kotlinx.coroutines.CancellationException> { share() }
    }

    @Test fun aSessionEndedWhileTheLinkIsWrittenGetsNoLink() {
        add("a")
        gateway.onWrite = { if (it.collection == PhotoBoothShare.LINKS_COLLECTION) session.end() }
        assertEquals(ShareOutcome.Failed(ShareFailure.OFFLINE), share())
    }

    @Test fun nothingMoreGoesUpOnceTheSessionHasEnded() {
        add("a")
        gateway.onWrite = { if (it.collection == PhotoBoothShare.PHOTOS_COLLECTION) session.end() }
        assertEquals(ShareOutcome.Failed(ShareFailure.OFFLINE), share())
        assertTrue(storage.puts.isEmpty())

        gateway.onWrite = {}
        add("b")
        storage.onPut = { if (it.path.endsWith("_t.jpg")) session.end() }
        assertEquals(ShareOutcome.Failed(ShareFailure.OFFLINE), share())
        assertTrue(storage.puts.none { !it.path.endsWith("_t.jpg") })
    }

    @Test fun downloadNamesStayUniqueAcrossTwoLinksOfASession() {
        add("a", selected = false, taken = 1_000_000_000_000L); add("b", taken = 1_000_000_000_000L)
        share()
        session.toggleSelected("a")
        share()
        val names = storage.puts.mapNotNull { it.name }
        assertEquals(names.toSet().size, names.size)
        assertEquals(listOf("photobooth-20010909-0146-1.jpg", "photobooth-20010909-0146-2.jpg"), names)
    }

    @Test fun aFailedUploadLeavesNoLinkAndCanBeRetried() {
        add("a"); add("b")
        storage.answer = { if (it.path.endsWith("up2.jpg")) PhotoBoothPutOutcome.Failed else PhotoBoothPutOutcome.Stored("bucket-a") }
        assertEquals(ShareOutcome.Failed(ShareFailure.OFFLINE), share())
        assertTrue(gateway.writes.none { it.collection == PhotoBoothShare.LINKS_COLLECTION })
        assertEquals(mapOf("a" to "up1"), session.uploadedIds)
        storage.answer = { PhotoBoothPutOutcome.Stored("bucket-a") }
        assertTrue(share() is ShareOutcome.Ready)
    }

    @Test fun aRetryUsesNewIdsAndSkipsWhatIsDone() {
        add("a"); add("b")
        storage.answer = { if (it.path.endsWith("up2.jpg")) PhotoBoothPutOutcome.Failed else PhotoBoothPutOutcome.Stored("bucket-a") }
        share()
        storage.answer = { PhotoBoothPutOutcome.Stored("bucket-a") }
        val out = share() as ShareOutcome.Ready
        assertEquals(mapOf("a" to "up1", "b" to "up3"), session.uploadedIds)
        val link = gateway.writes.last()
        assertEquals(listOf("up1", "up3"), (link.data["photos"] as List<*>).map { (it as Map<*, *>)["id"] })
        assertEquals(2, out.photoCount)
        assertEquals(listOf("up1", "up2", "up3"), gateway.writes.filter { it.collection == PhotoBoothShare.PHOTOS_COLLECTION }.map { it.docId })
    }

    @Test fun aSecondLinkOfTheSessionReusesUploadsAndTheEndTime() {
        add("a"); add("b", selected = false)
        val first = share() as ShareOutcome.Ready
        clock += 60_000
        session.toggleSelected("b")
        val puts = storage.puts.size
        val second = share() as ShareOutcome.Ready
        assertEquals(first.expiresAtMillis, second.expiresAtMillis)
        assertEquals(puts + 2, storage.puts.size)
        assertEquals(mapOf("a" to "up1", "b" to "up2"), session.uploadedIds)
        session.toggleSelected("b")
        val progress = mutableListOf<Pair<Int, Int>>()
        val third = share { d, t -> progress += d to t } as ShareOutcome.Ready
        assertEquals("bucket-a", gateway.writes.last().data["bucket"])
        assertEquals(listOf(0 to 0), progress)
        assertEquals(1, third.photoCount)
        assertEquals(first.expiresAtMillis, third.expiresAtMillis)
    }

    @Test fun refusesMoreThanTwentyPhotos() {
        repeat(21) { add("p$it") }
        assertEquals(ShareOutcome.Failed(ShareFailure.TOO_MANY), share())
        assertTrue(gateway.writes.isEmpty()); assertTrue(storage.puts.isEmpty())
        session.toggleSelected("p0")
        assertTrue(share() is ShareOutcome.Ready)
    }

    @Test fun nothingSelectedIsRefused() {
        add("a", selected = false)
        assertEquals(ShareOutcome.Failed(ShareFailure.NOTHING_SELECTED), share())
        assertTrue(gateway.writes.isEmpty())
    }

    @Test fun notSignedInIsReportedBeforeAnyWrite() {
        add("a")
        signedIn = false
        assertEquals(ShareOutcome.Failed(ShareFailure.NOT_SIGNED_IN), share())
        signedIn = true; org = " "
        assertEquals(ShareOutcome.Failed(ShareFailure.NOT_SIGNED_IN), share())
        assertTrue(gateway.writes.isEmpty()); assertTrue(storage.puts.isEmpty())
        assertNull(session.shareExpiresAtMillis)
    }

    @Test fun aRulesRefusalIsReportedAsDenied() {
        add("a")
        gateway.failOn = { IllegalStateException("PERMISSION_DENIED: Missing or insufficient permissions") }
        assertEquals(ShareOutcome.Failed(ShareFailure.DENIED, storageRefused = false), share())
        gateway.failOn = { null }
        storage.answer = { PhotoBoothPutOutcome.Denied }
        assertEquals(ShareOutcome.Failed(ShareFailure.DENIED, storageRefused = true), share())
    }

    @Test fun pausedAndTheUpdateLockReportUpdateRequired() {
        add("a")
        storage.answer = { PhotoBoothPutOutcome.Paused }
        assertEquals(ShareOutcome.Failed(ShareFailure.UPDATE_REQUIRED), share())
        storage.answer = { PhotoBoothPutOutcome.Stored("bucket-a") }
        gateway.failOn = { RequiredUpdateLock.PausedException() }
        assertEquals(ShareOutcome.Failed(ShareFailure.UPDATE_REQUIRED), share())
    }

    @Test fun otherErrorsAreOffline() {
        add("a")
        gateway.failOn = { java.io.IOException("unreachable") }
        assertEquals(ShareOutcome.Failed(ShareFailure.OFFLINE), share())
        gateway.failOn = { null }
        storage.onPut = { error("boom") }
        assertEquals(ShareOutcome.Failed(ShareFailure.OFFLINE), share())
    }

    @Test fun progressCountsTwoFilesPerPhoto() {
        add("a"); add("b")
        val progress = mutableListOf<Pair<Int, Int>>()
        share { d, t -> progress += d to t }
        assertEquals(listOf(0 to 4, 1 to 4, 2 to 4, 3 to 4, 4 to 4), progress)
    }

    @Test fun aSessionEndedMeanwhileGetsNoLink() {
        add("a")
        storage.onPut = { session.end() }
        assertEquals(ShareOutcome.Failed(ShareFailure.OFFLINE), share())
        assertTrue(gateway.writes.none { it.collection == PhotoBoothShare.LINKS_COLLECTION })
    }

    @Test fun aStaleSequenceCannotTouchTheNextSession() {
        add("a")
        storage.onPut = { p ->
            if (p.path.endsWith("up1.jpg")) {
                session.end()
                add("next")
            }
        }
        val epoch = session.epoch
        val out = runBlocking { sharer().share(session, epoch) { _, _ -> } }
        assertEquals(ShareOutcome.Failed(ShareFailure.OFFLINE), out)
        assertTrue(session.uploadedIds.isEmpty())
        assertNull(session.shareBucket)
        assertNull(session.shareExpiresAtMillis)
        assertTrue(gateway.writes.none { it.collection == PhotoBoothShare.LINKS_COLLECTION })
    }

    @Test fun aSessionPastItsEndTimeSharesNothing() {
        add("a", selected = true)
        share()
        clock += LIFETIME + 1
        val writes = gateway.writes.size
        assertEquals(ShareOutcome.Failed(ShareFailure.OFFLINE), share())
        assertEquals(writes, gateway.writes.size)
    }

    @Test fun twoBucketsInOneSequenceWriteNoLink() {
        add("a")
        storage.answer = { if (it.path.endsWith("up1.jpg")) PhotoBoothPutOutcome.Stored("bucket-b") else PhotoBoothPutOutcome.Stored("bucket-a") }
        assertEquals(ShareOutcome.Failed(ShareFailure.OFFLINE), share())
        assertTrue(gateway.writes.none { it.collection == PhotoBoothShare.LINKS_COLLECTION })
    }

    @Test fun endClearsTheShareState() {
        add("a")
        share()
        assertTrue(session.uploadedIds.isNotEmpty()); assertEquals("bucket-a", session.shareBucket)
        session.end()
        assertTrue(session.uploadedIds.isEmpty())
        assertNull(session.shareExpiresAtMillis); assertNull(session.shareBucket)
        assertFalse(session.markUploaded("a", "x", 0))
    }

    private companion object {
        const val LIFETIME = 24L * 60 * 60 * 1000
    }
}

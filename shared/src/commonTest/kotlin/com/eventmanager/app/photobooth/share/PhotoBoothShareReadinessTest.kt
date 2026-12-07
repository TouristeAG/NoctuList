package com.eventmanager.app.photobooth.share

import com.eventmanager.app.data.remote.NOCTULIST_FIRESTORE_RULES_VERSION
import com.eventmanager.app.data.remote.NoOpFirestoreGateway
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking

class PhotoBoothShareReadinessTest {
    private class Write(val orgId: String, val collection: String, val docId: String, val data: Map<String, Any?>, val merge: Boolean)

    private class FakeGateway : NoOpFirestoreGateway() {
        val writes = mutableListOf<Write>()
        val deletes = mutableListOf<Triple<String, String, String>>()
        var writeFailure: Throwable? = null
        var deleteFailure: Throwable? = null

        override fun isAvailable(): Boolean = true

        override suspend fun setPlainDocument(orgId: String, collection: String, docId: String, data: Map<String, Any?>, merge: Boolean) {
            writes += Write(orgId, collection, docId, data, merge)
            writeFailure?.let { throw it }
        }

        override suspend fun deleteDocument(orgId: String, collection: String, docId: String) {
            deletes += Triple(orgId, collection, docId)
            deleteFailure?.let { throw it }
        }
    }

    private val page = "<html><!-- ${PhotoBoothShareReadiness.SITE_MARKER} --></html>"
    private val gateway = FakeGateway()
    private val fetched = mutableListOf<String>()
    private var pageText: String? = page
    private var fetchFailure: Throwable? = null
    private var signedIn = true
    private var org = "org1"
    private var base = "https://site.example"
    private var saved = 0
    private val saves = mutableListOf<Int>()
    private var probeCounter = 0
    private var clock = 1_000_000L

    private fun readiness() = PhotoBoothShareReadiness(
        gateway = gateway,
        orgId = { org },
        isSignedIn = { signedIn },
        siteBase = { base },
        fetchText = { url ->
            fetched += url
            fetchFailure?.let { throw it }
            pageText
        },
        readyVersion = { saved },
        saveReadyVersion = { saved = it; saves += it },
        newProbeId = { "probe${probeCounter++}" },
        now = { clock },
    )

    private fun check() = runBlocking { readiness().check() }

    private val denied = IllegalStateException("PERMISSION_DENIED: Missing or insufficient permissions")

    @Test
    fun theSiteAndTheRulesCanBeAskedOneByOneIgnoringTheSavedVersion() {
        saved = NOCTULIST_FIRESTORE_RULES_VERSION
        gateway.writeFailure = denied
        assertEquals(true, runBlocking { readiness().siteHasPage() })
        assertEquals(true, runBlocking { readiness().rulesKnowLinks() })
        pageText = "<html>old</html>"
        assertEquals(false, runBlocking { readiness().siteHasPage() })
        pageText = null
        assertEquals(null, runBlocking { readiness().siteHasPage() })
        base = " "
        assertEquals(false, runBlocking { readiness().siteHasPage() })
        gateway.writeFailure = null
        assertEquals(false, runBlocking { readiness().rulesKnowLinks() })
        gateway.writeFailure = IllegalStateException("UNAVAILABLE")
        assertEquals(null, runBlocking { readiness().rulesKnowLinks() })
        signedIn = false
        assertEquals(null, runBlocking { readiness().rulesKnowLinks() })
    }

    @Test
    fun readyWhenThePageIsThereAndTheProbeIsRefused() {
        gateway.writeFailure = denied
        assertEquals(ShareReadiness.READY, check())
        assertEquals(listOf(NOCTULIST_FIRESTORE_RULES_VERSION), saves)
        assertEquals(listOf("https://site.example/photobooth.html"), fetched)
        assertTrue(gateway.deletes.isEmpty())
    }

    @Test
    fun aSavedVersionSkipsTheNetwork() {
        saved = NOCTULIST_FIRESTORE_RULES_VERSION
        assertEquals(ShareReadiness.READY, check())
        assertTrue(fetched.isEmpty())
        assertTrue(gateway.writes.isEmpty())
    }

    @Test
    fun aSavedVersionOfAnOlderRulesNumberIsCheckedAgain() {
        saved = NOCTULIST_FIRESTORE_RULES_VERSION - 1
        gateway.writeFailure = denied
        assertEquals(ShareReadiness.READY, check())
        assertEquals(1, fetched.size)
        assertEquals(1, gateway.writes.size)
        assertEquals(NOCTULIST_FIRESTORE_RULES_VERSION, saved)
    }

    @Test
    fun notPublishedWhenThePageIsMissingOrOld() {
        pageText = "<html>404</html>"
        assertEquals(ShareReadiness.NOT_PUBLISHED, check())
        pageText = ""
        assertEquals(ShareReadiness.NOT_PUBLISHED, check())
        assertTrue(gateway.writes.isEmpty())
        assertTrue(saves.isEmpty())
    }

    @Test
    fun notPublishedWhenTheOldRulesTakeTheProbeAndTheProbeIsRemoved() {
        assertEquals(ShareReadiness.NOT_PUBLISHED, check())
        val w = gateway.writes.single()
        assertEquals(listOf(Triple("org1", w.collection, w.docId)), gateway.deletes)
        assertTrue(saves.isEmpty())
    }

    @Test
    fun aFailedProbeCleanupStillAnswersNotPublished() {
        gateway.deleteFailure = IllegalStateException("offline")
        assertEquals(ShareReadiness.NOT_PUBLISHED, check())
        assertEquals(1, gateway.deletes.size)
        assertTrue(saves.isEmpty())
    }

    @Test
    fun unknownWithoutNetwork() {
        pageText = null
        assertEquals(ShareReadiness.UNKNOWN, check())
        assertTrue(gateway.writes.isEmpty())
        pageText = page
        gateway.writeFailure = IllegalStateException("UNAVAILABLE: no route")
        assertEquals(ShareReadiness.UNKNOWN, check())
        fetchFailure = IllegalStateException("boom")
        assertEquals(ShareReadiness.UNKNOWN, check())
        assertTrue(saves.isEmpty())
    }

    @Test
    fun unknownWithoutASiteBase() {
        base = ""
        assertEquals(ShareReadiness.UNKNOWN, check())
        assertTrue(fetched.isEmpty())
    }

    @Test
    fun aSiteBaseOfOnlySlashesIsUnknownLikeAnEmptyOne() {
        for (value in listOf("/", " // ", "  ")) {
            base = value
            assertEquals(ShareReadiness.UNKNOWN, check(), "base '$value'")
        }
        assertTrue(fetched.isEmpty())
    }

    @Test
    fun aTrailingSlashDoesNotDoubleTheSlash() {
        base = "https://site.example/"
        gateway.writeFailure = denied
        check()
        assertEquals(listOf("https://site.example/photobooth.html"), fetched)
    }

    @Test
    fun notSignedIn() {
        signedIn = false
        assertEquals(ShareReadiness.NOT_SIGNED_IN, check())
        signedIn = true
        org = "  "
        assertEquals(ShareReadiness.NOT_SIGNED_IN, check())
        assertTrue(fetched.isEmpty())
        assertTrue(gateway.writes.isEmpty())
    }

    @Test
    fun theProbeUsesAFreshIdAndTheLinksCollection() {
        check()
        check()
        assertEquals(2, gateway.writes.size)
        assertTrue(gateway.writes.all { it.collection == PhotoBoothShare.LINKS_COLLECTION && !it.merge && it.orgId == "org1" })
        assertEquals(listOf("probe0", "probe1"), gateway.writes.map { it.docId })
        assertEquals(mapOf<String, Any?>("probe" to true), gateway.writes[0].data)
    }

    @Test
    fun cancellationIsNotSwallowed() {
        fetchFailure = CancellationException("stop")
        var thrown = false
        try { check() } catch (e: CancellationException) { thrown = true }
        assertTrue(thrown)
    }

    @Test
    fun aStorageRefusalAnswersNotPublishedForTenMinutesThenLetsOneTryThrough() {
        saved = NOCTULIST_FIRESTORE_RULES_VERSION
        val readiness = readiness()
        readiness.noteStorageRefused()
        // The Firestore side looks ready; the refusal came from Storage.
        assertEquals(ShareReadiness.NOT_PUBLISHED, runBlocking { readiness.check() })
        clock += 9 * 60_000L
        assertEquals(ShareReadiness.NOT_PUBLISHED, runBlocking { readiness.check() })
        clock += 61_000L
        assertEquals(ShareReadiness.READY, runBlocking { readiness.check() })
        assertEquals(ShareReadiness.READY, runBlocking { readiness.check() })
        readiness.noteStorageRefused()
        assertEquals(ShareReadiness.NOT_PUBLISHED, runBlocking { readiness.check() })
    }

    @Test
    fun aStorageRefusalBelongsToItsOrganisation() {
        saved = NOCTULIST_FIRESTORE_RULES_VERSION
        val readiness = readiness()
        readiness.noteStorageRefused()
        org = "org2"
        assertEquals(ShareReadiness.READY, runBlocking { readiness.check() })
        org = "org1"
        assertEquals(ShareReadiness.NOT_PUBLISHED, runBlocking { readiness.check() })
    }

    @Test
    fun signedOutStaysSignedOutAfterAStorageRefusal() {
        val readiness = readiness()
        readiness.noteStorageRefused()
        signedIn = false
        assertEquals(ShareReadiness.NOT_SIGNED_IN, runBlocking { readiness.check() })
    }
}

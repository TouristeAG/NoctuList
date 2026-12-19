package com.eventmanager.app.portal

import com.eventmanager.app.data.remote.NOCTULIST_FIRESTORE_RULES_VERSION
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val PROBE_KEY = "${VolunteerSignupForm.COLLECTION}/${VolunteerSignupForm.RULES_PROBE}"

class SignupReviewReadinessTest {
    private val saved = mutableMapOf<String, Int>()
    private val fetched = mutableListOf<String>()
    private var pageText: String? = "<html><!-- ${SignupReviewReadiness.SITE_MARKER} --></html>"
    private var base = "https://site.example/"

    private fun readiness(gateway: FakeGateway) = SignupReviewReadiness(
        gateway = gateway,
        siteBase = { base },
        readyVersion = { org -> saved[org] ?: 0 },
        saveReadyVersion = { org, version -> saved[org] = version },
        fetchText = { url ->
            fetched += url
            pageText
        },
    )

    /** Rules 27: the probe is refused; the account may still read the path. */
    private fun rules27() = FakeGateway().apply {
        serverReachable = true
        deniedPaths += PROBE_KEY
    }

    @Test
    fun reviewIsAskedOnlyWhenSiteAndRulesAreReady() = runBlocking<Unit> {
        val gateway = rules27()

        assertEquals(ReviewReadiness.READY, readiness(gateway).check("org-a"))
        assertEquals(listOf("https://site.example${SignupReviewReadiness.PAGE}"), fetched)
        assertEquals(NOCTULIST_FIRESTORE_RULES_VERSION, saved["org-a"])
        assertNull(gateway.docs[PROBE_KEY])

        for (state in ReviewReadiness.entries) {
            for (settingOn in listOf(true, false)) {
                assertEquals(settingOn && state == ReviewReadiness.READY, reviewRequiredFor(settingOn, state), "$settingOn $state")
            }
        }
    }

    @Test
    fun anOldPageIsSiteOutdatedAndNothingIsProbed() = runBlocking<Unit> {
        val gateway = rules27()
        pageText = "<html><!-- noctulist-signup-page 1 --></html>"

        assertEquals(ReviewReadiness.SITE_OUTDATED, readiness(gateway).check("org-a"))
        assertTrue(gateway.writes.isEmpty())
        assertTrue(saved.isEmpty())

        // No site address: an old site as well.
        base = "  "
        assertEquals(ReviewReadiness.SITE_OUTDATED, readiness(gateway).check("org-a"))
        assertTrue(gateway.writes.isEmpty())
    }

    @Test
    fun aSiteThatDoesNotAnswerIsUnknown() = runBlocking<Unit> {
        val gateway = rules27()
        pageText = null

        assertEquals(ReviewReadiness.UNKNOWN, readiness(gateway).check("org-a"))
        assertTrue(gateway.writes.isEmpty())
        assertTrue(saved.isEmpty())

        val throwing = SignupReviewReadiness(
            gateway = gateway,
            siteBase = { base },
            readyVersion = { 0 },
            saveReadyVersion = { _, _ -> error("nothing to remember") },
            fetchText = { throw IllegalStateException("offline") },
        )
        assertNull(throwing.siteKnowsReview())
        assertEquals(ReviewReadiness.UNKNOWN, throwing.check("org-a"))
    }

    @Test
    fun oldRulesTakeTheProbeAndItIsRemoved() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { serverReachable = true }

        assertEquals(ReviewReadiness.RULES_OUTDATED, readiness(gateway).check("org-a"))
        assertEquals(listOf(PROBE_KEY to mapOf<String, Any?>("probe" to true, "status" to "PROBE")), gateway.payloads.toList())
        assertTrue(PROBE_KEY in gateway.deleted)
        assertNull(gateway.docs[PROBE_KEY])
        assertTrue(saved.isEmpty())
    }

    @Test
    fun aRefusalFromASignedOutAccountProvesNothing() = runBlocking<Unit> {
        val gateway = rules27().apply { deniedReads += PROBE_KEY }

        assertEquals(ReviewReadiness.UNKNOWN, readiness(gateway).check("org-a"))
        assertTrue(saved.isEmpty())

        // A refusal that is not a permission error proves nothing either.
        val failing = FakeGateway().apply {
            serverReachable = true
            refuseWrites = true
        }
        assertEquals(ReviewReadiness.UNKNOWN, readiness(failing).check("org-a"))
        assertTrue(saved.isEmpty())
    }

    @Test
    fun offlineNothingIsWritten() = runBlocking<Unit> {
        val offline = FakeGateway()

        assertEquals(ReviewReadiness.UNKNOWN, readiness(offline).check("org-a"))
        assertTrue(offline.writes.isEmpty())
        assertTrue(fetched.isEmpty())
        assertEquals(ReviewReadiness.UNKNOWN, readiness(rules27()).check("  "))
        assertTrue(saved.isEmpty())
    }

    @Test
    fun aReadyAnswerIsRememberedPerOrganisationAndVersion() = runBlocking<Unit> {
        val gateway = rules27()
        assertEquals(ReviewReadiness.READY, readiness(gateway).check("org-a"))
        assertEquals(1, fetched.size)

        // A second check fetches nothing and writes nothing.
        val offline = FakeGateway()
        assertEquals(ReviewReadiness.READY, readiness(offline).check("org-a"))
        assertEquals(1, fetched.size)
        assertTrue(offline.writes.isEmpty())

        // Another organisation checks again.
        assertEquals(ReviewReadiness.READY, readiness(rules27()).check("org-b"))
        assertEquals(2, fetched.size)

        // A version remembered for older rules checks again.
        saved["org-a"] = NOCTULIST_FIRESTORE_RULES_VERSION - 1
        assertEquals(ReviewReadiness.READY, readiness(rules27()).check("org-a"))
        assertEquals(3, fetched.size)
        assertEquals(NOCTULIST_FIRESTORE_RULES_VERSION, saved["org-a"])
    }
}

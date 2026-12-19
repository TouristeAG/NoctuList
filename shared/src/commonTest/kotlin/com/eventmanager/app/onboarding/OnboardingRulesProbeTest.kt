package com.eventmanager.app.onboarding

import com.eventmanager.app.data.remote.NOCTULIST_FIRESTORE_RULES_VERSION
import com.eventmanager.app.portal.FakeGateway
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val PROBE_KEY = "${OnboardingPaths.CONFIG}/${OnboardingPaths.RULES_PROBE}"
private const val BOARD_KEY = "${OnboardingPaths.CONFIG}/${OnboardingPaths.BOARD}"

class OnboardingRulesProbeTest {
    private val saved = mutableMapOf<String, Int>()

    private fun probe(gateway: FakeGateway) = OnboardingRulesProbe(
        gateway = gateway,
        readyVersion = { org -> saved[org] ?: 0 },
        saveReadyVersion = { org, version -> saved[org] = version },
    )

    private fun reachable() = FakeGateway().apply { serverReachable = true }

    @Test
    fun aRefusedProbeMeansTheCurrentRulesArePublished() = runBlocking<Unit> {
        val gateway = reachable()
        gateway.deniedPaths += PROBE_KEY

        assertEquals(OnboardingRulesState.READY, probe(gateway).check("org-a"))
        assertEquals(NOCTULIST_FIRESTORE_RULES_VERSION, saved["org-a"])
        assertNull(gateway.docs[PROBE_KEY])
    }

    @Test
    fun aRefusedProbeCountsOnlyWhenTheAccountMayReadTheBoard() = runBlocking<Unit> {
        val gateway = reachable()
        gateway.deniedPaths += PROBE_KEY
        gateway.docs[BOARD_KEY] = mapOf("columns" to emptyList<Any>())

        assertEquals(OnboardingRulesState.READY, probe(gateway).check("org-a"))
        assertEquals(NOCTULIST_FIRESTORE_RULES_VERSION, saved["org-a"])
    }

    @Test
    fun aRefusedProbeWithARefusedBoardReadIsUnknownAndNotRemembered() = runBlocking<Unit> {
        // Signed out, or not a member: the write is refused by the account, not by rules 26.
        val gateway = reachable()
        gateway.deniedPaths += PROBE_KEY
        gateway.deniedReads += BOARD_KEY

        assertEquals(OnboardingRulesState.UNKNOWN, probe(gateway).check("org-a"))
        assertTrue(saved.isEmpty())
    }

    @Test
    fun aRefusedProbeWithAnUnreachableServerIsUnknownAndNotRemembered() = runBlocking<Unit> {
        val gateway = reachable()
        gateway.deniedPaths += PROBE_KEY
        gateway.failServerReads = true

        assertEquals(OnboardingRulesState.UNKNOWN, probe(gateway).check("org-a"))
        assertTrue(saved.isEmpty())
    }

    @Test
    fun anAcceptedProbeMeansOlderRulesAndIsRemoved() = runBlocking<Unit> {
        val gateway = reachable()

        assertEquals(OnboardingRulesState.OUTDATED, probe(gateway).check("org-a"))
        assertTrue(PROBE_KEY in gateway.writes)
        assertNull(gateway.docs[PROBE_KEY])
        assertTrue(PROBE_KEY in gateway.deleted)
        assertNull(saved["org-a"])
    }

    @Test
    fun anyOtherOutcomeIsUnknownAndWritesNothing() = runBlocking<Unit> {
        val offline = FakeGateway()
        assertEquals(OnboardingRulesState.UNKNOWN, probe(offline).check("org-a"))
        assertTrue(offline.writes.isEmpty())

        val failing = reachable()
        failing.refuseWrites = true
        assertEquals(OnboardingRulesState.UNKNOWN, probe(failing).check("org-a"))

        assertEquals(OnboardingRulesState.UNKNOWN, probe(reachable()).check("  "))
        assertTrue(saved.isEmpty())
    }

    @Test
    fun aRememberedAnswerSkipsTheProbeForThatOrganisationOnly() = runBlocking<Unit> {
        saved["org-a"] = NOCTULIST_FIRESTORE_RULES_VERSION
        val gateway = FakeGateway()
        assertEquals(OnboardingRulesState.READY, probe(gateway).check("org-a"))
        assertTrue(gateway.writes.isEmpty())
        // Another organisation, or an answer remembered for older rules, is probed again.
        assertEquals(OnboardingRulesState.UNKNOWN, probe(gateway).check("org-b"))
        saved["org-a"] = NOCTULIST_FIRESTORE_RULES_VERSION - 1
        assertEquals(OnboardingRulesState.UNKNOWN, probe(gateway).check("org-a"))
    }
}

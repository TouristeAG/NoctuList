package com.eventmanager.app.onboarding

import com.eventmanager.app.data.remote.FirestoreGateway
import com.eventmanager.app.data.remote.NOCTULIST_FIRESTORE_RULES_VERSION
import com.eventmanager.app.data.remote.isFirestorePermissionDenied
import com.eventmanager.app.data.update.RequiredUpdateLock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

/** Whether the published Firestore rules protect the Intégration data. */
enum class OnboardingRulesState {
    /** Rules 26 or newer: the space may read and write its collections. */
    READY,

    /** Older rules: door and POS accounts could read the sign-ups, so the space stays closed. */
    OUTDATED,

    /** No answer (offline, timeout, update lock, unknown error): ask again later. */
    UNKNOWN,
}

/**
 * Tells, before the Intégration board starts for an organisation, whether rules 26 are published, as
 * [com.eventmanager.app.photobooth.share.PhotoBoothShareReadiness] does for photo links. Rules 26 refuse
 * every write of `onboardingConfig/rulesProbe`; older rules let an admin or member write it through the
 * general member rule (the probe is then removed). A refused write is taken as rules 26 only when, in the
 * same check, a server read of `onboardingConfig/board` (allowed to admins and members) succeeds: a
 * signed-out or non-member account is refused too, and must not store READY. A READY answer is remembered per organisation and
 * rules version through [readyVersion] and [saveReadyVersion]; the others are not. Logs nothing.
 */
class OnboardingRulesProbe(
    private val gateway: FirestoreGateway,
    private val readyVersion: (orgId: String) -> Int,
    private val saveReadyVersion: (orgId: String, version: Int) -> Unit,
    private val timeoutMs: Long = PROBE_TIMEOUT_MS,
    /** Whether the server confirmed the app's last read. */
    private val serverReachable: () -> Boolean = gateway::isServerReachable,
) {
    suspend fun check(orgId: String): OnboardingRulesState {
        val org = orgId.trim()
        if (org.isBlank()) return OnboardingRulesState.UNKNOWN
        if (readyVersion(org) == NOCTULIST_FIRESTORE_RULES_VERSION) return OnboardingRulesState.READY
        // Offline, the write would only be queued: no answer, and nothing left to land later.
        if (!gateway.isAvailable() || !serverReachable() || RequiredUpdateLock.isEngaged) {
            return OnboardingRulesState.UNKNOWN
        }
        val accepted = try {
            withTimeoutOrNull(timeoutMs) {
                gateway.setPlainDocument(org, OnboardingPaths.CONFIG, OnboardingPaths.RULES_PROBE, mapOf("probe" to true), merge = false)
                true
            } ?: return OnboardingRulesState.UNKNOWN
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isFirestorePermissionDenied(e)) return OnboardingRulesState.UNKNOWN
            false
        }
        if (!accepted) {
            // A signed-out or non-member account is refused too: the refusal proves rules 26 only when
            // this account may read the board document (a missing document is a valid answer).
            if (!boardReadableOnServer(org)) return OnboardingRulesState.UNKNOWN
            saveReadyVersion(org, NOCTULIST_FIRESTORE_RULES_VERSION)
            return OnboardingRulesState.READY
        }
        // The older rules took the probe: remove it. It holds nothing; the answer does not depend on its removal.
        try {
            withTimeoutOrNull(timeoutMs) {
                gateway.deleteDocument(org, OnboardingPaths.CONFIG, OnboardingPaths.RULES_PROBE)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
        return OnboardingRulesState.OUTDATED
    }

    private suspend fun boardReadableOnServer(org: String): Boolean = try {
        withTimeoutOrNull(timeoutMs) {
            gateway.readDocumentFromServerOrThrow(org, OnboardingPaths.CONFIG, OnboardingPaths.BOARD)
            true
        } ?: false
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }

    companion object {
        const val PROBE_TIMEOUT_MS = 10_000L
    }
}

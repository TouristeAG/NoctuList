package com.eventmanager.app.portal

import com.eventmanager.app.data.remote.FirestoreGateway
import com.eventmanager.app.data.remote.NOCTULIST_FIRESTORE_RULES_VERSION
import com.eventmanager.app.data.remote.isFirestorePermissionDenied
import com.eventmanager.app.data.update.RequiredUpdateLock
import com.eventmanager.app.photobooth.share.photoBoothFetchText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

/** Whether a registration link may ask for an admin's validation. */
enum class ReviewReadiness {
    /** The published site and rules 27 both honour `reviewRequired`. */
    READY,

    /** The published sign-up page does not know validation (or no site address). */
    SITE_OUTDATED,

    /** The published rules are older than 27. */
    RULES_OUTDATED,

    /** No answer (offline, timeout, update lock, signed out): the link is made without validation. */
    UNKNOWN,
}

/**
 * Tells whether a volunteer link may carry `reviewRequired`: the published `signup.html` carries
 * [SITE_MARKER], and the rules are 27. Rules 27 refuse every write of `volunteerSignupForms/rulesProbe`;
 * older rules accept it (the probe is then removed). A refusal counts only when, in the same check, a
 * server read of that same path succeeds: a signed-out or non-member account is refused too. A READY
 * answer is remembered per organisation and rules version; the others are not. Logs nothing.
 */
class SignupReviewReadiness(
    private val gateway: FirestoreGateway,
    private val siteBase: () -> String,
    private val readyVersion: (orgId: String) -> Int,
    private val saveReadyVersion: (orgId: String, version: Int) -> Unit,
    /** Page text, or null on any network failure or non-200 answer. */
    private val fetchText: suspend (url: String) -> String? = ::photoBoothFetchText,
    /** Whether the server confirmed the app's last read. */
    private val serverReachable: () -> Boolean = gateway::isServerReachable,
    private val timeoutMs: Long = 10_000L,
) {
    /** True: marker found; false: page answered without it, or no site address; null: no answer. */
    suspend fun siteKnowsReview(): Boolean? {
        val base = siteBase().trim().trimEnd('/')
        if (base.isEmpty()) return false
        val page = try {
            withTimeoutOrNull(timeoutMs) { fetchText(base + PAGE) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        } ?: return null
        return page.contains(SITE_MARKER)
    }

    suspend fun check(orgId: String): ReviewReadiness {
        val org = orgId.trim()
        if (org.isBlank()) return ReviewReadiness.UNKNOWN
        if (readyVersion(org) == NOCTULIST_FIRESTORE_RULES_VERSION) return ReviewReadiness.READY
        // Offline, the probe would only be queued: no answer, and nothing left to land later.
        if (!gateway.isAvailable() || !serverReachable() || RequiredUpdateLock.isEngaged) return ReviewReadiness.UNKNOWN
        when (siteKnowsReview()) {
            null -> return ReviewReadiness.UNKNOWN
            false -> return ReviewReadiness.SITE_OUTDATED
            true -> Unit
        }
        val accepted = try {
            withTimeoutOrNull(timeoutMs) {
                gateway.setPlainDocument(
                    org,
                    VolunteerSignupForm.COLLECTION,
                    VolunteerSignupForm.RULES_PROBE,
                    mapOf("probe" to true, "status" to "PROBE"),
                    merge = false,
                )
                true
            } ?: return ReviewReadiness.UNKNOWN
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isFirestorePermissionDenied(e)) return ReviewReadiness.UNKNOWN
            false
        }
        if (!accepted) {
            if (!probePathReadableOnServer(org)) return ReviewReadiness.UNKNOWN
            saveReadyVersion(org, NOCTULIST_FIRESTORE_RULES_VERSION)
            return ReviewReadiness.READY
        }
        // Older rules took the probe: remove it. It holds nothing; the answer does not depend on its removal.
        try {
            withTimeoutOrNull(timeoutMs) {
                gateway.deleteDocument(org, VolunteerSignupForm.COLLECTION, VolunteerSignupForm.RULES_PROBE)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
        return ReviewReadiness.RULES_OUTDATED
    }

    /** A missing document is a valid answer: only a refused or failed read proves nothing. */
    private suspend fun probePathReadableOnServer(org: String): Boolean = try {
        withTimeoutOrNull(timeoutMs) {
            gateway.readDocumentFromServerOrThrow(org, VolunteerSignupForm.COLLECTION, VolunteerSignupForm.RULES_PROBE)
            true
        } ?: false
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }

    companion object {
        const val SITE_MARKER = "noctulist-signup-page 2"
        const val PAGE = "/signup.html"
    }
}

/** Validation is asked only when the setting is on and the site and rules can honour it. */
fun reviewRequiredFor(settingOn: Boolean, readiness: ReviewReadiness): Boolean = settingOn && readiness == ReviewReadiness.READY

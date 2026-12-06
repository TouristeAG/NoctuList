package com.eventmanager.app.photobooth.share

import com.eventmanager.app.data.remote.FirestoreGateway
import com.eventmanager.app.data.remote.NOCTULIST_FIRESTORE_RULES_VERSION
import com.eventmanager.app.data.remote.isFirestorePermissionDenied
import com.eventmanager.app.data.utils.NanoIdGenerator
import java.net.HttpURLConnection
import java.net.URI
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class ShareReadiness { READY, NOT_PUBLISHED, NOT_SIGNED_IN, UNKNOWN }

/**
 * Tells, before a group starts shooting, whether sharing is in service for this organisation: the web
 * site carries the download page, and the Firestore rules are the version that knows photo links.
 *
 * The rules are tested with a probe: under the current rules a member's write of a document that is not
 * a valid link into the links collection is refused; under the previous rules the general member rule
 * accepts it (the probe is then removed). Logs nothing: no organisation, probe id or address.
 *
 * The Storage rules cannot be probed by a member without writing a photo, so a refusal of a real upload is
 * remembered ([noteStorageRefused]), in memory only: for [STORAGE_REFUSAL_HOLD_MS] the check answers
 * NOT_PUBLISHED, so the next groups are told before they shoot; then one share is let through again.
 */
class PhotoBoothShareReadiness(
    private val gateway: FirestoreGateway,
    private val orgId: () -> String,
    private val isSignedIn: () -> Boolean,
    private val siteBase: () -> String,
    /** Page text, or null on any network failure or non-200 answer. */
    private val fetchText: suspend (url: String) -> String? = ::photoBoothFetchText,
    private val readyVersion: () -> Int,
    private val saveReadyVersion: (Int) -> Unit,
    private val newProbeId: () -> String = NanoIdGenerator::generatePhotoBoothLinkId,
    private val now: () -> Long = System::currentTimeMillis,
) {
    /** Organisation and time of the last Storage refusal of an upload. */
    @Volatile private var storageRefused: Pair<String, Long>? = null

    /** A photo upload of the active organisation was refused by the Storage rules. */
    fun noteStorageRefused() {
        val org = orgId().trim()
        if (org.isNotBlank()) storageRefused = org to now()
    }

    suspend fun check(): ShareReadiness {
        val org = orgId().trim()
        if (!isSignedIn() || org.isBlank()) return ShareReadiness.NOT_SIGNED_IN
        storageRefused?.let { (refusedOrg, at) ->
            if (refusedOrg == org) {
                if (now() - at in 0 until STORAGE_REFUSAL_HOLD_MS) return ShareReadiness.NOT_PUBLISHED
                storageRefused = null
            }
        }
        if (readyVersion() == NOCTULIST_FIRESTORE_RULES_VERSION) return ShareReadiness.READY
        if (siteBase().trim().trimEnd('/').isEmpty()) return ShareReadiness.UNKNOWN
        when (siteHasPage()) {
            null -> return ShareReadiness.UNKNOWN
            false -> return ShareReadiness.NOT_PUBLISHED
            true -> Unit
        }
        return when (rulesKnowLinks()) {
            true -> {
                saveReadyVersion(NOCTULIST_FIRESTORE_RULES_VERSION)
                ShareReadiness.READY
            }
            false -> ShareReadiness.NOT_PUBLISHED
            null -> ShareReadiness.UNKNOWN
        }
    }

    /**
     * The site carries the download page (true), an older page or no site address (false), or the site did not
     * answer (null). Ignores the saved version.
     */
    suspend fun siteHasPage(): Boolean? {
        val base = siteBase().trim().trimEnd('/')
        if (base.isEmpty()) return false
        val page = try {
            fetchText(base + PAGE)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        } ?: return null
        return page.contains(SITE_MARKER)
    }

    /**
     * The Firestore rules know photo links (true), older rules (false), or no answer (null, also when signed out or
     * without an organisation). Ignores the saved version.
     */
    suspend fun rulesKnowLinks(): Boolean? {
        val org = orgId().trim()
        if (!isSignedIn() || org.isBlank()) return null
        val probeId = newProbeId()
        try {
            gateway.setPlainDocument(org, PhotoBoothShare.LINKS_COLLECTION, probeId, mapOf("probe" to true), merge = false)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return if (isFirestorePermissionDenied(e)) true else null
        }
        // The previous rules took the probe: they do not know photo links yet.
        try {
            gateway.deleteDocument(org, PhotoBoothShare.LINKS_COLLECTION, probeId)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // The probe holds nothing sensitive; the answer does not depend on its removal.
        }
        return false
    }

    companion object {
        const val SITE_MARKER = "noctulist-photobooth-page 1"
        const val PAGE = "/photobooth.html"
        const val STORAGE_REFUSAL_HOLD_MS = 10 * 60_000L
    }
}

private const val FETCH_TIMEOUT_MS = 5_000
private const val FETCH_MAX_BYTES = 64 * 1024

/** GET [url] and return at most 64 KB of text; null on any failure or non-200. Follows no redirect. */
suspend fun photoBoothFetchText(url: String): String? = withContext(Dispatchers.IO) {
    var connection: HttpURLConnection? = null
    try {
        connection = (URI(url).toURL().openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = FETCH_TIMEOUT_MS
            readTimeout = FETCH_TIMEOUT_MS
            instanceFollowRedirects = false
        }
        if (connection.responseCode != 200) return@withContext null
        connection.inputStream.use { input ->
            val buffer = ByteArray(FETCH_MAX_BYTES)
            var filled = 0
            while (filled < buffer.size) {
                val n = input.read(buffer, filled, buffer.size - filled)
                if (n < 0) break
                filled += n
            }
            String(buffer, 0, filled, Charsets.UTF_8)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    } finally {
        connection?.disconnect()
    }
}

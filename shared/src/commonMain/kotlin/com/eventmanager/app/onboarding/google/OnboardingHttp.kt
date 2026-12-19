package com.eventmanager.app.onboarding.google

import com.eventmanager.app.data.drive.GoogleUserApiAuth
import com.eventmanager.app.onboarding.ImportBatch
import com.google.api.client.googleapis.javanet.GoogleNetHttpTransport
import com.google.api.client.http.GenericUrl
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What Google answered. [status] 0: no answer (no network, no credential, not a Google address). */
data class HttpReply(val status: Int, val body: String)

/** The only way the Intégration readers reach Google; tests use a fake. */
fun interface OnboardingHttp {
    suspend fun get(url: String): HttpReply
}

/** What a reader gives back: a batch, or a code made of A-Z, 0-9 and `_`, never Google's own text. */
sealed interface ReadResult {
    data class Ok(val batch: ImportBatch) : ReadResult
    data class Failed(val code: String) : ReadResult
}

private val GOOGLE_HOSTS = listOf("https://sheets.googleapis.com/", "https://forms.googleapis.com/")
private const val TIMEOUT_MS = 15_000

/**
 * GET as the signed-in user, with the token the desktop sign-in stored. Only the Sheets and Forms APIs are
 * ever called; the token never leaves the request and is never logged.
 */
class GoogleUserHttp(private val auth: GoogleUserApiAuth) : OnboardingHttp {
    override suspend fun get(url: String): HttpReply {
        if (GOOGLE_HOSTS.none { url.startsWith(it) }) return NO_ANSWER
        return try {
            withContext(Dispatchers.IO) {
                // Loading the credential reads the token store and may refresh it: off the caller's thread.
                val initializer = auth.requestInitializer() ?: return@withContext NO_ANSWER
                val request = GoogleNetHttpTransport.newTrustedTransport()
                    .createRequestFactory(initializer)
                    .buildGetRequest(GenericUrl(url))
                request.throwExceptionOnExecuteError = false
                request.connectTimeout = TIMEOUT_MS
                request.readTimeout = TIMEOUT_MS
                val response = request.execute()
                try {
                    HttpReply(response.statusCode, response.parseAsString().orEmpty())
                } finally {
                    runCatching { response.disconnect() }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            NO_ANSWER
        }
    }

    private companion object {
        val NO_ANSWER = HttpReply(0, "")
    }
}

/**
 * The code of a refused call. Google's text is only searched for its reason markers, never passed on:
 * 0 `NETWORK`; 403 with `SERVICE_DISABLED` or `accessNotConfigured` `API_DISABLED`; 401 and 403 `NO_ACCESS`
 * (missing consent included); 404 `NOT_FOUND`; anything else `HTTP_{status}` (429 and 5xx: try again later).
 */
fun googleErrorCode(reply: HttpReply): String = when {
    reply.status == 0 -> "NETWORK"
    reply.status == 403 && ("SERVICE_DISABLED" in reply.body || "accessNotConfigured" in reply.body) -> "API_DISABLED"
    reply.status == 401 || reply.status == 403 -> "NO_ACCESS"
    reply.status == 404 -> "NOT_FOUND"
    reply.status < 0 -> "NETWORK"
    else -> "HTTP_${reply.status}"
}

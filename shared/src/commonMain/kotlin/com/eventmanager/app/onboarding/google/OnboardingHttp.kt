package com.eventmanager.app.onboarding.google

import com.eventmanager.app.data.drive.GoogleUserApiAuth
import com.eventmanager.app.onboarding.ImportBatch
import com.google.api.client.googleapis.javanet.GoogleNetHttpTransport
import com.google.api.client.http.GenericUrl
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream

/**
 * What Google answered. [status] 0: no answer (no network, no credential, not a Google address);
 * [STATUS_TOO_BIG]: the body was over [ONBOARDING_HTTP_MAX_BYTES] and was dropped.
 * [authenticate] is the `WWW-Authenticate` header (Google's challenge, never a token), "" when absent.
 */
data class HttpReply(val status: Int, val body: String, val authenticate: String = "")

/** The only way the Intégration readers reach Google; tests use a fake. */
fun interface OnboardingHttp {
    suspend fun get(url: String): HttpReply
}

/**
 * What a reader gives back: a batch, or a code made of A-Z, 0-9 and `_`, never Google's own text.
 * Callers ask for consent again ([GoogleUserApiAuth.requestScopes]) on `NO_CONSENT` only: `NO_ACCESS` means the
 * signed-in account cannot open the file, and new consent would not change that.
 */
sealed interface ReadResult {
    data class Ok(val batch: ImportBatch) : ReadResult
    data class Failed(val code: String) : ReadResult
}

const val ONBOARDING_HTTP_MAX_BYTES = 20 * 1024 * 1024
const val STATUS_TOO_BIG = -1

/**
 * This device holds no usable Google credential: none stored, or Google refused to refresh it (revoked, expired
 * refresh token). The person must sign in or give consent again on this device; maps to `NO_CONSENT`.
 */
const val STATUS_NO_CREDENTIAL = -2

private val GOOGLE_HOSTS = listOf("https://sheets.googleapis.com/", "https://forms.googleapis.com/")
private const val TIMEOUT_MS = 15_000

/** All of [input] when it holds at most [limit] bytes, null as soon as it holds more. */
fun readLimited(input: InputStream, limit: Int): ByteArray? {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(64 * 1024)
    var total = 0L
    while (true) {
        val n = input.read(buffer)
        if (n < 0) break
        total += n
        if (total > limit) return null
        out.write(buffer, 0, n)
    }
    return out.toByteArray()
}

/**
 * GET as the signed-in user, with the token the desktop sign-in stored. Only the Sheets and Forms APIs are
 * ever called, and the credential is not even loaded for any other address. Redirects are not followed (the
 * credential would be sent again to wherever they point): a 3xx comes back as is. The token never leaves the
 * request and is never logged.
 */
class GoogleUserHttp(private val auth: GoogleUserApiAuth) : OnboardingHttp {
    override suspend fun get(url: String): HttpReply {
        if (GOOGLE_HOSTS.none { url.startsWith(it) }) return NO_ANSWER
        return try {
            withContext(Dispatchers.IO) {
                // Loading the credential reads the token store and may refresh it: off the caller's thread.
                val initializer = auth.requestInitializer() ?: return@withContext NO_CREDENTIAL
                val request = GoogleNetHttpTransport.newTrustedTransport()
                    .createRequestFactory(initializer)
                    .buildGetRequest(GenericUrl(url))
                request.throwExceptionOnExecuteError = false
                request.followRedirects = false
                request.connectTimeout = TIMEOUT_MS
                request.readTimeout = TIMEOUT_MS
                val response = request.execute()
                try {
                    val status = response.statusCode
                    val authenticate = response.headers.authenticate.orEmpty()
                    val length = response.headers.contentLength
                    if (length != null && length > ONBOARDING_HTTP_MAX_BYTES) return@withContext HttpReply(STATUS_TOO_BIG, "")
                    val stream = response.content
                    val bytes = if (stream == null) {
                        ByteArray(0)
                    } else {
                        stream.use { readLimited(it, ONBOARDING_HTTP_MAX_BYTES) } ?: return@withContext HttpReply(STATUS_TOO_BIG, "")
                    }
                    HttpReply(status, String(bytes, response.contentCharset ?: Charsets.UTF_8), authenticate)
                } finally {
                    runCatching { response.disconnect() }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            replyForFailure(e)
        }
    }

    private companion object {
        val NO_ANSWER = HttpReply(0, "")
        val NO_CREDENTIAL = HttpReply(STATUS_NO_CREDENTIAL, "")
    }
}

/**
 * The reply for a call that threw. A refused token refresh (`TokenResponseException`, for example `invalid_grant`
 * after the access was revoked) is this device's credential problem, [STATUS_NO_CREDENTIAL]; anything else is no
 * answer (0, `NETWORK`). Matched by class name along the cause chain, so no OAuth class is needed here.
 */
fun replyForFailure(e: Throwable): HttpReply {
    var current: Throwable? = e
    var depth = 0
    while (current != null && depth < 8) {
        if (current::class.java.simpleName == "TokenResponseException") return HttpReply(STATUS_NO_CREDENTIAL, "")
        current = current.cause
        depth++
    }
    return HttpReply(0, "")
}

private val SCOPE_MARKERS = listOf("ACCESS_TOKEN_SCOPE_INSUFFICIENT", "insufficientPermissions")

/**
 * The code of a refused call. Google's text is only searched for its reason markers, never passed on:
 * 0 `NETWORK`; [STATUS_TOO_BIG] `TOO_BIG`; [STATUS_NO_CREDENTIAL] and 401 (the token itself was refused) `NO_CONSENT`;
 * 403 with `SERVICE_DISABLED` or `accessNotConfigured` `API_DISABLED`; 403 with `ACCESS_TOKEN_SCOPE_INSUFFICIENT` or
 * `insufficientPermissions` in the body, or `insufficient_scope` in `WWW-Authenticate`, `NO_CONSENT` (ask for
 * consent); other 403 `NO_ACCESS`; 404 `NOT_FOUND`;
 * anything else `HTTP_{status}` (3xx: a redirect not followed; 429 and 5xx: try again later).
 */
fun googleErrorCode(reply: HttpReply): String = when {
    reply.status == 0 -> "NETWORK"
    reply.status == STATUS_TOO_BIG -> "TOO_BIG"
    reply.status == STATUS_NO_CREDENTIAL -> "NO_CONSENT"
    reply.status < 0 -> "NETWORK"
    reply.status == 401 -> "NO_CONSENT"
    reply.status == 403 && ("SERVICE_DISABLED" in reply.body || "accessNotConfigured" in reply.body) -> "API_DISABLED"
    reply.status == 403 && (SCOPE_MARKERS.any { it in reply.body } || "insufficient_scope" in reply.authenticate) -> "NO_CONSENT"
    reply.status == 403 -> "NO_ACCESS"
    reply.status == 404 -> "NOT_FOUND"
    else -> "HTTP_${reply.status}"
}

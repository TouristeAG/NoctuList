package com.eventmanager.app.onboarding.workspace

import com.eventmanager.app.data.drive.GoogleUserApiAuth
import com.eventmanager.app.onboarding.google.HttpReply
import com.eventmanager.app.onboarding.google.STATUS_NO_CREDENTIAL
import com.eventmanager.app.onboarding.google.STATUS_TOO_BIG
import com.eventmanager.app.onboarding.google.readLimited
import com.eventmanager.app.onboarding.google.replyForFailure
import com.google.api.client.googleapis.javanet.GoogleNetHttpTransport
import com.google.api.client.http.ByteArrayContent
import com.google.api.client.http.GenericUrl
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val TIMEOUT_MS = 15_000
private const val MAX_BYTES = 1024 * 1024
private val METHODS = setOf("GET", "POST", "PUT")

/** True for the Directory users collection or one of its users, and nothing else. */
internal fun isDirectoryUsersUrl(url: String): Boolean {
    if (!url.startsWith(DIRECTORY_USERS_URL)) return false
    val rest = url.removePrefix(DIRECTORY_USERS_URL)
    if (rest.isEmpty() || rest.startsWith("?")) return true
    if (!rest.startsWith("/")) return false
    val user = rest.drop(1).substringBefore('?')
    return user.isNotEmpty() && '/' !in user && ".." !in user && '#' !in rest
}

/**
 * Calls the Directory API as the signed-in admin, with the token the desktop sign-in stored. Same transport
 * settings as [com.eventmanager.app.onboarding.google.GoogleUserHttp]: only the users endpoint, the credential is
 * not even loaded for any other address, no redirect followed, no exception on an error status, 15 s timeouts,
 * a capped body. Nothing is logged: the bodies carry a password.
 */
class GoogleDirectoryHttp(private val auth: GoogleUserApiAuth) : WorkspaceHttp {
    override suspend fun send(method: String, url: String, body: String?): HttpReply {
        if (method !in METHODS || !isDirectoryUsersUrl(url)) return NO_ANSWER
        return try {
            withContext(Dispatchers.IO) {
                val initializer = auth.requestInitializer() ?: return@withContext NO_CREDENTIAL
                val content = body?.let { ByteArrayContent("application/json; charset=UTF-8", it.toByteArray(Charsets.UTF_8)) }
                val request = GoogleNetHttpTransport.newTrustedTransport()
                    .createRequestFactory(initializer)
                    .buildRequest(method, GenericUrl(url), content)
                request.throwExceptionOnExecuteError = false
                // google-http-client can log whole requests at a verbose log level; these bodies carry a password.
                request.isLoggingEnabled = false
                request.isCurlLoggingEnabled = false
                request.followRedirects = false
                request.connectTimeout = TIMEOUT_MS
                request.readTimeout = TIMEOUT_MS
                val response = request.execute()
                try {
                    val status = response.statusCode
                    val authenticate = response.headers.authenticate.orEmpty()
                    val length = response.headers.contentLength
                    if (length != null && length > MAX_BYTES) return@withContext HttpReply(STATUS_TOO_BIG, "")
                    val stream = response.content
                    val bytes = if (stream == null) {
                        ByteArray(0)
                    } else {
                        stream.use { readLimited(it, MAX_BYTES) } ?: return@withContext HttpReply(STATUS_TOO_BIG, "")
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

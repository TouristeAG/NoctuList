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

/** One path segment: a percent-encoded key, nothing that could climb or end the path. */
private fun isKey(segment: String): Boolean =
    segment.isNotEmpty() && '/' !in segment && '?' !in segment && '#' !in segment && ".." !in segment && segment != "."

/** True for the Directory users collection or one of its users, and nothing else. */
internal fun isDirectoryUsersUrl(url: String): Boolean {
    if (!url.startsWith(DIRECTORY_USERS_URL)) return false
    val rest = url.removePrefix(DIRECTORY_USERS_URL)
    if (rest.isEmpty() || rest.startsWith("?")) return '#' !in rest
    if (!rest.startsWith("/")) return false
    val user = rest.drop(1).substringBefore('?')
    return user.isNotEmpty() && '/' !in user && ".." !in user && '#' !in rest
}

/**
 * The only calls this app makes to the Directory API, each with its one method: the users (read, create, new
 * password), a user's photo (PUT), the list of the customer's groups (GET), adding a member to a group (POST, no
 * query), and the list of the customer's organisational units (GET). Nothing that deletes or suspends.
 */
fun isAllowedDirectoryCall(method: String, url: String): Boolean {
    if (method !in METHODS || '#' in url || !url.startsWith("$DIRECTORY_URL/")) return false
    val path = url.removePrefix("$DIRECTORY_URL/").substringBefore('?')
    val query = url.substringAfter('?', missingDelimiterValue = "")
    val hasQuery = '?' in url
    val parts = path.split('/')
    return when {
        parts.size == 4 && parts[0] == "users" && parts[2] == "photos" && parts[3] == "thumbnail" ->
            method == "PUT" && isKey(parts[1]) && !hasQuery
        parts[0] == "users" -> isDirectoryUsersUrl(url)
        parts == listOf("groups") -> method == "GET" && (query == "customer=my_customer" || query.startsWith("customer=my_customer&"))
        parts.size == 3 && parts[0] == "groups" && parts[2] == "members" -> method == "POST" && isKey(parts[1]) && !hasQuery
        parts == listOf("customer", "my_customer", "orgunits") -> method == "GET"
        else -> false
    }
}

/**
 * Calls the Directory API as the signed-in admin, with the token the desktop sign-in stored. Same transport
 * settings as [com.eventmanager.app.onboarding.google.GoogleUserHttp]: only [isAllowedDirectoryCall], the credential is
 * not even loaded for any other address, no redirect followed, no exception on an error status, 15 s timeouts,
 * a capped body. Nothing is logged: the bodies carry a password.
 */
class GoogleDirectoryHttp(private val auth: GoogleUserApiAuth) : WorkspaceHttp {
    override suspend fun send(method: String, url: String, body: String?): HttpReply {
        if (!isAllowedDirectoryCall(method, url)) return NO_ANSWER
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

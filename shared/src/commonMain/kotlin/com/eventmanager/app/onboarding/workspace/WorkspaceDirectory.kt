package com.eventmanager.app.onboarding.workspace

import com.eventmanager.app.onboarding.google.HttpReply
import com.eventmanager.app.onboarding.google.googleErrorCode
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.net.URLEncoder
import java.time.Instant

/** The only way the Workspace actions reach Google; tests use a fake. [body] is JSON, or null for a GET. */
fun interface WorkspaceHttp {
    suspend fun send(method: String, url: String, body: String?): HttpReply
}

enum class DirectoryError { NO_CONSENT, NOT_ADMIN, TAKEN, DOMAIN, LICENSES, API_DISABLED, NETWORK, NOT_FOUND, FAILED }

sealed interface DirectoryResult<out T> {
    data class Ok<T>(val value: T) : DirectoryResult<T>
    data class Failed(val error: DirectoryError, val status: Int) : DirectoryResult<Nothing>
}

/** A user to create. [toString] leaves the password out, so it can never be printed. */
data class NewWorkspaceUser(
    val email: String,
    val firstName: String,
    val lastName: String,
    val password: String,
    val recoveryEmail: String,
) {
    override fun toString(): String = "NewWorkspaceUser(password=***)"
}

/** [lastLoginMillis] 0 when the person never signed in. */
data class WorkspaceUserInfo(val lastLoginMillis: Long, val mustChangePassword: Boolean)

const val DIRECTORY_USERS_URL = "https://admin.googleapis.com/admin/directory/v1/users"

/** The Admin SDK Directory calls this part needs, as the signed-in admin. Logs nothing. */
class WorkspaceDirectory(private val http: WorkspaceHttp) {

    suspend fun insert(user: NewWorkspaceUser): DirectoryResult<Unit> {
        val body = buildJsonObject {
            put("primaryEmail", user.email.trim())
            putJsonObject("name") {
                put("givenName", user.firstName.trim())
                put("familyName", user.lastName.trim())
            }
            put("password", user.password)
            put("changePasswordAtNextLogin", true)
            if (user.recoveryEmail.isNotBlank()) put("recoveryEmail", user.recoveryEmail.trim())
        }.toString()
        return unit(http.send("POST", DIRECTORY_USERS_URL, body))
    }

    suspend fun get(email: String): DirectoryResult<WorkspaceUserInfo> {
        val reply = http.send("GET", "${userUrl(email)}?fields=lastLoginTime,changePasswordAtNextLogin", null)
        if (reply.status !in 200..299) return DirectoryResult.Failed(directoryError(reply), reply.status)
        val info = parseUserInfo(reply.body) ?: return DirectoryResult.Failed(DirectoryError.FAILED, reply.status)
        return DirectoryResult.Ok(info)
    }

    suspend fun resetPassword(email: String, password: String): DirectoryResult<Unit> {
        val body = buildJsonObject {
            put("password", password)
            put("changePasswordAtNextLogin", true)
        }.toString()
        return unit(http.send("PUT", userUrl(email), body))
    }

    /** The first of `local2@domain` .. `local9@domain` that Google does not know; null when all exist or a call fails. */
    suspend fun nextFree(address: String): String? {
        val clean = address.trim()
        if (clean.count { it == '@' } != 1) return null
        val local = clean.substringBefore('@')
        val domain = clean.substringAfter('@')
        if (local.isEmpty() || domain.isEmpty()) return null
        for (n in 2..9) {
            val candidate = "$local$n@$domain"
            when (val result = get(candidate)) {
                is DirectoryResult.Ok -> continue
                is DirectoryResult.Failed -> return if (result.error == DirectoryError.NOT_FOUND) candidate else null
            }
        }
        return null
    }

    private fun unit(reply: HttpReply): DirectoryResult<Unit> =
        if (reply.status in 200..299) DirectoryResult.Ok(Unit) else DirectoryResult.Failed(directoryError(reply), reply.status)

    private fun userUrl(email: String): String =
        "$DIRECTORY_USERS_URL/" + URLEncoder.encode(email.trim(), Charsets.UTF_8).replace("+", "%20")
}

/** "1970-01-01T00:00:00.000Z" (never signed in), a missing or an unreadable time all give 0. */
internal fun parseUserInfo(body: String): WorkspaceUserInfo? {
    val json = try {
        Json.parseToJsonElement(body) as? JsonObject
    } catch (e: Exception) {
        null
    } ?: return null
    val login = (json["lastLoginTime"] as? JsonPrimitive)?.takeIf { it.isString }?.content
    val millis = login?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() } ?: 0L
    val mustChange = (json["changePasswordAtNextLogin"] as? JsonPrimitive)?.booleanOrNull ?: false
    return WorkspaceUserInfo(lastLoginMillis = millis.coerceAtLeast(0L), mustChangePassword = mustChange)
}

private val LICENSE_MARKERS = listOf("licen", "user limit")
private const val NOT_ADMIN_MARKER = "not authorized to access this resource"

/**
 * The error of a refused Directory call. Google's text is only searched for markers, never passed on; the
 * licence and domain texts are matched loosely (to confirm on a real Workspace).
 */
fun directoryError(reply: HttpReply): DirectoryError {
    val body = reply.body.lowercase()
    val code = googleErrorCode(reply)
    return when {
        code == "NETWORK" -> DirectoryError.NETWORK
        code == "NO_CONSENT" -> DirectoryError.NO_CONSENT
        code == "API_DISABLED" -> DirectoryError.API_DISABLED
        reply.status == 409 -> DirectoryError.TAKEN
        LICENSE_MARKERS.any { it in body } -> DirectoryError.LICENSES
        (reply.status == 400 || reply.status == 404) && "domain" in body -> DirectoryError.DOMAIN
        reply.status == 403 && NOT_ADMIN_MARKER in body -> DirectoryError.NOT_ADMIN
        reply.status == 404 -> DirectoryError.NOT_FOUND
        else -> DirectoryError.FAILED
    }
}

package com.eventmanager.app.onboarding.workspace

import com.eventmanager.app.onboarding.google.HttpReply
import com.eventmanager.app.onboarding.google.STATUS_NO_CREDENTIAL
import com.eventmanager.app.onboarding.google.googleErrorCode
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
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

/**
 * [INVALID]: Google refuses the address itself ("Invalid Input: primary_user_email"). [BUSY]: Google's rate or quota
 * limit, to try again a moment later.
 */
enum class DirectoryError { NO_CONSENT, NOT_ADMIN, TAKEN, DOMAIN, INVALID, LICENSES, API_DISABLED, NETWORK, NOT_FOUND, BUSY, FAILED }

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

/**
 * What [WorkspaceDirectory.get] reads of an account. [lastLoginMillis] is 0 when the person never signed in and -1
 * when Google gave no readable time. [creationMillis] is 0 when unknown. A missing admin flag is read as an admin,
 * so an answer without it never lets a password be reset. [recoveryEmail] is the personal address given at the
 * creation, "" when there is none.
 */
data class WorkspaceUserInfo(
    val lastLoginMillis: Long,
    val mustChangePassword: Boolean,
    val isAdmin: Boolean = false,
    val isDelegatedAdmin: Boolean = false,
    val creationMillis: Long = 0L,
    val primaryEmail: String = "",
    val recoveryEmail: String = "",
)

const val DIRECTORY_USERS_URL = "https://admin.googleapis.com/admin/directory/v1/users"

/** The fields [WorkspaceDirectory.get] asks for, and nothing else. */
internal const val USER_FIELDS = "primaryEmail,lastLoginTime,changePasswordAtNextLogin,isAdmin,isDelegatedAdmin,creationTime,recoveryEmail"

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
        val reply = http.send("POST", DIRECTORY_USERS_URL, body)
        val result = unit(reply)
        // On a creation, a 404 can only be about the domain or the customer, never about the new user.
        if (result is DirectoryResult.Failed && result.error == DirectoryError.NOT_FOUND) {
            val domain = DOMAIN_MESSAGE.containsMatchIn(googleErrorOf(reply).message)
            return DirectoryResult.Failed(if (domain) DirectoryError.DOMAIN else DirectoryError.FAILED, result.status)
        }
        return result
    }

    suspend fun get(email: String): DirectoryResult<WorkspaceUserInfo> {
        val reply = http.send("GET", "${userUrl(email)}?fields=$USER_FIELDS", null)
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

    /**
     * The first of `local{after+1}@domain` .. `local9@domain` that Google does not know; null when all exist, when
     * [after] is 9 or more, or when a call fails. [after] is the number of the last suggestion Google refused (a
     * group or an alias is unknown to `users.get` but taken for `users.insert`), so the search moves past it.
     */
    suspend fun nextFree(address: String, after: Int = 1): String? {
        val clean = address.trim()
        if (clean.count { it == '@' } != 1) return null
        val local = clean.substringBefore('@')
        val domain = clean.substringAfter('@')
        if (local.isEmpty() || domain.isEmpty()) return null
        for (n in maxOf(2, after + 1)..9) {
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

/**
 * "1970-01-01T00:00:00.000Z" is a person who never signed in (0); a missing or unreadable login time is -1, so it
 * is never taken for "never signed in". A missing `isAdmin` or `isDelegatedAdmin` reads as true.
 */
internal fun parseUserInfo(body: String): WorkspaceUserInfo? {
    val json = try {
        Json.parseToJsonElement(body) as? JsonObject
    } catch (e: Exception) {
        null
    } ?: return null
    fun time(key: String): Long? = (json[key] as? JsonPrimitive)?.takeIf { it.isString }?.content
        ?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() }
    fun flag(key: String): Boolean? = (json[key] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull
    val login = time("lastLoginTime")?.takeIf { it >= 0L } ?: -1L
    return WorkspaceUserInfo(
        lastLoginMillis = login,
        mustChangePassword = flag("changePasswordAtNextLogin") ?: false,
        isAdmin = flag("isAdmin") ?: true,
        isDelegatedAdmin = flag("isDelegatedAdmin") ?: true,
        creationMillis = time("creationTime")?.coerceAtLeast(0L) ?: 0L,
        primaryEmail = (json["primaryEmail"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim().orEmpty(),
        recoveryEmail = (json["recoveryEmail"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim().orEmpty(),
    )
}

/** What Google's error body says: `error.message` and every `reason` of `error.errors[]` and `error.details[]`. */
internal data class GoogleError(val message: String, val reasons: Set<String>)

/** Reads Google's JSON error; a body that is not one gives its own text as the message and no reason. */
internal fun googleErrorOf(reply: HttpReply): GoogleError {
    val error = try {
        (Json.parseToJsonElement(reply.body) as? JsonObject)?.get("error") as? JsonObject
    } catch (e: Exception) {
        null
    } ?: return GoogleError(reply.body.take(500), emptySet())
    val message = (error["message"] as? JsonPrimitive)?.takeIf { it.isString }?.content.orEmpty()
    val reasons = listOf("errors", "details").flatMap { key ->
        (error[key] as? JsonArray).orEmpty().mapNotNull { item ->
            ((item as? JsonObject)?.get("reason") as? JsonPrimitive)?.takeIf { it.isString }?.content
        }
    }.toSet()
    return GoogleError(message, reasons)
}

private val DOMAIN_MESSAGE = Regex("""domain (name )?(not found|does not exist|is not verified|not verified)|invalid domain|unknown domain""", RegexOption.IGNORE_CASE)
private val LICENSE_MESSAGE = Regex("""licen[cs]e|user limit""", RegexOption.IGNORE_CASE)
private val SCOPE_REASONS = setOf("insufficientPermissions", "ACCESS_TOKEN_SCOPE_INSUFFICIENT")
private val API_REASONS = setOf("accessNotConfigured", "SERVICE_DISABLED")
private val BUSY_REASONS = setOf("rateLimitExceeded", "userRateLimitExceeded", "quotaExceeded")

/**
 * The error of a refused Directory call, read from Google's JSON error (`error.code`, `error.message`, the
 * `reason`s). Every Google body carries `"domain": "global"`, so the word "domain" alone means nothing; only a
 * message about a domain gives DOMAIN. Google's text is never passed on. The licence and domain messages are
 * matched loosely (to confirm on a real Workspace).
 */
fun directoryError(reply: HttpReply): DirectoryError {
    when (googleErrorCode(reply)) {
        "NETWORK" -> return DirectoryError.NETWORK
        "TOO_BIG" -> return DirectoryError.FAILED
    }
    if (reply.status == STATUS_NO_CREDENTIAL) return DirectoryError.NO_CONSENT
    val error = googleErrorOf(reply)
    val status = reply.status
    return when {
        status == 404 -> DirectoryError.NOT_FOUND
        status == 409 || "duplicate" in error.reasons -> DirectoryError.TAKEN
        error.reasons.any { it in API_REASONS } -> DirectoryError.API_DISABLED
        status == 429 || (status == 403 && error.reasons.any { it in BUSY_REASONS }) -> DirectoryError.BUSY
        status == 401 || error.reasons.any { it in SCOPE_REASONS } || "insufficient_scope" in reply.authenticate ->
            DirectoryError.NO_CONSENT
        status == 412 || "limitExceeded" in error.reasons || LICENSE_MESSAGE.containsMatchIn(error.message) -> DirectoryError.LICENSES
        status == 403 -> DirectoryError.NOT_ADMIN
        status == 400 && DOMAIN_MESSAGE.containsMatchIn(error.message) -> DirectoryError.DOMAIN
        status == 400 && ("invalid" in error.reasons || error.message.startsWith("Invalid Input", ignoreCase = true)) ->
            DirectoryError.INVALID
        else -> DirectoryError.FAILED
    }
}

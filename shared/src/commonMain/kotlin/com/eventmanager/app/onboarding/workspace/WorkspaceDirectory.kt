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
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.net.URLEncoder
import java.time.Instant
import java.util.Base64

/** The only way the Workspace actions reach Google; tests use a fake. [body] is JSON, or null for a GET. */
fun interface WorkspaceHttp {
    suspend fun send(method: String, url: String, body: String?): HttpReply
}

/**
 * [INVALID]: Google refuses the address itself ("Invalid Input: primary_user_email"). [BUSY]: Google's rate or quota
 * limit, to try again a moment later. [ORG_UNIT]: the organisational unit asked for does not exist.
 */
enum class DirectoryError { NO_CONSENT, NOT_ADMIN, TAKEN, DOMAIN, INVALID, ORG_UNIT, LICENSES, API_DISABLED, NETWORK, NOT_FOUND, BUSY, FAILED }

sealed interface DirectoryResult<out T> {
    data class Ok<T>(val value: T) : DirectoryResult<T>
    data class Failed(val error: DirectoryError, val status: Int) : DirectoryResult<Nothing>
}

/**
 * A user to create. [toString] leaves the password out, so it can never be printed. The others are sent only when
 * not blank: [orgUnitPath] the unit ("/" the root), [phone] a line of `phones[]`, [recoveryPhone] in E.164
 * ([recoveryPhoneOf]). A card has no function field, so no `organizations[]` is ever sent.
 */
data class NewWorkspaceUser(
    val email: String,
    val firstName: String,
    val lastName: String,
    val password: String,
    val recoveryEmail: String,
    val orgUnitPath: String = "",
    val phone: String = "",
    val recoveryPhone: String = "",
) {
    override fun toString(): String = "NewWorkspaceUser(password=***)"

    /** The details taken from the card, which Google may refuse without the account being at fault. */
    val hasCardDetails: Boolean get() = phone.isNotBlank() || recoveryPhone.isNotBlank()

    fun withoutCardDetails(): NewWorkspaceUser = copy(phone = "", recoveryPhone = "")
}

/** The longest first or last name Google takes (`name.givenName`, `name.familyName`). */
const val WORKSPACE_NAME_MAX = 60

/** True when Google can take [firstName] and [lastName] as they are: both filled, neither longer than it allows. */
fun workspaceNamesUsable(firstName: String, lastName: String): Boolean {
    val first = firstName.trim()
    val last = lastName.trim()
    return first.isNotEmpty() && last.isNotEmpty() && first.length <= WORKSPACE_NAME_MAX && last.length <= WORKSPACE_NAME_MAX
}

/** A Google group: its address and its name (the address when Google gives no name). */
data class WorkspaceGroup(val email: String, val name: String)

/**
 * The groups [WorkspaceDirectory.listGroups] read, as a plain list; [truncated] when the reading stopped at its page
 * limit before Google's last page, so the screens can say the list is not whole. Equal to any list with the same groups.
 */
class WorkspaceGroups(private val items: List<WorkspaceGroup>, val truncated: Boolean = false) : List<WorkspaceGroup> by items {
    override fun equals(other: Any?): Boolean = items == other
    override fun hashCode(): Int = items.hashCode()
    override fun toString(): String = "WorkspaceGroups(size=${items.size}, truncated=$truncated)"
}

/** An organisational unit: its path ("/" the root) and its name ("" for the root). */
data class WorkspaceOrgUnit(val path: String, val name: String)

/** Adding a member: [Added] also when the person already was one; [Gone] when the group does not exist. */
sealed interface MemberResult {
    data object Added : MemberResult
    data object Gone : MemberResult
    data class Failed(val error: DirectoryError, val status: Int) : MemberResult
}

/**
 * What [WorkspaceDirectory.get] reads of an account. [lastLoginMillis] is 0 when the person never signed in and -1
 * when Google gave no readable time. [creationMillis] is 0 when unknown. [adminKnown] is false when Google left out
 * `isAdmin` or `isDelegatedAdmin`: then [isAdmin] and [isDelegatedAdmin] say nothing and the account is acted on by
 * no one ([NotResettableReason.ROLE_UNKNOWN]). [recoveryEmail] is the personal address given at the creation, ""
 * when there is none. [givenName] and [familyName] as Google holds them.
 */
data class WorkspaceUserInfo(
    val lastLoginMillis: Long,
    val mustChangePassword: Boolean,
    val isAdmin: Boolean = false,
    val isDelegatedAdmin: Boolean = false,
    val creationMillis: Long = 0L,
    val primaryEmail: String = "",
    val recoveryEmail: String = "",
    val adminKnown: Boolean = true,
    val givenName: String = "",
    val familyName: String = "",
)

const val DIRECTORY_URL = "https://admin.googleapis.com/admin/directory/v1"
const val DIRECTORY_USERS_URL = "$DIRECTORY_URL/users"

/** Groups read per page, Google's maximum. */
private const val GROUPS_PAGE = 200

/** Pages read at most: 10 000 groups, far more than an association has; the list stops there. */
private const val GROUPS_PAGES = 50

/** The largest photo sent; Google keeps a small thumbnail of it anyway. */
internal const val MAX_PHOTO_BYTES = 2_000_000

/** The fields [WorkspaceDirectory.get] asks for, and nothing else. */
internal const val USER_FIELDS = "primaryEmail,lastLoginTime,changePasswordAtNextLogin,isAdmin,isDelegatedAdmin,creationTime,recoveryEmail,name"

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
            if (user.orgUnitPath.isNotBlank()) put("orgUnitPath", user.orgUnitPath.trim())
            if (user.recoveryPhone.isNotBlank()) put("recoveryPhone", user.recoveryPhone.trim())
            if (user.phone.isNotBlank()) {
                putJsonArray("phones") {
                    addJsonObject {
                        put("value", user.phone.trim())
                        put("type", "mobile")
                    }
                }
            }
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

    /**
     * Every group of the Workspace, page by page, in Google's order; at most [GROUPS_PAGES] pages, and then the
     * list says it is [WorkspaceGroups.truncated].
     */
    suspend fun listGroups(): DirectoryResult<List<WorkspaceGroup>> {
        val groups = mutableListOf<WorkspaceGroup>()
        var token: String? = null
        repeat(GROUPS_PAGES) {
            val page = token?.let { "&pageToken=" + encode(it) }.orEmpty()
            val reply = http.send("GET", "$DIRECTORY_URL/groups?customer=my_customer&maxResults=$GROUPS_PAGE$page", null)
            if (reply.status !in 200..299) return DirectoryResult.Failed(directoryError(reply), reply.status)
            val json = parseObject(reply.body) ?: return DirectoryResult.Failed(DirectoryError.FAILED, reply.status)
            (json["groups"] as? JsonArray).orEmpty().forEach { item ->
                val group = item as? JsonObject ?: return@forEach
                val email = group.text("email")
                if (email.isNotEmpty()) groups += WorkspaceGroup(email, group.text("name").ifEmpty { email })
            }
            token = json.text("nextPageToken").ifEmpty { null }
            if (token == null) return DirectoryResult.Ok(WorkspaceGroups(groups))
        }
        return DirectoryResult.Ok(WorkspaceGroups(groups, truncated = true))
    }

    /** Every organisational unit, the root "/" first, then by path. */
    suspend fun listOrgUnits(): DirectoryResult<List<WorkspaceOrgUnit>> {
        val reply = http.send("GET", "$DIRECTORY_URL/customer/my_customer/orgunits?type=all", null)
        if (reply.status !in 200..299) return DirectoryResult.Failed(directoryError(reply), reply.status)
        val json = parseObject(reply.body) ?: return DirectoryResult.Failed(DirectoryError.FAILED, reply.status)
        val units = (json["organizationUnits"] as? JsonArray).orEmpty().mapNotNull { item ->
            val unit = item as? JsonObject ?: return@mapNotNull null
            val path = unit.text("orgUnitPath")
            if (!path.startsWith("/") || path == "/") null else WorkspaceOrgUnit(path, unit.text("name"))
        }.distinctBy { it.path }.sortedBy { it.path.lowercase() }
        return DirectoryResult.Ok(listOf(WorkspaceOrgUnit("/", "")) + units)
    }

    /** Adds [user] to [group] as a plain member. Nothing else about the group is changed. */
    suspend fun addMember(group: String, user: String): MemberResult {
        val body = buildJsonObject {
            put("email", user.trim())
            put("role", "MEMBER")
        }.toString()
        val reply = http.send("POST", "$DIRECTORY_URL/groups/${encode(group.trim())}/members", body)
        if (reply.status in 200..299) return MemberResult.Added
        val error = directoryError(reply)
        if (error == DirectoryError.TAKEN) return MemberResult.Added
        if (reply.status == 404 && GROUP_KEY.containsMatchIn(googleErrorOf(reply).message)) return MemberResult.Gone
        return MemberResult.Failed(error, reply.status)
    }

    /**
     * Puts [bytes] (a JPEG or a PNG of at most [MAX_PHOTO_BYTES]) as [email]'s photo, in web-safe base64. Anything
     * else is refused as [DirectoryError.INVALID] without a call.
     */
    suspend fun setPhoto(email: String, bytes: ByteArray): DirectoryResult<Unit> {
        val mime = photoMimeType(bytes)
        if (mime == null || bytes.size > MAX_PHOTO_BYTES) return DirectoryResult.Failed(DirectoryError.INVALID, 0)
        val body = buildJsonObject {
            put("photoData", Base64.getUrlEncoder().encodeToString(bytes))
            put("mimeType", mime)
        }.toString()
        return unit(http.send("PUT", "${userUrl(email)}/photos/thumbnail", body))
    }

    private fun unit(reply: HttpReply): DirectoryResult<Unit> =
        if (reply.status in 200..299) DirectoryResult.Ok(Unit) else DirectoryResult.Failed(directoryError(reply), reply.status)

    private fun userUrl(email: String): String = "$DIRECTORY_USERS_URL/" + encode(email.trim())

    private fun encode(value: String): String = URLEncoder.encode(value, Charsets.UTF_8).replace("+", "%20")
}

private val GROUP_KEY = Regex("""groupKey""", RegexOption.IGNORE_CASE)

private fun parseObject(body: String): JsonObject? = try {
    Json.parseToJsonElement(body) as? JsonObject
} catch (e: Exception) {
    null
}

private fun JsonObject.text(key: String): String = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim().orEmpty()

/** "JPEG" or "PNG" from the first bytes, else null: the only formats the app's photos come in. */
fun photoMimeType(bytes: ByteArray): String? {
    fun at(i: Int) = bytes.getOrNull(i)?.toInt()?.and(0xFF)
    return when {
        at(0) == 0xFF && at(1) == 0xD8 && at(2) == 0xFF -> "JPEG"
        at(0) == 0x89 && at(1) == 0x50 && at(2) == 0x4E && at(3) == 0x47 -> "PNG"
        else -> null
    }
}

private val PHONE_CHARS = Regex("""[0-9 +()./\-]+""")

/** [raw] trimmed when it looks like a phone number (6 to 20 digits, phone characters only), else null. */
fun phoneForDirectory(raw: String): String? {
    val value = raw.trim()
    if (value.isEmpty() || value.length > 40 || !PHONE_CHARS.matches(value)) return null
    val digits = value.count { it.isDigit() }
    return value.takeIf { digits in 6..20 }
}

/**
 * [raw] in E.164 (`+41791234567`), only when it is clearly one: the number starts with `+` or `00`, and right after
 * its country code (read with the ITU plan, [countryCodeLength]) comes no 0. A national number (`079 123 45 67`
 * could be Swiss or French), a trunk 0 kept after the country code (`+41 079…`, `+410791234567`), letters, or a
 * length E.164 does not allow give null; the number then only goes in `phones[]`. `(0)` after the country code is
 * the usual way to write the trunk 0 and is dropped.
 */
fun recoveryPhoneOf(raw: String): String? {
    val value = phoneForDirectory(raw)?.replace("(0)", " ") ?: return null
    if ('(' in value || ')' in value || value.count { it == '+' } > 1) return null
    val rest = when {
        value.startsWith("+") -> value.drop(1)
        value.startsWith("00") -> value.drop(2)
        else -> return null
    }.trim()
    // "+41 079 …": the group after the country code starts with the trunk 0, which E.164 leaves out.
    val tokens = rest.split(' ', '.', '-', '/').filter { it.isNotEmpty() }
    if (tokens.size > 1 && tokens[0].length <= 3 && tokens[1].startsWith("0")) return null
    val digits = rest.filter { it.isDigit() }
    if (digits.length !in 8..15 || digits.startsWith("0")) return null
    val code = countryCodeLength(digits)
    // The national number never starts with 0 in E.164: "+410791234567" is "+41" and a trunk 0.
    if (digits.length - code < 4 || digits[code] == '0') return null
    return "+$digits"
}

/** The two-digit country codes of the ITU plan; 1 and 7 have one digit, every other code three. */
private val TWO_DIGIT_CODES = setOf(
    "20", "27", "30", "31", "32", "33", "34", "36", "39", "40", "41", "43", "44", "45", "46", "47", "48", "49",
    "51", "52", "53", "54", "55", "56", "57", "58", "60", "61", "62", "63", "64", "65", "66", "81", "82", "84",
    "86", "90", "91", "92", "93", "94", "95", "98",
)

/** How many of [digits]' first digits are the country code. */
private fun countryCodeLength(digits: String): Int = when {
    digits.startsWith("1") || digits.startsWith("7") -> 1
    digits.take(2) in TWO_DIGIT_CODES -> 2
    else -> 3
}

/**
 * "1970-01-01T00:00:00.000Z" is a person who never signed in (0); a missing or unreadable login time is -1, so it
 * is never taken for "never signed in". A missing `isAdmin` or `isDelegatedAdmin` is "unknown" ([WorkspaceUserInfo.adminKnown]).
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
    val admin = flag("isAdmin")
    val delegated = flag("isDelegatedAdmin")
    val name = json["name"] as? JsonObject
    return WorkspaceUserInfo(
        lastLoginMillis = login,
        mustChangePassword = flag("changePasswordAtNextLogin") ?: false,
        // Decided: a flag Google left out is unknown, read neither as "administrator" nor as "not one".
        isAdmin = admin ?: false,
        isDelegatedAdmin = delegated ?: false,
        creationMillis = time("creationTime")?.coerceAtLeast(0L) ?: 0L,
        primaryEmail = (json["primaryEmail"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim().orEmpty(),
        recoveryEmail = (json["recoveryEmail"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim().orEmpty(),
        adminKnown = admin != null && delegated != null,
        givenName = name?.text("givenName").orEmpty(),
        familyName = name?.text("familyName").orEmpty(),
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
private val ORG_UNIT_MESSAGE = Regex("""INVALID_OU_ID|org(anization(al)?)? ?unit""", RegexOption.IGNORE_CASE)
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
        (status == 400 || status == 404) && ORG_UNIT_MESSAGE.containsMatchIn(error.message) -> DirectoryError.ORG_UNIT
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

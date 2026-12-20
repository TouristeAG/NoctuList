package com.eventmanager.app.onboarding.workspace

import com.eventmanager.app.data.remote.InstitutionGoogleWebOAuth
import com.eventmanager.app.onboarding.google.HttpReply
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.io.File
import java.net.URLDecoder
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.Instant
import java.util.Base64

/** The two files of a simulation; the tests keep them in memory. */
interface SimulationStore {
    /** The scenario's text, null when there is none. */
    fun readScenario(): String?
    fun readState(): String?
    fun writeState(text: String)

    /** Forgets everything the app's calls changed: the simulated Workspace is as its scenario says again. */
    fun clearState()
}

/**
 * The scenario file and the state file next to it. Without a scenario file, [defaultScenario] (the built-in one)
 * is used; a scenario file that exists but cannot be read gives no scenario, as before.
 */
class FileSimulationStore(scenarioFile: File, private val defaultScenario: () -> String? = { null }) : SimulationStore {
    private val scenario = scenarioFile.absoluteFile
    val stateFile: File = File(scenario.parentFile, SIMULATION_STATE_FILE)

    override fun readScenario(): String? =
        if (scenario.exists()) {
            runCatching { scenario.takeIf { it.isFile }?.readText(Charsets.UTF_8) }.getOrNull()
        } else {
            defaultScenario()
        }

    override fun readState(): String? = runCatching { stateFile.takeIf { it.isFile }?.readText(Charsets.UTF_8) }.getOrNull()

    override fun clearState() {
        stateFile.delete()
    }

    override fun writeState(text: String) {
        stateFile.parentFile?.mkdirs()
        val tmp = File(stateFile.parentFile, "$SIMULATION_STATE_FILE.tmp")
        tmp.writeText(text, Charsets.UTF_8)
        try {
            Files.move(tmp.toPath(), stateFile.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (e: Exception) {
            Files.move(tmp.toPath(), stateFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }
}

/**
 * An account of the simulated Workspace. Never a password: only that one was set ([passwordSet]) and whether it
 * must be changed at the next sign-in. [lastLoginMillis] is 0 while the person never signed in.
 */
internal data class SimulatedUser(
    val email: String,
    val firstName: String,
    val lastName: String,
    val recoveryEmail: String,
    val orgUnitPath: String,
    val creationMillis: Long,
    val lastLoginMillis: Long,
    val passwordSet: Boolean,
    val mustChangePassword: Boolean,
    val isAdmin: Boolean = false,
    val isDelegatedAdmin: Boolean = false,
    val photo: Boolean = false,
    val phone: String = "",
    val recoveryPhone: String = "",
    val aliases: List<String> = emptyList(),
)

/**
 * What changed since the scenario: the accounts created or touched (a seed account is copied here on its first
 * change), the members added, the failures of [SimulationSwitches.flakyGroups] already used, the consent given.
 */
internal data class SimulationState(
    val users: List<SimulatedUser> = emptyList(),
    val members: Map<String, List<String>> = emptyMap(),
    val flakyUsed: Map<String, Int> = emptyMap(),
    val consent: WorkspaceConsent? = null,
    /** The groups ticked by default and the unit of a new account, kept here so nothing fake reaches the organisation. */
    val defaultGroups: List<WorkspaceGroup>? = null,
    val defaultOrgUnit: String? = null,
)

/**
 * A Google Workspace that lives on this computer while « Workspace fictif » is on: the scenario (the owner's file,
 * else the built-in one) and the state the app's calls change. Its [http] answers the Admin SDK Directory calls the app makes, with
 * Google's status codes and JSON bodies, so every real path of [WorkspaceDirectory] and [WorkspaceAccountActions]
 * runs unchanged; nothing reaches the network. [log] gets the call and its status only.
 */
class WorkspaceSimulation(
    private val store: SimulationStore,
    private val now: () -> Long = System::currentTimeMillis,
    private val pause: suspend (Long) -> Unit = { delay(it) },
    private val log: (String) -> Unit = {},
) {
    private val lock = Any()

    val http: WorkspaceHttp = WorkspaceHttp { method, url, body -> answer(method, url, body) }

    /** The scenario as it is in its file now; null when the file is gone or unreadable. */
    fun scenario(): SimulationScenario? = store.readScenario()?.let(::parseSimulationScenario)

    /** How the welcome mail is handled; never a real mail when the scenario cannot be read. */
    fun mail(): SimulatedMail = scenario()?.mail ?: SimulatedMail.SIMULATED

    /** The scopes the simulated Google sign-in holds: what « Autoriser Google » gave, else the scenario's start. */
    fun grantedScopes(): Set<String> {
        val scenario = scenario() ?: return emptySet()
        val level = synchronized(lock) { loadState().consent } ?: scenario.consent
        return scopesOf(level)
    }

    /** The simulated consent page. True when the admin "accepted"; the level is kept in the state. */
    fun requestConsent(): Boolean {
        val scenario = scenario() ?: return false
        val level = when (scenario.consentAnswer) {
            SimulatedConsentAnswer.DENIED -> return false.also { log("consent denied") }
            SimulatedConsentAnswer.ACCOUNTS_ONLY -> WorkspaceConsent.ACCOUNTS_ONLY
            SimulatedConsentAnswer.FULL -> WorkspaceConsent.FULL
        }
        synchronized(lock) { saveState(loadState().copy(consent = level)) }
        log("consent $level")
        return true
    }

    /**
     * The person behind [address] signs in for the first time and chooses their password, as they would at Google.
     * False when the simulated Workspace has no such account.
     */
    fun markSignedIn(address: String): Boolean {
        val scenario = scenario() ?: return false
        val key = address.trim().lowercase()
        val done = synchronized(lock) {
            val state = loadState()
            val user = directory(scenario, state).firstOrNull { it.email == key } ?: return@synchronized false
            saveState(state.withUser(user.copy(lastLoginMillis = now(), mustChangePassword = false)))
            true
        }
        log("sign-in ${if (done) "ok" else "unknown"}")
        return done
    }

    /** The Google account the simulated consent stands for: the scenario's first administrator, else admin@ its domain. */
    fun adminAccount(): String? {
        val scenario = scenario() ?: return null
        return scenario.users.firstOrNull { it.admin }?.email ?: scenario.domains.firstOrNull()?.let { "admin@$it" }
    }

    /** The groups ticked by default in this simulation; null while none was saved here. */
    fun defaultGroups(): List<WorkspaceGroup>? = synchronized(lock) { loadState().defaultGroups }

    fun setDefaultGroups(groups: List<WorkspaceGroup>) = synchronized(lock) { saveState(loadState().copy(defaultGroups = groups)) }

    /** The unit of a new account in this simulation, "/" the root; null while none was saved here. */
    fun defaultOrgUnit(): String? = synchronized(lock) { loadState().defaultOrgUnit }

    fun setDefaultOrgUnit(path: String) = synchronized(lock) { saveState(loadState().copy(defaultOrgUnit = path)) }

    /** « Remettre à zéro »: the accounts, members, consent and defaults made here are forgotten. */
    fun reset() = synchronized(lock) { store.clearState() }.also { log("state reset") }

    /** True when the simulated Workspace has [address] and the person never signed in. */
    fun neverSignedIn(address: String): Boolean {
        val scenario = scenario() ?: return false
        val key = address.trim().lowercase()
        return synchronized(lock) { directory(scenario, loadState()).firstOrNull { it.email == key } }?.lastLoginMillis == 0L
    }

    // region Answers

    private suspend fun answer(method: String, url: String, body: String?): HttpReply {
        val route = routeOf(method, url)
        val reply = reply(method, url, body, route)
        log("$route ${reply.status}")
        return reply
    }

    private suspend fun reply(method: String, url: String, body: String?, route: String): HttpReply {
        // The same allow-list as the real transport: anything else is "no answer".
        if (!isAllowedDirectoryCall(method, url)) return NO_ANSWER
        val scenario = scenario() ?: return NO_ANSWER
        val switches = scenario.switches
        if (switches.slowMs > 0) pause(switches.slowMs)
        if (switches.networkDown) return NO_ANSWER
        if (switches.apiDisabled) return apiDisabled()
        if (switches.notAdmin) return googleError(403, "Not Authorized to access this resource/api", "forbidden", "PERMISSION_DENIED")
        val directoryScoped = route == ROUTE_GROUPS || route == ROUTE_MEMBERS || route == ROUTE_UNITS
        if (switches.groupsConsentMissing && directoryScoped) return insufficientScopes()
        if (switches.revokeConsentAfterInsert && synchronized(lock) { loadState().consent } == WorkspaceConsent.NONE) {
            return insufficientScopes()
        }
        val write = method != "GET"
        if (switches.rateLimit && write) {
            return googleError(429, "Quota exceeded for quota metric 'Queries' and limit 'Queries per minute per user'.", "rateLimitExceeded", "RESOURCE_EXHAUSTED")
        }
        val path = url.removePrefix("$DIRECTORY_URL/").substringBefore('?')
        val query = queryOf(url)
        val parts = path.split('/')
        // A new account Google does not show everywhere yet.
        if (route == ROUTE_GET || route == ROUTE_UPDATE || route == ROUTE_PHOTO || route == ROUTE_MEMBERS) {
            val key = if (route == ROUTE_MEMBERS) parse(body)?.text("email").orEmpty() else decode(parts[1])
            if (tooNew(scenario, key)) {
                return if (route == ROUTE_MEMBERS) googleError(404, "Resource Not Found: memberKey", "notFound", "NOT_FOUND") else userNotFound()
            }
        }
        return when (route) {
            ROUTE_INSERT -> insert(scenario, body)
            ROUTE_GET -> get(scenario, decode(parts[1]), query["fields"], switches.omitAdminFlags)
            ROUTE_UPDATE -> update(scenario, decode(parts[1]), body)
            ROUTE_PHOTO -> photo(scenario, decode(parts[1]), body)
            ROUTE_GROUPS -> groups(scenario, query)
            ROUTE_MEMBERS -> addMember(scenario, decode(parts[1]), body)
            ROUTE_UNITS -> units(scenario)
            else -> NO_ANSWER
        }
    }

    private fun insert(scenario: SimulationScenario, body: String?): HttpReply {
        val json = parse(body) ?: return invalid("Invalid JSON payload received.")
        val email = json.text("primaryEmail").lowercase()
        val name = json["name"] as? JsonObject
        val given = name?.text("givenName").orEmpty()
        val family = name?.text("familyName").orEmpty()
        if (email.count { it == '@' } != 1 || email.startsWith("@") || email.endsWith("@") || ' ' in email) {
            return invalid("Invalid Input: primary_user_email")
        }
        if (given.isEmpty()) return invalid("Invalid Given/Family Name: GivenName")
        if (family.isEmpty()) return invalid("Invalid Given/Family Name: FamilyName")
        val password = json.text("password")
        if (password.length < 8) return invalid("Invalid Password")
        if (scenario.switches.refuseCardDetails) {
            val detail = listOf("recoveryPhone", "phones").firstOrNull { it in json }
            if (detail != null) return invalid("Invalid Input: $detail")
        }
        val domain = email.substringAfter('@')
        // A scenario with a real-looking domain creates nothing at all.
        if (unsafeSimulationDomains(scenario.domains).isNotEmpty()) return googleError(400, "Domain not found.", "invalid", "INVALID_ARGUMENT")
        if (domain !in scenario.domains) return googleError(400, "Domain not found.", "invalid", "INVALID_ARGUMENT")
        val unit = json.text("orgUnitPath").ifEmpty { "/" }
        val unitPath = if (unit == "/") "/" else scenario.orgUnits.firstOrNull { it.path.equals(unit.trimEnd('/'), ignoreCase = true) }?.path
            ?: return invalid("Invalid Input: INVALID_OU_ID")
        if (scenario.switches.licencesExhausted) {
            return googleError(412, "Domain user limit reached.", "conditionNotMet", "FAILED_PRECONDITION")
        }
        val created = synchronized(lock) {
            val state = loadState()
            if (taken(scenario, state, email)) return@synchronized null
            val user = SimulatedUser(
                email = email,
                firstName = given,
                lastName = family,
                recoveryEmail = json.text("recoveryEmail"),
                orgUnitPath = unitPath,
                creationMillis = now(),
                lastLoginMillis = 0L,
                passwordSet = true,
                mustChangePassword = json.flag("changePasswordAtNextLogin") ?: false,
                phone = (json["phones"] as? JsonArray)?.firstOrNull()?.let { it as? JsonObject }?.text("value").orEmpty(),
                recoveryPhone = json.text("recoveryPhone"),
            )
            val after = state.withUser(user)
            saveState(if (scenario.switches.revokeConsentAfterInsert) after.copy(consent = WorkspaceConsent.NONE) else after)
            user
        } ?: return googleError(409, "Entity already exists.", "duplicate", "ALREADY_EXISTS")
        if (scenario.switches.loseInsertAnswer) return NO_ANSWER
        return ok(userJson(created, null, scenario.switches.omitAdminFlags))
    }

    private fun get(scenario: SimulationScenario, key: String, fields: String?, omitAdminFlags: Boolean): HttpReply {
        val user = synchronized(lock) { find(directory(scenario, loadState()), key) } ?: return userNotFound()
        return ok(userJson(user, fields, omitAdminFlags))
    }

    /** [key] is an account created less than [SimulationSwitches.lateAccountSeconds] ago. */
    private fun tooNew(scenario: SimulationScenario, key: String): Boolean {
        val late = scenario.switches.lateAccountSeconds
        if (late <= 0L || key.isBlank()) return false
        val user = synchronized(lock) { find(loadState().users, key) } ?: return false
        return user.lastLoginMillis == 0L && now() - user.creationMillis < late * 1000L
    }

    private fun update(scenario: SimulationScenario, key: String, body: String?): HttpReply {
        val json = parse(body) ?: return invalid("Invalid JSON payload received.")
        val password = json["password"]?.let { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }
        if (password != null && password.length < 8) return invalid("Invalid Password")
        val updated = synchronized(lock) {
            val state = loadState()
            val user = find(directory(scenario, state), key) ?: return@synchronized null
            val changed = user.copy(
                passwordSet = user.passwordSet || password != null,
                mustChangePassword = json.flag("changePasswordAtNextLogin") ?: user.mustChangePassword,
            )
            saveState(state.withUser(changed))
            changed
        } ?: return userNotFound()
        return ok(userJson(updated, null, scenario.switches.omitAdminFlags))
    }

    private fun photo(scenario: SimulationScenario, key: String, body: String?): HttpReply {
        val json = parse(body) ?: return invalid("Invalid JSON payload received.")
        val data = json.text("photoData")
        val bytes = runCatching { Base64.getUrlDecoder().decode(data) }.getOrNull()
        if (data.isEmpty() || bytes == null || bytes.isEmpty()) return invalid("Invalid Input: photoData")
        if (photoMimeType(bytes) == null || json.text("mimeType").isEmpty()) return invalid("Invalid Input: photoData")
        when (scenario.switches.photo) {
            SimulatedPhoto.REFUSED -> return invalid("Invalid Input: photoData")
            SimulatedPhoto.FAIL -> return backendError()
            SimulatedPhoto.OK -> Unit
        }
        val user = synchronized(lock) {
            val state = loadState()
            val user = find(directory(scenario, state), key) ?: return@synchronized null
            saveState(state.withUser(user.copy(photo = true)))
            user
        } ?: return userNotFound()
        return ok(
            buildJsonObject {
                put("kind", "admin#directory#user#photo")
                put("id", idOf(user.email))
                put("primaryEmail", user.email)
                put("mimeType", json.text("mimeType"))
                put("photoData", data)
            },
        )
    }

    private fun groups(scenario: SimulationScenario, query: Map<String, String>): HttpReply {
        if (query["customer"] != "my_customer") return invalid("Invalid Input: customer")
        val asked = query["maxResults"]?.toIntOrNull()?.coerceIn(1, 200) ?: 200
        val size = minOf(asked, scenario.groupsPageSize)
        val start = query["pageToken"]?.let { token ->
            token.removePrefix(PAGE_TOKEN).toIntOrNull()?.takeIf { token.startsWith(PAGE_TOKEN) && it >= 0 }
                ?: return invalid("Invalid Input: pageToken")
        } ?: 0
        val members = synchronized(lock) { membersOf(scenario, loadState()) }
        val page = scenario.groups.drop(start).take(size)
        val next = (start + size).takeIf { it < scenario.groups.size }
        return ok(
            buildJsonObject {
                put("kind", "admin#directory#groups")
                put("etag", "\"sim-groups-$start\"")
                if (page.isNotEmpty()) {
                    putJsonArray("groups") {
                        page.forEach { group ->
                            addJsonObject {
                                put("kind", "admin#directory#group")
                                put("id", idOf(group.email))
                                put("etag", "\"sim-${idOf(group.email)}\"")
                                put("email", group.email)
                                put("name", group.name)
                                put("directMembersCount", (members[group.email]?.size ?: 0).toString())
                                put("description", "")
                                put("adminCreated", true)
                            }
                        }
                    }
                }
                if (next != null) put("nextPageToken", "$PAGE_TOKEN$next")
            },
        )
    }

    private fun addMember(scenario: SimulationScenario, groupKey: String, body: String?): HttpReply {
        val json = parse(body) ?: return invalid("Invalid JSON payload received.")
        val memberEmail = json.text("email").lowercase()
        if ('@' !in memberEmail) return invalid("Invalid Input: memberKey")
        val group = scenario.groups.firstOrNull { it.email == groupKey.trim().lowercase() }
            ?: return googleError(404, "Resource Not Found: groupKey", "notFound", "NOT_FOUND")
        if (group.email in scenario.switches.refusedGroups) {
            return googleError(403, "Not Authorized to access this resource/api", "forbidden", "PERMISSION_DENIED")
        }
        return synchronized(lock) {
            val state = loadState()
            val failures = scenario.switches.flakyGroups[group.email] ?: 0
            val used = state.flakyUsed[group.email] ?: 0
            if (used < failures) {
                saveState(state.copy(flakyUsed = state.flakyUsed + (group.email to used + 1)))
                return@synchronized backendError()
            }
            val users = directory(scenario, state)
            val member = find(users, memberEmail)
            if (member == null && memberEmail.substringAfter('@') in scenario.domains) {
                return@synchronized googleError(404, "Resource Not Found: memberKey", "notFound", "NOT_FOUND")
            }
            val address = member?.email ?: memberEmail
            if (address in membersOf(scenario, state)[group.email].orEmpty()) {
                return@synchronized googleError(409, "Member already exists.", "duplicate", "ALREADY_EXISTS")
            }
            val added = state.members[group.email].orEmpty() + address
            saveState(state.copy(members = state.members + (group.email to added)))
            ok(
                buildJsonObject {
                    put("kind", "admin#directory#member")
                    put("id", idOf(address))
                    put("email", address)
                    put("role", json.text("role").ifEmpty { "MEMBER" })
                    put("type", "USER")
                    put("status", "ACTIVE")
                },
            )
        }
    }

    private fun units(scenario: SimulationScenario): HttpReply = ok(
        buildJsonObject {
            put("kind", "admin#directory#orgUnits")
            put("etag", "\"sim-orgunits\"")
            if (scenario.orgUnits.isNotEmpty()) {
                putJsonArray("organizationUnits") {
                    scenario.orgUnits.forEach { unit ->
                        addJsonObject {
                            put("kind", "admin#directory#orgUnit")
                            put("name", unit.name)
                            put("description", "")
                            put("orgUnitPath", unit.path)
                            put("orgUnitId", "id:" + idOf(unit.path))
                            put("parentOrgUnitPath", unit.path.substringBeforeLast('/').ifEmpty { "/" })
                        }
                    }
                }
            }
        },
    )

    // endregion

    // region Directory

    /** The accounts as they are now: those of the state, then the scenario's that were never changed. */
    private fun directory(scenario: SimulationScenario, state: SimulationState): List<SimulatedUser> {
        val stored = state.users.map { it.email }.toSet()
        val at = now()
        return state.users + scenario.users.filter { it.email !in stored }.map { seed ->
            val created = at - (seed.createdHoursAgo * HOUR_MS).toLong()
            SimulatedUser(
                email = seed.email,
                firstName = seed.firstName,
                lastName = seed.lastName,
                recoveryEmail = seed.recoveryEmail,
                orgUnitPath = seed.orgUnitPath,
                creationMillis = created,
                lastLoginMillis = if (seed.signedIn) maxOf(created + HOUR_MS, at - DAY_MS).coerceAtMost(at) else 0L,
                passwordSet = true,
                mustChangePassword = !seed.signedIn,
                isAdmin = seed.admin,
                isDelegatedAdmin = seed.delegatedAdmin,
                aliases = seed.aliases,
            )
        }
    }

    /** By primary address or alias, as Google's `userKey`. */
    private fun find(users: List<SimulatedUser>, key: String): SimulatedUser? {
        val k = key.trim().lowercase()
        return users.firstOrNull { it.email == k } ?: users.firstOrNull { k in it.aliases }
    }

    /** An address Google would refuse for a new account: an account, an alias or a group has it. */
    private fun taken(scenario: SimulationScenario, state: SimulationState, email: String): Boolean =
        find(directory(scenario, state), email) != null || scenario.groups.any { it.email == email }

    private fun membersOf(scenario: SimulationScenario, state: SimulationState): Map<String, List<String>> =
        scenario.groups.associate { group -> group.email to (group.members + state.members[group.email].orEmpty()).distinct() }

    private fun SimulationState.withUser(user: SimulatedUser): SimulationState =
        copy(users = users.filter { it.email != user.email } + user)

    // endregion

    // region State file

    private fun loadState(): SimulationState = store.readState()?.let(::stateFrom) ?: SimulationState()

    private fun saveState(state: SimulationState) = store.writeState(stateTo(state))

    // endregion

    private companion object {
        const val HOUR_MS = 60L * 60 * 1000
        const val DAY_MS = 24 * HOUR_MS
        const val PAGE_TOKEN = "sim-page-"
        const val ROUTE_INSERT = "users.insert"
        const val ROUTE_GET = "users.get"
        const val ROUTE_UPDATE = "users.update"
        const val ROUTE_PHOTO = "users.photos.update"
        const val ROUTE_GROUPS = "groups.list"
        const val ROUTE_MEMBERS = "members.insert"
        const val ROUTE_UNITS = "orgunits.list"
        val NO_ANSWER = HttpReply(0, "")
    }

    /** The Directory method a call is, for the log and the switches; "refused" for anything else. */
    private fun routeOf(method: String, url: String): String {
        if (!isAllowedDirectoryCall(method, url)) return "refused"
        val parts = url.removePrefix("$DIRECTORY_URL/").substringBefore('?').split('/')
        return when {
            parts[0] == "users" && parts.size == 1 -> if (method == "POST") ROUTE_INSERT else "refused"
            parts[0] == "users" && parts.size == 2 -> when (method) {
                "GET" -> ROUTE_GET
                "PUT" -> ROUTE_UPDATE
                else -> "refused"
            }
            parts[0] == "users" && parts.size == 4 -> ROUTE_PHOTO
            parts == listOf("groups") -> ROUTE_GROUPS
            parts[0] == "groups" -> ROUTE_MEMBERS
            parts[0] == "customer" -> ROUTE_UNITS
            else -> "refused"
        }
    }
}

/** The scopes a consent level stands for. */
internal fun scopesOf(level: WorkspaceConsent): Set<String> = when (level) {
    WorkspaceConsent.NONE -> emptySet()
    WorkspaceConsent.ACCOUNTS_ONLY -> setOf(InstitutionGoogleWebOAuth.SCOPE_ADMIN_DIRECTORY_USER)
    WorkspaceConsent.FULL -> InstitutionGoogleWebOAuth.WORKSPACE_SCOPES.toSet()
}

// region Google's answers

private fun ok(json: JsonObject) = HttpReply(200, json.toString())

private fun googleError(code: Int, message: String, reason: String, status: String, details: JsonArray? = null, authenticate: String = ""): HttpReply =
    HttpReply(
        code,
        buildJsonObject {
            putJsonObject("error") {
                put("code", code)
                put("message", message)
                putJsonArray("errors") {
                    addJsonObject {
                        put("message", message)
                        put("domain", "global")
                        put("reason", reason)
                    }
                }
                put("status", status)
                if (details != null) put("details", details)
            }
        }.toString(),
        authenticate,
    )

private fun invalid(message: String) = googleError(400, message, "invalid", "INVALID_ARGUMENT")

private fun userNotFound() = googleError(404, "Resource Not Found: userKey", "notFound", "NOT_FOUND")

private fun backendError() = googleError(503, "The service is currently unavailable.", "backendError", "UNAVAILABLE")

private fun apiDisabled() = googleError(
    403,
    "Admin SDK API has not been used in project 000000000000 before or it is disabled. Enable it by visiting " +
        "https://console.developers.google.com/apis/api/admin.googleapis.com/overview?project=000000000000 then retry.",
    "accessNotConfigured",
    "PERMISSION_DENIED",
    details = buildJsonArray {
        addJsonObject {
            put("@type", "type.googleapis.com/google.rpc.ErrorInfo")
            put("reason", "SERVICE_DISABLED")
            put("domain", "googleapis.com")
        }
    },
)

private fun insufficientScopes() = googleError(
    403,
    "Request had insufficient authentication scopes.",
    "insufficientPermissions",
    "PERMISSION_DENIED",
    details = buildJsonArray {
        addJsonObject {
            put("@type", "type.googleapis.com/google.rpc.ErrorInfo")
            put("reason", "ACCESS_TOKEN_SCOPE_INSUFFICIENT")
            put("domain", "googleapis.com")
        }
    },
    authenticate = "Bearer realm=\"https://accounts.google.com/\", error=\"insufficient_scope\"",
)

/**
 * Google's user resource; only the [fields] asked for (top-level names), all of them when none is asked. With
 * [omitAdminFlags] the administrator flags are left out, as Google might.
 */
private fun userJson(user: SimulatedUser, fields: String?, omitAdminFlags: Boolean = false): JsonObject {
    val full = buildJsonObject {
        put("kind", "admin#directory#user")
        put("id", idOf(user.email))
        put("primaryEmail", user.email)
        putJsonObject("name") {
            put("givenName", user.firstName)
            put("familyName", user.lastName)
            put("fullName", "${user.firstName} ${user.lastName}".trim())
        }
        if (!omitAdminFlags) {
            put("isAdmin", user.isAdmin)
            put("isDelegatedAdmin", user.isDelegatedAdmin)
        }
        put("lastLoginTime", Instant.ofEpochMilli(user.lastLoginMillis).toString().let(::googleTime))
        put("creationTime", Instant.ofEpochMilli(user.creationMillis).toString().let(::googleTime))
        put("agreedToTerms", user.lastLoginMillis > 0L)
        put("suspended", false)
        put("changePasswordAtNextLogin", user.mustChangePassword)
        put("orgUnitPath", user.orgUnitPath)
        put("isMailboxSetup", true)
        if (user.recoveryEmail.isNotEmpty()) put("recoveryEmail", user.recoveryEmail)
        if (user.recoveryPhone.isNotEmpty()) put("recoveryPhone", user.recoveryPhone)
        if (user.aliases.isNotEmpty()) putJsonArray("aliases") { user.aliases.forEach { add(JsonPrimitive(it)) } }
        if (user.photo) put("thumbnailPhotoUrl", "https://lh3.googleusercontent.com/a-/simulated")
    }
    val wanted = fields?.split(',')?.map { it.trim().substringBefore('/').substringBefore('(') }?.filter { it.isNotEmpty() }?.toSet()
    if (wanted.isNullOrEmpty()) return full
    return JsonObject(full.filterKeys { it in wanted })
}

/** "1970-01-01T00:00:00.000Z": Google always writes the milliseconds. */
private fun googleTime(iso: String): String {
    val base = iso.removeSuffix("Z")
    val withMillis = if ('.' in base) base.substringBefore('.') + "." + base.substringAfter('.').padEnd(3, '0').take(3) else "$base.000"
    return withMillis + "Z"
}

private fun idOf(key: String): String = (key.lowercase().hashCode().toLong() and 0xFFFFFFFFL).toString().padStart(21, '1')

// endregion

// region Small helpers

private fun decode(segment: String): String = URLDecoder.decode(segment, Charsets.UTF_8)

private fun queryOf(url: String): Map<String, String> =
    url.substringAfter('?', "").split('&').filter { it.isNotEmpty() }.associate { pair ->
        decode(pair.substringBefore('=')) to decode(pair.substringAfter('=', ""))
    }

private fun parse(body: String?): JsonObject? = body?.let {
    try {
        Json.parseToJsonElement(it) as? JsonObject
    } catch (e: Exception) {
        null
    }
}

private fun JsonObject.text(key: String): String = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim().orEmpty()

private fun JsonObject.flag(key: String): Boolean? = (this[key] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull

private fun JsonObject.long(key: String): Long = (this[key] as? JsonPrimitive)?.takeIf { !it.isString }?.longOrNull ?: 0L

internal fun stateTo(state: SimulationState): String {
    val json = buildJsonObject {
        put("note", "Workspace fictif de la session de test. Aucun mot de passe ici. Supprimer ce fichier remet le Workspace comme au début.")
        state.consent?.let { put("consent", it.name.lowercase()) }
        putJsonArray("users") {
            state.users.forEach { user ->
                addJsonObject {
                    put("email", user.email)
                    put("firstName", user.firstName)
                    put("lastName", user.lastName)
                    put("recoveryEmail", user.recoveryEmail)
                    put("orgUnitPath", user.orgUnitPath)
                    put("creationTime", Instant.ofEpochMilli(user.creationMillis).toString())
                    put("creationMillis", user.creationMillis)
                    put("lastLoginMillis", user.lastLoginMillis)
                    put("passwordSet", user.passwordSet)
                    put("mustChangePassword", user.mustChangePassword)
                    put("isAdmin", user.isAdmin)
                    put("isDelegatedAdmin", user.isDelegatedAdmin)
                    put("photo", user.photo)
                    put("phone", user.phone)
                    put("recoveryPhone", user.recoveryPhone)
                    putJsonArray("aliases") { user.aliases.forEach { add(JsonPrimitive(it)) } }
                }
            }
        }
        putJsonObject("members") { state.members.forEach { (group, list) -> putJsonArray(group) { list.forEach { add(JsonPrimitive(it)) } } } }
        putJsonObject("flakyUsed") { state.flakyUsed.forEach { (group, n) -> put(group, n) } }
        state.defaultGroups?.let { groups ->
            putJsonArray("defaultGroups") {
                groups.forEach { group ->
                    addJsonObject {
                        put("email", group.email)
                        put("name", group.name)
                    }
                }
            }
        }
        state.defaultOrgUnit?.let { put("defaultOrgUnit", it) }
    }
    return PRETTY.encodeToString(JsonElement.serializer(), json)
}

private val PRETTY = Json { prettyPrint = true }

internal fun stateFrom(text: String): SimulationState? {
    val json = parse(text) ?: return null
    fun strings(element: JsonElement?): List<String> =
        (element as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content?.trim()?.lowercase() }
    return SimulationState(
        users = (json["users"] as? JsonArray).orEmpty().mapNotNull { item ->
            val user = item as? JsonObject ?: return@mapNotNull null
            val email = user.text("email").lowercase().takeIf { '@' in it } ?: return@mapNotNull null
            SimulatedUser(
                email = email,
                firstName = user.text("firstName"),
                lastName = user.text("lastName"),
                recoveryEmail = user.text("recoveryEmail"),
                orgUnitPath = user.text("orgUnitPath").ifEmpty { "/" },
                creationMillis = user.long("creationMillis"),
                lastLoginMillis = user.long("lastLoginMillis"),
                passwordSet = user.flag("passwordSet") ?: false,
                mustChangePassword = user.flag("mustChangePassword") ?: false,
                isAdmin = user.flag("isAdmin") ?: false,
                isDelegatedAdmin = user.flag("isDelegatedAdmin") ?: false,
                photo = user.flag("photo") ?: false,
                phone = user.text("phone"),
                recoveryPhone = user.text("recoveryPhone"),
                aliases = strings(user["aliases"]),
            )
        }.distinctBy { it.email },
        members = (json["members"] as? JsonObject).orEmpty().mapKeys { it.key.lowercase() }.mapValues { strings(it.value) },
        flakyUsed = (json["flakyUsed"] as? JsonObject).orEmpty().mapNotNull { (group, n) ->
            ((n as? JsonPrimitive)?.longOrNull ?: return@mapNotNull null).let { group.lowercase() to it.toInt() }
        }.toMap(),
        consent = when (json.text("consent")) {
            "none" -> WorkspaceConsent.NONE
            "accounts_only" -> WorkspaceConsent.ACCOUNTS_ONLY
            "full" -> WorkspaceConsent.FULL
            else -> null
        },
        defaultGroups = (json["defaultGroups"] as? JsonArray)?.mapNotNull { item ->
            val group = item as? JsonObject ?: return@mapNotNull null
            val email = group.text("email").takeIf { '@' in it } ?: return@mapNotNull null
            WorkspaceGroup(email, group.text("name"))
        },
        defaultOrgUnit = json.text("defaultOrgUnit").takeIf { it.startsWith("/") },
    )
}

// endregion

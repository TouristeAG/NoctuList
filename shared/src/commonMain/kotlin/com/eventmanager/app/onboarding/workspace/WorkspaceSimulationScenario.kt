package com.eventmanager.app.onboarding.workspace

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

/** The scenario of the simulated Workspace, in `<user.home>/.noctulist`; the built-in one when it is not there. */
const val SIMULATION_SCENARIO_FILE = "fake-workspace.json"

/** What the simulated Workspace holds, next to the scenario. Never a password. */
const val SIMULATION_STATE_FILE = "fake-workspace-state.json"

/** The welcome mail in a simulation: not sent but reported sent, sent for real, or failed. */
enum class SimulatedMail { SIMULATED, REAL, FAIL }

/** What the simulated Google consent page answers when the admin presses « Autoriser Google ». */
enum class SimulatedConsentAnswer { FULL, ACCOUNTS_ONLY, DENIED }

/** The photo upload: taken, refused as Google refuses a picture it cannot use, or failing (to try again). */
enum class SimulatedPhoto { OK, REFUSED, FAIL }

data class SimulatedGroup(val email: String, val name: String, val members: List<String> = emptyList())

/** An account that is there before anything is created. [createdHoursAgo] counts from now, at each read. */
data class SimulatedSeedUser(
    val email: String,
    val firstName: String,
    val lastName: String,
    val recoveryEmail: String = "",
    val admin: Boolean = false,
    val delegatedAdmin: Boolean = false,
    val signedIn: Boolean = false,
    val createdHoursAgo: Double = 24.0 * 365,
    val aliases: List<String> = emptyList(),
    val orgUnitPath: String = "/",
)

/**
 * The failures the owner can provoke. [flakyGroups]: a group address (lower case) and how many member additions
 * fail before it works. [slowMs]: the time every answer takes. [loseInsertAnswer]: the account is created but its
 * answer never comes. [refusedGroups]: groups whose member additions are always refused (403). [omitAdminFlags]:
 * Google leaves isAdmin and isDelegatedAdmin out of its answers. [lateAccountSeconds]: for that long after its
 * creation a new account is not found yet by the other calls. [revokeConsentAfterInsert]: Google's access is taken
 * back right after an account is created.
 */
data class SimulationSwitches(
    val networkDown: Boolean = false,
    val notAdmin: Boolean = false,
    val apiDisabled: Boolean = false,
    val licencesExhausted: Boolean = false,
    val groupsConsentMissing: Boolean = false,
    val rateLimit: Boolean = false,
    val refuseCardDetails: Boolean = false,
    val photo: SimulatedPhoto = SimulatedPhoto.OK,
    val slowMs: Long = 0L,
    val flakyGroups: Map<String, Int> = emptyMap(),
    val loseInsertAnswer: Boolean = false,
    val refusedGroups: Set<String> = emptySet(),
    val omitAdminFlags: Boolean = false,
    val lateAccountSeconds: Long = 0L,
    val revokeConsentAfterInsert: Boolean = false,
)

/**
 * The scenario file. [consent] is what the app holds when the session starts (before « Autoriser Google »),
 * [consentAnswer] what the simulated consent page answers. [groupsPageSize] makes the group list come in several
 * pages, as it does at Google past 200 groups.
 */
data class SimulationScenario(
    val domains: List<String>,
    val orgUnits: List<WorkspaceOrgUnit> = emptyList(),
    val groups: List<SimulatedGroup> = emptyList(),
    val users: List<SimulatedSeedUser> = emptyList(),
    val consent: WorkspaceConsent = WorkspaceConsent.FULL,
    val consentAnswer: SimulatedConsentAnswer = SimulatedConsentAnswer.FULL,
    val mail: SimulatedMail = SimulatedMail.SIMULATED,
    val groupsPageSize: Int = 200,
    val switches: SimulationSwitches = SimulationSwitches(),
)

private const val MAX_SLOW_MS = 60_000L

/** The only endings a simulated domain may have: names reserved for tests, which no real Workspace can hold. */
val SIMULATION_DOMAIN_ENDINGS = listOf(".example", ".test", ".invalid")

/**
 * The scenario's [domains] that are not reserved test names ([SIMULATION_DOMAIN_ENDINGS]). While there is one, the
 * simulation creates nothing: a simulated account on a real domain could pass for a real one on a card.
 */
fun unsafeSimulationDomains(domains: List<String>): List<String> =
    domains.filter { domain -> SIMULATION_DOMAIN_ENDINGS.none { domain.trim().lowercase().endsWith(it) } }

/**
 * `//` outside a string starts a comment that runs to the end of its line, so the commented example in `docs/` can
 * be copied as it is. A `//` inside a string ("https://...") is kept.
 */
internal fun withoutComments(text: String): String {
    val out = StringBuilder(text.length)
    var inString = false
    var escaped = false
    var i = 0
    while (i < text.length) {
        val c = text[i]
        when {
            inString -> {
                out.append(c)
                when {
                    escaped -> escaped = false
                    c == '\\' -> escaped = true
                    c == '"' -> inString = false
                }
            }
            c == '"' -> {
                inString = true
                out.append(c)
            }
            c == '/' && text.getOrNull(i + 1) == '/' -> {
                while (i < text.length && text[i] != '\n') i++
                continue
            }
            else -> out.append(c)
        }
        i++
    }
    return out.toString()
}

/**
 * Reads a scenario; null when the text is not a JSON object. Anything else is lenient: an unknown key is ignored,
 * a value of the wrong kind gives the default.
 */
fun parseSimulationScenario(text: String): SimulationScenario? {
    val json = try {
        Json.parseToJsonElement(withoutComments(text)) as? JsonObject
    } catch (e: Exception) {
        null
    } ?: return null
    val switches = json["switches"] as? JsonObject ?: JsonObject(emptyMap())
    return SimulationScenario(
        domains = json.strings("domains").map { it.lowercase() }.distinct(),
        orgUnits = json.objects("orgUnits").mapNotNull { unit ->
            val path = unit.text("path").trimEnd('/').ifEmpty { return@mapNotNull null }
            if (!path.startsWith("/")) return@mapNotNull null
            WorkspaceOrgUnit(path, unit.text("name").ifEmpty { path.substringAfterLast('/') })
        }.distinctBy { it.path.lowercase() },
        groups = json.objects("groups").mapNotNull { group ->
            val email = group.text("email").lowercase().takeIf { '@' in it } ?: return@mapNotNull null
            SimulatedGroup(email, group.text("name"), group.strings("members").map { it.lowercase() })
        }.distinctBy { it.email },
        users = json.objects("users").mapNotNull { user ->
            val email = user.text("email").lowercase().takeIf { '@' in it } ?: return@mapNotNull null
            SimulatedSeedUser(
                email = email,
                firstName = user.text("firstName"),
                lastName = user.text("lastName"),
                recoveryEmail = user.text("recoveryEmail"),
                admin = user.flag("admin") ?: false,
                delegatedAdmin = user.flag("delegatedAdmin") ?: false,
                signedIn = user.flag("signedIn") ?: false,
                createdHoursAgo = (user["createdHoursAgo"] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull
                    ?.coerceAtLeast(0.0) ?: (24.0 * 365),
                aliases = user.strings("aliases").map { it.lowercase() },
                orgUnitPath = user.text("orgUnitPath").ifEmpty { "/" },
            )
        }.distinctBy { it.email },
        consent = when (json.text("consent").lowercase()) {
            "none" -> WorkspaceConsent.NONE
            "accounts_only" -> WorkspaceConsent.ACCOUNTS_ONLY
            else -> WorkspaceConsent.FULL
        },
        consentAnswer = when (json.text("consentAnswer").lowercase()) {
            "denied" -> SimulatedConsentAnswer.DENIED
            "accounts_only" -> SimulatedConsentAnswer.ACCOUNTS_ONLY
            else -> SimulatedConsentAnswer.FULL
        },
        mail = when (json.text("mail").lowercase()) {
            "real" -> SimulatedMail.REAL
            "fail" -> SimulatedMail.FAIL
            else -> SimulatedMail.SIMULATED
        },
        groupsPageSize = ((json["groupsPageSize"] as? JsonPrimitive)?.takeIf { !it.isString }?.longOrNull ?: 200L)
            .coerceIn(1L, 200L).toInt(),
        switches = SimulationSwitches(
            networkDown = switches.flag("networkDown") ?: false,
            notAdmin = switches.flag("notAdmin") ?: false,
            apiDisabled = switches.flag("apiDisabled") ?: false,
            licencesExhausted = switches.flag("licencesExhausted") ?: false,
            groupsConsentMissing = switches.flag("groupsConsentMissing") ?: false,
            rateLimit = switches.flag("rateLimit") ?: false,
            refuseCardDetails = switches.flag("refuseCardDetails") ?: false,
            photo = when (switches.text("photo").lowercase()) {
                "refused" -> SimulatedPhoto.REFUSED
                "fail" -> SimulatedPhoto.FAIL
                else -> SimulatedPhoto.OK
            },
            slowMs = ((switches["slowMs"] as? JsonPrimitive)?.takeIf { !it.isString }?.longOrNull ?: 0L).coerceIn(0L, MAX_SLOW_MS),
            flakyGroups = (switches["flakyGroups"] as? JsonObject).orEmpty().mapNotNull { (key, value) ->
                val times = (value as? JsonPrimitive)?.takeIf { !it.isString }?.longOrNull?.toInt() ?: return@mapNotNull null
                key.trim().lowercase() to times.coerceIn(0, 100)
            }.toMap(),
            loseInsertAnswer = switches.flag("loseInsertAnswer") ?: false,
            refusedGroups = switches.strings("refusedGroups").map { it.lowercase() }.toSet(),
            omitAdminFlags = switches.flag("omitAdminFlags") ?: false,
            lateAccountSeconds = ((switches["lateAccountSeconds"] as? JsonPrimitive)?.takeIf { !it.isString }?.longOrNull ?: 0L)
                .coerceIn(0L, 600L),
            revokeConsentAfterInsert = switches.flag("revokeConsentAfterInsert") ?: false,
        ),
    )
}

private fun JsonObject.text(key: String): String = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim().orEmpty()

private fun JsonObject.flag(key: String): Boolean? = (this[key] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull

private fun JsonObject.strings(key: String): List<String> =
    (this[key] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content?.trim()?.takeIf { s -> s.isNotEmpty() } }

private fun JsonObject.objects(key: String): List<JsonObject> = (this[key] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }

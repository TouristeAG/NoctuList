package com.eventmanager.app.onboarding.workspace

import com.eventmanager.app.data.remote.InstitutionGoogleWebOAuth
import com.eventmanager.app.portal.PortalGoogleAddressTemplate
import com.eventmanager.app.portal.PortalInputValidator
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.put

/** The address [template] gives, or [fallbackTemplate] when it is blank; "" when neither gives one. */
fun proposedWorkspaceAddress(template: String, fallbackTemplate: String, firstName: String, lastName: String): String {
    val rule = template.ifBlank { fallbackTemplate }
    if (rule.isBlank()) return ""
    return PortalGoogleAddressTemplate.render(rule, firstName, lastName).orEmpty()
}

enum class AddressCheck { OK, EMPTY, INVALID, DOMAIN }

/** DOMAIN only when [verifiedDomains] is known (not empty) and the address is on none of them. */
fun checkWorkspaceAddress(address: String, verifiedDomains: List<String>): AddressCheck {
    if (address.isBlank()) return AddressCheck.EMPTY
    val clean = PortalInputValidator.cleanEmail(address) ?: return AddressCheck.INVALID
    if (verifiedDomains.isNotEmpty() && !PortalGoogleAddressTemplate.usesVerifiedDomain(clean, verifiedDomains)) {
        return AddressCheck.DOMAIN
    }
    return AddressCheck.OK
}

private val MAIL_PLACEHOLDER = Regex("""\{(prénom|prenom|adresse|mot de passe|association)\}""")
private const val PASSWORD_PLACEHOLDER = "{mot de passe}"

/**
 * The welcome mail: [template], or [default] when blank, with {prénom} {adresse} {mot de passe} {association}
 * replaced in one pass (a value is never read as a placeholder). A text without {mot de passe} gets the address
 * and the password appended, so the person can always sign in.
 */
fun welcomeMailText(template: String, default: String, firstName: String, address: String, password: String, association: String): String {
    val text = template.ifBlank { default }
    val filled = MAIL_PLACEHOLDER.replace(text) { match ->
        when (match.groupValues[1]) {
            "prénom", "prenom" -> firstName.trim()
            "adresse" -> address.trim()
            "mot de passe" -> password
            else -> association.trim()
        }
    }
    return if (PASSWORD_PLACEHOLDER in text) filled else filled.trimEnd() + "\n\n" + address.trim() + "\n" + password
}

/** The person signed in and chose their own password. */
fun workspaceDone(info: WorkspaceUserInfo): Boolean = info.lastLoginMillis > 0L && !info.mustChangePassword

/**
 * The number [suggestion] adds to [base] (`lea.martin3@x.org` from `lea.martin@x.org` is 3), or null when the
 * suggestion is not [base] with a number from 2 to 9 on the same domain.
 */
fun suggestionNumber(base: String, suggestion: String): Int? {
    val b = base.trim().lowercase()
    val s = suggestion.trim().lowercase()
    if (b.count { it == '@' } != 1 || s.count { it == '@' } != 1) return null
    if (b.substringAfter('@') != s.substringAfter('@')) return null
    val local = b.substringBefore('@')
    val rest = s.substringBefore('@')
    if (local.isEmpty() || !rest.startsWith(local)) return null
    return rest.removePrefix(local).toIntOrNull()?.takeIf { it in 2..9 }
}

/** Most default groups kept in the settings, as many as a card can keep to do. */
const val WORKSPACE_DEFAULT_GROUPS = com.eventmanager.app.onboarding.WORKSPACE_PENDING_GROUPS

private const val GROUP_NAME_MAX = 200
private const val GROUP_EMAIL_MAX = 254

/** `onboarding_workspace_groups`: a JSON list of `{email, name}`, "" when there is none. */
fun workspaceGroupsToSetting(groups: List<WorkspaceGroup>): String {
    val clean = cleanGroups(groups)
    if (clean.isEmpty()) return ""
    return buildJsonArray {
        clean.forEach { group ->
            addJsonObject {
                put("email", group.email)
                put("name", group.name)
            }
        }
    }.toString()
}

/** Lenient: anything that is not a list of groups with an address reads as nothing; the name falls back to it. */
fun workspaceGroupsFromSetting(raw: String): List<WorkspaceGroup> {
    if (raw.isBlank()) return emptyList()
    val list = try {
        Json.parseToJsonElement(raw) as? JsonArray
    } catch (e: Exception) {
        null
    } ?: return emptyList()
    return cleanGroups(
        list.mapNotNull { item ->
            val obj = item as? JsonObject ?: return@mapNotNull null
            fun text(key: String) = (obj[key] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim().orEmpty()
            WorkspaceGroup(text("email"), text("name"))
        },
    )
}

/** Trimmed, with an address no longer than one can be, each address once, the name or else the address. */
private fun cleanGroups(groups: List<WorkspaceGroup>): List<WorkspaceGroup> =
    groups.asSequence()
        .map { WorkspaceGroup(it.email.trim(), it.name.trim().take(GROUP_NAME_MAX)) }
        .filter { it.email.isNotEmpty() && it.email.length <= GROUP_EMAIL_MAX && '@' in it.email }
        .distinctBy { it.email.lowercase() }
        .map { if (it.name.isEmpty()) it.copy(name = it.email) else it }
        .take(WORKSPACE_DEFAULT_GROUPS)
        .toList()

/** `onboarding_workspace_orgunit`: the saved path, or the root "/" when nothing (or no path) is saved. */
fun orgUnitFromSetting(raw: String): String = raw.trim().takeIf { it.startsWith("/") } ?: "/"

/** Lower case without accents, for sorting and searching names the way a person reads them. */
internal fun folded(text: String): String =
    java.text.Normalizer.normalize(text.lowercase(), java.text.Normalizer.Form.NFD).filter { Character.getType(it) != Character.NON_SPACING_MARK.toInt() }

/**
 * The groups of the creation window: Google's list by name, the [defaults] that Google still has ticked (by
 * address, lower case), and the defaults Google no longer has ([gone]), which are shown and never sent.
 */
data class GroupChoice(val groups: List<WorkspaceGroup>, val ticked: Set<String>, val gone: List<WorkspaceGroup>)

fun groupChoice(google: List<WorkspaceGroup>, defaults: List<WorkspaceGroup>): GroupChoice {
    val sorted = google.distinctBy { it.email.lowercase() }.sortedWith(compareBy({ folded(it.name) }, { it.email.lowercase() }))
    val known = sorted.map { it.email.lowercase() }.toSet()
    val ticked = defaults.map { it.email.trim().lowercase() }.filter { it in known }.toSet()
    val gone = defaults.filter { it.email.trim().lowercase() !in known }
    return GroupChoice(sorted, ticked, gone)
}

/** The groups whose name or address holds [query], accents and case ignored; all of them for a blank query. */
fun filterGroups(groups: List<WorkspaceGroup>, query: String): List<WorkspaceGroup> {
    val q = folded(query.trim())
    if (q.isEmpty()) return groups
    return groups.filter { q in folded(it.name) || q in it.email.lowercase() }
}

/** [saved] as Google spells it when it is among [units] (case ignored), null when it is gone. */
fun savedUnitIn(units: List<WorkspaceOrgUnit>, saved: String): String? =
    units.firstOrNull { it.path.equals(saved.trim(), ignoreCase = true) }?.path

/**
 * What the admin's Google consent on this device allows: [NONE] no Directory access, [ACCOUNTS_ONLY] accounts but
 * not the groups or the units (a consent given before they existed, or a scope unticked on Google's page), [FULL].
 */
enum class WorkspaceConsent { NONE, ACCOUNTS_ONLY, FULL }

fun workspaceConsent(granted: Set<String>): WorkspaceConsent = when {
    InstitutionGoogleWebOAuth.SCOPE_ADMIN_DIRECTORY_USER !in granted -> WorkspaceConsent.NONE
    InstitutionGoogleWebOAuth.WORKSPACE_SCOPES.all { it in granted } -> WorkspaceConsent.FULL
    else -> WorkspaceConsent.ACCOUNTS_ONLY
}

/**
 * What the card gives the new account without asking: the photo of the linked volunteer profile, the phone as a
 * `phones[]` line, and the same phone as recovery number when its country is certain ([recoveryPhoneOf]).
 */
data class WorkspaceCardDetails(val photo: Boolean, val phone: String, val recoveryPhone: String) {
    val isEmpty: Boolean get() = !photo && phone.isEmpty()
}

/** The card's phone, else the linked profile's; a value that is no phone number gives none. */
fun workspaceCardDetails(cardPhone: String, profilePhone: String, hasPhoto: Boolean): WorkspaceCardDetails {
    val phone = phoneForDirectory(cardPhone.ifBlank { profilePhone }).orEmpty()
    return WorkspaceCardDetails(hasPhoto, phone, recoveryPhoneOf(phone).orEmpty())
}

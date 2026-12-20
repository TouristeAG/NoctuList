package com.eventmanager.app.onboarding.workspace

import com.eventmanager.app.portal.PortalGoogleAddressTemplate
import com.eventmanager.app.portal.PortalInputValidator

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

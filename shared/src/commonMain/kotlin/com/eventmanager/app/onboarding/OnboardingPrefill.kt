package com.eventmanager.app.onboarding

import com.eventmanager.app.data.models.Gender
import com.eventmanager.app.portal.PortalInputValidator
import com.eventmanager.app.portal.ReviewReadiness
import java.time.DateTimeException
import java.time.LocalDate

/** A value the account-creation form can be prefilled with; [key] is its name in the form's `prefill`. */
enum class PrefillField(val key: String) {
    FIRST_NAME("firstName"),
    LAST_NAME("lastName"),
    EMAIL("email"),
    PHONE("phone"),
    BIRTH_DATE("dateOfBirth"),
    GENDER("gender"),
}

val DEFAULT_PREFILL_FIELDS: Set<PrefillField> =
    setOf(PrefillField.FIRST_NAME, PrefillField.LAST_NAME, PrefillField.EMAIL, PrefillField.PHONE)

private const val NO_PREFILL_FIELDS = "NONE"

/** Comma separated names; unknown names are dropped; blank gives the default, `NONE` an empty choice. */
fun prefillFieldsFromSetting(raw: String): Set<PrefillField> {
    if (raw.isBlank()) return DEFAULT_PREFILL_FIELDS
    val names = raw.split(',').map { it.trim() }.toSet()
    return PrefillField.entries.filter { it.name in names }.toSet()
}

/** In the enum's order; `NONE` for an empty set, so the choice is not read back as the default. */
fun prefillFieldsToSetting(fields: Set<PrefillField>): String =
    if (fields.isEmpty()) NO_PREFILL_FIELDS else PrefillField.entries.filter { it in fields }.joinToString(",") { it.name }

/** One line of the send window: the card's text, what the form would receive (null when not usable), ticked or not. */
data class PrefillRow(val field: PrefillField, val shown: String, val value: String?, val checked: Boolean)

/** First and last name; when both are blank, the full name cut at its first space. */
private fun names(person: OnboardingPerson, fields: List<OnboardingField>): Pair<String, String> {
    val first = valueOf(person, fields, OnboardingTarget.FIRST_NAME)
    val last = valueOf(person, fields, OnboardingTarget.LAST_NAME)
    if (first.isNotEmpty() || last.isNotEmpty()) return first to last
    val full = valueOf(person, fields, OnboardingTarget.FULL_NAME)
    val space = full.indexOf(' ')
    return if (space < 0) full to "" else full.substring(0, space).trim() to full.substring(space + 1).trim()
}

private fun cardText(person: OnboardingPerson, fields: List<OnboardingField>, field: PrefillField, names: Pair<String, String>): String =
    when (field) {
        PrefillField.FIRST_NAME -> names.first
        PrefillField.LAST_NAME -> names.second
        PrefillField.EMAIL -> valueOf(person, fields, OnboardingTarget.EMAIL)
        PrefillField.PHONE -> valueOf(person, fields, OnboardingTarget.PHONE)
        PrefillField.BIRTH_DATE -> valueOf(person, fields, OnboardingTarget.BIRTH_DATE)
        PrefillField.GENDER -> valueOf(person, fields, OnboardingTarget.GENDER)
    }

/** Always six rows in the enum's order; a row is ticked when it is a default and has a usable value. */
fun prefillRows(person: OnboardingPerson, fields: List<OnboardingField>, defaults: Set<PrefillField>): List<PrefillRow> {
    val names = names(person, fields)
    return PrefillField.entries.map { field ->
        val shown = cardText(person, fields, field, names)
        val value = prefillValue(field, shown)
        PrefillRow(field, shown, value, field in defaults && value != null)
    }
}

/** The cleaned value, as the public page and the rules accept it; null when it cannot be prefilled. */
fun prefillValue(field: PrefillField, text: String): String? = when (field) {
    PrefillField.FIRST_NAME, PrefillField.LAST_NAME -> PortalInputValidator.cleanName(text)
    PrefillField.EMAIL -> PortalInputValidator.cleanEmail(text)
    PrefillField.PHONE -> PortalInputValidator.cleanPhone(text)
    PrefillField.BIRTH_DATE -> birthDateIso(text)
    PrefillField.GENDER -> recogniseGender(text)?.name
}

/** Ticked rows with a value, keyed as the form's `prefill`. */
fun prefillMap(rows: List<PrefillRow>): Map<String, String> =
    rows.mapNotNull { row -> row.value?.takeIf { row.checked }?.let { row.field.key to it } }.toMap()

/**
 * The row of [field] with [text] as the admin typed it: [PrefillRow.shown] is the text, the value is computed
 * again, and the row is ticked exactly when that value is usable. The card is not changed; the other rows neither.
 */
fun withCorrection(rows: List<PrefillRow>, field: PrefillField, text: String): List<PrefillRow> =
    rows.map { row ->
        if (row.field != field) {
            row
        } else {
            val value = prefillValue(field, text)
            row.copy(shown = text, value = value, checked = value != null)
        }
    }

/** The chosen names in the enum's order, joined by ", ": the first capitalised, the others lower-cased; [none] when empty. */
fun prefillSummary(fields: Set<PrefillField>, names: (PrefillField) -> String, none: String): String {
    val chosen = PrefillField.entries.filter { it in fields }.map { names(it) }
    if (chosen.isEmpty()) return none
    return chosen.mapIndexed { index, name ->
        if (index == 0) name.replaceFirstChar { it.uppercase() } else name.lowercase()
    }.joinToString(", ")
}

/** What the send window says about validation before the link is made. */
enum class ReviewNotice { WILL_WAIT, OFF, SITE_OUTDATED, RULES_OUTDATED, UNKNOWN }

/** The setting off is [ReviewNotice.OFF] whatever the check said; not checked yet (null) is [ReviewNotice.UNKNOWN]. */
fun reviewNotice(settingOn: Boolean, readiness: ReviewReadiness?): ReviewNotice = when {
    !settingOn -> ReviewNotice.OFF
    readiness == null -> ReviewNotice.UNKNOWN
    else -> when (readiness) {
        ReviewReadiness.READY -> ReviewNotice.WILL_WAIT
        ReviewReadiness.SITE_OUTDATED -> ReviewNotice.SITE_OUTDATED
        ReviewReadiness.RULES_OUTDATED -> ReviewNotice.RULES_OUTDATED
        ReviewReadiness.UNKNOWN -> ReviewNotice.UNKNOWN
    }
}

private val GENDER_WORDS: Map<String, Gender> = buildMap {
    listOf("femme", "f", "feminin", "female", "woman", "madame", "mme", "mujer", "femenino", "frau", "weiblich", "donna", "femmina", "女")
        .forEach { put(it, Gender.FEMALE) }
    listOf("homme", "h", "m", "masculin", "male", "man", "monsieur", "mr", "hombre", "masculino", "mann", "mannlich", "uomo", "maschio", "男")
        .forEach { put(it, Gender.MALE) }
    listOf("non binaire", "nonbinaire", "non binary", "nonbinary", "no binario", "nb", "divers", "非二元")
        .forEach { put(it, Gender.NON_BINARY) }
    listOf("autre", "other", "otro", "otra", "andere", "altro").forEach { put(it, Gender.OTHER) }
}

/**
 * A gender only when the whole text is one of a short list (accents, case, hyphens and a final
 * period ignored). Anything more is not guessed; nothing gives PREFER_NOT_TO_DISCLOSE.
 */
fun recogniseGender(text: String): Gender? {
    val key = fold(text)
        .replace('-', ' ')
        .replace('_', ' ')
        .removeSuffix(".")
        .replace(Regex("\\s+"), " ")
        .trim()
    return GENDER_WORDS[key]
}

private val ISO_DATE = Regex("^(\\d{4})-(\\d{2})-(\\d{2})$")
private val LOCAL_DATE = Regex("^(\\d{1,2})([./-])(\\d{1,2})\\2(\\d{4})$")

/**
 * `yyyy-MM-dd` as is; `d.M.yyyy`, `d/M/yyyy` or `d-M-yyyy` day first, month first only when the
 * second number is above 12. A two-digit year, a year outside 1900 to this one, or anything else: null.
 */
fun birthDateIso(text: String): String? {
    val trimmed = text.trim()
    val (year, month, day) = ISO_DATE.matchEntire(trimmed)?.destructured?.let { (y, m, d) ->
        Triple(y.toInt(), m.toInt(), d.toInt())
    } ?: LOCAL_DATE.matchEntire(trimmed)?.groupValues?.let { g ->
        val a = g[1].toInt()
        val b = g[3].toInt()
        if (b > 12) Triple(g[4].toInt(), a, b) else Triple(g[4].toInt(), b, a)
    } ?: return null
    if (year < 1900 || year > LocalDate.now().year) return null
    return try {
        LocalDate.of(year, month, day).toString()
    } catch (_: DateTimeException) {
        null
    }
}

/** What the add-volunteer window is opened with: the card's values, a date and a gender only when certain. */
data class VolunteerDraft(
    val firstName: String,
    val lastName: String,
    val email: String,
    val phone: String,
    val dateOfBirthIso: String,
    val gender: Gender?,
)

fun volunteerDraft(person: OnboardingPerson, fields: List<OnboardingField>): VolunteerDraft {
    val (first, last) = names(person, fields)
    val email = valueOf(person, fields, OnboardingTarget.EMAIL)
    return VolunteerDraft(
        firstName = first,
        lastName = last,
        email = PortalInputValidator.cleanEmail(email) ?: email,
        phone = valueOf(person, fields, OnboardingTarget.PHONE),
        dateOfBirthIso = birthDateIso(valueOf(person, fields, OnboardingTarget.BIRTH_DATE)).orEmpty(),
        gender = recogniseGender(valueOf(person, fields, OnboardingTarget.GENDER)),
    )
}

package com.eventmanager.app.onboarding

/**
 * Label recognition. The label is folded: NFD, combining marks of type Mn removed, lower case, then every
 * character that is not a letter, a digit or a spacing combining mark (Mc, Hindi vowel signs) becomes a
 * space, runs of spaces collapse. The server port must do exactly the same (vectors: "targets").
 */
private fun foldLabel(label: String): String {
    val sb = StringBuilder()
    for (c in fold(label)) {
        val keep = c.isLetterOrDigit() || Character.getType(c) == Character.COMBINING_SPACING_MARK.toInt()
        sb.append(if (keep) c else ' ')
    }
    return sb.toString().trim().split(' ').filter { it.isNotEmpty() }.joinToString(" ")
}

private class Keywords(val words: List<String>, val exact: List<String> = emptyList()) {
    val folded = words.map { foldLabel(it) }
    val foldedExact = exact.map { foldLabel(it) }
}

private fun isLatinKeyword(folded: String): Boolean = folded.all { it in 'a'..'z' || it in '0'..'9' || it == ' ' }

/** Latin keywords match whole words (a run of words for "e mail"), the others match as substrings. */
private fun matchesWord(folded: String, padded: String, keyword: String): Boolean =
    if (isLatinKeyword(keyword)) padded.contains(" $keyword ") else folded.contains(keyword)

private fun Keywords.matches(folded: String, padded: String): Boolean =
    folded.isNotEmpty() && (folded in foldedExact || folded.let { f -> this.folded.any { matchesWord(f, padded, it) } })

private val EMAIL_WORDS = Keywords(listOf("email", "e mail", "mail", "courriel", "correo", "邮箱", "郵箱", "电子邮件", "電子郵件", "ईमेल"))
private val PHONE_WORDS = Keywords(listOf("telephone", "tel", "phone", "mobile", "portable", "natel", "telefono", "movil", "celular", "电话", "電話", "手机", "手機", "फोन", "फ़ोन"))
private val BIRTH_WORDS = Keywords(listOf("naissance", "birth", "birthday", "nacimiento", "生日", "出生", "जन्म"))
private val AGE_WORDS = Keywords(listOf("age", "edad", "年龄", "年齡", "उम्र", "आयु"))
private val GENDER_WORDS = Keywords(listOf("genre", "sexe", "gender", "sex", "genero", "sexo", "性别", "性別", "लिंग"))
private val FULL_WORDS = Keywords(listOf("nom complet", "full name", "nombre completo", "姓名", "नाम"), exact = listOf("name"))
private val FIRST_WORDS = Keywords(listOf("prenom", "first name", "firstname", "given name", "nombre", "名字"), exact = listOf("名"))
private val LAST_WORDS = Keywords(
    listOf("nom", "last name", "lastname", "surname", "family name", "apellido", "apellidos", "姓氏"), exact = listOf("姓"),
)

/** The field target a question label stands for, [OnboardingTarget.CUSTOM] when nothing matches. */
fun recogniseTarget(label: String): OnboardingTarget {
    val folded = foldLabel(label)
    if (folded.isEmpty()) return OnboardingTarget.CUSTOM
    val words = folded.split(' ')
    if (words.size > 6 && folded.all { !it.isLetter() || it.code < 0x250 }) return OnboardingTarget.CUSTOM
    val padded = " $folded "
    fun has(w: String) = padded.contains(" $w ")
    return when {
        EMAIL_WORDS.matches(folded, padded) -> OnboardingTarget.EMAIL
        PHONE_WORDS.matches(folded, padded) -> OnboardingTarget.PHONE
        BIRTH_WORDS.matches(folded, padded) -> OnboardingTarget.BIRTH_DATE
        AGE_WORDS.matches(folded, padded) -> OnboardingTarget.AGE
        GENDER_WORDS.matches(folded, padded) -> OnboardingTarget.GENDER
        (has("prenom") && has("nom")) || (has("nombre") && (has("apellido") || has("apellidos"))) ||
            FULL_WORDS.matches(folded, padded) -> OnboardingTarget.FULL_NAME
        FIRST_WORDS.matches(folded, padded) -> OnboardingTarget.FIRST_NAME
        LAST_WORDS.matches(folded, padded) -> OnboardingTarget.LAST_NAME
        else -> OnboardingTarget.CUSTOM
    }
}

/** [current] adapted to [questions]. [detachMissing]: a field whose question is gone becomes a field filled by hand. */
fun fieldsForSource(
    current: List<OnboardingField>,
    questions: List<OnboardingQuestion>,
    detachMissing: Boolean,
): List<OnboardingField> {
    val fields = current.toMutableList()
    val keys = LinkedHashSet<String>()
    for (question in questions) {
        val key = idTrim(question.key)
        if (key.isEmpty() || !keys.add(key)) continue
        if (fields.any { idTrim(it.sourceKey) == key }) continue
        val id = questionFieldId(key)
        val back = fields.indexOfFirst { it.id == id }
        if (back >= 0) {
            fields[back] = fields[back].copy(sourceKey = key)
            continue
        }
        val label = question.label.trim()
        val target = recogniseTarget(label)
        if (target != OnboardingTarget.CUSTOM && fields.none { it.target == target && !idBlank(it.sourceKey) }) {
            val adopt = fields.indexOfFirst { it.target == target && idBlank(it.sourceKey) }
            if (adopt >= 0) {
                fields[adopt] = fields[adopt].copy(sourceKey = key)
                continue
            }
        }
        if (fields.size >= OnboardingLimits.FIELDS) continue
        val name = cleanName(label).ifEmpty { cleanName(key) }
        val recognised = target != OnboardingTarget.CUSTOM && fields.none { it.target == target && !idBlank(it.sourceKey) }
        fields.add(
            OnboardingField(
                id = id,
                label = name,
                target = if (recognised) target else OnboardingTarget.CUSTOM,
                primary = recognised,
                active = true,
                sourceKey = key,
            ),
        )
    }
    if (detachMissing) {
        for (i in fields.indices) {
            val f = fields[i]
            if (!idBlank(f.sourceKey) && idTrim(f.sourceKey) !in keys) fields[i] = f.copy(sourceKey = "")
        }
    }
    return fields
}

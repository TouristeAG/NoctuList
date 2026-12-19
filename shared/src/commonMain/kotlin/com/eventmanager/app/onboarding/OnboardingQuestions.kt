package com.eventmanager.app.onboarding

/*
 * What a TypeScript port must copy exactly (vectors: "targets" and "fields" in onboarding-cases.json):
 *  - Processing is per UTF-16 code unit: a supplementary-plane character is two surrogates, neither is a
 *    letter or a digit, so it becomes a space.
 *  - Fold order: trim (Kotlin isWhitespace), NFD, remove every Mn mark, lower-case.
 *  - After the fold, a unit stays only when it is a letter (\p{L}), a decimal digit (Unicode Nd ONLY: "²" is
 *    not one) or a spacing mark (\p{Mc}); every other unit becomes a space; runs of spaces collapse.
 *    Keywords go through the same fold.
 *  - "Latin" label: every letter of the folded label is below U+0250.
 *  - Word count for the "more than 6 words" cut: text inside (...) is removed from the raw label first, then
 *    the folded words are counted, and only words with at least 2 letters count (digit groups and single
 *    letters such as the "d" of "d'indiquer" do not).
 *  - Latin keywords match whole words (a run of words for "e mail"), others as substrings; "exact" ones
 *    match the whole folded label.
 *  - Ambiguous keywords are recognised by what the label may contain, not by an exclusion list:
 *    - First of all, a label containing any of the words "contact d urgence", "urgence", "emergency",
 *      "parent(s)", "tuteur(s)", "representant", "newsletter", "application" is CUSTOM.
 *    - GENDER: sexe, sex, gender, genero, sexo (and CJK/Hindi); "genre" only as the LAST word, all words before
 *      it among ton, votre, quel, est, mon.
 *    - BIRTH_DATE: the phrases "date de naissance", "ne e le", "ne le", "nee le", "date of birth", and the words
 *      birthdate, birthday, dob, anniversaire (and es/CJK/Hindi); a bare "naissance" or "birth" only when every
 *      word of the label is that word or one of le la l les un une ton ta tes votre vos mon ma mes your my the a.
 *    - LAST_NAME: "nom" as the LAST word with only ton, votre, mon before it; or the phrases "nom de famille",
 *      "nom d usage"; plus last name, lastname, surname, family name, apellido(s), CJK.
 *    - PHONE: nothing at all when the folded label starts with "do you have", "as tu" or "avez vous"; "mobile" or
 *      "portable" alone only for labels of at most 3 words, without "ordinateur", not starting "es tu"/"etes vous".
 *    - FIRST_NAME: prenom, first name, firstname, given name, or the whole label "nombre"; FULL_NAME as in the code.
 *    - The order of the tests is the order of the `when` in recogniseTarget.
 */
private fun foldLabel(label: String): String {
    val sb = StringBuilder()
    for (c in fold(label)) {
        val keep = c.isLetter() || Character.getType(c) == Character.DECIMAL_DIGIT_NUMBER.toInt() ||
            Character.getType(c) == Character.COMBINING_SPACING_MARK.toInt()
        sb.append(if (keep) c else ' ')
    }
    return sb.toString().trim().split(' ').filter { it.isNotEmpty() }.joinToString(" ")
}

private val PARENTHESES = Regex("\\([^)]*\\)")

private fun isLatinKeyword(folded: String): Boolean = folded.all { it in 'a'..'z' || it in '0'..'9' || it == ' ' }

private class Label(raw: String) {
    val folded = foldLabel(raw)
    val words = if (folded.isEmpty()) emptyList() else folded.split(' ')
    val padded = " $folded "
    val tooLong: Boolean = folded.all { !it.isLetter() || it.code < 0x250 } &&
        foldLabel(raw.replace(PARENTHESES, " ")).split(' ').count { w -> w.count { it.isLetter() } >= 2 } > 6

    fun has(keyword: String): Boolean {
        val k = foldLabel(keyword)
        return if (isLatinKeyword(k)) padded.contains(" $k ") else folded.contains(k)
    }

    fun hasAny(vararg keywords: String) = keywords.any(::has)
    fun isExactly(vararg keywords: String) = keywords.any { folded == foldLabel(it) }
}

private val GENRE_PREFIX = setOf("ton", "votre", "quel", "est", "mon")
private val NAME_PREFIX = setOf("ton", "votre", "mon")
private val ARTICLES = setOf("le", "la", "l", "les", "un", "une", "ton", "ta", "tes", "votre", "vos", "mon", "ma", "mes", "your", "my", "the", "a")

/** Never a known field, whatever else the label contains. */
private fun isAboutSomeoneElse(l: Label): Boolean =
    l.hasAny("contact d urgence", "urgence", "emergency", "parent", "parents", "tuteur", "tuteurs", "representant", "newsletter", "application")

private fun genreIsAsked(l: Label): Boolean =
    l.words.lastOrNull() == "genre" && l.words.dropLast(1).all { it in GENRE_PREFIX }

/** Only the words allowed around the keyword: [prefix] before it, nothing after it. */
private fun onlyWithin(l: Label, keyword: String, prefix: Set<String>): Boolean =
    l.words.lastOrNull() == keyword && l.words.dropLast(1).all { it in prefix }

private fun lastNameIsAsked(l: Label): Boolean =
    onlyWithin(l, "nom", NAME_PREFIX) || l.hasAny("nom de famille", "nom d usage")

private fun phoneIsAsked(l: Label): Boolean {
    if (l.folded.startsWith("do you have") || l.folded.startsWith("as tu") || l.folded.startsWith("avez vous")) return false
    if (l.hasAny(
            "telephone", "tel", "phone", "natel", "numero de portable", "numero de mobile", "telefono", "movil",
            "celular", "电话", "電話", "手机", "手機", "फोन", "फ़ोन",
        )
    ) return true
    return l.hasAny("mobile", "portable") && l.words.size <= 3 && !l.has("ordinateur") &&
        !l.folded.startsWith("es tu") && !l.folded.startsWith("etes vous")
}

private fun birthIsAsked(l: Label): Boolean =
    l.hasAny(
        "date de naissance", "ne e le", "ne le", "nee le", "birthdate", "birthday", "dob", "date of birth", "anniversaire",
        "nacimiento", "生日", "出生", "जन्म",
    ) ||
        ((l.has("naissance") || l.has("birth")) && l.words.all { it == "naissance" || it == "birth" || it in ARTICLES })

/** The field target a question label stands for, [OnboardingTarget.CUSTOM] when nothing matches. */
fun recogniseTarget(label: String): OnboardingTarget {
    val l = Label(label)
    if (l.folded.isEmpty() || l.tooLong || isAboutSomeoneElse(l)) return OnboardingTarget.CUSTOM
    return when {
        l.hasAny("email", "e mail", "mail", "courriel", "adresse electronique", "correo", "邮箱", "郵箱", "电子邮件", "電子郵件", "ईमेल") ->
            OnboardingTarget.EMAIL
        phoneIsAsked(l) -> OnboardingTarget.PHONE
        birthIsAsked(l) -> OnboardingTarget.BIRTH_DATE
        l.hasAny("age", "edad", "年龄", "年齡", "उम्र", "आयु") -> OnboardingTarget.AGE
        l.hasAny("sexe", "sex", "gender", "genero", "sexo", "性别", "性別", "लिंग") || genreIsAsked(l) -> OnboardingTarget.GENDER
        (l.has("prenom") && l.has("nom")) || (l.has("nombre") && l.hasAny("apellido", "apellidos")) ||
            l.hasAny("nom complet", "full name", "your name", "nom et prenom", "prenom et nom", "nombre completo", "姓名", "नाम") ||
            l.isExactly("name") -> OnboardingTarget.FULL_NAME
        l.hasAny("prenom", "first name", "firstname", "given name", "名字") || l.isExactly("nombre", "名") -> OnboardingTarget.FIRST_NAME
        lastNameIsAsked(l) || l.hasAny("last name", "lastname", "surname", "family name", "apellido", "apellidos", "姓氏") ||
            l.isExactly("姓") -> OnboardingTarget.LAST_NAME
        else -> OnboardingTarget.CUSTOM
    }
}

/** [current] adapted to [questions]. [detachMissing]: a field whose question is gone becomes a field filled by hand. */
fun fieldsForSource(
    current: List<OnboardingField>,
    questions: List<OnboardingQuestion>,
    detachMissing: Boolean,
): List<OnboardingField> {
    val keys = LinkedHashSet<String>()
    for (question in questions) {
        val key = idTrim(question.key)
        if (key.isNotEmpty()) keys.add(key)
    }
    val fields = current.toMutableList()
    // Detach first, so a field of the old form is free to be adopted by a question of the new one.
    if (detachMissing) {
        for (i in fields.indices) {
            val f = fields[i]
            if (!idBlank(f.sourceKey) && idTrim(f.sourceKey) !in keys) fields[i] = f.copy(sourceKey = "")
        }
    }
    val handled = HashSet<String>()
    for (question in questions) {
        val key = idTrim(question.key)
        if (key.isEmpty() || !handled.add(key)) continue
        if (fields.any { idTrim(it.sourceKey) == key }) continue
        val id = questionFieldId(key)
        val back = fields.indexOfFirst { it.id == id }
        if (back >= 0) {
            fields[back] = fields[back].copy(sourceKey = key)
            continue
        }
        val label = question.label.trim()
        val target = recogniseTarget(label)
        val recognised = target != OnboardingTarget.CUSTOM && fields.none { it.target == target && !idBlank(it.sourceKey) }
        if (recognised) {
            val adopt = fields.indexOfFirst { it.target == target && idBlank(it.sourceKey) }
            if (adopt >= 0) {
                fields[adopt] = fields[adopt].copy(sourceKey = key)
                continue
            }
        }
        if (fields.size >= OnboardingLimits.FIELDS) continue
        fields.add(
            OnboardingField(
                id = id,
                label = cleanName(label).ifEmpty { cleanName(key) },
                target = if (recognised) target else OnboardingTarget.CUSTOM,
                primary = recognised,
                active = true,
                sourceKey = key,
            ),
        )
    }
    return fields
}

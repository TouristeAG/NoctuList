package com.eventmanager.app.onboarding

/*
 * Label recognition, written out so that it can be ported without reading the code. The keyword lists are in
 * the object `KeywordLists` below and are THE data: a port copies them verbatim (same order, same entries,
 * CJK and Hindi included). The rules around them are exactly these, in this order.
 *
 * Folding (vectors "targets" and "fields" in onboarding-cases.json):
 *  - Per UTF-16 code unit: a supplementary-plane character is two surrogates, neither a letter nor a digit,
 *    so it becomes a space.
 *  - Order: trim (Kotlin isWhitespace), NFD, remove every Mn mark, lower-case.
 *  - Then a unit stays only when it is a letter (\p{L}), a decimal digit (Unicode Nd ONLY: "²" is not one) or a
 *    spacing mark (\p{Mc}); every other unit becomes a space; runs of spaces collapse. Keywords are folded too.
 *  - words = the folded label split on spaces.
 *
 * Keyword kinds:
 *  - A "Latin keyword" is one whose folded form only holds a-z, 0-9 and spaces. It matches a run of whole
 *    words of the label (every position where it occurs). Its "end" is the index of the word after the run.
 *  - Any other keyword (CJK, Hindi) matches as a substring of the folded label and has no end (no guard).
 *  - An "exact" entry matches when the whole folded label equals it (no guard).
 *  - A bare word "e" directly before the keyword "mail" belongs to it (for the "preceded by" test).
 *
 * Steps for a label:
 *  1. CUSTOM when the folded label is empty.
 *  2. CUSTOM when it is Latin (every letter below U+0250) and has more than 6 words once the text inside (...) is
 *     removed from the raw label and only words with at least 2 letters are counted.
 *  3. CUSTOM when it contains any BLOCK entry (Latin ones as whole words): someone else's data or a non-field.
 *  4. An "opener" label starts (folded) with one of OPENERS: a yes/no question, never EMAIL nor PHONE.
 *  5. Targets are tried in this order, the first that matches wins; each yields its ends:
 *     EMAIL (keywords, an occurrence is skipped when the word before it is par, by or via; skipped if opener)
 *     PHONE (skipped if opener; keywords with the same par/by/via rule; else mobile/portable ONLY when the label
 *            has at most 3 words, no word "ordinateur", and does not start with "es tu" or "etes vous")
 *     BIRTH_DATE (keywords; else a bare "naissance"/"birth" when EVERY word of the label is naissance, birth or
 *            one of ARTICLES)
 *     AGE (keywords)
 *     GENDER (keywords; else "genre" as the LAST word with only GENRE_PREFIX words before it)
 *     FULL_NAME (the word prenom and the word nom both present [ends of nom]; or the word nombre with apellido
 *            or apellidos [ends of that]; or the keywords; or the whole label equals "name")
 *     FIRST_NAME (keywords; or the whole label equals "nombre" or "名")
 *     LAST_NAME (the word "nom" as the LAST word with only NAME_PREFIX words before it; or the keywords, which
 *            hold the phrases "nom de famille" and "nom d usage"; or the whole label equals "姓")
 *  6. Possessive guard on the winning target: it stands only if at least one of its matches has no end, or its
 *     end is not followed by one of de du d des of for AND at least one more word after that. Otherwise CUSTOM
 *     (it does not fall through to another target). The phrase is matched first: the guard looks after the
 *     whole phrase ("nom de famille", "date de naissance", "numero de telephone" are not continuations).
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

private object KeywordLists {
    val EMAIL = listOf("email", "e mail", "mail", "courriel", "adresse electronique", "correo", "邮箱", "郵箱", "电子邮件", "電子郵件", "ईमेल")
    val PHONE = listOf(
        "telephone", "tel", "phone", "natel", "numero de portable", "numero de mobile", "telefono", "movil",
        "celular", "电话", "電話", "手机", "手機", "फोन", "फ़ोन",
    )
    val PHONE_LOOSE = listOf("mobile", "portable")
    val BIRTH = listOf(
        "date de naissance", "ne e le", "ne le", "nee le", "birthdate", "birthday", "dob", "date of birth", "anniversaire",
        "nacimiento", "生日", "出生", "जन्म",
    )
    val BIRTH_BARE = listOf("naissance", "birth")
    val AGE = listOf("age", "edad", "年龄", "年齡", "उम्र", "आयु")
    val GENDER = listOf("sexe", "sex", "gender", "genero", "sexo", "性别", "性別", "लिंग")
    val FULL = listOf("nom complet", "full name", "your name", "nom et prenom", "prenom et nom", "nombre completo", "姓名", "नाम")
    val FULL_EXACT = listOf("name")
    val FIRST = listOf("prenom", "first name", "firstname", "given name", "名字")
    val FIRST_EXACT = listOf("nombre", "名")
    val LAST = listOf("nom de famille", "nom d usage", "last name", "lastname", "surname", "family name", "apellido", "apellidos", "姓氏")
    val LAST_EXACT = listOf("姓")
    val BLOCK = listOf(
        "contact d urgence", "urgence", "emergency", "parent", "parents", "tuteur", "tuteurs", "representant", "newsletter",
        "application", "parrain", "marraine", "referent", "referrer", "proche", "proches", "ami", "amie", "amis", "amies",
        "conjoint", "conjointe", "partenaire", "enfant", "enfants", "friend", "friends", "sponsor", "guardian",
    )
    val OPENERS = listOf(
        "acceptes tu", "acceptez vous", "souhaites tu", "souhaitez vous", "veux tu", "voulez vous", "do you", "would you",
        "can we", "as tu", "avez vous", "peut on",
    )
    val BY = setOf("par", "by", "via")
    val GENRE_PREFIX = setOf("ton", "votre", "quel", "est", "mon")
    val NAME_PREFIX = setOf("ton", "votre", "mon")
    val ARTICLES = setOf("le", "la", "l", "les", "un", "une", "ton", "ta", "tes", "votre", "vos", "mon", "ma", "mes", "your", "my", "the", "a")
    val GUARD = setOf("de", "du", "d", "des", "of", "for")
}

private val PARENTHESES = Regex("\\([^)]*\\)")

private fun isLatinKeyword(folded: String): Boolean = folded.all { it in 'a'..'z' || it in '0'..'9' || it == ' ' }

private class Label(raw: String) {
    val folded = foldLabel(raw)
    val words = if (folded.isEmpty()) emptyList() else folded.split(' ')
    val tooLong: Boolean = folded.all { !it.isLetter() || it.code < 0x250 } &&
        foldLabel(raw.replace(PARENTHESES, " ")).split(' ').count { w -> w.count { it.isLetter() } >= 2 } > 6

    fun has(keyword: String): Boolean = ends(listOf(keyword)) != null
    fun hasAny(keywords: List<String>): Boolean = ends(keywords) != null
    fun isExactly(keywords: List<String>): Boolean = keywords.any { folded == foldLabel(it) }

    /** Ends of every match (-1: no end), null when nothing matches. See the steps in the top comment. */
    fun ends(keywords: List<String>, notAfter: Set<String> = emptySet()): List<Int>? {
        val out = ArrayList<Int>()
        for (raw in keywords) {
            val k = foldLabel(raw)
            if (k.isEmpty()) continue
            if (isLatinKeyword(k)) {
                val kw = k.split(' ')
                for (i in 0..words.size - kw.size) {
                    if (words.subList(i, i + kw.size) != kw) continue
                    var start = i
                    if (k == "mail" && start > 0 && words[start - 1] == "e") start--
                    if (start > 0 && words[start - 1] in notAfter) continue
                    out.add(i + kw.size)
                }
            } else if (folded.contains(k)) {
                out.add(-1)
            }
        }
        return out.ifEmpty { null }
    }

    fun stands(ends: List<Int>): Boolean =
        ends.any { it < 0 || !(it + 1 < words.size && words[it] in KeywordLists.GUARD) }
}

private val NO_END = listOf(-1)

/** What the label asks for, with the ends of its matches; null when it matches no target. */
private fun matchTarget(l: Label): Pair<OnboardingTarget, List<Int>>? {
    val k = KeywordLists
    val opener = k.OPENERS.any { l.folded.startsWith(it) }
    if (!opener) l.ends(k.EMAIL, k.BY)?.let { return OnboardingTarget.EMAIL to it }
    if (!opener) {
        l.ends(k.PHONE, k.BY)?.let { return OnboardingTarget.PHONE to it }
        if (l.words.size <= 3 && !l.has("ordinateur") && !l.folded.startsWith("es tu") && !l.folded.startsWith("etes vous")) {
            l.ends(k.PHONE_LOOSE, k.BY)?.let { return OnboardingTarget.PHONE to it }
        }
    }
    l.ends(k.BIRTH)?.let { return OnboardingTarget.BIRTH_DATE to it }
    if (l.hasAny(k.BIRTH_BARE) && l.words.all { it in k.BIRTH_BARE || it in k.ARTICLES }) return OnboardingTarget.BIRTH_DATE to NO_END
    l.ends(k.AGE)?.let { return OnboardingTarget.AGE to it }
    l.ends(k.GENDER)?.let { return OnboardingTarget.GENDER to it }
    if (l.words.lastOrNull() == "genre" && l.words.dropLast(1).all { it in k.GENRE_PREFIX }) return OnboardingTarget.GENDER to NO_END
    val full = (if (l.has("prenom")) l.ends(listOf("nom")) else null)
        ?: (if (l.has("nombre")) l.ends(listOf("apellido", "apellidos")) else null)
        ?: l.ends(k.FULL)
        ?: (if (l.isExactly(k.FULL_EXACT)) NO_END else null)
    if (full != null) return OnboardingTarget.FULL_NAME to full
    val first = l.ends(k.FIRST) ?: (if (l.isExactly(k.FIRST_EXACT)) NO_END else null)
    if (first != null) return OnboardingTarget.FIRST_NAME to first
    if (l.words.lastOrNull() == "nom" && l.words.dropLast(1).all { it in k.NAME_PREFIX }) return OnboardingTarget.LAST_NAME to NO_END
    val last = l.ends(k.LAST) ?: (if (l.isExactly(k.LAST_EXACT)) NO_END else null)
    if (last != null) return OnboardingTarget.LAST_NAME to last
    return null
}

/** The field target a question label stands for, [OnboardingTarget.CUSTOM] when nothing matches. */
fun recogniseTarget(label: String): OnboardingTarget {
    val l = Label(label)
    if (l.folded.isEmpty() || l.tooLong || l.hasAny(KeywordLists.BLOCK)) return OnboardingTarget.CUSTOM
    val (target, ends) = matchTarget(l) ?: return OnboardingTarget.CUSTOM
    return if (l.stands(ends)) target else OnboardingTarget.CUSTOM
}

/**
 * [current] adapted to [questions]. [detachMissing]: a field whose question is gone becomes a field filled by hand.
 * [adopt]: a recognised question takes the free field of its target (a default field nobody fills yet). Only when
 * linking: afterwards, answers to a new question may already be stored under its own question id, so a new question
 * always gets that field ([questionFieldId]) and its target only when no field has it yet. The server's
 * `fieldsForSource(…, adopt)` is the same (vectors: "fields").
 */
fun fieldsForSource(
    current: List<OnboardingField>,
    questions: List<OnboardingQuestion>,
    detachMissing: Boolean,
    adopt: Boolean = true,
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
        val recognised = target != OnboardingTarget.CUSTOM && fields.none { it.target == target && (!adopt || !idBlank(it.sourceKey)) }
        if (recognised && adopt) {
            val free = fields.indexOfFirst { it.target == target && idBlank(it.sourceKey) }
            if (free >= 0) {
                fields[free] = fields[free].copy(sourceKey = key)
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

private val INVISIBLE = Regex("[\\p{Cc}\\u061C\\u200B\\u200E\\u200F\\u202A-\\u202E\\u2066-\\u2069\\uFEFF]")

/**
 * [text] without control characters (line breaks, NUL), bidi controls (U+061C, U+200E, U+200F, U+202A-U+202E,
 * U+2066-U+2069), U+200B and U+FEFF, as the reception link cleans the keys and labels it receives: a label shown in
 * the settings cannot reorder or hide text. ZWJ and ZWNJ (U+200D, U+200C) stay, as do other format characters: they
 * shape Hindi, Persian and emoji. Applied to the labels of fields made from a source's questions. The server's
 * `visibleText` is the same (vectors: "visibleLabels").
 */
fun visibleText(text: String): String = text.replace(INVISIBLE, "")

/**
 * [current] followed by the questions of [incoming] whose key it does not have yet, in their order, up to
 * [OnboardingLimits.FIELDS] questions; null when there is none to add. A known question keeps its label. The
 * server's `questionsWithNew` is the same (vectors: "newQuestions").
 */
fun questionsWithNew(current: List<OnboardingQuestion>, incoming: List<OnboardingQuestion>): List<OnboardingQuestion>? {
    val known = current.mapTo(HashSet()) { idTrim(it.key) }
    val added = ArrayList<OnboardingQuestion>()
    for (question in incoming) {
        if (current.size + added.size >= OnboardingLimits.FIELDS) break
        val key = idTrim(question.key)
        if (key.isEmpty() || !known.add(key)) continue
        added += question.copy(key = key)
    }
    return if (added.isEmpty()) null else current + added
}

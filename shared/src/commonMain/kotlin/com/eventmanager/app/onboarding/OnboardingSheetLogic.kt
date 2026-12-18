package com.eventmanager.app.onboarding

data class SheetField(val field: OnboardingField, val value: String)

/**
 * [toFill] are the active, non-primary fields without a value for this person, offered by the
 * "add an answer" menu (an empty primary field already shows in the first block, ready to fill).
 */
data class SheetContent(
    val primary: List<SheetField>,
    val secondary: List<SheetField>,
    val toFill: List<OnboardingField> = emptyList(),
)

/** Active fields only, in configuration order; primary ones first block, the others second. Empty secondary values are left out, empty primary ones are kept. */
fun sheetContent(person: OnboardingPerson, fields: List<OnboardingField>): SheetContent {
    val active = fields.filter { it.active }
    val primary = active.filter { it.primary }.map { SheetField(it, person.fields[it.id].orEmpty()) }
    val others = active.filter { !it.primary }.map { SheetField(it, person.fields[it.id].orEmpty()) }
    val (secondary, empty) = others.partition { it.value.isNotBlank() }
    return SheetContent(primary, secondary, empty.map { it.field })
}

/** The "other answers" block shows when there are values, or when it can offer fields to fill. */
fun showOtherAnswers(content: SheetContent, editable: Boolean): Boolean =
    content.secondary.isNotEmpty() || (editable && content.toFill.isNotEmpty())

/** Whether an answer edited in place is written: only when its saved form changed, so an empty new answer writes nothing. */
fun answerNeedsSave(value: String, original: String): Boolean = cleanText(value) != cleanText(original)

/** "Reçue le …" line: null for a manual person. */
fun receivedAt(person: OnboardingPerson): Long? =
    if (person.source.kind == OnboardingSourceKind.MANUAL || person.source.receivedAt <= 0L) null else person.source.receivedAt

/**
 * What the note field shows after a remote snapshot brings [remote]: the remote text when nothing
 * was typed since the last save ([local] equals [saved]) and it is not the echo of that save, or
 * null to keep the local text untouched.
 */
fun noteFromRemote(local: String, saved: String, remote: String): String? =
    if (local == saved && remote != cleanText(saved)) remote else null

/** True when [local] differs from the last saved text once both are cleaned as the service stores them. */
fun noteNeedsSave(local: String, saved: String): Boolean = cleanText(local) != cleanText(saved)

/** Archived people matching [query] on name or e-mail, as the board's search does, most recently archived first. */
fun archivedPeople(people: List<OnboardingPerson>, fields: List<OnboardingField>, query: String): List<OnboardingPerson> {
    val needle = fold(query)
    return people
        .filter { it.status == OnboardingStatus.ARCHIVED }
        .filter { person ->
            needle.isEmpty() ||
                fold(displayName(person, fields)).contains(needle) ||
                fold(valueOf(person, fields, OnboardingTarget.EMAIL)).contains(needle)
        }
        .sortedByDescending { it.archivedAt }
}

/** E-mail and phone keep a full-width row with their copy button; other values fit in half a row. */
fun isWideSheetValue(field: OnboardingField): Boolean =
    field.target == OnboardingTarget.EMAIL || field.target == OnboardingTarget.PHONE

/**
 * The first block of the sheet as rows of one or two values, in configuration order: two short values
 * side by side, e-mail and phone alone, and the value being edited ([editingId]) alone so its editor
 * has the whole width. A short value with no short neighbour takes its row alone.
 */
fun sheetKeyRows(items: List<SheetField>, editingId: String?): List<List<SheetField>> {
    fun alone(item: SheetField) = isWideSheetValue(item.field) || item.field.id == editingId
    val rows = mutableListOf<List<SheetField>>()
    var i = 0
    while (i < items.size) {
        val item = items[i]
        val next = items.getOrNull(i + 1)
        if (!alone(item) && next != null && !alone(next)) {
            rows += listOf(item, next)
            i += 2
        } else {
            rows += listOf(item)
            i += 1
        }
    }
    return rows
}

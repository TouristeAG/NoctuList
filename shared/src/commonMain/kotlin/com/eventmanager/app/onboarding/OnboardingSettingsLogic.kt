package com.eventmanager.app.onboarding

/** Longest column, check or field name, in characters. */
const val ONBOARDING_NAME_MAX = 40

/**
 * Typed or pasted text kept within [max] characters: a paste that is too long is cut, not refused,
 * and never in the middle of a surrogate pair.
 */
fun capInput(text: String, max: Int): String {
    if (text.length <= max) return text
    var cut = text.take(max)
    if (cut.isNotEmpty() && cut.last().isHighSurrogate()) cut = cut.dropLast(1)
    return cut
}

/** A name as it is saved: trimmed and at most [ONBOARDING_NAME_MAX] characters. Blank means invalid. */
fun cleanName(raw: String): String = raw.trim().take(ONBOARDING_NAME_MAX).trim()

/** [list] with the item at [from] moved to [to]. Out-of-range indices return the list unchanged. */
fun <T> moveItem(list: List<T>, from: Int, to: Int): List<T> {
    if (from !in list.indices || to !in list.indices || from == to) return list
    return list.toMutableList().apply { add(to, removeAt(from)) }
}

/** The board with a new last column, or null at [OnboardingLimits.COLUMNS] or for a blank name. */
fun addColumn(board: OnboardingBoard, name: String, id: String): OnboardingBoard? {
    val clean = cleanName(name)
    if (clean.isEmpty() || board.columns.size >= OnboardingLimits.COLUMNS) return null
    return board.copy(columns = board.columns + OnboardingColumn(id, clean))
}

/** The board with [columnId] renamed, or null for a blank name. */
fun renameColumn(board: OnboardingBoard, columnId: String, name: String): OnboardingBoard? {
    val clean = cleanName(name)
    if (clean.isEmpty()) return null
    return board.copy(columns = board.columns.map { if (it.id == columnId) it.copy(name = clean) else it })
}

/** The board with a new last check, or null at [OnboardingLimits.CHECKS] or for a blank name. */
fun addCheck(board: OnboardingBoard, name: String, id: String): OnboardingBoard? {
    val clean = cleanName(name)
    if (clean.isEmpty() || board.checks.size >= OnboardingLimits.CHECKS) return null
    return board.copy(checks = board.checks + OnboardingCheck(id, clean))
}

/** The board without [checkId]. The marks already stored on cards stay and are ignored. */
fun removeCheck(board: OnboardingBoard, checkId: String): OnboardingBoard =
    board.copy(checks = board.checks.filter { it.id != checkId })

/** [fields] with a field filled by hand, or null at [OnboardingLimits.FIELDS] or for a blank label. */
fun addManualField(fields: List<OnboardingField>, label: String, id: String): List<OnboardingField>? {
    val clean = cleanName(label)
    if (clean.isEmpty() || fields.size >= OnboardingLimits.FIELDS) return null
    return fields + OnboardingField(id, clean, OnboardingTarget.CUSTOM, primary = false, active = true, sourceKey = "")
}

/** [fields] with [fieldId] relabelled, or null for a blank label. */
fun renameField(fields: List<OnboardingField>, fieldId: String, label: String): List<OnboardingField>? {
    val clean = cleanName(label)
    if (clean.isEmpty()) return null
    return fields.map { if (it.id == fieldId) it.copy(label = clean) else it }
}

/**
 * [fields] with [fieldId] pointing to [target]. A built-in target is held by one field only: the
 * field that had it becomes a free field.
 */
fun setTarget(fields: List<OnboardingField>, fieldId: String, target: OnboardingTarget): List<OnboardingField> {
    if (fields.none { it.id == fieldId }) return fields
    return fields.map {
        when {
            it.id == fieldId -> it.copy(target = target)
            target != OnboardingTarget.CUSTOM && it.target == target -> it.copy(target = OnboardingTarget.CUSTOM)
            else -> it
        }
    }
}

private val SPACE_BEFORE_MARK = Regex("[ \\t]+(?=[?!:;»])")
private val SPACE_AFTER_GUILLEMET = Regex("(?<=«)[ \\t]+")

/**
 * A field label as displayed (never as stored): the space before `?`, `!`, `:`, `;` or `»` and after `«`
 * becomes a non-breaking space, so a wrapped label never leaves a punctuation mark alone on a line.
 */
fun displayLabel(label: String): String =
    label.replace(SPACE_BEFORE_MARK, "\u00A0").replace(SPACE_AFTER_GUILLEMET, "\u00A0")
